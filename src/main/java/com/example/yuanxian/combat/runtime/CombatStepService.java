package com.example.yuanxian.combat.runtime;

import com.example.yuanxian.combat.definition.AttackMoveDefinition;
import com.example.yuanxian.combat.definition.StepDefinition;
import com.example.yuanxian.combat.session.CombatSession;
import com.example.yuanxian.entity.npc.NpcEntity;
import com.example.yuanxian.entity.tactics.Footwork;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;
import java.util.OptionalDouble;
import java.util.function.DoublePredicate;
import java.util.function.Predicate;

/**
 * Server-decided action footwork. The server chooses whether and how far the attacker steps
 * (collision, support and target-magnetism checks) and then hands the owning client a motion
 * impulse, exactly like vanilla knockback: {@code setDeltaMovement} plus {@code hurtMarked}, which
 * {@code ServerEntity.sendChanges} turns into a {@code ClientboundSetEntityMotionPacket} for the
 * player and its trackers. The client's own physics carries it out, so there is no teleport snap
 * and no silent revert by the next client position packet. Hits never depend on the client's
 * echo: the resolver uses the server-planned origin recorded in the returned sweep.
 */
public final class CombatStepService {
    private static final double SAMPLE_INCREMENT = 0.1;
    /**
     * Ground drag compensation. A grounded entity keeps {@code 0.6 * 0.91 = 0.546} of its
     * horizontal speed each tick (block friction 0.6 times the 0.91 air factor), so an initial
     * speed {@code v} covers {@code v * (1 + 0.546 + 0.546^2 + ...) = v / 0.454} blocks.
     * Hence {@code v = distance * 0.454}; about 85% of the distance is covered in three ticks.
     */
    static final double GROUND_DRAG_COMPENSATION = 1.0 - 0.6 * 0.91;
    /** Steps up to this length are light footwork, which stays put when a target is in range. */
    static final double LIGHT_STEP_LIMIT = 0.5;
    /** Magnetism stops the attacker this far short of the target's hitbox edge. */
    static final double MAGNETISM_STANDOFF = 0.6;
    /** Magnetism considers targets within this half-angle of the action facing. */
    static final double MAGNETISM_HALF_ANGLE_DEGREES = 30.0;

    private CombatStepService() {
    }

    public static Optional<CombatHitResolver.StepSweep> tryStep(
            LivingEntity player,
            AttackMoveDefinition move,
            StepDefinition step,
            float facingYaw,
            CombatSession session) {
        if (com.example.yuanxian.cultivation.fate.PhoenixRuntime.active(player) || !player.onGround() || com.example.yuanxian.combat.foundation.ControlService.isRooted(player)) {
            return Optional.empty();
        }
        Vec3 start = player.position();
        double yaw = Math.toRadians(facingYaw);
        Vec3 forward = new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw));
        double planned = plannedStep(player, move, step, forward, session);
        if (!(planned > 0.0)) {
            return Optional.empty();
        }
        double safeDistance = player instanceof ServerPlayer
                ? safeDistance(player, forward, planned, step.supportDepth())
                : supportedGroundDistance(player, forward, planned, step.supportDepth());
        if (safeDistance <= 0.0) {
            return Optional.empty();
        }

        // A server-owned body has no player input echo. Resolve its bounded step through vanilla
        // collision now; a drag-estimated impulse can continue past the safe edge once airborne.
        if (player instanceof NpcEntity npc) {
            Footwork.advance(npc, start.add(forward.scale(safeDistance)), Footwork.Medium.GROUND);
            return Optional.empty();
        }
        if (!(player instanceof ServerPlayer)) {
            player.move(MoverType.SELF, forward.scale(safeDistance));
            player.setDeltaMovement(0, player.getDeltaMovement().y, 0);
            return Optional.empty();
        }
        double speed = impulseForDistance(safeDistance);
        player.setDeltaMovement(forward.x * speed, 0.0, forward.z * speed);
        player.hurtMarked = true;
        return Optional.of(new CombatHitResolver.StepSweep(
                start, start.add(forward.scale(safeDistance)), step.actionTick()));
    }

    private static double plannedStep(LivingEntity actor, AttackMoveDefinition move, StepDefinition step,
                                      Vec3 forward, CombatSession session) {
        return magnetizedDistance(step.maximumDistance(),
                nearestTargetEdge(actor, forward, move.range() + step.maximumDistance(), session),
                move.range(), step.maximumDistance() <= LIGHT_STEP_LIMIT);
    }

    /** Normal NPC steps are automatic. Preview the same magnetism before committing the next swing. */
    public static Vec3 npcStepOrigin(NpcEntity npc, AttackMoveDefinition move, float yaw) {
        var step = move.step().orElse(null);
        if (step == null || !npc.onGround() || !Footwork.movable(npc)) return npc.position();
        Vec3 forward = Vec3.directionFromRotation(0, yaw);
        double planned = plannedStep(npc, move, step, forward, null);
        if (planned <= 0) return npc.position();
        double distance = supportedGroundDistance(npc, forward, planned, step.supportDepth());
        Vec3 end = npc.position().add(forward.scale(distance));
        return distance > 0 && Footwork.clear(npc, npc.position(), end, Footwork.Medium.GROUND) ? end : npc.position();
    }

    /** 普攻终结段只响应主动输入，保留纵向速度，以角色的真实位置结算命中。 */
    public static void basicFinisher(LivingEntity actor, StepDefinition step, float yaw, boolean retreat) {
        if (com.example.yuanxian.combat.foundation.ControlService.isRooted(actor)
                || com.example.yuanxian.cultivation.fate.PhoenixRuntime.active(actor)) return;
        double radians = Math.toRadians(yaw);
        Vec3 heading = new Vec3(-Math.sin(radians), 0, Math.cos(radians)).scale(retreat ? -1 : 1);
        if (!actor.onGround()) {
            if (actor instanceof ServerPlayer player && AirMovement.airborne(player) && !AirMovement.castingBlocked(player)) {
                double safe = AirStride.safeDistance(player, heading, step.maximumDistance());
                if (safe > 0) {
                    var end = player.position().add(heading.scale(safe));
                    player.connection.teleport(end.x, end.y, end.z, player.getYRot(), player.getXRot());
                }
            }
            return;
        }
        double distance = supportedGroundDistance(actor, heading, step.maximumDistance(), step.supportDepth());
        if (distance <= 0) return;
        if (actor instanceof NpcEntity npc) {
            Footwork.advance(npc, npc.position().add(heading.scale(distance)), Footwork.Medium.GROUND);
            return;
        }
        double velocity = impulseForDistance(distance);
        actor.setDeltaMovement(heading.x * velocity, actor.getDeltaMovement().y, heading.z * velocity);
        actor.hurtMarked = true;
    }

    /**
     * Longest distance up to {@code maximumDistance} (in {@value #SAMPLE_INCREMENT}-block samples) that
     * the player can slide along the horizontal unit vector {@code forward} without hitting a collider
     * and still with ground within {@code supportDepth} below the destination; 0 when none is safe.
     * Shared by action steps and the 身法 dodge.
     */
    public static double safeDistance(LivingEntity player, Vec3 forward, double maximumDistance, double supportDepth) {
        return chooseSafeDistance(
                maximumDistance,
                SAMPLE_INCREMENT,
                distance -> isSafeDestination(player, forward.scale(distance), supportDepth));
    }

    /** Every part of this step needs support, including the ground before the destination. */
    public static double supportedGroundDistance(LivingEntity actor, Vec3 forward, double maximumDistance,
            double supportDepth) {
        return chooseSupportedPath(maximumDistance, SAMPLE_INCREMENT,
                distance -> isSafeDestination(actor, forward.scale(distance), supportDepth));
    }

    /**
     * Air movement has no destination-floor requirement. Test the entire swept body, not a center
     * ray or only the endpoint: a thin wall, overhang or stair must never be skipped. The enclosing
     * swept box deliberately errs towards refusing tight diagonal gaps.
     */
    static double safeAirDistance(LivingEntity player, Vec3 forward, double maximumDistance) {
        return chooseAirDistance(player.getBoundingBox(), forward, maximumDistance, swept ->
                ((ServerLevel) player.level()).hasChunksAt(BlockPos.containing(swept.minX, swept.minY, swept.minZ),
                        BlockPos.containing(swept.maxX, swept.maxY, swept.maxZ))
                        && ((ServerLevel) player.level()).getWorldBorder().isWithinBounds(swept)
                        && ((ServerLevel) player.level()).noCollision(player, swept));
    }

    static double chooseAirDistance(AABB body, Vec3 forward, double maximumDistance, Predicate<AABB> clearSweep) {
        return chooseSafeDistance(maximumDistance, SAMPLE_INCREMENT,
                distance -> clearSweep.test(body.expandTowards(forward.scale(distance)).deflate(1.0E-5)));
    }

    /** Initial ground speed (blocks per tick) that slides a grounded entity {@code distance}. */
    static double impulseForDistance(double distance) {
        return distance * GROUND_DRAG_COMPENSATION;
    }

    /**
     * Step length after target magnetism. With no target ahead the full step is used. A light
     * step drops to zero when the target is already in range, and every step stops
     * {@link #MAGNETISM_STANDOFF} short of the target's hitbox edge.
     */
    static double magnetizedDistance(
            double maximumDistance,
            OptionalDouble nearestTargetEdge,
            double range,
            boolean lightStep) {
        if (nearestTargetEdge.isEmpty()) {
            return maximumDistance;
        }
        double edge = nearestTargetEdge.getAsDouble();
        if (lightStep && edge <= range) {
            return 0.0;
        }
        return Math.max(0.0, Math.min(maximumDistance, edge - MAGNETISM_STANDOFF));
    }

    static double chooseSafeDistance(
            double maximumDistance,
            double increment,
            DoublePredicate safe) {
        if (!(maximumDistance > 0.0) || !(increment > 0.0)) {
            throw new IllegalArgumentException("Distance and increment must be positive");
        }
        int samples = (int) Math.ceil(maximumDistance / increment - 1.0E-9);
        for (int index = samples; index >= 1; index--) {
            double candidate = Math.min(maximumDistance, index * increment);
            if (safe.test(candidate)) {
                return candidate;
            }
        }
        return 0.0;
    }

    /** Stop at the first unsupported sample, even if there is another platform beyond a gap. */
    static double chooseSupportedPath(double maximum, double increment, DoublePredicate safe) {
        double last = 0;
        for (int i = 1; i <= (int) Math.ceil(maximum / increment - 1.0E-9); i++) {
            double candidate = Math.min(maximum, i * increment);
            if (!safe.test(candidate)) break;
            last = candidate;
        }
        return last;
    }

    /** Horizontal distance from the attacker's feet to the nearest legal target ahead, if any. */
    private static OptionalDouble nearestTargetEdge(
            LivingEntity player,
            Vec3 forward,
            double reach,
            CombatSession session) {
        Vec3 origin = player.position();
        double minimumCos = Math.cos(Math.toRadians(MAGNETISM_HALF_ANGLE_DEGREES));
        double nearest = Double.POSITIVE_INFINITY;
        for (Entity candidate : ((ServerLevel) player.level()).getEntities(
                player,
                player.getBoundingBox().inflate(reach, 1.0, reach),
                entity -> CombatHitResolver.legalTarget(player, entity, session))) {
            AABB box = candidate.getBoundingBox();
            Vec3 center = box.getCenter();
            double toX = center.x - origin.x;
            double toZ = center.z - origin.z;
            double length = Math.sqrt(toX * toX + toZ * toZ);
            if (length > 1.0E-6 && (toX * forward.x + toZ * forward.z) / length < minimumCos) {
                continue;
            }
            double edge = horizontalEdgeDistance(origin, box);
            if (edge <= reach && edge < nearest) {
                nearest = edge;
            }
        }
        return nearest == Double.POSITIVE_INFINITY ? OptionalDouble.empty() : OptionalDouble.of(nearest);
    }

    static double horizontalEdgeDistance(Vec3 origin, AABB box) {
        double dx = Math.max(Math.max(box.minX - origin.x, 0.0), origin.x - box.maxX);
        double dz = Math.max(Math.max(box.minZ - origin.z, 0.0), origin.z - box.maxZ);
        return Math.sqrt(dx * dx + dz * dz);
    }

    private static boolean isSafeDestination(
            LivingEntity player,
            Vec3 displacement,
            double supportDepth) {
        AABB destination = player.getBoundingBox().move(displacement);
        AABB swept = player.getBoundingBox().expandTowards(displacement).deflate(1.0E-5);
        if (!player.level().hasChunksAt(BlockPos.containing(swept.minX, swept.minY, swept.minZ),
                BlockPos.containing(swept.maxX, swept.maxY, swept.maxZ))
                || !player.level().getWorldBorder().isWithinBounds(swept)
                || !player.level().noCollision(player, swept)
                || !player.level().noCollision(player, destination)) {
            return false;
        }
        if (player.level().noCollision(player, destination.move(0.0, -supportDepth, 0.0))) {
            return false;
        }
        Vec3 startCenter = player.position().add(0.0, player.getBbHeight() * 0.5, 0.0);
        BlockHitResult clip = player.level().clip(new ClipContext(
                startCenter,
                startCenter.add(displacement),
                ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE,
                player));
        return clip.getType() == HitResult.Type.MISS
                || clip.getLocation().distanceToSqr(startCenter) + 0.0025
                >= displacement.lengthSqr();
    }
}
