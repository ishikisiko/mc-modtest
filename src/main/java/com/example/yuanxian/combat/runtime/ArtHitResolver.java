package com.example.yuanxian.combat.runtime;

import com.example.yuanxian.combat.art.ArtDefinition;
import com.example.yuanxian.combat.art.ArtMath;
import com.example.yuanxian.combat.session.CombatSession;
import com.example.yuanxian.combat.runtime.CombatCaster;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import java.util.*;

/** Bounded, wall-aware area queries. Reuses the base combat team's/PvP/invulnerability policy. */
public final class ArtHitResolver {
    private ArtHitResolver() {}
    public static List<CombatHitResolver.TargetContact> resolve(LivingEntity player, CombatSession session,
            ArtDefinition.Phase phase, Vec3 feet) {
        return resolve(player, session, phase, feet, session.facingYaw(), 0);
    }

    public static List<CombatHitResolver.TargetContact> resolve(LivingEntity player, CombatSession session,
            ArtDefinition.Phase phase, Vec3 feet, float yaw, float pitch) {
        Vec3 origin = feet.add(0,phase.height(),0);
        double reach = phase.reach();
        Vec3 forward = Vec3.directionFromRotation(pitch, yaw);
        Vec3 right = Vec3.directionFromRotation(0, yaw + 90);
        Vec3 localUp = right.cross(forward).normalize();
        double height = Math.abs(forward.y) * reach + phase.halfHeight();
        AABB broad = new AABB(origin.x-reach,origin.y-height,origin.z-reach,
                origin.x+reach,origin.y+height,origin.z+reach);
        List<CombatHitResolver.TargetContact> result = new ArrayList<>();
        int remaining = session.remainingTargetCapacity(phase.targets());
        if (remaining == 0) return List.of();
        java.util.function.Function<AABB, Vec3> intersection = box -> {
            if (!broad.intersects(box)) return null;
            if (!ArtMath.inReach(origin.x,origin.z,box.minX,box.minZ,box.maxX,box.maxZ,reach)) return null;
            Vec3 contact = box.getCenter();
            if (phase.shape().equals("line")) {
                Vec3 extents = CombatWaveResolver.extents(forward, yaw, phase.width() * .5, phase.halfHeight());
                var fraction = CombatWaveResolver.contact(origin, origin.add(forward.scale(reach)), extents, box);
                if (fraction.isEmpty()) return null;
                contact = origin.add(forward.scale(reach * fraction.getAsDouble()));
            } else if (phase.shape().equals("fan")) {
                Vec3 delta = contact.subtract(origin);
                double verticalExtent = Math.abs(localUp.y) * box.getYsize() * .5
                        + (Math.abs(localUp.x) * box.getXsize() + Math.abs(localUp.z) * box.getZsize()) * .5;
                if (Math.abs(delta.dot(localUp)) > phase.halfHeight() + verticalExtent
                        || Math.abs(Math.atan2(delta.dot(right), delta.dot(forward))) > Math.toRadians(phase.arc() * .5))
                    return null;
            }
            // Trace to an actual point inside the target, not an inflated envelope in front of a wall.
            Vec3 surface = new Vec3(Math.max(box.minX,Math.min(box.maxX,contact.x)),
                    Math.max(box.minY,Math.min(box.maxY,pitch == 0 ? origin.y : contact.y)),Math.max(box.minZ,Math.min(box.maxZ,contact.z)));
            if (phase.shape().equals("ring") && !feet.equals(player.position())
                    && !CombatTargetLock.clear(player, player.getEyePosition(), surface)) return null;
            BlockHitResult hit = player.level().clip(new ClipContext(origin,surface,
                    ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,player));
            if (hit.getType()==HitResult.Type.BLOCK && hit.getLocation().distanceToSqr(origin)+.0001 < surface.distanceToSqr(origin)) return null;
            return surface;
        };
        CombatDodgeService.shadows(player, origin, (actor, box) ->
                CombatHitResolver.legalTarget(player, actor, session) && intersection.apply(box) != null);
        for (Entity target : CombatCaster.level(player).getEntities(player,broad,
                entity -> CombatHitResolver.legalTarget(player,entity,session))) {
            Vec3 surface = intersection.apply(target.getBoundingBox());
            if (surface != null) result.add(new CombatHitResolver.TargetContact(target, surface.distanceToSqr(origin), surface));
        }
        result.sort(Comparator.comparingDouble(CombatHitResolver.TargetContact::distanceSquared)
                .thenComparingInt(c -> c.target().getId()));
        return CombatTargets.firstDistinct(result, contact -> CombatTargets.hitId(contact.target()), remaining);
    }
}
