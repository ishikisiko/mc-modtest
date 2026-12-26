package com.example.yuanxian.combat.runtime;

import com.example.yuanxian.combat.definition.AttackMoveDefinition;
import com.example.yuanxian.combat.definition.HitboxDefinition;
import com.example.yuanxian.combat.session.CombatSession;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;

public final class CombatHitResolver {
    /** Only a lunge-length step also sweeps the attacker's body path as a hit capsule. */
    static final double LUNGE_BODY_SWEEP_DISTANCE = 0.6;

    private CombatHitResolver() {
    }

    /** Pure contact query. No session, dodge, hit ledger or damage effects. */
    public static boolean overlaps(HitboxDefinition shape, Vec3 feet, float yaw, float pitch, AABB box) {
        for (var sample : shape.samples()) {
            var world = CombatGeometry.transform(sample, feet, yaw, pitch);
            if (CombatGeometry.firstContact(world, box, shape.horizontalTolerance(), shape.verticalTolerance()).isPresent())
                return true;
        }
        return false;
    }

    public static boolean canReach(LivingEntity attacker, Entity target, AttackMoveDefinition move, float yaw) {
        return canReach(attacker, target, attacker.position(), yaw, 0,
                new BasicCombatGeometry.Shape(move.hitbox(), null, false, true));
    }

    public static boolean canReach(LivingEntity attacker, Entity target, Vec3 feet, float yaw, float pitch,
                                   BasicCombatGeometry.Shape shape) {
        if (target.isMultipartEntity() && target.getParts() != null) {
            for (var part : target.getParts()) {
                if (canReach(attacker, part, feet, yaw, pitch, shape)) return true;
            }
            return false;
        }
        if (!legalTarget(attacker, target, null)) return false;
        var box = target.getBoundingBox();
        if (!overlaps(shape.core(), feet, yaw, pitch, box)
                && (shape.outer() == null || !overlaps(shape.outer(), feet, yaw, pitch, box))) return false;
        Vec3 eye = feet.add(0, attacker.getEyeHeight(), 0);
        return !blockedByWall(attacker, target, eye);
    }

    public static Resolution resolve(
            LivingEntity attacker,
            CombatSession session,
            AttackMoveDefinition move,
            int actionTick,
            Optional<StepSweep> stepSweep) {
        return resolve(attacker, session, move.hitbox(), actionTick, stepSweep, move.maximumTargets(),
                move.step().isPresent());
    }

    public static Resolution resolve(LivingEntity attacker, CombatSession session, HitboxDefinition hitbox,
            int actionTick, Optional<StepSweep> stepSweep, int maximumTargets, boolean bodySweep) {
        // After a step the hitbox follows the server-planned origin, never the client's echo.
        Vec3 origin = stepSweep
                .map(sweep -> sweep.originAt(actionTick))
                .orElseGet(attacker::position);
        List<CombatGeometry.WorldSample> worldSamples = new ArrayList<>(
                hitbox.samplesAt(actionTick).stream()
                        .map(sample -> CombatGeometry.transform(
                                sample, origin, session.facingYaw(), session.attackPitch()))
                        .toList());
        if (bodySweep && stepSweep.isPresent()
                && stepSweep.orElseThrow().distance() >= LUNGE_BODY_SWEEP_DISTANCE) {
            StepSweep sweep = stepSweep.orElseThrow();
            worldSamples.add(new CombatGeometry.WorldSample(
                    sweep.start().add(0.0, 0.9, 0.0),
                    sweep.end().add(0.0, 0.9, 0.0),
                    0.24,
                    0.72));
        }
        if (worldSamples.isEmpty()) {
            return new Resolution(List.of(), List.of());
        }

        int remainingTargets = session.remainingTargetCapacity(maximumTargets);
        if (remainingTargets == 0) {
            return new Resolution(List.of(), List.copyOf(worldSamples));
        }

        AABB broadBounds = CombatGeometry.broadBounds(
                worldSamples, hitbox.horizontalTolerance(), hitbox.verticalTolerance());
        CombatDodgeService.shadows(attacker, attacker.getEyePosition(), (actor, box) ->
                legalTarget(attacker, actor, session) && broadBounds.intersects(box)
                        && worldSamples.stream().anyMatch(sample -> CombatGeometry.firstContact(sample, box,
                        hitbox.horizontalTolerance(), hitbox.verticalTolerance()).isPresent()));
        ServerLevel level = ((ServerLevel) attacker.level());
        List<TargetContact> contacts = new ArrayList<>();
        for (Entity candidate : level.getEntities(attacker, broadBounds, entity ->
                legalTarget(attacker, entity, session))) {
            TargetContact contact = firstContact(
                    attacker, candidate, worldSamples, hitbox.horizontalTolerance(), hitbox.verticalTolerance());
            if (contact != null && !blockedByWall(attacker, candidate)) {
                contacts.add(contact);
            }
        }
        contacts.sort(Comparator
                .comparingDouble(TargetContact::distanceSquared)
                .thenComparingInt(contact -> contact.target().getId()));
        contacts = CombatTargets.firstDistinct(contacts, contact -> CombatTargets.hitId(contact.target()), remainingTargets);
        return new Resolution(List.copyOf(contacts), List.copyOf(worldSamples));
    }

    public static boolean legalTarget(
            LivingEntity attacker,
            Entity target,
            CombatSession session) {
        Entity owner = CombatTargets.owner(target);
        if (!CombatTargets.physicalTarget(target)
                || owner == attacker
                || !owner.isAlive()
                || owner.isRemoved()
                || target == attacker
                || target.level() != attacker.level()
                || target.isRemoved()
                || !target.isAlive()
                || target.isSpectator()
                || !target.isAttackable()
                || target.skipAttackInteraction(attacker)
                || session != null && session.wasAttempted(CombatTargets.hitId(target))
                || attacker.isAlliedTo(target)) {
            return false;
        }
        if (!CombatActors.mayHarm(attacker, owner)) {
            return false;
        }
        return !target.isInvulnerableTo(CombatActors.source(attacker))
                && !owner.isInvulnerableTo(CombatActors.source(attacker));
    }

    private static TargetContact firstContact(
            LivingEntity attacker,
            Entity target,
            List<CombatGeometry.WorldSample> samples,
            double horizontalTolerance,
            double verticalTolerance) {
        double closestDistance = Double.POSITIVE_INFINITY;
        Vec3 closestPoint = null;
        for (CombatGeometry.WorldSample sample : samples) {
            OptionalDouble contact = CombatGeometry.firstContact(
                    sample, target.getBoundingBox(), horizontalTolerance, verticalTolerance);
            if (contact.isEmpty()) {
                continue;
            }
            Vec3 point = sample.start().lerp(sample.end(), contact.getAsDouble());
            double distance = point.distanceToSqr(attacker.position());
            if (distance < closestDistance) {
                closestDistance = distance;
                closestPoint = point;
            }
        }
        return closestPoint == null ? null : new TargetContact(target, closestDistance, closestPoint);
    }

    private static boolean blockedByWall(LivingEntity attacker, Entity target) {
        return blockedByWall(attacker, target, attacker.getEyePosition());
    }

    private static boolean blockedByWall(LivingEntity attacker, Entity target, Vec3 origin) {
        Vec3 targetCenter = target.getBoundingBox().getCenter();
        if (!attacker.level().hasChunksAt(
                net.minecraft.core.BlockPos.containing(Math.min(origin.x, targetCenter.x), Math.min(origin.y, targetCenter.y),
                        Math.min(origin.z, targetCenter.z)),
                net.minecraft.core.BlockPos.containing(Math.max(origin.x, targetCenter.x), Math.max(origin.y, targetCenter.y),
                        Math.max(origin.z, targetCenter.z)))) return true;
        BlockHitResult hit = attacker.level().clip(new ClipContext(
                origin,
                targetCenter,
                ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE,
                attacker));
        return hit.getType() == HitResult.Type.BLOCK
                && blockPrecedesTarget(origin, hit.getLocation(), targetCenter);
    }

    static boolean blockPrecedesTarget(Vec3 origin, Vec3 blockHit, Vec3 targetCenter) {
        return blockHit.distanceToSqr(origin) + 0.01 < targetCenter.distanceToSqr(origin);
    }

    /**
     * A server-planned step: the attacker's position when the step was decided, the planned
     * destination, and the action tick of the step impulse.
     */
    public record StepSweep(Vec3 start, Vec3 end, int stepTick) {
        /** Planned feet origin at an action tick: the start until the step tick, the end after. */
        public Vec3 originAt(int actionTick) {
            double progress = Math.max(0.0, Math.min(1.0, actionTick - stepTick));
            return start.lerp(end, progress);
        }

        public double distance() {
            return start.distanceTo(end);
        }
    }

    public record TargetContact(Entity target, double distanceSquared, Vec3 contactPoint) {
    }

    public record Resolution(
            List<TargetContact> contacts,
            List<CombatGeometry.WorldSample> samples) {
    }
}
