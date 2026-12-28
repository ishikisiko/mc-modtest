package com.example.yuanxian.client.combat;

import com.example.yuanxian.client.cultivation.ClientCultivationState;
import com.example.yuanxian.combat.CombatMode;
import com.example.yuanxian.combat.DodgeDirection;
import com.example.yuanxian.combat.network.AirInput;
import com.example.yuanxian.combat.network.AirState;
import com.example.yuanxian.combat.network.AirState.Pose;
import com.example.yuanxian.combat.runtime.AirMovementRules;
import com.example.yuanxian.network.FlyingSwordInputFlags;
import com.zigythebird.playeranim.animation.PlayerAnimationController;
import com.zigythebird.playeranim.api.PlayerAnimationAccess;
import com.zigythebird.playeranim.api.PlayerAnimationFactory;
import com.zigythebird.playeranimcore.animation.AnimationData;
import com.zigythebird.playeranimcore.animation.layered.modifier.AbstractFadeModifier;
import com.zigythebird.playeranimcore.animation.layered.modifier.SpeedModifier;
import com.zigythebird.playeranimcore.api.firstPerson.FirstPersonMode;
import com.zigythebird.playeranimcore.bones.PlayerAnimBone;
import com.zigythebird.playeranimcore.easing.EasingType;
import com.zigythebird.playeranimcore.enums.PlayState;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

/** 空中姿势覆盖待机和地面走路。施放时上身交给原武技，腿仍按踏步或御空动作播放。 */
final class ClientAirMovement {
    private static final ResourceLocation LAYER = ResourceLocation.parse("yuanxian:air_movement");
    private record Frame(AbstractClientPlayer player, AirState state, long time) {}
    private static final Map<Integer, Frame> FRAMES = new HashMap<>();
    private static byte previous;
    private static long refresh;
    private static long localPoseStart;
    private static DodgeDirection intent = DodgeDirection.NONE;

    private ClientAirMovement() {}

    static void install() {
        AirState.install(ClientAirMovement::receive);
        NeoForge.EVENT_BUS.addListener(ClientAirMovement::input);
    }

    static void registerAnimation() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER, CombatAnimationController.LAYER_PRIORITY + 1,
                player -> {
                    var controller = new PlayerAnimationController(player, (animation, state, setter) -> PlayState.STOP);
                    controller.setFirstPersonMode(FirstPersonMode.DISABLED);
                    controller.addModifierBefore(new AirBlend(player));
                    return controller;
                });
    }

    private static void input(MovementInputUpdateEvent event) {
        var mc = Minecraft.getInstance();
        var player = mc.player;
        if (player == null || event.getEntity() != player || player.isPassenger() || !player.isAlive()
                || ClientCombatState.mode() != CombatMode.CULTIVATION
                || ClientCultivationState.latest().filter(p -> p.learnedTechniques().containsKey(AirMovementRules.STEP)).isEmpty())
            return;
        var input = event.getInput();
        intent = DodgeDirection.fromInput(input.forwardImpulse, input.leftImpulse);
        boolean enabled = mc.screen == null && mc.isWindowActive();
        byte keys = enabled ? FlyingSwordInputFlags.pack(input.up, input.down, input.left, input.right,
                input.jumping, input.shiftKeyDown, mc.options.keySprint.isDown()) : 0;
        long now = ClientCombatClock.ticks();
        if (keys != previous || now >= refresh && (keys != 0 || !player.onGround())) {
            PacketDistributor.sendToServer(new AirInput(keys));
            previous = keys;
            refresh = now + 3;
        }
        var frame = FRAMES.get(player.getId());
        if (frame == null || frame.player() != player || !frame.state().controlled() || now - frame.time() > 5
                || player.getAbilities().flying || player.isFallFlying()) return;
        // 保留潜行键给心法。普通行走的加速度不能再叠到服务端算出的飞行速度上。
        input.forwardImpulse = input.leftImpulse = 0;
        input.jumping = false;
        player.setDeltaMovement(frame.state().velocity());
        player.fallDistance = 0;
    }

    // 同一刻按下潜行和左键时，攻击事件可能先于本刻的移动输入。
    static void beforeAttack(LocalPlayer player) {
        if (player == null || player.onGround() || player.isPassenger() || ClientCombatState.mode() != CombatMode.CULTIVATION
                || ClientCultivationState.latest().filter(p -> p.learnedTechniques().containsKey(AirMovementRules.STEP)).isEmpty())
            return;
        boolean sneak = Minecraft.getInstance().options.keyShift.isDown();
        if (sneak == FlyingSwordInputFlags.has(previous, FlyingSwordInputFlags.DESCEND)) return;
        previous ^= (byte) FlyingSwordInputFlags.DESCEND;
        PacketDistributor.sendToServer(new AirInput(previous));
    }

    static DodgeDirection direction(LocalPlayer player) {
        var frame = FRAMES.get(player.getId());
        return frame != null && frame.player() == player && frame.state().controlled() ? intent
                : DodgeDirection.fromInput(player.input.forwardImpulse, player.input.leftImpulse);
    }

    private static Pose pose(AbstractClientPlayer player) {
        var frame = FRAMES.get(player.getId());
        return frame != null && frame.player() == player ? frame.state().pose() : Pose.NONE;
    }

    static boolean pursuing(LocalPlayer player) { return pose(player) == Pose.SKY_PURSUIT; }
    static boolean ownDodge(AbstractClientPlayer player) {
        return switch (pose(player)) {
            case AIR_DASH, SKY_PASS, SKY_PURSUIT -> true;
            default -> false;
        };
    }

    static FirstPersonSwing.Pose weaponPose(LocalPlayer player, float partialTick, FirstPersonSwing.Pose rest) {
        var pose = pose(player);
        if (pose != Pose.SKY_PASS && pose != Pose.PLUNGE_RISE && pose != Pose.PLUNGE_FALL && pose != Pose.PLUNGE_LAND)
            return rest;
        float tick = (float) (ClientCombatClock.now(partialTick) - localPoseStart);
        boolean spear = com.example.yuanxian.combat.definition.CombatStyles.bundled().weapon(player.getMainHandItem())
                .flatMap(item -> item.family()).filter("spear"::equals).isPresent();
        var grip = RealmArtPoses.basicGrip(pose.name().toLowerCase(Locale.ROOT), tick, spear, rest);
        float weight = switch (pose) {
            case SKY_PASS -> Math.min(tick, (10 - tick) / 3);
            case PLUNGE_RISE -> tick;
            case PLUNGE_LAND -> (12 - tick) / 4;
            default -> 1;
        };
        return FirstPersonSwing.Pose.interpolate(rest, grip, Math.clamp(weight, 0, 1));
    }

    static boolean awaitServer(LocalPlayer player) {
        if (player.onGround()) return false;
        return ownDodge(player) || pose(player) == Pose.SKY_FLY || pose(player) == Pose.PLUNGE_FALL
                || Minecraft.getInstance().options.keyShift.isDown()
                && ClientCultivationState.latest().filter(p -> p.learnedTechniques().containsKey(AirMovementRules.STEP)).isPresent();
    }

    private static void receive(AirState state) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.level.getEntity(state.entityId()) instanceof AbstractClientPlayer player)) return;
        Pose prior = pose(player);
        FRAMES.put(state.entityId(), new Frame(player, state, ClientCombatClock.ticks()));
        if (state.pose() == prior) return;
        if (player == mc.player) localPoseStart = ClientCombatClock.ticks();
        if (state.pose() == Pose.NONE) {
            stop(player);
            return;
        }
        if (PlayerAnimationAccess.getPlayerAnimationLayer(player, LAYER) instanceof PlayerAnimationController controller) {
            var id = ResourceLocation.fromNamespaceAndPath("yuanxian", state.pose().name().toLowerCase(Locale.ROOT));
            int fade = switch (state.pose()) {
                case AIR_DASH, SKY_PASS, SKY_PURSUIT, PLUNGE_LAND, PLUNGE_FALL -> 1;
                case SKY_HOVER, FLOAT_HOVER, SKY_FLY, FLOAT_MOVE, DRIFT_DOWN -> 5;
                default -> 2;
            };
            controller.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(fade, EasingType.EASE_OUT_SINE), id);
            controller.triggerAnimation(id, 0);
        }
    }

    private static void stop(AbstractClientPlayer player) {
        if (PlayerAnimationAccess.getPlayerAnimationLayer(player, LAYER) instanceof PlayerAnimationController controller) {
            controller.stopTriggeredAnimation();
            controller.stop();
            controller.forceAnimationReset();
        }
    }

    static void clear() {
        FRAMES.values().forEach(frame -> stop(frame.player()));
        FRAMES.clear();
        refresh = 0;
        previous = 0;
        intent = DodgeDirection.NONE;
    }

    static void tick(Minecraft mc) {
        long tick = ClientCombatClock.ticks();
        FRAMES.values().removeIf(frame -> {
            var player = frame.player();
            if (player.level() == mc.level && player.isAlive() && !player.isRemoved()
                    && (frame.state().pose() == Pose.NONE || tick - frame.time() < 16)) return false;
            stop(player);
            return true;
        });
    }

    static void hud(GuiGraphics g) {
        var mc = Minecraft.getInstance();
        var player = mc.player;
        if (player == null || mc.options.hideGui || mc.getCameraEntity() != player || !player.isAlive()
                || ClientCombatState.mode() != CombatMode.CULTIVATION || player.isPassenger()) return;
        var frame = FRAMES.get(player.getId());
        if (frame == null || frame.player() != player) return;
        var state = frame.state();
        boolean flight = state.capacity() > 0;
        boolean recovering = flight && state.halfTicks() < 2 * state.capacity();
        if (!recovering && (player.onGround() || state.pose() == Pose.NONE && state.steps() == 0)) return;
        int cx = g.guiWidth() / 2;
        int y = g.guiHeight() / 2 + 23;
        if (flight) {
            g.fill(cx - 31, y, cx + 31, y + 4, 0xBD0D2327);
            int fill = Math.clamp(state.halfTicks() * 30 / state.capacity(), 0, 60);
            g.fill(cx - 30, y + 1, cx - 30 + fill, y + 3, state.halfTicks() < 40 ? 0xFFF2B076 : 0xFF86EBDA);
            int tenths = (state.halfTicks() + 3) / 4;
            String value = tenths / 10 + "." + tenths % 10 + " 秒";
            g.drawString(mc.font, value, cx - mc.font.width(value) / 2, y + 6, 0xFFCCF8EF, true);
        }
        if (player.onGround()) return;
        if (state.pose() == Pose.DRIFT_DOWN && state.lastDash()) {
            g.drawString(mc.font, "可闪身", cx + 35, y - 2, 0xFFFFDF97, true);
        } else if (state.controlled()) {
            for (int i = 0; i < state.rebounds(); i++) g.fill(cx + 34 + i * 5, y, cx + 37 + i * 5, y + 4, 0xFFFFDF97);
        } else {
            for (int i = 0; i < state.steps(); i++) {
                int x = cx + 7 * i - (state.steps() * 7 - 2) / 2;
                g.fill(x - 1, y - 7, x + 6, y - 2, 0xA0000000);
                g.fill(x, y - 6, x + 5, y - 3, 0xFF9CF2E1);
            }
        }
    }

    private static final class AirBlend extends SpeedModifier {
        private final AbstractClientPlayer player;
        private float lean, roll;
        private boolean attacking;

        AirBlend(AbstractClientPlayer player) {
            super(1);
            this.player = player;
        }

        @Override public void tick(AnimationData data) {
            super.tick(data);
            var frame = FRAMES.get(player.getId());
            if (frame == null || frame.player() != player) return;
            var state = frame.state();
            var current = state.pose();
            Vec3 v = state.velocity();
            var facing = Vec3.directionFromRotation(0, player.getYRot());
            double forward = v.dot(facing);
            double side = v.dot(Vec3.directionFromRotation(0, player.getYRot() + 90));
            boolean sky = current == Pose.SKY_FLY || current == Pose.SKY_HOVER;
            float pitch = 0, bank = 0;
            if (sky || current == Pose.FLOAT_MOVE || current == Pose.FLOAT_HOVER) {
                var wing = sky ? AirMovementRules.get().skyFlight() : AirMovementRules.get().floatFlight();
                double speed = wing.speed().getLast() / 20;
                double f = forward / speed;
                double boost = Math.clamp((f - 1) / .7, 0, 1);
                pitch = (float) (f > 0 ? Math.min(1, f) * (sky ? 56 : 26) + boost * (sky ? 22 : 26)
                        : Math.max(-1, f) * (sky ? 24 : 15) - Math.clamp(v.y / speed, -1, 1) * 24);
                bank = (float) -Math.clamp(side / speed, -1, 1) * (sky ? 38 : 20);
            } else if (current == Pose.SKY_PURSUIT) pitch = 50;
            else if (current == Pose.SKY_PASS) pitch = 44;
            else if (current == Pose.AIR_DASH) {
                var delta = new Vec3(player.getX() - player.xo, 0, player.getZ() - player.zo).normalize();
                pitch = (float) (delta.dot(facing) * (delta.dot(facing) < 0 ? 34 : 52));
                bank = (float) (-42 * delta.dot(Vec3.directionFromRotation(0, player.getYRot() + 90)));
            }
            attacking = !ownDodge(player) && (CombatAnimationController.playingMove(player) || ClientDefense.guarding(player));
            float response = ownDodge(player) ? .75f : sky ? .3f : .22f;
            lean = Mth.lerp(response, lean, pitch * Mth.DEG_TO_RAD * (attacking ? .35f : 1));
            roll = Mth.lerp(response, roll, bank * Mth.DEG_TO_RAD * (attacking ? .5f : 1));
        }

        @Override public PlayerAnimBone get3DTransform(PlayerAnimBone bone) {
            String name = bone.getName();
            boolean leg = name.equals("right_leg") || name.equals("left_leg");
            var shown = attacking && !leg ? bone : super.get3DTransform(bone);
            if (name.equals("body")) {
                shown.rotX += lean;
                shown.rotZ += roll;
            } else if (name.equals("head")) {
                shown.rotX -= lean * .72f;
                shown.rotZ -= roll * .55f;
            }
            return shown;
        }
    }
}
