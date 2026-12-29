package com.example.yuanxian.client.combat;

import com.example.yuanxian.client.cultivation.panel.PanelAssets;
import com.example.yuanxian.cultivation.fate.MartialLegacy;
import com.example.yuanxian.cultivation.fate.MartialLegacy.Form;
import com.example.yuanxian.cultivation.fate.MartialNetwork;
import com.example.yuanxian.cultivation.fate.MartialRules;
import com.example.yuanxian.cultivation.fate.MartialRuntime;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.client.model.pipeline.VertexConsumerWrapper;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.TriState;
import org.joml.Matrix4f;

/** 战影仅借用玩家渲染器和皮肤，从不加入 ClientLevel 的实体列表。 */
public final class ClientMartialFates {
    private static ClientLevel world;
    private static final Map<UUID, MartialNetwork.Status> STATUS = new HashMap<>();
    private static final Map<UUID, Cast> CASTS = new HashMap<>();
    private static final Map<UUID, Company> COMPANIES = new HashMap<>();

    private ClientMartialFates() {}

    static void install() {
        MartialNetwork.install(ClientMartialFates::status, ClientMartialFates::formation, ClientMartialFates::motion);
        NeoForge.EVENT_BUS.addListener(ClientMartialFates::render);
        NeoForge.EVENT_BUS.addListener((RenderNameTagEvent event) -> {
            if (event.getEntity() instanceof Projection) event.setCanRender(TriState.FALSE);
        });
    }

    private static void ensureWorld() {
        if (world == Minecraft.getInstance().level) return;
        world = Minecraft.getInstance().level;
        STATUS.clear();
        CASTS.clear();
        COMPANIES.clear();
    }

    static void tick() {
        ensureWorld();
        long now = ClientCombatClock.ticks();
        COMPANIES.values().removeIf(c -> now >= c.until);
        CASTS.values().removeIf(c -> now >= c.start + c.duration);
        if (world != null && now % 100 == 0) STATUS.keySet().removeIf(id -> world.getPlayerByUUID(id) == null);
    }

    private static void status(MartialNetwork.Status state) {
        ensureWorld();
        if (state.banner() || state.forms() != 0) STATUS.put(state.owner(), state);
        else STATUS.remove(state.owner());
    }

    public static MartialNetwork.Status local() {
        ensureWorld();
        var player = Minecraft.getInstance().player;
        return player == null ? null : STATUS.get(player.getUUID());
    }

    static MartialNetwork.Status of(AbstractClientPlayer player) {
        return player instanceof Projection ? null : STATUS.get(player.getUUID());
    }

    public static PanelAssets.Icon formIcon(Form form) {
        return icon("true_form_" + form.name().toLowerCase(Locale.ROOT));
    }

    public static PanelAssets.Icon skillIcon(ResourceLocation id, PanelAssets.Icon fallback) {
        if (MartialRuntime.MUSTER.equals(id)) return icon("muster");
        if (!MartialRuntime.TRUE_FORM.equals(id)) return fallback;
        var state = local();
        return formIcon(state == null ? Form.WOLF : state.selected());
    }

    private static PanelAssets.Icon icon(String name) {
        return new PanelAssets.Icon(ResourceLocation.fromNamespaceAndPath("yuanxian",
                "textures/gui/advanced_arts/" + name + ".png"), 32);
    }

    private static void motion(MartialNetwork.Motion motion) {
        ensureWorld();
        if (motion.ticks() == 0) CASTS.remove(motion.owner());
        else CASTS.put(motion.owner(), new Cast(motion.form(), ClientCombatClock.ticks(), motion.ticks()));
    }

    private record Cast(Form form, long start, int duration) {
        float progress(float partial) {
            return (float) Math.clamp((ClientCombatClock.now(partial) - start) / duration, 0, 1);
        }

        float arm(HumanoidArm arm, float t) {
            float side = arm == HumanoidArm.RIGHT ? 1 : -1;
            return switch (form) {
                case WOLF -> {
                    float contact = side == 1 ? (float) MartialRules.get().wolf().ticks() / duration : 1;
                    yield -.8f - 1.25f * Math.max(0, 1 - Math.abs(t - contact) * 4);
                }
                case TIGER -> -1.4f - 1.22f * (float) Math.sin(Math.PI * t);
                case APE -> -1.1f - 1.97f * Math.min(1, Math.min(t * 2.5f, (1 - t) * 4));
                case DRAGON -> -1.5f + side * .64f * (float) Math.sin(Math.TAU * t);
            };
        }

        float spread(float t) {
            return switch (form) {
                case WOLF -> .35f;
                case TIGER -> .65f * (1 - t);
                case APE -> .28f;
                case DRAGON -> .8f * (float) Math.cos(Math.TAU * t);
            };
        }
    }

    static void firstPerson(AbstractClientPlayer player, HumanoidArm side, Matrix4f arm, float partial) {
        var cast = CASTS.get(player.getUUID());
        if (cast == null) return;
        float t = cast.progress(partial);
        float sign = side == HumanoidArm.RIGHT ? 1 : -1;
        float lift = -cast.arm(side, t) - 1.4f;
        arm.translate(0, -.18f * lift, -.23f * lift).rotateX(-.48f * lift).rotateZ(sign * cast.spread(t) * .65f);
    }

    static boolean pose(PlayerModel<?> model, AbstractClientPlayer actor, float partial) {
        if (actor instanceof Projection echo) {
            float thrust = echo.thrust(partial);
            model.rightArm.xRot = -1.05f + .86f * thrust + echo.getXRot() * (float) (Math.PI / 180);
            model.rightArm.yRot = -.2f + .18f * thrust;
            model.leftArm.xRot = -1.13f + .26f * thrust;
            model.leftArm.yRot = .47f;
            model.body.yRot = .36f * (1 - thrust);
            model.body.xRot = thrust * .22f;
            model.leftLeg.xRot = .31f;
            model.rightLeg.xRot = -.38f;
            model.leftPants.copyFrom(model.leftLeg);
            model.rightPants.copyFrom(model.rightLeg);
        } else {
            var cast = CASTS.get(actor.getUUID());
            if (cast == null) return false;
            float t = cast.progress(partial);
            model.rightArm.xRot = cast.arm(HumanoidArm.RIGHT, t);
            model.leftArm.xRot = cast.arm(HumanoidArm.LEFT, t);
            model.rightArm.zRot = cast.spread(t);
            model.leftArm.zRot = -model.rightArm.zRot;
            model.body.xRot = cast.form == Form.APE ? .72f * t * t : .25f;
            model.body.yRot = cast.form == Form.WOLF ? .47f * (float) Math.sin(t * Math.TAU) : 0;
        }
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftSleeve.copyFrom(model.leftArm);
        model.jacket.copyFrom(model.body);
        return true;
    }

    private static final class Projection extends RemotePlayer {
        private long strike = -100;
        Projection(ClientLevel level, AbstractClientPlayer owner, MartialNetwork.Shadow shadow) {
            super(level, owner.getGameProfile());
            setSilent(true);
            var gear = shadow.warrior().equipment();
            for (int i = 0; i < gear.size(); i++) setItemSlot(MartialLegacy.Warrior.SLOTS.get(i), gear.get(i));
            setPos(shadow.feet());
            setOldPosAndRot();
        }

        float thrust(float partial) {
            double age = ClientCombatClock.now(partial) - strike;
            return (float) Math.clamp(1 - Math.max(0, age - 2) / 4, 0, 1);
        }

        void face(MartialNetwork.Formation state) {
            yBodyRotO = yBodyRot = yHeadRotO = yHeadRot = yRotO = state.yaw();
            setYRot(state.yaw());
            xRotO = state.pitch();
            setXRot(state.pitch());
            if (state.strike()) strike = ClientCombatClock.ticks();
        }
    }

    private record Company(List<Projection> projections, long until) {}

    private static void formation(MartialNetwork.Formation state) {
        ensureWorld();
        if (state.shadows().isEmpty() || world == null) {
            COMPANIES.remove(state.owner());
            return;
        }
        if (!(world.getPlayerByUUID(state.owner()) instanceof AbstractClientPlayer owner)) return;
        var previous = COMPANIES.get(state.owner());
        var projections = !state.strike() || previous == null || previous.projections.size() != state.shadows().size()
                ? state.shadows().stream().map(s -> new Projection(world, owner, s)).toList() : previous.projections;
        projections.forEach(p -> p.face(state));
        COMPANIES.put(state.owner(), new Company(projections, ClientCombatClock.ticks() + state.remaining()));
    }

    private static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || COMPANIES.isEmpty()) return;
        var mc = Minecraft.getInstance();
        if (mc.level != world) return;
        var buffers = mc.renderBuffers().bufferSource();
        MultiBufferSource spectral = type -> new VertexConsumerWrapper(buffers.getBuffer(type)) {
            @Override public VertexConsumer setColor(int r, int g, int b, int a) {
                parent.setColor(r * 5 / 8, g * 7 / 8, b, a * 3 / 4);
                return this;
            }
        };
        Vec3 camera = event.getCamera().getPosition();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        for (var company : COMPANIES.values()) for (var echo : company.projections) {
            if (echo.distanceToSqr(camera) > 64 * 64) continue;
            echo.tickCount = (int) ClientCombatClock.ticks();
            Vec3 offset = echo.position().subtract(camera).add(Vec3.directionFromRotation(0, echo.getYRot())
                    .scale(echo.thrust(partial) * .48));
            var pose = new PoseStack();
            pose.translate(offset.x, offset.y, offset.z);
            mc.getEntityRenderDispatcher().getRenderer(echo).render(echo, echo.getYRot(), partial, pose, spectral, 0xF000F0);
        }
        buffers.endBatch();
    }
}
