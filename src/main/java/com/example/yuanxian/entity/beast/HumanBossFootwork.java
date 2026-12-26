package com.example.yuanxian.entity.beast;

import com.example.yuanxian.entity.beast.HumanBossRules.Art;
import com.example.yuanxian.entity.beast.HumanBossRules.Step;
import com.example.yuanxian.entity.tactics.CombatRoute;
import com.example.yuanxian.entity.tactics.Footwork;
import com.example.yuanxian.entity.tactics.Footwork.Medium;
import com.example.yuanxian.entity.tactics.MotionCue;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Extra steps never update an already released sword, lotus seed or mist origin. */
final class HumanBossFootwork {
    private final HumanBossEntity owner;
    private final BeastManeuver variant;
    private final Art art;
    private final Vec3 initial;
    private Vec3 alteredHeading;
    private CombatRoute extra;
    private boolean blocked;

    HumanBossFootwork(HumanBossEntity owner, BeastMoveDefinition move, Art art) {
        this.owner = owner;
        this.variant = move.maneuver();
        this.art = art;
        this.initial = owner.position();
    }

    void startStep(Step step, LivingEntity target, boolean jabHit) {
        alteredHeading = null;
        if (variant == null || target == null || !owner.tactics().ready(variant)) return;
        Vec3 forward = BeastGeometry.forward(owner.lockedMoveYaw());
        if (variant.kind() == BeastManeuver.Kind.SWALLOW_BACK && variant.accepts(owner.distanceTo(target))) {
            for (int side : new int[]{owner.tactics().slots().preferred(), -owner.tactics().slots().preferred()}) {
                Vec3 heading = forward.yRot((float)Math.toRadians(variant.angle() * side));
                if (alternate(heading, step, side)) return;
            }
        }
        if (variant.kind() == BeastManeuver.Kind.ELBOW && step.equals(art.steps().get(1)) && !jabHit) {
            double lateral = Footwork.left(forward).dot(target.position().subtract(owner.position()));
            if (Math.abs(lateral) > HumanBossRules.get().combo().meleeRadius()) {
                int side = lateral > 0 ? 1 : -1;
                alternate(Footwork.left(forward).scale(side), step, side);
            }
        }
    }

    private boolean alternate(Vec3 heading, Step step, int side) {
        Vec3 to = owner.position().add(heading.scale(step.distance()));
        if (!Footwork.clear(owner, owner.position(), to, Medium.GROUND)) return false;
        alteredHeading = heading;
        owner.tactics().markChanged();
        owner.showMotion(MotionCue.STEP, step.end() - step.start(), side);
        return true;
    }

    Vec3 step(Step step, int tick) {
        Vec3 direction = alteredHeading == null ? BeastGeometry.forward(owner.lockedMoveYaw()) : alteredHeading;
        return direction.scale(step.displacement(tick));
    }

    void tick(int tick, LivingEntity target) {
        if (variant == null || blocked) return;
        if (variant.kind() == BeastManeuver.Kind.LOTUS_BACK && tick == art.beat(2) + 1
                && target != null && !owner.stopped(0) && variant.accepts(target.distanceTo(owner))
                && owner.tactics().ready(variant)) {
            Vec3 forward = BeastGeometry.forward(owner.lockedMoveYaw());
            for (int side : new int[]{1, -1}) {
                Vec3 back = Footwork.left(forward).scale(side).subtract(forward).normalize();
                var path = new CombatRoute(owner).line(owner.position().add(back.scale(variant.distance())),
                        variant.ticks(), Medium.GROUND);
                if (!path.valid()) continue;
                extra = path;
                owner.showMotion(MotionCue.RETREAT, variant.ticks(), side);
                owner.tactics().markChanged();
                break;
            }
        }
        if (!owner.tactics().changedMove()) return;
        switch (variant.kind()) {
            case STAR_RISE, MIST_RISE -> {
                int last = art.beats().getLast();
                if (tick <= last) {
                    owner.takeMovement();
                    return;
                }
                if (tick == last + 1) {
                    var landing = initial.subtract(0, variant.height(), 0);
                    if (!Footwork.fits(owner, landing, Medium.GROUND)) {
                        blocked = true;
                        return;
                    }
                    extra = new CombatRoute(owner).line(landing, variant.finishTicks(), Medium.AIR);
                    owner.showMotion(MotionCue.DESCEND, variant.finishTicks(), 0);
                }
            }
            case UPPERCUT -> {
                int elapsed = tick - art.beat(0);
                if (elapsed < 1 || elapsed > variant.ticks()) return;
                if (elapsed == 1) owner.showMotion(MotionCue.BOUND, variant.ticks(), 0);
                double fraction = (double) elapsed / variant.ticks();
                double height = initial.y + variant.height() * 4 * fraction * (1 - fraction);
                var to = new Vec3(owner.getX(), height, owner.getZ());
                blocked = !Footwork.advance(owner, to, Medium.AIR);
                if (!blocked) owner.takeMovement();
            }
            default -> {}
        }
        if (extra != null && !extra.done()) {
            blocked = !extra.valid() || !extra.advance();
            if (!blocked) owner.takeMovement();
        }
    }
}
