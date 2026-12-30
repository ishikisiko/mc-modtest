package com.example.yuanxian.client.combat;

import com.example.yuanxian.combat.art.ArtDefinition;
import com.example.yuanxian.combat.network.MentorTrialState;
import com.example.yuanxian.combat.network.MentorTrialState.Phase;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.growth.TechniqueCombatGrowth;
import com.example.yuanxian.entity.ModEntities;
import com.example.yuanxian.entity.npc.NpcEntity;
import com.example.yuanxian.portrait.NpcColours;
import com.example.yuanxian.sim.runtime.WorldSimText;
import com.mojang.math.Axis;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

/** 只向本人投影。长老模型不加入 ClientLevel，玩家使用独立骨架，不替换真实手持物。 */
public final class ClientMentorTrial {
    private static ClientLevel level;
    private static MentorTrialState state;
    private static long start;
    private static NpcEntity instructor;
    private static TechniqueDemo move;
    private static boolean sent;
    private static boolean awaitRelease;

    private ClientMentorTrial() {}

    public static void install() {
        MentorTrialState.install(ClientMentorTrial::receive);
        NeoForge.EVENT_BUS.addListener(ClientMentorTrial::render);
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> {
            var mc = Minecraft.getInstance();
            if (state != null && (mc.level != level || mc.player == null || !mc.player.isAlive())) clear();
            if (awaitRelease && !ClientCombatKeyMappings.ART_PRIMARY.isDown()) awaitRelease = false;
        });
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> clear());
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.Clone event) -> clear());
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Opening event) -> {
            if (state != null && event.getNewScreen() instanceof PauseScreen) {
                PacketDistributor.sendToServer(new MentorTrialState.Intent(state.ticket(), true));
            }
        });
    }

    private static void clear() {
        move = null;
        instructor = null;
        level = null;
        state = null;
        sent = false;
    }

    static TechniqueActor actor(LivingEntity entity) {
        return instructor != null && entity == instructor && move != null ? move.actor : null;
    }

    /** 只接管第一槽的一次新按下。按住按键到试招结束时，先等松开再恢复原槽。 */
    static boolean consumePrimary(boolean pressed) {
        if (state == null || state.phase() == Phase.TRAVEL) return awaitRelease;
        awaitRelease = true;
        if (pressed && !sent && state.phase() == Phase.READY) {
            sent = true;
            PacketDistributor.sendToServer(new MentorTrialState.Intent(state.ticket(), false));
        }
        return true;
    }

    private static void receive(MentorTrialState update) {
        var mc = Minecraft.getInstance();
        if (update.phase() == Phase.END) {
            if (state != null && state.ticket().equals(update.ticket())) clear();
            return;
        }
        if (mc.player == null || mc.level == null || !mc.player.isAlive()) return;
        clear();
        level = mc.level;
        state = update;
        if (state.phase() == Phase.TRAVEL) return;
        var definition = ModCultivationRegistries.technique(level.registryAccess(), state.technique()).orElse(null);
        if (definition == null) {
            PacketDistributor.sendToServer(new MentorTrialState.Intent(state.ticket(), true));
            return;
        }
        var technique = Component.translatable(definition.translationKey());
        if (state.phase() == Phase.READY) {
            var key = ClientCombatKeyMappings.ART_PRIMARY;
            var prompt = key.isUnbound() ? Component.literal("请先在控制设置中绑定第一个技能键。")
                    : Component.literal("按 ").append(key.getTranslatedKeyMessage()).append(" 试用《").append(technique).append("》");
            mc.player.displayClientMessage(prompt, true);
            return;
        }
        var origin = state.origin();
        var growth = TechniqueCombatGrowth.fromProgress(null, state.technique(), definition);
        move = new TechniqueDemo(state.technique(), definition, growth, ChatFormatting.AQUA.getColor());
        if (state.phase() == Phase.DEMONSTRATE) {
            instructor = ModEntities.CULTIVATOR.get().create(level);
            if (instructor != null) {
                instructor.setLook(state.look());
                instructor.setColours(NpcColours.unpack(state.colours()));
                instructor.setPos(origin.x, origin.y, origin.z);
                move.actor.instructor(instructor);
            }
            String realm = ResourceLocation.parse(state.realm().realmId()).getPath();
            mc.player.displayClientMessage(Component.literal(state.name() + "（").append(WorldSimText.stage(realm, state.realm().stage()))
                    .append("）正在演示《").append(technique).append("》"), true);
        } else {
            mc.player.displayClientMessage(Component.literal("正在试用《").append(technique).append("》"), true);
        }
        start = ClientCombatClock.ticks();
        ArtDefinition.find(state.technique()).ifPresent(art -> level.playLocalSound(origin.x, origin.y, origin.z,
                SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, .5f, art.castPitch(), false));
    }

    private static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || move == null) return;
        var mc = Minecraft.getInstance();
        if (mc.level != level || mc.player == null || !mc.player.isAlive()) return;
        double elapsed = ClientCombatClock.now(event.getPartialTick().getGameTimeDeltaPartialTick(false)) - start;
        if (elapsed >= state.ticks()) return;
        var buffers = mc.renderBuffers().bufferSource();
        var graphics = new GuiGraphics(mc, buffers);
        var offset = state.origin().subtract(event.getCamera().getPosition());
        graphics.pose().translate(offset.x, offset.y, offset.z);
        graphics.pose().mulPose(Axis.YP.rotationDegrees(-state.yaw()));
        move.project(graphics, elapsed, state.ticks());
        buffers.endBatch();
    }
}
