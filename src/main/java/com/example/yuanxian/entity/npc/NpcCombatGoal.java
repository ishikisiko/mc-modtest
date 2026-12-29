package com.example.yuanxian.entity.npc;

import com.example.yuanxian.combat.session.NpcBasicPlan;
import com.example.yuanxian.combat.runtime.CombatActors;
import com.example.yuanxian.combat.runtime.CombatReactionService;
import com.example.yuanxian.combat.runtime.CombatStepService;
import com.example.yuanxian.combat.session.CombatSessionManager;
import java.util.EnumSet;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

/** Reactive, bounded decision maker. Damage is exclusively the shared combat executor's job. */
public final class NpcCombatGoal extends Goal {
    /** 被追着打超过这么久就不再逃。 */
    private static final int CHASED_TICKS = 30, STAND_TICKS = 80, REGROUP_TICKS = 160;
    private static final double CHASED_RANGE = 3;
    private static final int[] ESCAPES = {0, 45, -45, 90, -90};

    private final NpcEntity npc;
    private long chasedSince = -1, standUntil;
    public NpcCombatGoal(NpcEntity npc) {
        this.npc = npc;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
    }
    @Override public boolean canUse() { return NpcCombatRuntime.canAct(npc) && npc.getTarget() != null; }
    @Override public boolean canContinueToUse() { return canUse(); }
    @Override public boolean requiresUpdateEveryTick() { return true; }
    private void stopWalking() {
        npc.getNavigation().stop();
        npc.getMoveControl().setWantedPosition(npc.getX(), npc.getY(), npc.getZ(), 0);
        npc.setZza(0); npc.setXxa(0);
    }
    @Override public void start() { stopWalking(); NpcCombatRuntime.engage(npc, true); }
    @Override public void stop() {
        npc.getNavigation().stop();
        npc.tactics().cancel();
        // Stun disables Goal flags temporarily; it must not erase the attacker or resume wages.
        if (npc.getTarget() == null || !NpcCombatRuntime.canAct(npc)) NpcCombatRuntime.disengage(npc);
    }

    @Override public void tick() {
        var target = npc.getTarget();
        if (target == null) return;
        var rules = NpcCombatRules.get();
        long now = npc.level().getGameTime();
        if (!CombatActors.mayHarm(npc, target) || target.isRemoved()
                || npc.position().distanceToSqr(npc.combatAnchor) > rules.pursuitRadius() * rules.pursuitRadius()) {
            NpcCombatRuntime.disengage(npc); return;
        }
        boolean visible = npc.tactics().observe(target);
        if (visible) npc.lastThreatTick = now;
        if (now - npc.lastThreatTick > rules.lostTargetTicks()
                || npc.distanceToSqr(target) > rules.followRange() * rules.followRange()) {
            NpcCombatRuntime.disengage(npc); return;
        }
        if (npc.tactics().intercepting()) return;
        if (CombatSessionManager.hasAction(npc)) stopWalking();
        if (com.example.yuanxian.combat.runtime.CombatDodgeService.isDodging(npc)) { stopWalking(); return; }
        if (npc instanceof RidgeReaverEntity reaver && reaver.guarding()) { stopWalking(); return; }
        if (CombatReactionService.isStaggered(npc)) return;
        if (NpcSkillRuntime.charging(npc)) {
            stopWalking();
            if (visible) NpcSkillRuntime.aim(npc, target);
        }
        if (now < npc.nextCombatDecision) return;
        npc.nextCombatDecision = now + rules.decisionTicks();
        if (NpcSkillRuntime.defend(npc, target)) {
            npc.tactics().stopWalk();
            stopWalking();
            return;
        }
        if (npc.tactics().committed()) return;
        if (NpcSkillRuntime.charging(npc)) return;
        if (CombatSessionManager.hasAction(npc)) {
            // Buffered input is still checked against the same active/buffer/chain windows.
            if ((npc.getHealth() / npc.getMaxHealth() > rules.retreatFraction() || now < standUntil) && npc.hasLineOfSight(target)
                    && !NpcSkillRuntime.hasReadyOffense(npc,target))
                CombatSessionManager.handleAttackIntent(npc);
            return;
        }
        if (CombatSessionManager.busy(npc)) { stopWalking(); return; }
        boolean unarmed = npc.getMainHandItem().isEmpty();
        boolean needsRetreat = npc.getHealth() / npc.getMaxHealth() <= rules.retreatFraction() && now >= standUntil;
        if (!visible) {
            var seen = npc.tactics().lastSeen();
            if (needsRetreat && seen != null) {
                retreat(target, seen.subtract(npc.position()), rules, now);
                return;
            }
            if (!npc.tactics().reposition(target, false, null) && !npc.tactics().intercept(target))
                npc.tactics().approach(target, false, rules.approachSpeed());
            return;
        }
        Vec3 toward = target.position().subtract(npc.position());
        npc.getLookControl().setLookAt(target, 30, 30);
        if ((needsRetreat || unarmed && !NpcSkillRuntime.hasReadyOffense(npc, target)
                && NpcSkillRuntime.rangedSpell(npc, false, 0) == null)
                && (retreat(target, toward, rules, now) || unarmed)) return;
        var plan = NpcBasicPlan.find(npc, target, npc.position(), false);
        if (!needsRetreat && npc.tactics().reposition(target, true, plan)) return;
        if (NpcSkillRuntime.tryAutomatic(npc, target) || CombatSessionManager.attack(npc, plan, false)) {
            stopWalking();
            return;
        }
        if (!needsRetreat && plan == null && npc.tactics().intercept(target)) return;
        npc.tactics().approach(target, true, rules.approachSpeed());
    }

    /** 重伤时先退。没有退路，或对方一直贴身追打，就返回 false 转身还手。 */
    private boolean retreat(LivingEntity target, Vec3 toward, NpcCombatRules rules, long now) {
        if (npc.distanceToSqr(target) >= rules.escapeDistance() * rules.escapeDistance()) {
            // 会主动找人的修士脱战后立刻又锁定同一人，反复脱战只会站着发呆。拉开距离后直接回身再战。
            if (npc.seeksFoes() && !npc.getMainHandItem().isEmpty()) return stand(now, REGROUP_TICKS);
            NpcCombatRuntime.disengage(npc);
            return true;
        }
        if (npc.distanceToSqr(target) > CHASED_RANGE * CHASED_RANGE) chasedSince = -1;
        else if (chasedSince < 0) chasedSince = now;
        else if (now - chasedSince >= CHASED_TICKS) return stand(now, STAND_TICKS);
        Vec3 away = new Vec3(-toward.x, 0, -toward.z).normalize();
        for (int turn : ESCAPES) {
            Vec3 heading = away.yRot((float) Math.toRadians(turn));
            double distance = CombatStepService.safeDistance(npc, heading, rules.escapeDistance(), 1);
            if (distance < CHASED_RANGE) continue;
            Vec3 point = npc.position().add(heading.scale(distance));
            if (!npc.tactics().withinPursuit(point)) continue;
            if (npc.getNavigation().moveTo(point.x, point.y, point.z, rules.retreatSpeed())) return true;
        }
        return stand(now, STAND_TICKS);
    }

    private boolean stand(long now, int ticks) {
        chasedSince = -1;
        standUntil = now + ticks;
        return false;
    }
}
