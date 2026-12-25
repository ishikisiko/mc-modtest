package com.example.yuanxian.client.combat;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.combat.network.PoiseState;
import com.example.yuanxian.combat.runtime.PoiseRules;
import com.example.yuanxian.entity.beast.BeastEntity;
import com.example.yuanxian.entity.beast.YanDengzhenEntity;
import com.example.yuanxian.entity.beast.ZhuJiuyinEntity;
import com.example.yuanxian.entity.npc.NpcEntity;
import it.unimi.dsi.fastutil.ints.Int2FloatOpenHashMap;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import org.joml.Vector4f;

/** 敌人头顶的血条和韧性条，只显示本人打中过的敌人。血量读原版同步值，韧性读服务器回执。 */
@EventBusSubscriber(modid = YuanxianMod.MOD_ID, value = Dist.CLIENT)
final class EnemyBars {
    private static final double RANGE = 24;
    private static final Map<Integer, EnemyBar> BARS = new HashMap<>();
    /** 上一刻的血量比例，用来给第一次命中留出掉血拖尾。 */
    private static Int2FloatOpenHashMap healthBefore = new Int2FloatOpenHashMap();
    private static ClientLevel level;
    private static long lastFrame;
    private static float seconds;

    private EnemyBars() { }

    static void install() {
        PoiseState.install(EnemyBars::receive);
        com.example.yuanxian.combat.network.DamageNumber.install(DamageNumbers::receive);
    }

    static void register(RegisterGuiLayersEvent event) {
        event.registerBelow(VanillaGuiLayers.CROSSHAIR,
                ResourceLocation.fromNamespaceAndPath(YuanxianMod.MOD_ID, "enemy_bars"), EnemyBars::render);
    }

    private static boolean eligible(Minecraft mc, Mob mob) {
        return !(mob instanceof EnderDragon) && !(mob instanceof WitherBoss)
                && !(mob instanceof OwnableEntity pet && mc.player.getUUID().equals(pet.getOwnerUUID()));
    }

    private static EnemyBar open(Mob mob, float before) {
        boolean boss = !(mob instanceof NpcEntity) && PoiseRules.get().boss(EntityType.getKey(mob.getType()));
        return BARS.computeIfAbsent(mob.getId(), id -> new EnemyBar(before, boss));
    }

    private static float health(Mob mob) {
        return mob.getMaxHealth() <= 0 ? 0 : Math.clamp(mob.getHealth() / mob.getMaxHealth(), 0, 1);
    }

    private static void receive(PoiseState state) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.level != level || mc.player == null
                || !(mc.level.getEntity(state.entityId()) instanceof Mob mob)) return;
        var bar = BARS.get(mob.getId());
        if (bar == null) {
            if (state.attackerId() != mc.player.getId() || !eligible(mc, mob)) return;
            bar = open(mob, healthBefore.getOrDefault(mob.getId(), health(mob)));
        }
        bar.poise(state.lost(), state.stun() / 20F, state.guard() / 20F, state.slowMove());
    }

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (mc.level != level) {
            DamageNumbers.clear();
            BARS.clear();
            healthBefore.clear();
            level = mc.level;
        }
        if (level == null || mc.player == null || mc.isPaused()) return;
        var now = new Int2FloatOpenHashMap();
        for (var entity : level.entitiesForRendering()) {
            if (!(entity instanceof Mob mob)) continue;
            int id = mob.getId();
            float health = health(mob), before = healthBefore.getOrDefault(id, health);
            now.put(id, health);
            var bar = BARS.get(id);
            if (bar == null) {
                var source = mob.getLastDamageSource();
                if (source == null || source.getEntity() != mc.player || !mob.isAlive() && health >= before
                        || !eligible(mc, mob)) continue;
                bar = open(mob, before);
            }
            bar.health(health);
            bar.visible = mc.player.distanceToSqr(mob) <= RANGE * RANGE && !mob.isInvisibleTo(mc.player)
                    && mc.player.hasLineOfSight(mob);
        }
        healthBefore = now;
        BARS.entrySet().removeIf(entry -> entry.getValue().done() || !(level.getEntity(entry.getKey()) instanceof Mob));
    }

    @SubscribeEvent
    static void capture(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        var mc = Minecraft.getInstance();
        long now = Util.getNanos();
        float dt = lastFrame == 0 || mc.isPaused() ? 0 : Math.clamp((now - lastFrame) * 1.0E-9F, 0, .1F);
        lastFrame = now;
        seconds = (seconds + dt) % 3600;
        if (mc.level != level) return;
        DamageNumbers.capture(event, dt);
        if (BARS.isEmpty()) return;
        var rules = PoiseRules.get();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        BARS.forEach((id, bar) -> {
            if (!(level.getEntity(id) instanceof Mob mob)) {
                bar.w = 0;
                return;
            }
            boolean slow = mob instanceof BeastEntity beast
                    && beast.shownMove().filter(move -> move.windupTicks() >= rules.heavyWindup()).isPresent();
            bar.advance(dt, mob.isAlive(), slow, rules.heavyFactor());
            // 碰撞体只覆盖躯干，预留冠、石阶及上层角灯的高度。
            double height = mob instanceof YanDengzhenEntity ? 4.68
                    : mob instanceof ZhuJiuyinEntity ? 9.45 : mob.getBbHeight();
            double lift = height + (mob.shouldShowName() ? .75 : .26);
            var at = mob.getPosition(partial).add(0, lift, 0).subtract(event.getCamera().getPosition());
            bar.distance = at.length();
            bar.near = bar.distance < (bar.near ? 5.5 : 4.5);
            var clip = new Vector4f((float) at.x, (float) at.y, (float) at.z, 1);
            event.getModelViewMatrix().transform(clip);
            event.getProjectionMatrix().transform(clip);
            bar.x = clip.x;
            bar.y = clip.y;
            bar.w = clip.w;
        });
    }

    private static void render(GuiGraphics g, DeltaTracker delta) {
        var mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.level != level || mc.player == null) return;
        DamageNumbers.render(g);
        if (BARS.isEmpty()) return;
        boolean health = EnemyBarConfig.health(), poise = EnemyBarConfig.poise();
        if (!health && !poise) return;
        var window = mc.getWindow();
        int width = window.getWidth(), height = window.getHeight();
        float toGui = (float) (1 / window.getGuiScale());
        BARS.values().stream().filter(bar -> bar.w > .05F)
                .sorted(Comparator.comparingDouble((EnemyBar bar) -> bar.distance).reversed()).forEach(bar -> {
                    int x = Math.round((bar.x / bar.w * .5F + .5F) * width);
                    int y = Math.round((.5F - bar.y / bar.w * .5F) * height);
                    // 按屏幕像素取整格。1080p 下近处 3 像素一格，离开 5 格后 2 像素一格。
                    int unit = Math.max(1, Math.round(height / (bar.near ? 360F : 540F)));
                    if (Math.abs(x - width / 2) > width / 2 + 80 * unit || y < -20 * unit || y > height + 20 * unit) return;
                    var pose = g.pose();
                    pose.pushPose();
                    pose.scale(toGui, toGui, 1);
                    pose.translate(x, y, 0);
                    pose.scale(unit, unit, 1);
                    g.drawManaged(() -> EnemyBarPainter.paint(g, bar, health, poise, seconds));
                    pose.popPose();
                });
    }
}
