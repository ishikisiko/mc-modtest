package com.example.yuanxian.client.combat;

import com.example.yuanxian.combat.CombatMode;
import com.example.yuanxian.combat.network.CombatDodgeStartPayload;
import com.example.yuanxian.combat.network.DefenseInput;
import com.example.yuanxian.combat.network.DefenseState;
import com.example.yuanxian.combat.runtime.CombatGuardService;
import com.example.yuanxian.combat.runtime.DefenseRules;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.data.TechniqueEffects;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.network.PacketDistributor;

/** 按键只上报按下和松开。动作、命中反馈和暂停时长来自服务器。 */
public final class ClientDefense {
    private static final Map<Integer, State> STATES = new HashMap<>();
    private static boolean guardDown;
    private static boolean altDown;
    private static long refreshAt;
    private static long lastTick = Long.MIN_VALUE;

    private static final class State {
        final LivingEntity actor;
        ResourceLocation guard, dodge;
        long raised, guardUntil, start, dodgeUntil, blockUntil, phaseUntil;
        float direction;
        boolean casting;

        State(LivingEntity actor) { this.actor = actor; }
    }

    private ClientDefense() {}

    static void install() {
        DefenseState.install(ClientDefense::receive, ClientDefense::phased);
    }

    /** F 与交换副手同键时，在原版读取交换请求前消费。离开修行战斗模式不触碰原版映射。 */
    static void beforeKeys(Minecraft mc) {
        var guard = ClientCombatKeyMappings.GUARD;
        if (mc.player == null || mc.level == null || mc.screen != null || !mc.player.isAlive()
                || mc.player.isSpectator() || ClientCombatState.mode() != CombatMode.CULTIVATION
                || guard.isUnbound() || !guard.getKey().equals(mc.options.keySwapOffhand.getKey())) return;
        while (mc.options.keySwapOffhand.consumeClick()) { }
    }

    static void keys(Minecraft mc) {
        var guard = ClientCombatKeyMappings.GUARD;
        boolean pressed = false;
        while (guard.consumeClick()) pressed = true;
        boolean input = mc.player != null && mc.level != null && mc.player.isAlive() && !mc.player.isSpectator()
                && mc.screen == null && mc.isWindowActive() && !mc.isPaused() && ClientCombatState.mode() == CombatMode.CULTIVATION;
        boolean guarding = input && (guard.isDown() || pressed);
        boolean holding = input && ClientCombatKeyMappings.DODGE.isDown();
        long now = ClientCombatClock.ticks();
        boolean refresh = now >= refreshAt;
        if (mc.player != null && mc.getConnection() != null) {
            if (guarding != guardDown) send(guarding ? DefenseInput.Key.GUARD_DOWN : DefenseInput.Key.GUARD_UP);
            else if (guarding && refresh) send(DefenseInput.Key.GUARD_HELD);
            if (holding != altDown || holding && refresh) send(holding ? DefenseInput.Key.DODGE_HELD : DefenseInput.Key.DODGE_UP);
        }
        guardDown = guarding;
        altDown = holding;
        if (refresh) refreshAt = now + CombatGuardService.INPUT_LEASE / 3;
    }

    private static void send(DefenseInput.Key key) {
        PacketDistributor.sendToServer(new DefenseInput(key));
    }

    private static State state(LivingEntity actor) {
        return STATES.compute(actor.getId(), (id, old) -> old != null && old.actor == actor ? old : new State(actor));
    }

    private static void receive(DefenseState update) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.level.getEntity(update.entityId()) instanceof LivingEntity actor)) return;
        var s = state(actor);
        long now = ClientCombatClock.ticks();
        switch (update.pose()) {
            case RAISE -> {
                if (s.guardUntil <= now || !update.technique().equals(s.guard)) s.raised = now;
                s.guardUntil = now + CombatGuardService.INPUT_LEASE * 2L;
                s.guard = update.technique();
                s.casting = ModCultivationRegistries.technique(mc.level.registryAccess(), s.guard)
                        .flatMap(t -> t.effects()).flatMap(TechniqueEffects::guard).map(TechniqueEffects.Guard::casting).orElse(false);
            }
            case LOWER -> s.guardUntil = now;
            case BLOCK -> {
                s.guard = update.technique();
                s.blockUntil = now + 4;
            }
            case PERFECT -> {
                if (update.technique().getPath().equals("liuyun_bu")) {
                    s.dodgeUntil = now;
                    if (actor == mc.player) ClientCombatState.markLocalDodge(now);
                }
            }
            case PHASE -> {
                s.phaseUntil = now + DefenseRules.get().phaseTicks();
                if (actor == mc.player) ClientCombatState.markLocalDodge(s.phaseUntil);
            }
            case RETURN -> {
                s.phaseUntil = now;
                if (actor == mc.player) ClientCombatState.markLocalDodge(now);
            }
        }
    }

    static void dodge(LivingEntity actor, CombatDodgeStartPayload payload, long localStart) {
        var s = state(actor);
        s.dodge = payload.techniqueId();
        s.start = localStart;
        s.dodgeUntil = localStart + payload.invulnerableTicks();
        s.direction = payload.directionYaw();
    }

    static void tick(Minecraft mc) {
        long now = ClientCombatClock.ticks();
        if (lastTick == now) return;
        lastTick = now;
        STATES.values().removeIf(s -> !s.actor.isAlive() || s.actor.isRemoved() || s.actor.level() != mc.level
                || now >= Math.max(Math.max(s.dodgeUntil, s.phaseUntil), Math.max(s.guardUntil, s.blockUntil)));
        for (var s : STATES.values()) {
            if (now >= s.dodgeUntil) continue;
            int id = s.actor.getId();
            ClientSwordQi.pause(id);
            ClientRealmArtFx.pause(id);
            CombatWorldTrails.pause(id);
            if (s.actor == mc.player) {
                ClientAdvancedArts.pause();
                ClientCombatState.pauseAction();
                FirstPersonWeaponAnimator.pause();
            }
        }
    }

    static void clear() {
        STATES.clear();
        lastTick = Long.MIN_VALUE;
        refreshAt = 0;
        guardDown = altDown = false;
    }

    static boolean guarding(LivingEntity actor) {
        var s = STATES.get(actor.getId());
        return s != null && s.actor == actor && ClientCombatClock.ticks() < s.guardUntil;
    }

    static boolean blocksAttack(LivingEntity actor) {
        return guarding(actor) && !STATES.get(actor.getId()).casting;
    }

    static boolean dodging(LivingEntity actor) {
        var s = STATES.get(actor.getId());
        return s != null && s.actor == actor && ClientCombatClock.ticks() < s.dodgeUntil;
    }

    public static boolean phased(LivingEntity actor) {
        var s = STATES.get(actor.getId());
        return s != null && s.actor == actor && ClientCombatClock.ticks() < s.phaseUntil;
    }

    /** 两种硬边人形骨架共用的姿态，角度为弧度；持械护身抬起主手，五行护体以空手向前结印。 */
    public record Pose(float weight, float lean, float twist, float roll, float right, float left, float spread) {}

    public static Pose pose(LivingEntity actor, float partial, boolean attacking) {
        var projection = ClientMentorTrial.actor(actor);
        if (projection != null) return projection.defense;
        var s = STATES.get(actor.getId());
        if (s == null || s.actor != actor) return null;
        double now = ClientCombatClock.now(partial);
        if (now < s.dodgeUntil && s.dodge != null) {
            float weight = (float)Math.sin(Math.PI * Math.clamp((now - s.start + .5) / (s.dodgeUntil - s.start + .5), 0, 1));
            double yaw = Math.toRadians(s.direction - actor.getYRot());
            return dodgePose(s.dodge.getPath(), weight, yaw);
        }
        if (now < s.phaseUntil) return new Pose(1, -.07f, .22f, 0, -.14f, -.14f, .58f);
        if (s.guard == null || now >= Math.max(s.guardUntil, s.blockUntil) || attacking && s.casting) return null;
        float weight = (float)Math.clamp((now - s.raised + 1) / 3, 0, 1);
        float recoil = (float)Math.clamp((s.blockUntil - now) / 4, 0, 1);
        return guardPose(s.guard.getPath(), weight, recoil);
    }

    static Pose dodgePose(String technique, float weight, double yaw) {
        float turn = (float)Math.sin(yaw);
        float lean = (float)Math.cos(yaw);
        return switch (technique) {
            case "youlong_shen" -> new Pose(weight, .34f, -.7f, turn*.33f, -.86f, .48f, .4f);
            case "jinghong_bu" -> new Pose(weight, -.33f, .3f, turn*.32f, -.4f, -.24f, 1.05f);
            case "zhaoying_shen" -> new Pose(weight, .22f, .9f, turn*.18f, -.95f, -.72f, -.34f);
            case "taixu_shen" -> new Pose(weight, .04f, 0, turn*.13f, .08f, .08f, .85f);
            case "taxue_wuhen" -> new Pose(weight, .14f*lean, .3f, turn*.16f, .26f, -.55f, .75f);
            default -> new Pose(weight, .4f*lean, -.35f, turn*.4f, .48f, -.9f, .22f);
        };
    }

    static Pose guardPose(String technique, float weight, float recoil) {
        float lean = .16f - recoil*.22f;
        return switch (technique) {
            case "jiefeng_shi" -> new Pose(weight, lean, -.52f, 0, -1.24f, -.62f, -.46f);
            case "lanmen_shi" -> new Pose(weight, lean, .58f, 0, -.68f, -1.42f, -.28f);
            case "baoshan_shi", "chenyue_shen" -> new Pose(weight, lean+.12f, .15f, 0, -1.53f, -1.31f, -.5f);
            case "zhoutian_gangqi" -> new Pose(weight, .05f, 0, 0, -.84f, -.84f, .74f);
            case "jinchan_shen" -> new Pose(weight, lean, .48f, -.1f, -1.76f, -.98f, .12f);
            case "buhuai_shen" -> new Pose(weight, .1f, 0, 0, -1.12f, -1.12f, -.58f);
            default -> new Pose(weight, lean, .32f, 0, -.88f, -1.43f, -.3f);
        };
    }

    public static void apply(PlayerModel<?> model, AbstractClientPlayer actor, float partial) {
        if (ClientMartialFates.pose(model, actor, partial)) return;
        if (ClientAirMovement.ownDodge(actor)) return;
        boolean attacking = actor == Minecraft.getInstance().player ? ClientCombatState.localActionActive()
                || ClientSwordQi.chargingLocal() : CombatAnimationController.isActive(actor);
        var pose = pose(actor, partial, attacking);
        if (pose != null) apply(model, pose);
    }

    static void apply(PlayerModel<?> model, Pose pose) {
        float weight = pose.weight();
        model.body.xRot = Mth.lerp(weight, model.body.xRot, pose.lean());
        model.body.yRot = Mth.lerp(weight, model.body.yRot, pose.twist());
        model.body.zRot = Mth.lerp(weight, model.body.zRot, pose.roll());
        model.rightArm.xRot = Mth.lerp(weight, model.rightArm.xRot, pose.right());
        model.leftArm.xRot = Mth.lerp(weight, model.leftArm.xRot, pose.left());
        model.rightArm.zRot = Mth.lerp(weight, model.rightArm.zRot, pose.spread());
        model.leftArm.zRot = Mth.lerp(weight, model.leftArm.zRot, -pose.spread());
        model.rightArm.yRot = Mth.lerp(weight, model.rightArm.yRot, -.36f + pose.twist());
        model.leftArm.yRot = Mth.lerp(weight, model.leftArm.yRot, .36f + pose.twist());
        model.jacket.copyFrom(model.body);
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftSleeve.copyFrom(model.leftArm);
    }
}
