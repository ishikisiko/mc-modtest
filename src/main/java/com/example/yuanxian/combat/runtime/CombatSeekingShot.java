package com.example.yuanxian.combat.runtime;

import com.example.yuanxian.combat.session.CombatSession;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Short, server swept spell flight. The original cast still owns damage and target accounting. */
public final class CombatSeekingShot {
    private Vec3 position;
    private Vec3 direction;
    private Entity target;
    private double remaining;
    private final double speed, width, sightRange;
    private final double turn;
    private int guideTicks;
    private final DustParticleOptions dust;

    public CombatSeekingShot(Vec3 position, Vec3 direction, Entity target, double range, double width,
            int flightTicks, double sightRange, CombatTargetingRules.Tuning tuning, DustParticleOptions dust) {
        this.position = position;
        this.direction = direction.normalize();
        this.target = target;
        this.remaining = range;
        this.width = width;
        this.sightRange = sightRange;
        speed = Math.min(12, range / Math.max(1, flightTicks));
        turn = tuning.turn() / tuning.guideTicks();
        guideTicks = tuning.guideTicks();
        this.dust = dust;
    }

    public Vec3 position() { return position; }
    public Vec3 direction() { return direction; }
    public boolean finished() { return remaining <= 1e-5; }

    public CombatWaveResolver.Resolution advance(LivingEntity caster, CombatSession session, int targets) {
        if (target != null && guideTicks-- > 0) {
            if (CombatTargetLock.visible(caster, target, sightRange)
                    && CombatTargetLock.clear(caster, position, CombatTargetLock.point(target))) {
                direction = CombatAim.turn(direction, CombatTargetLock.point(target).subtract(position), turn);
            } else {
                target = null;
            }
        }
        double length = Math.min(remaining, speed);
        var next = position.add(direction.scale(length));
        var extent = new Vec3(width, width, width);
        if (!caster.level().getWorldBorder().isWithinBounds(net.minecraft.core.BlockPos.containing(next))) {
            remaining = 0;
            return new CombatWaveResolver.Resolution(java.util.List.of(), position, true);
        }
        var result = CombatWaveResolver.resolve(caster, session, position, next, extent, targets);
        Vec3 end = result.position();
        if (dust != null) {
            int marks = Math.max(1, Math.min(6, (int) Math.ceil(position.distanceTo(end) / .65)));
            for (int i = 1; i <= marks; i++) {
                Vec3 at = position.lerp(end, (double) i / marks);
                CombatCaster.level(caster).sendParticles(dust, at.x, at.y, at.z, 1, 0, 0, 0, 0);
            }
        }
        position = end;
        remaining = result.blocked() ? 0 : remaining - length;
        return result;
    }
}
