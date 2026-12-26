package com.example.yuanxian.entity.npc;

import com.example.yuanxian.combat.DodgeDirection;
import com.example.yuanxian.combat.art.ArtDefinition;
import com.example.yuanxian.combat.definition.CombatStyles;
import com.example.yuanxian.combat.elemental.ElementalSpell;
import com.example.yuanxian.combat.runtime.CombatDodgeService;
import com.example.yuanxian.combat.runtime.CombatTargetLock;
import com.example.yuanxian.combat.session.CombatSessionManager;
import com.example.yuanxian.combat.session.NpcBasicPlan;
import com.example.yuanxian.entity.tactics.ApproachSlots;
import com.example.yuanxian.entity.tactics.Footwork;
import com.example.yuanxian.entity.tactics.TacticalRules;
import com.example.yuanxian.entity.tactics.TargetTrail;
import com.example.yuanxian.wilderness.dungeon.DungeonRuntime;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;

/** Owns mutually exclusive combat locomotion, not attack timing or damage. */
public final class NpcTactics {
    private static final ResourceLocation STEP = ResourceLocation.parse("yuanxian:tactics/step");
    private static final ResourceLocation ACTIVE = ResourceLocation.parse("yuanxian:tactics/active");
    private final NpcEntity npc;
    private final TargetTrail trail = new TargetTrail();
    private final ApproachSlots slots;
    private final NpcIntercept air;
    private UUID opponent;
    private Vec3 walkingTo;
    private long walkUntil;
    private long retryAt;
    private int turnTicks;
    private boolean afterGuard;
    private boolean usingArt;
    private boolean traveling;
    private String lastArt = "";

    NpcTactics(NpcEntity npc) {
        this.npc = npc;
        slots = new ApproachSlots(npc);
        air = new NpcIntercept(npc, slots);
    }

    private String family() {
        return CombatStyles.bundled().weapon(npc.getMainHandItem()).flatMap(w -> w.family())
                .filter(TacticalRules.get().bands()::containsKey).orElse("fist");
    }

    public boolean withinPursuit(Vec3 end) {
        double r = NpcCombatRules.get().pursuitRadius();
        return npc.combatAnchor.distanceToSqr(end) <= r * r && Footwork.inBounds(npc, end);
    }

    public boolean fixedAirAim() { return air.fixedAim(); }
    public boolean airborne() { return air.airborne(); }
    boolean moved() { return air.moved(); }
    int landingDelay() { return air.debt(); }
    void restoreLanding(int delay) { air.restoreLanding(delay); }
    String lastArt() { return lastArt; }
    int side() { return slots.preferred(); }
    void releasePosition() { slots.release(); }
    void guardEnded() { afterGuard = true; }
    boolean committed() { return air.active() || walkingTo != null || turnTicks > 0; }
    boolean waitingForArt() {
        return npc instanceof EvilCultivatorEntity && NpcSkillRuntime.cooldown(npc, ACTIVE) > 0;
    }

    public boolean dodgeFits(Vec3 heading, double length, boolean ground) {
        return NpcDodgePlan.fits(npc, heading, length, ground);
    }

    boolean evade(LivingEntity threat, ResourceLocation technique, Projectile shot) {
        return !air.active() && NpcDodgePlan.evade(npc, threat, technique, shot, family());
    }

    public void dodged(DodgeDirection direction) {
        walkingTo = null;
        slots.release();
        if (direction.forward() > 0 && direction.left() != 0 && family().equals("sword"))
            turnTicks = TacticalRules.get().turnTicks();
    }

    boolean observe(LivingEntity target) {
        if (!target.getUUID().equals(opponent)) {
            cancel();
            opponent = target.getUUID();
        }
        return trail.observe(npc, target, air.threshold());
    }

    /** Called after goals, including when a landing must finish without a valid attack target. */
    void tick() {
        long now = npc.level().getGameTime();
        if (usingArt && !CombatSessionManager.hasAction(npc) && !NpcSkillRuntime.charging(npc)) finishArt(now);
        air.tick(trail);
        if (air.active()) return;
        if (CombatDodgeService.isDodging(npc)) return;
        if (turnTicks > 0) {
            Footwork.halt(npc);
            if (npc.getTarget() != null && npc.hasLineOfSight(npc.getTarget())) Footwork.face(npc, npc.getTarget().position());
            turnTicks--;
        }
        if (walkingTo != null && (now >= walkUntil || npc.position().distanceToSqr(walkingTo) < .16
                || !Footwork.movable(npc) || npc.getTarget() == null || !withinPursuit(walkingTo)
                || !Footwork.clear(npc, npc.position(), walkingTo, Footwork.Medium.GROUND))) {
            Footwork.halt(npc);
            walkingTo = null;
            slots.release();
        }
    }

    void artStarted(String id, boolean travel) {
        lastArt = id;
        usingArt = true;
        traveling = travel;
        if (travel) slots.lockRush();
        if (npc instanceof EvilCultivatorEntity)
            NpcSkillRuntime.cooldown(npc, ACTIVE, Math.max(npc.level().getGameTime(),
                    CombatSessionManager.recoveryUntil(npc)) + TacticalRules.get().activeGap());
    }

    private void finishArt(long now) {
        usingArt = false;
        if (npc instanceof EvilCultivatorEntity)
            NpcSkillRuntime.cooldown(npc, ACTIVE, now + TacticalRules.get().activeGap());
        if (traveling) {
            air.afterTravel();
            slots.release();
            traveling = false;
        }
    }

    boolean wantsTravel(ElementalSpell spell, LivingEntity target) {
        if (!air.travelReady() || Footwork.siege(npc) || TacticalRules.rank(npc) < 1
                || DungeonRuntime.scriptedBoss(npc)) return false;
        double gap = target.position().subtract(npc.position()).horizontalDistance();
        return switch (spell.element()) {
            case FIRE -> gap <= TacticalRules.get().castNear();
            case WATER -> gap <= TacticalRules.get().close()
                    || com.example.yuanxian.combat.foundation.ControlService.isRooted(npc);
            case METAL, EARTH -> gap >= spell.range() * .65 && gap <= spell.range() + TacticalRules.get().close();
            case WOOD -> gap >= TacticalRules.get().castNear() && gap <= spell.range();
            default -> false;
        };
    }

    boolean reserveTravel(ArtDefinition art, LivingEntity target) {
        var spell = art.elemental().orElseThrow();
        return slots.claim(target, 0, true, false, spell.totalTicks());
    }

    boolean reposition(LivingEntity target, boolean visible, NpcBasicPlan hit) {
        long now = npc.level().getGameTime();
        if (DungeonRuntime.scriptedBoss(npc) || !Footwork.movable(npc) || !npc.onGround()
                || CombatSessionManager.busy(npc)) return false;
        var rules = TacticalRules.get();
        Vec3 point = trail.lastSeen();
        if (point == null) return false;
        boolean caster = NpcSkillRuntime.rangedSpell(npc, false, 0) != null;
        String style = caster ? "caster" : family();
        int rank = TacticalRules.rank(npc);
        Vec3 forward = Footwork.direction(npc.position(), point);
        double gap = npc.position().subtract(point).horizontalDistance();
        var band = rules.band(style, rank);
        if (now >= retryAt && NpcSkillRuntime.cooldown(npc, STEP) == 0) {
            boolean guard = afterGuard;
            afterGuard = false;
            int flank = trail.circling() == 0 ? slots.preferred() : trail.circling();
            double along = 0, across = 0;
            if (guard && gap >= rules.reaverRange().getFirst() && gap <= rules.reaverRange().getLast()
                    && npc.getLookAngle().dot(forward) > 0) {
                across = rules.reaverStep();
            } else if (!visible && caster) {
                across = rules.castSide().getLast();
            } else if (visible && caster && gap < rules.castNear()) {
                along = -rules.castSide().getFirst();
            } else if (visible && style.equals("spear") && gap < rules.spearNear()) {
                along = -rules.spearRetreat().getFirst();
                across = Math.sqrt(Math.pow(rules.spearRetreat().getLast(), 2) - along * along);
            } else if (visible && style.equals("fist") && trail.withdrawing() && gap > band.getFirst()) {
                along = Math.min(gap - band.getFirst(), rules.fistClose()) * .8;
                across = along * .75;
            } else if (visible && trail.circling() != 0 && !caster && gap <= band.getLast() + rules.swordCut()) {
                across = rules.swordCut();
            }
            if (along != 0 || across != 0) {
                retryAt = now + rules.retryTicks();
                if (walk(forward, along, across, flank, visible, point, rules, rank)) return true;
                if (!visible && caster && walk(forward, 0, rules.castSide().getFirst(), flank, false, point, rules, rank))
                    return true;
            }
        }
        if (hit != null || visible && NpcSkillRuntime.hasReadyOffense(npc, target)) return false;
        return air.prepare(target, trail);
    }

    private boolean walk(Vec3 forward, double along, double across, int preferred, boolean visible,
                         Vec3 point, TacticalRules rules, int rank) {
        for (int side : new int[]{preferred, -preferred}) {
            Vec3 end = npc.position().add(forward.scale(along)).add(Footwork.left(forward).scale(side * across));
            if (!withinPursuit(end) || !Footwork.clear(npc, npc.position(), end, Footwork.Medium.GROUND)
                    || Footwork.siege(npc) && end.distanceToSqr(npc.position()) > Math.pow(rules.maxSiegeStep(), 2))
                continue;
            if (!visible && !CombatTargetLock.clear(npc, end.add(0, npc.getEyeHeight(), 0), point.add(0, 1, 0))) continue;
            if (!slots.claim(npc.getTarget(), side, along > 0, false, rules.walkTicks())) continue;
            if (!npc.getNavigation().moveTo(end.x, end.y, end.z, NpcCombatRules.get().approachSpeed())) {
                slots.release();
                return false;
            }
            walkingTo = end;
            long now = npc.level().getGameTime();
            walkUntil = now + rules.walkTicks();
            NpcSkillRuntime.cooldown(npc, STEP, now + rules.cultivatorTicks().get(rank));
            return true;
        }
        return false;
    }

    void approach(LivingEntity target, boolean visible, double speed) {
        Vec3 point = trail.lastSeen();
        if (point == null || !withinPursuit(point)) {
            Footwork.halt(npc);
            return;
        }
        double distance = npc.position().subtract(point).horizontalDistance();
        if (visible && distance <= NpcCombatRules.get().escapeDistance()
                && !slots.claim(target, 0, false, false, 0)) {
            Footwork.halt(npc);
            return;
        }
        var band = TacticalRules.get().band(family(), TacticalRules.rank(npc));
        Vec3 heading = Footwork.direction(npc.position(), point);
        if (visible && distance > band.getLast()) {
            Vec3 stand = point.subtract(heading.scale(band.getLast()));
            var floor = Footwork.surface(npc, stand, 1, 2);
            if (floor != null && withinPursuit(floor) && Footwork.fits(npc, floor, Footwork.Medium.GROUND)
                    && npc.getNavigation().moveTo(floor.x, floor.y, floor.z, speed)) return;
        }
        npc.getNavigation().moveTo(point.x, point.y, point.z, speed);
    }

    public void cancel() {
        opponent = null;
        trail.clear();
        walkingTo = null;
        afterGuard = false;
        turnTicks = 0;
        if (usingArt) finishArt(npc.level().getGameTime());
        air.cancel();
        slots.release();
    }
}
