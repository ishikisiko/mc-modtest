package com.example.yuanxian.entity.beast;

import com.example.yuanxian.combat.runtime.AirMovement;
import com.example.yuanxian.combat.runtime.CombatDodgeService;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import static com.example.yuanxian.entity.beast.FoxArena.ease;

/** 一条真实尾骨链按选定位置伸长。受缚者仍能出剑，位移受地形、世界边界和实际移动速度约束。 */
final class FoxGrip {
    private static final FoxRules RULES = FoxRules.get();
    private static final FoxRig RIG = FoxRig.INSTANCE;
    private final NineTailedFoxEntity fox;
    private final FoxArena space;
    private final FoxCombat battle;
    private LivingEntity captive;
    private Vec3 locked, start, forward, floor, anchor;
    private double height;
    private int brokenAt = -1;

    FoxGrip(NineTailedFoxEntity fox, FoxArena space, FoxCombat battle) {
        this.fox = fox;
        this.space = space;
        this.battle = battle;
    }

    void reset() {
        captive = null;
        locked = null;
        brokenAt = -1;
    }

    private boolean bound() { return captive != null; }

    FoxFrame.Grip snapshot() {
        return bound() ? new FoxFrame.Grip(captive.getId(), anchor) : null;
    }

    boolean cut(Vec3 point) {
        if (!bound()) return false;
        brokenAt = fox.runningMoveTick();
        captive = null;
        battle.impact("cut", point);
        fox.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.3F, 1.35F);
        return true;
    }

    private void lock(BeastMoveDefinition move, Vec3 aim, LivingEntity target) {
        start = fox.position();
        forward = BeastGeometry.forward(fox.lockedMoveYaw());
        height = target == null ? RULES.gripHeight() : Math.min(RULES.gripHeight(), target.getBbHeight() * .62);
        Vec3 feet = target == null ? aim.add(0, -1, 0) : target.position();
        locked = start.add(FoxArena.bounded(feet.subtract(start), move.hit().far()));
        var impact = path(RULES.grabSlam() / 20.0);
        var support = space.trace(impact.add(0, 2, 0), impact.add(0, -move.hit().far(), 0));
        floor = support.blocked() && support.normal().y > .5 ? support.at() : impact;
    }

    private Vec3 reference(double t) {
        return FoxArena.offset(forward, RIG.carry(t));
    }

    private Vec3 path(double t) {
        Vec3 rest = reference(RULES.grabLift() / 20.0);
        Vec3 change = reference(t).subtract(rest);
        double ratio = locked.subtract(start).horizontalDistance() / rest.horizontalDistance();
        return locked.add(change.multiply(ratio, 1, ratio));
    }

    FoxPose pose(BeastMoveDefinition move, int tick, Vec3 focus, LivingEntity target) {
        double t = tick / 20.0;
        if (tick == move.turnLockTick()) lock(move, focus, target);
        if (locked == null) return FoxPose.body("snare", t, fox.position(), fox.getYRot());
        if (tick == move.activeTicks().first()) capture(move);
        if (brokenAt >= 0) {
            // 断开后用 18 刻收回狐尾，再按原速完成落足，不能在收尾姿势上定住数秒。
            int retractedAt = brokenAt + 18;
            t += (6.6 - retractedAt / 20.0) * ease(tick, brokenAt, retractedAt);
            if (t >= FoxPose.duration("snare")) {
                fox.cancelCurrentMove(move.cooldownTicks());
                return null;
            }
        }
        Vec3 desired = path(t);
        double slam = ease(tick, RULES.grabSlam() - 9, RULES.grabSlam() + 2);
        desired = desired.lerp(floor, slam);
        if (bound()) carry(move, tick, desired);
        double reach = ease(t, .65, 1.72) * (1 - ease(t, 4.66, 6.6));
        anchor = bound() ? captive.position().lerp(desired, .46) : desired;
        Vec3 adjustment = anchor.subtract(start.add(reference(Math.min(t, 4.56))))
                .add(0, height - RULES.gripHeight(), 0).scale(ease(reach, .24, 1));
        return new FoxPose("snare", t, fox.position(), fox.lockedMoveYaw(), 0, 1, adjustment);
    }

    private void capture(BeastMoveDefinition move) {
        double r = move.hit().halfWidth();
        var center = locked.add(0, height, 0);
        var zone = AABB.ofSize(center, 2 * r, 2 * r, 2 * r);
        CombatDodgeService.shadows(fox, start, (actor, box) -> space.legal(actor) && zone.intersects(box));
        double best = Double.POSITIVE_INFINITY;
        for (var actor : space.targets(zone)) {
            if (actor.isPassenger() || CombatDodgeService.isDodging(actor) || actor.isMultipartEntity()) continue;
            Vec3 mid = actor.getBoundingBox().getCenter();
            if (mid.distanceToSqr(center) >= best || !space.clear(fox.getEyePosition(), mid)) continue;
            best = mid.distanceToSqr(center);
            captive = actor;
        }
        if (bound()) {
            AirMovement.knockDown(captive);
            fox.playSound(SoundEvents.FOX_BITE, 1.6F, .79F);
        }
    }

    private void carry(BeastMoveDefinition move, int tick, Vec3 desired) {
        if (!space.legal(captive) || captive.isPassenger() || captive.distanceToSqr(fox) > Math.pow(move.hit().far() + 2, 2)
                || captive.position().distanceToSqr(desired) > 36) {
            captive = null;
            return;
        }
        Vec3 from = captive.position();
        Vec3 delta = FoxArena.bounded(desired.subtract(from), 2.8);
        var box = captive.getBoundingBox().deflate(.015);
        AABB next = box.expandTowards(delta);
        if (!fox.loaded(next) || !fox.level().getWorldBorder().isWithinBounds(next)) {
            captive = null;
            return;
        }
        boolean blocked = !fox.level().noCollision(captive, next);
        boolean release = tick >= move.activeTicks().last();
        if (blocked || release) {
            if (tick >= RULES.grabLift()) {
                var impact = contact(box, delta);
                if (impact.blocked()) {
                    battle.impact("snare", impact.at(), impact.normal());
                    space.damage(move, captive, fox.position(), false, false);
                    fox.playSound(SoundEvents.GENERIC_EXPLODE.value(), 1.6F, .86F);
                } else {
                    captive.setDeltaMovement(delta.add(0, -1.4, 0));
                    captive.hurtMarked = true;
                }
            }
            captive = null;
            return;
        }
        space.pull(captive, delta);
        captive.fallDistance = 0;
    }

    private FoxArena.Stop contact(AABB box, Vec3 delta) {
        Vec3 center = box.getCenter();
        Vec3 toward = delta.normalize();
        var wall = space.trace(center, center.add(delta).add(toward.scale(.66)));
        if (wall.blocked()) return wall;
        return space.trace(center, center.add(0, Math.min(0, delta.y) - box.getYsize() * .5 - .75, 0));
    }
}
