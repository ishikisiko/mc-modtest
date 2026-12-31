package com.example.yuanxian.entity.beast;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import static com.example.yuanxian.entity.beast.FoxArena.ease;

/** 法相有自己的选敌、立足点、动作相位和命中表。真身换招或被打断不重置已显化的法相。 */
final class FoxAvatar {
    private static final FoxRules.Avatar RULES = FoxRules.get().avatar();
    private final NineTailedFoxEntity fox;
    private final FoxCombat battle;
    private final FoxArena space;
    private final Set<Integer> hit = new HashSet<>();
    private final List<String> available = new ArrayList<>();
    private FoxPose pose;
    private FoxFrame.Beam beam;
    private String action;
    private Vec3 origin, destination, aim, palm = Vec3.ZERO;
    private float yaw, fromYaw;
    private int age, started, nextPulse;
    private boolean released;

    FoxAvatar(NineTailedFoxEntity fox, FoxCombat battle, FoxArena space) {
        this.fox = fox;
        this.battle = battle;
        this.space = space;
    }

    boolean active() { return action != null; }
    FoxPose pose() { return pose; }
    FoxFrame.Beam beam() { return beam; }
    Vec3 palm() { return palm; }

    void summon(Vec3 focus) {
        reset();
        action = "descent";
        yaw = fox.lockedMoveYaw();
        origin = fox.position().add(FoxArena.offset(BeastGeometry.forward(yaw), SkyBattleRules.vector(RULES.offset())));
        aim = focus;
        available.addAll(List.of("palm", "skyTails", "ray"));
        fox.playSound(SoundEvents.BEACON_ACTIVATE, 3, .72F);
    }

    void reset() {
        available.clear();
        hit.clear();
        age = 0;
        action = null;
        beam = null;
        pose = null;
        palm = Vec3.ZERO;
    }

    void tick() {
        if (!active()) return;
        if (age >= RULES.lifetime()) {
            reset();
            return;
        }
        beam = null;
        if (age < RULES.open()) {
            int offset = fox.art("descent").activeTicks().first();
            pose = new FoxPose(action, (age + offset) / 20.0, origin, yaw, 0,
                    ease(age, 0, 50), Vec3.ZERO);
        } else if (age < RULES.lifetime() - RULES.fade() && (!available.isEmpty()
                || !action.equals("descent") && age - started < RULES.art(action).length())) {
            if (action.equals("descent") || age - started >= RULES.art(action).length()) choose();
            swing(RULES.art(action));
        } else {
            pose = new FoxPose(action, FoxPose.duration(action), pose.feet(), pose.yaw(), 0,
                    1 - ease(age + 1, RULES.lifetime() - RULES.fade(), RULES.lifetime()), Vec3.ZERO);
        }
        age++;
    }

    private void choose() {
        var target = fox.getTarget();
        if (!space.legal(target)) target = nearest();
        if (target != null) aim = target.getBoundingBox().getCenter();
        origin = pose.feet();
        fromYaw = pose.yaw();
        Vec3 direction = aim.subtract(origin);
        yaw = direction.horizontalDistanceSqr() < .01 ? fromYaw : BeastGeometry.yawToward(direction.x, direction.z);
        // 每轮根据实际距离和人群选择，三种攻击各一次，没有固定连段。
        if (available.contains("ray") && direction.length() > fox.art("breath").hit().far()) action = "ray";
        else if (available.contains("skyTails") && space.targets(fox.getBoundingBox().inflate(24)).size() > 1)
            action = "skyTails";
        else action = available.get(fox.getRandom().nextInt(available.size()));
        available.remove(action);
        started = age;
        nextPulse = age;
        released = false;
        hit.clear();

        Vec3 feet = target == null ? aim.add(0, -1, 0) : target.position();
        if (action.equals("palm")) {
            var support = space.trace(feet.add(0, .44, 0), feet.add(0, -.72, 0));
            palm = support.blocked() ? support.at() : aim;
            var impact = FoxPose.body(action, RULES.palm().start() / 20.0, Vec3.ZERO, yaw);
            destination = palm.subtract(impact.near());
        } else if (action.equals("skyTails")) {
            // 将地面的一束斜尾扫过锁定点，空中的其余八尾仍各走自己的骨节轨迹。
            var contact = FoxPose.body(action, 2.65, Vec3.ZERO, yaw).tail(8, .81);
            destination = feet.subtract(contact.x, 0, contact.z);
        } else {
            double range = fox.art("descent").hit().far();
            var center = FoxPose.body(action, 3.84, Vec3.ZERO, yaw);
            Vec3 at = aim.subtract(center.mouth()).subtract(center.headAxis().scale(range * .94));
            destination = new Vec3(at.x, feet.y, at.z);
        }
        if (!fox.loaded(AABB.ofSize(destination, 1, 1, 1))) {
            destination = origin;
            if (action.equals("palm"))
                palm = FoxPose.body(action, RULES.palm().start() / 20.0, origin, yaw).near();
        }
    }

    private LivingEntity nearest() {
        LivingEntity best = null;
        double limit = fox.definition().attributes().followRange();
        double distance = limit * limit;
        for (var target : space.targets(fox.getBoundingBox().inflate(limit))) {
            double d = fox.distanceToSqr(target);
            if (d < distance && fox.hasLineOfSight(target)) {
                best = target;
                distance = d;
            }
        }
        return best;
    }

    private void swing(FoxRules.Art art) {
        double duration = FoxPose.duration(action);
        double time = duration * (age - started) / (art.length() - 1);
        double tick = time * 20;
        double progress = ease(tick, 0, art.start() * .86);
        var before = pose;
        pose = FoxPose.body(action, time, origin.lerp(destination, progress), Mth.rotLerp((float) progress, fromYaw, yaw));
        if (tick < art.start()) return;
        // 动作以 30 FPS 存储；法相调度按招式独立伸缩，跨过单帧拍击也必须命中。
        if (!released) {
            released = true;
            fox.playSound(action.equals("ray") ? SoundEvents.ENDER_DRAGON_SHOOT
                    : action.equals("palm") ? SoundEvents.GENERIC_EXPLODE.value() : SoundEvents.PLAYER_ATTACK_SWEEP, 3, .68F);
            if (action.equals("palm")) crush(art);
        }
        if (tick > art.end()) return;
        if (action.equals("skyTails")) sweep(art, before);
        if (action.equals("ray")) burn(art, tick);
    }

    private void crush(FoxRules.Art art) {
        var center = pose.near();
        var stop = space.trace(center.add(0, .5, 0), center.add(0, -.65, 0));
        Vec3 point = stop.blocked() ? stop.at() : center;
        battle.impact("palm", point, stop.normal());
        var strike = fox.art("descent");
        double r = art.radius();
        Vec3 from = point.add(0, .34, 0);
        space.hit(strike, hit, new AABB(point, point).inflate(r), from, box -> box.distanceToSqr(point) <= r * r,
                actor -> space.damage(strike, actor, from, art.damage(), art.push(), true, false));
    }

    private void sweep(FoxRules.Art art, FoxPose previous) {
        int length = FoxRig.NODES;
        var now = new Vec3[FoxRules.TAILS][length];
        var old = new Vec3[FoxRules.TAILS][length];
        AABB bounds = new AABB(pose.hip(), previous.hip());
        for (int i = 0; i < now.length; i++) {
            for (int j = 0; j < length; j++) {
                double u = j / (double) (length - 1);
                now[i][j] = pose.tail(i, u);
                old[i][j] = previous.tail(i, u);
                bounds = bounds.minmax(new AABB(now[i][j], old[i][j]));
            }
        }
        var strike = fox.art("descent");
        space.hit(strike, hit, bounds.inflate(art.radius()), pose.hip(), box -> {
            for (int i = 0; i < now.length; i++) {
                for (int j = 1; j < length; j++) {
                    if (FoxArena.sweep(box, now[i][j - 1], now[i][j], art.radius())
                            || FoxArena.sweep(box, old[i][j], now[i][j], art.radius())) return true;
                }
            }
            return false;
        }, actor -> {
            if (space.damage(strike, actor, pose.hip(), art.damage(), art.push(), true, false))
                battle.impact("tail", actor.getBoundingBox().getCenter());
        });
    }

    private void burn(FoxRules.Art art, double tick) {
        Vec3 from = pose.mouth();
        double grow = ease(tick, art.start() - 1, art.start() + 8);
        double power = ease(tick, art.start() - 1, art.start() + 5) * (1 - ease(tick, art.end() - 7, art.end() + 1));
        Vec3 end = from.add(pose.headAxis().scale(fox.art("descent").hit().far() * grow));
        beam = new FoxFrame.Beam(from, space.trace(from, end).at(), power);
        if (age >= nextPulse) {
            hit.clear();
            nextPulse = age + FoxRules.get().pulseInterval();
        }
        space.beam(fox.art("descent"), hit, beam, art.radius(), art);
    }
}
