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
    /** 跟步时略微下压，保持踩在地上。 */
    private static final double GROUND_PULL = .05;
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
    boolean intercepting() { return air.active(); }
    boolean intercept(LivingEntity target) {
        return !DungeonRuntime.scriptedBoss(npc) && air.prepare(target, trail);
    }
    Vec3 lastSeen() { return trail.lastSeen(); }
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
        stopWalk();
        if (direction.forward() > 0 && direction.left() != 0 && family().equals("sword"))
            turnTicks = TacticalRules.get().turnTicks();
    }

    void stopWalk() {
        walkingTo = null;
        if (!traveling && !air.active()) slots.release();
    }

    boolean observe(LivingEntity target) {
        if (!target.getUUID().equals(opponent)) {
            // Retargeting invalidates uncommitted routes, not the recovery of an art in progress.
            trail.clear();
            walkingTo = null;
            afterGuard = false;
            slots.release();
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
        if (travel) {
            slots.lockRush();
            air.afterTravel();
        }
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
                    || com.example.yuanxian.combat.foundation.ControlService.isRooted(npc)
                    || gap <= spell.range() && blockedByBody(target);
            case METAL, EARTH -> gap >= spell.range() * .65 && gap <= spell.range() + TacticalRules.get().close();
            case WOOD -> gap >= TacticalRules.get().castNear() && gap <= spell.range();
            default -> false;
        };
    }

    private boolean blockedByBody(LivingEntity target) {
        Vec3 from = npc.getBoundingBox().getCenter(), to = target.getBoundingBox().getCenter();
        return !npc.level().getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(from, to).inflate(.5),
                other -> other != npc && other != target && other.isAlive() && !other.isSpectator()
                        && other.getBoundingBox().inflate(npc.getBbWidth() * .5).clip(from, to).isPresent()).isEmpty();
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
                // These weapon styles lock on frame zero. Any follow-through must finish before that lock.
                boolean betweenMoves = hit != null && hit.index() > 0;
                if (betweenMoves && (rank < 1 || hit.style().move(hit.index()).step().isPresent())) return false;
                across = betweenMoves ? rules.earlyShift() : rules.swordCut();
            }
            if (along != 0 || across != 0) {
                retryAt = now + rules.retryTicks();
                if (walk(forward, along, across, flank, visible, point, rules, rank)) return true;
                if (!visible && caster && walk(forward, 0, rules.castSide().getFirst(), flank, false, point, rules, rank))
                    return true;
            }
        }
        return false;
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
        String style = NpcSkillRuntime.rangedSpell(npc, false, 0) == null ? family() : "caster";
        var rules = TacticalRules.get();
        var band = rules.band(style, TacticalRules.rank(npc));
        if (visible && distance <= NpcCombatRules.get().escapeDistance()
                && !slots.claim(target, 0, false, false, 0)) {
            Vec3 wait = slots.waitingPoint(target, Math.max(rules.waitDistance(), band.getFirst()));
            if (wait == null || !withinPursuit(wait)
                    || !npc.getNavigation().moveTo(wait.x, wait.y, wait.z, speed * rules.waitSpeed())) Footwork.halt(npc);
            return;
        }
        Vec3 heading = Footwork.direction(npc.position(), point);
        if (visible && distance > band.getLast()) {
            Vec3 stand = point.subtract(heading.scale((band.getFirst() + band.getLast()) * .5));
            var floor = Footwork.surface(npc, stand, 1, 2);
            if (floor != null && withinPursuit(floor) && Footwork.fits(npc, floor, Footwork.Medium.GROUND)
                    && npc.getNavigation().moveTo(floor.x, floor.y, floor.z, speed)) return;
        }
        npc.getNavigation().moveTo(point.x, point.y, point.z, speed);
    }

    /** 普攻途中对手退开时迈步跟上，停在兵器的常用距离。朝向已随这一段锁定，绕到侧面的对手不追。 */
    public void follow(float yaw) {
        var target = npc.getTarget();
        if (target == null || air.active() || !npc.onGround() || !Footwork.movable(npc)
                || !npc.getSensing().hasLineOfSight(target)) return;
        var rules = TacticalRules.get();
        var band = rules.band(family(), TacticalRules.rank(npc));
        double excess = target.position().subtract(npc.position()).horizontalDistance()
                - (band.getFirst() + band.getLast()) * .5;
        Vec3 heading = Footwork.direction(npc.position(), target.position());
        if (excess <= 0 || heading.dot(Vec3.directionFromRotation(0, yaw)) < Math.cos(Math.toRadians(rules.followAngle())))
            return;
        Vec3 step = heading.scale(Math.min(excess, rules.followStep()));
        Vec3 end = npc.position().add(step);
        if (!withinPursuit(end) || !Footwork.clear(npc, npc.position(), end, Footwork.Medium.GROUND)) return;
        npc.move(net.minecraft.world.entity.MoverType.SELF, step.add(0, -GROUND_PULL, 0));
        npc.hasImpulse = true;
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
