package com.example.yuanxian.combat.session;

import com.example.yuanxian.combat.definition.BasicCombat;
import com.example.yuanxian.combat.definition.CombatStyleDefinition;
import com.example.yuanxian.combat.definition.FinisherStep;
import com.example.yuanxian.combat.runtime.BasicCombatGeometry;
import com.example.yuanxian.combat.runtime.CombatActors;
import com.example.yuanxian.combat.runtime.CombatAim;
import com.example.yuanxian.combat.runtime.CombatHitResolver;
import com.example.yuanxian.combat.runtime.CombatStepService;
import com.example.yuanxian.entity.npc.NpcEntity;
import com.example.yuanxian.entity.tactics.Footwork;
import com.example.yuanxian.entity.tactics.TacticalRules;
import java.util.Arrays;
import java.util.Comparator;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Read-only until the goal submits a single intent. The executor still checks every hit at impact. */
public record NpcBasicPlan(CombatStyleDefinition style, BasicCombat.Tier tier, int index,
                           FinisherStep step, float yaw, float pitch) {
    public static NpcBasicPlan find(NpcEntity npc, LivingEntity target, Vec3 feet, boolean airOpener) {
        if (target == null || !target.isAlive() || target.level() != npc.level()
                || !CombatActors.mayHarm(npc, target)) return null;
        var tier = BasicCombat.tier(npc);
        var style = BasicCombat.style(npc.getMainHandItem(), tier).orElse(null);
        if (style == null || airOpener && !BasicCombat.projected(style)) return null;
        int index = airOpener ? 0 : CombatSessionManager.nextBasicIndex(npc, style);
        if (index < 0) return null;
        if (target.isMultipartEntity() && target.getParts() != null) {
            for (var part : Arrays.stream(target.getParts())
                    .sorted(Comparator.comparingDouble(p -> p.position().distanceToSqr(feet))).toList()) {
                var result = against(npc, part, feet, style, tier, index);
                if (result != null) return result;
            }
            return null;
        }
        return against(npc, target, feet, style, tier, index);
    }

    private static NpcBasicPlan against(NpcEntity npc, Entity target, Vec3 feet, CombatStyleDefinition style,
                                        BasicCombat.Tier tier, int index) {
        var move = style.move(index);
        var weapon = BasicCombat.weapon(style);
        boolean finisher = index == style.moves().size() - 1 && move.step().isPresent()
                && TacticalRules.rank(npc) >= 1 && npc.onGround() && feet.equals(npc.position()) && Footwork.movable(npc);
        double reach = weapon == null ? move.range() : weapon.reach(move, index, tier);
        if (target.getBoundingBox().distanceToSqr(feet.add(0, 1.05, 0)) > Math.pow(reach +
                move.step().map(s -> s.maximumDistance()).orElse(0.0) + 2, 2)) return null;
        Vec3 delta = target.getBoundingBox().getCenter().subtract(feet.add(0, 1.05, 0));
        float yaw = CombatAim.yaw(delta, npc.getYRot());
        float pitch = BasicCombatGeometry.pitch(style, move, delta, false);
        NpcBasicPlan plan = new NpcBasicPlan(style, tier, index, FinisherStep.NONE, yaw, pitch);
        if (finisher && weapon != null && delta.horizontalDistance() <= TacticalRules.get().close()) {
            var retreat = plan.afterStep(npc, target, feet, FinisherStep.RETREAT, weapon.retreat().distance());
            if (retreat != null) return retreat;
        }
        Vec3 origin = index != style.moves().size() - 1 && feet.equals(npc.position())
                ? CombatStepService.npcStepOrigin(npc, move, yaw) : feet;
        if (plan.reaches(npc, target, origin)) return plan;
        return finisher ? plan.afterStep(npc, target, feet, FinisherStep.FORWARD,
                move.step().orElseThrow().maximumDistance()) : null;
    }

    private NpcBasicPlan afterStep(NpcEntity npc, Entity target, Vec3 feet, FinisherStep input, double distance) {
        Vec3 direction = Vec3.directionFromRotation(0, yaw).scale(input == FinisherStep.RETREAT ? -1 : 1);
        var stepRule = style.move(index).step().orElseThrow();
        if (CombatStepService.supportedGroundDistance(npc, direction, distance, stepRule.supportDepth()) + 1e-5 < distance)
            return null;
        Vec3 end = feet.add(direction.scale(distance));
        if (!Footwork.clear(npc, feet, end, Footwork.Medium.GROUND)) return null;
        var shifted = new NpcBasicPlan(style, tier, index, input, yaw, pitch);
        return shifted.reaches(npc, target, end) ? shifted : null;
    }

    public boolean reaches(NpcEntity npc, Entity target, Vec3 feet) {
        return CombatHitResolver.canReach(npc, target, feet, yaw, pitch,
                BasicCombatGeometry.shape(style, tier, index, step));
    }

    /** Used by defenders evaluating a visible attack, without touching the attacker's target ledger. */
    static boolean threatens(CombatSession action, Vec3 origin, AABB body) {
        var shape = BasicCombatGeometry.shape(action.style(), action.basicTier(),
                action.currentMoveIndex(), action.finisherStep());
        float yaw = action.facingYaw(), pitch = action.attackPitch();
        return CombatHitResolver.overlaps(shape.core(), origin, yaw, pitch, body)
                || shape.outer() != null && CombatHitResolver.overlaps(shape.outer(), origin, yaw, pitch, body);
    }

    void face(NpcEntity npc) {
        npc.setYRot(yaw);
        npc.setYHeadRot(yaw);
        npc.setYBodyRot(yaw);
        npc.setXRot(pitch);
    }
}
