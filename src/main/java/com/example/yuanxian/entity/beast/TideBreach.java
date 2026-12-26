package com.example.yuanxian.entity.beast;

import com.example.yuanxian.combat.runtime.CombatDodgeService;
import com.example.yuanxian.combat.runtime.CombatReactionService;
import com.example.yuanxian.combat.runtime.CombatTargetLock;
import com.example.yuanxian.entity.tactics.Footwork;
import com.example.yuanxian.entity.tactics.MotionCue;
import com.example.yuanxian.entity.tactics.TacticalRules;
import com.example.yuanxian.worldplan.wonder.FieldArenaEncounter;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** One shared sweep slot per tide. The warning and the swept physical head use the same world path. */
final class TideBreach {
    private final FieldEncounterBoss boss;
    private final FieldEncounterRules.Breach rules;
    private final int sweepIndex;
    private final Set<UUID> hit = new HashSet<>();
    private UUID watched;
    private Vec3 hoverPoint;
    private int hoverTicks;
    private long retryAt;
    private int age = -1;
    private Vec3 origin, surface, destination, direction;
    private boolean draining;
    private boolean waiting;
    private boolean locked;

    TideBreach(FieldEncounterBoss boss) {
        this.boss = boss;
        rules = FieldEncounterRules.bundled().encounter().breach();
        sweepIndex = boss.definition().moveIndex(boss.beastId().withPath(FieldEncounterBoss.DRAGON + "_sweep")).orElseThrow();
    }

    private ServerLevel level() { return (ServerLevel) boss.level(); }
    boolean busy() { return age >= 0 || waiting; }

    void observe(LivingEntity target) {
        if (busy()) return;
        if (target == null || !FieldArenaEncounter.breachAvailable(level(), boss) || !boss.hasLineOfSight(target)) {
            hoverTicks = 0;
            return;
        }
        var water = FieldArenaEncounter.waterSheet(level(), target.position());
        double height = water == null ? -1 : target.getY() - (water.getY() + 1);
        if (height < rules.minHeight() || height > rules.maxHeight()) {
            hoverTicks = 0;
            return;
        }
        if (!target.getUUID().equals(watched) || hoverTicks == 0
                || hoverPoint.subtract(target.position()).horizontalDistance() >= TacticalRules.get().flank()) {
            watched = target.getUUID();
            hoverPoint = target.position();
            hoverTicks = 0;
        }
        hoverTicks++;
    }

    boolean tryBegin(LivingEntity target, double gap) {
        if (busy() || hoverTicks < rules.hoverTicks() || !target.getUUID().equals(watched)
                || gap < rules.near() || gap > rules.far() || !boss.moveReady(sweepIndex)
                || !boss.onGround() || !Footwork.movable(boss) || level().getGameTime() < retryAt) return false;
        long time = FieldArenaEncounter.floodRemaining(level(), boss);
        if (time < rules.latestRemaining() || time > rules.earliestRemaining()
                || !FieldArenaEncounter.breachAvailable(level(), boss)) return false;
        retryAt = level().getGameTime() + TacticalRules.get().retryTicks();
        origin = boss.position();
        if (!plan(target)) return false;
        if (!boss.tactics().slots().claim(target, 0, true, true, rules.landTick() + 1)) return false;
        age = 0;
        draining = false;
        hit.clear();
        boss.showMotion(MotionCue.BRACE, rules.launchTick(), 0);
        return true;
    }

    private boolean plan(LivingEntity target) {
        var water = FieldArenaEncounter.waterSheet(level(), origin);
        if (water == null) return false;
        direction = Footwork.direction(origin, target.position());
        surface = new Vec3(origin.x, water.getY() + 1, origin.z);
        Vec3 end = surface.add(direction.scale(rules.distance()));
        var at = FieldArenaEncounter.waterSheet(level(), end);
        if (at == null) return false;
        destination = new Vec3(end.x, at.getY() + 1, end.z);
        if (!channel() || !clearBody(origin, surface)) return false;
        boolean reaches = false;
        Vec3 previous = surface;
        for (int i = rules.launchTick(); i <= rules.landTick(); i++) {
            Vec3 next = feet(i);
            if (!clearBody(previous, next)) return false;
            var head = headAt(next);
            if (ThunderTigerGeometry.sweptBoxIntersects(head, next.subtract(previous), target.getBoundingBox()))
                reaches = true;
            previous = next;
        }
        return reaches;
    }

    private boolean channel() {
        int samples = (int) Math.ceil(rules.distance() * 2);
        for (int i = 0; i <= samples; i++) {
            if (FieldArenaEncounter.waterSheet(level(), surface.lerp(destination, (double)i / samples)) == null)
                return false;
        }
        for (var part : boss.getParts()) {
            if (FieldArenaEncounter.waterSheet(level(), part.boxAt(destination, direction).getCenter()) == null)
                return false;
        }
        return true;
    }

    private Vec3 feet(int tick) {
        double t = (double)(tick - rules.launchTick()) / (rules.landTick() - rules.launchTick());
        return surface.lerp(destination, t).add(0, 4 * rules.peak() * t * (1 - t), 0);
    }

    private AABB headAt(Vec3 pos) { return boss.getParts()[0].boxAt(pos, direction); }

    private boolean clearBody(Vec3 from, Vec3 to) {
        if (!boss.tacticalPoint(to) || !Footwork.clear(boss, from, to, Footwork.Medium.AIR)) return false;
        for (var part : boss.getParts()) {
            AABB swept = part.boxAt(from, direction).expandTowards(to.subtract(from)).deflate(1e-5);
            if (!Footwork.loaded(boss, swept) || !level().noCollision(boss, swept)) return false;
        }
        return true;
    }

    void tick() {
        if (waiting) {
            if (FieldArenaEncounter.floodRemaining(level(), boss) <= 0) waiting = false;
            else Footwork.halt(boss);
            return;
        }
        if (age < 0 || CombatReactionService.isFrozen(boss)) return;
        var target = boss.getTarget();
        boolean legal = target != null && target.getUUID().equals(watched) && target.isAlive() && boss.canAttack(target);
        if (!Footwork.movable(boss) || !legal && age < rules.lockTick()) {
            interrupt();
            return;
        }
        if (age == rules.lockTick()) {
            if (!legal || !boss.hasLineOfSight(target)
                    || hoverPoint.subtract(target.position()).horizontalDistance() >= TacticalRules.get().flank()
                    || !plan(target) || !FieldArenaEncounter.claimBreach(level(), boss)) {
                interrupt();
                return;
            }
            boss.tactics().slots().lockRush();
            locked = true;
            boss.consumeMove(sweepIndex, rules.landTick() - age + boss.definition().move(sweepIndex).cooldownTicks());
        }
        boss.faceYaw(Footwork.yaw(direction));
        boss.takeMovement();
        if (age < rules.launchTick()) {
            Vec3 next = origin.lerp(surface, (double)(age + 1) / rules.launchTick());
            if (!clearBody(boss.position(), next) || !Footwork.advance(boss, next, Footwork.Medium.AIR)) {
                interrupt();
                return;
            }
            if (age >= rules.lockTick() && age % 2 == 0) warn();
        } else {
            if (age == rules.launchTick()) {
                if (!channel()) { interrupt(); return; }
                boss.showMotion(MotionCue.BREACH, rules.landTick() - rules.launchTick(), 0);
            }
            Vec3 previous = boss.position();
            Vec3 next = feet(age);
            if (!clearBody(previous, next) || !Footwork.advance(boss, next, Footwork.Medium.AIR)) {
                interrupt();
                return;
            }
            if (!draining) strike(previous, target);
            if (age == rules.landTick()) {
                finish();
                return;
            }
        }
        age++;
    }

    private void warn() {
        Vec3 first = headAt(surface).getCenter(), last = headAt(destination).getCenter();
        for (int step = 0; step <= rules.distance(); step++) {
            Vec3 p = first.lerp(last, step / rules.distance());
            var water = FieldArenaEncounter.waterSheet(level(), p);
            if (water == null) continue;
            level().sendParticles(ParticleTypes.CLOUD, p.x, water.getY() + 1.08, p.z, 2, .13, .035, .13, .005);
        }
    }

    private void strike(Vec3 previous, LivingEntity target) {
        var move = boss.definition().move(sweepIndex);
        if (hit.size() >= move.maximumTargets()) return;
        Vec3 delta = boss.position().subtract(previous);
        AABB head = headAt(boss.position());
        var candidates = level().getEntitiesOfClass(LivingEntity.class, head.minmax(headAt(previous)),
                mob -> mob != boss && !hit.contains(mob.getUUID()) && boss.isVictim(mob, target)
                        && ThunderTigerGeometry.sweptBoxIntersects(head, delta, mob.getBoundingBox())
                        && CombatTargetLock.clear(boss, head.getCenter(), mob.getBoundingBox().getCenter()));
        CombatDodgeService.shadows(boss, head.getCenter(), (actor, box) ->
                !hit.contains(actor.getUUID()) && boss.isVictim(actor, target)
                        && ThunderTigerGeometry.sweptBoxIntersects(head, delta, box));
        candidates.sort(Comparator.comparingDouble(victim -> victim.distanceToSqr(head.getCenter())));
        for (var victim : candidates) {
            if (draining || !boss.isAlive() || age < 0 || hit.size() >= move.maximumTargets()) break;
            if (hit.add(victim.getUUID())) boss.hitVictim(move, victim, move.damageMultiplier(),
                    move.knockback(), Footwork.yaw(direction), boss.damageSources().mobAttack(boss));
        }
    }

    /** The weak point opens immediately. A body already in flight completes the safe part without attacking. */
    boolean reflux() {
        waiting = false;
        if (age < 0) return false;
        draining = true;
        if (age > rules.launchTick()) return true;
        stop();
        return false;
    }

    private void interrupt() {
        if (locked) finish();
        else stop();
    }

    private void finish() {
        boolean reflux = draining;
        stop();
        waiting = !reflux && FieldArenaEncounter.floodRemaining(level(), boss) > 0;
        if (reflux) boss.startReflux();
    }

    void stop() {
        if (age >= 0) {
            boss.consumeMove(sweepIndex, locked ? boss.definition().move(sweepIndex).cooldownTicks()
                    : boss.definition().chase().cancelledCooldownTicks());
            boss.tactics().slots().release();
            boss.showMotion(MotionCue.NONE, 0, 0);
        }
        age = -1;
        locked = false;
        waiting = false;
        draining = false;
        hoverTicks = 0;
    }
}
