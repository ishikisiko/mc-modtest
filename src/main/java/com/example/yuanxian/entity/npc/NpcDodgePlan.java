package com.example.yuanxian.entity.npc;

import com.example.yuanxian.combat.DodgeDirection;
import com.example.yuanxian.combat.runtime.CombatDodgeService;
import com.example.yuanxian.combat.session.CombatSessionManager;
import com.example.yuanxian.combat.session.NpcBasicPlan;
import com.example.yuanxian.entity.beast.BeastEntity;
import com.example.yuanxian.entity.beast.BeastGeometry;
import com.example.yuanxian.entity.tactics.Footwork;
import com.example.yuanxian.entity.tactics.TacticalRules;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Pick just one direction. The dodge service still owns the actual distance, price and protection. */
final class NpcDodgePlan {
    private NpcDodgePlan() {}

    static boolean evade(NpcEntity npc, LivingEntity threat, ResourceLocation id, Projectile shot, String family) {
        var choice = CombatDodgeService.currentChoice(npc, id).orElse(null);
        if (choice == null || !npc.hasLineOfSight(threat)) return false;
        double distance = CombatDodgeService.plannedDistance(npc, choice);
        boolean grounded = com.example.yuanxian.cultivation.fate.WindStepRuntime.grounded(npc);
        int rank = TacticalRules.rank(npc);
        var band = TacticalRules.get().band(family, rank);
        double center = (band.getFirst() + band.getLast()) * .5;
        boolean counter = family.equals("sword") || family.equals("fist");
        int best = Integer.MIN_VALUE;
        DodgeDirection result = null;
        for (var direction : DodgeDirection.values()) {
            if (direction == DodgeDirection.NONE || rank == 0 && direction.forward() > 0) continue;
            Vec3 heading = Vec3.directionFromRotation(0, direction.worldYaw(npc.getYRot()));
            Vec3 delta = heading.scale(distance);
            Vec3 end = npc.position().add(delta);
            AABB box = npc.getBoundingBox().move(delta);
            if (!npc.tactics().dodgeFits(heading, distance, grounded) || dangerous(npc, threat, shot, box)) continue;
            boolean canAnswer = NpcBasicPlan.find(npc, threat, end, false) != null;
            double gap = end.subtract(threat.position()).horizontalDistance();
            int score = canAnswer ? 100 : 0;
            if (counter && canAnswer && direction.forward() > 0 && direction.left() != 0) score += 50;
            if (direction.left() == npc.tactics().side()) score++;
            score -= (int) Math.round(Math.abs(gap - center) * 10);
            if (score > best) {
                best = score;
                result = direction;
            }
        }
        if (result == null && grounded) result = DodgeDirection.NONE;
        return result != null && CombatDodgeService.handleIntent(npc, result, id);
    }

    static boolean fits(NpcEntity npc, Vec3 heading, double length, boolean ground) {
        if (npc.tactics().airborne() || length < 0 || !Double.isFinite(length)) return false;
        if (length == 0) return true;
        Vec3 delta = heading.scale(length);
        Vec3 end = npc.position().add(delta);
        if (!npc.tactics().withinPursuit(end)
                || Footwork.siege(npc) && length > TacticalRules.get().maxSiegeStep()
                || !Footwork.clear(npc, npc.position(), end, ground ? Footwork.Medium.GROUND : Footwork.Medium.AIR))
            return false;
        var swept = npc.getBoundingBox().expandTowards(delta);
        Vec3 center = npc.getBoundingBox().getCenter();
        for (var other : npc.level().getEntitiesOfClass(LivingEntity.class, swept,
                e -> e != npc && e.isAlive() && !e.isSpectator())) {
            double radius = npc.getBbWidth() * .5;
            AABB enlarged = other.getBoundingBox().inflate(radius, npc.getBbHeight() * .5, radius);
            if (enlarged.contains(center.add(delta)) || !enlarged.contains(center)
                    && enlarged.clip(center, center.add(delta)).isPresent()) return false;
        }
        return true;
    }

    private static boolean dangerous(NpcEntity npc, LivingEntity source, Projectile shot, AABB box) {
        if (shot != null) {
            Vec3 end = shot.position().add(shot.getDeltaMovement().scale(NpcCombatRules.get().decisionTicks()));
            return box.inflate(shot.getBbWidth() * .5).clip(shot.position(), end).isPresent();
        }
        if (source instanceof BeastEntity beast && beast.shownMove().isPresent()) {
            var hit = beast.shownMove().orElseThrow().hit();
            return BeastGeometry.hitOverlaps(hit, beast.getX(), beast.getY(), beast.getZ(), beast.getYRot(), box);
        }
        if (CombatSessionManager.basicThreat(source, box)) return true;
        Vec3 toward = Footwork.direction(source.position(), npc.position());
        Vec3 from = box.getCenter().subtract(source.position());
        return from.dot(toward) >= 0 && Math.abs(from.dot(Footwork.left(toward))) < npc.getBbWidth()
                && from.horizontalDistance() <= npc.position().subtract(source.position()).horizontalDistance();
    }
}
