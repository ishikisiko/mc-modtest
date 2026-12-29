package com.example.yuanxian.entity.beast;

import com.example.yuanxian.combat.runtime.CombatActors;
import com.example.yuanxian.entity.beast.BeastManeuver.Kind;
import com.example.yuanxian.entity.beast.BeastManeuver.Timing;
import com.example.yuanxian.entity.tactics.ApproachSlots;
import com.example.yuanxian.entity.tactics.CombatRoute;
import com.example.yuanxian.entity.tactics.Footwork;
import com.example.yuanxian.entity.tactics.MotionCue;
import com.example.yuanxian.entity.tactics.TacticalRules;
import com.example.yuanxian.entity.tactics.TargetTrail;
import com.example.yuanxian.wilderness.dungeon.DungeonRuntime;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** The selected attack is only committed after the last preparation tick. Recovery may outlast its clip. */
final class BeastTactics {
    private final BeastEntity beast;
    private final TargetTrail trail = new TargetTrail();
    private final ApproachSlots slots;
    private final Set<ResourceLocation> plainNext = new HashSet<>();
    private final boolean boss;
    private final boolean enabled;
    private long nextStep;
    private long retry;
    private long nextRise;
    private int riseAfterLanding;
    private UUID targetId;
    private CombatRoute route;
    private BeastManeuver variant;
    private int queued = BeastEntity.NO_MOVE;
    private int side;
    private float startYaw;
    private boolean moved;
    private boolean rush;
    private boolean groundEnd;
    private boolean climbingOut;
    private boolean changedMove;
    private boolean hit;
    private int sequence;

    BeastTactics(BeastEntity beast) {
        this.beast = beast;
        slots = new ApproachSlots(beast);
        boss = beast instanceof ThunderTigerEntity || beast instanceof FieldEncounterBoss || beast instanceof HumanBossEntity;
        enabled = !(beast instanceof ProvincialAnimal || beast instanceof FinalBossEntity || beast instanceof NascentBossEntity
                || beast instanceof LotusGuardEntity || beast instanceof TombCorpseKingEntity);
    }

    boolean busy() { return route != null; }
    boolean moved() { return moved; }
    boolean hit() { return hit; }
    boolean changedMove() { return changedMove; }
    boolean steeringFlight() {
        return busy() && (variant.kind() == Kind.VULTURE_ARC || variant.kind() == Kind.CANOPY);
    }
    void markChanged() { changedMove = true; }
    void landedHit() { hit = true; }
    TargetTrail trail() { return trail; }
    ApproachSlots slots() { return slots; }

    void beginTick() {
        moved = false;
        if (!enabled || beast.isNoAi()) return;
        if (riseAfterLanding > 0 && (beast.onGround() || beast.isInWater())) {
            nextRise = beast.level().getGameTime() + riseAfterLanding;
            riseAfterLanding = 0;
        }
        observe(beast.getTarget());
    }

    void observe(LivingEntity target) {
        if (!enabled) return;
        if (target == null || !target.getUUID().equals(targetId)) {
            if (targetId != null) {
                if (busy() && variant.kind().timing() != Timing.RECOVERY) abort();
                slots.release();
                trail.clear();
            }
            targetId = target == null ? null : target.getUUID();
        }
        if (target != null) trail.observe(beast, target, TacticalRules.get().close());
    }

    boolean original(int index, LivingEntity target, double distance) {
        var move = beast.definition().move(index);
        var variant = move.maneuver();
        if (!enabled || DungeonRuntime.scriptedBoss(beast)) return true;
        boolean formation = variant != null && (variant.kind() == Kind.PACK || variant.kind() == Kind.CORPSE_FLANK);
        if (formation && BeastRoutes.companion(beast, target, slots) && !plainNext.contains(move.id())) {
            beast.getNavigation().stop();
            return false;
        }
        if (!boss && (distance <= TacticalRules.get().close() * 2 || formation)) {
            boolean claimed = slots.claim(target, 0, false, false, move.totalTicks());
            if (!claimed && formation) return false;
        }
        if (variant != null && variant.kind().timing() == Timing.BEFORE) plainNext.remove(move.id());
        return true;
    }

    boolean approach(LivingEntity target) {
        if (!eligible() || !beast.getSensing().hasLineOfSight(target)) return false;
        for (var move : beast.definition().moves()) {
            var v = move.maneuver();
            if (v != null && v.kind().timing() == Timing.APPROACH && prepare(move, target, -1)) return true;
        }
        return false;
    }

    boolean before(int index, LivingEntity target) {
        var move = beast.definition().move(index);
        if (plainNext.contains(move.id())) return false;
        return move.maneuver() != null && move.maneuver().kind().timing() == Timing.BEFORE
                && prepare(move, target, index);
    }

    void recovery(BeastMoveDefinition move, LivingEntity target) {
        var v = move.maneuver();
        if (v == null || v.kind().timing() != Timing.RECOVERY || plainNext.remove(move.id()) || target == null) return;
        if (prepare(move, target, -1)) tick(target);
    }

    boolean mayChase(LivingEntity target) {
        if (!enabled || beast.isSiegeMove() || DungeonRuntime.scriptedBoss(beast)) return true;
        if (!beast.getSensing().hasLineOfSight(target)) {
            Vec3 last = trail.lastSeen();
            if (last != null && Footwork.inBounds(beast, last))
                beast.getNavigation().moveTo(last.x, last.y, last.z, beast.definition().chase().speedModifier());
            else beast.getNavigation().stop();
            return false;
        }
        if (boss) return true;
        for (var move : beast.definition().moves()) {
            if (move.maneuver() != null && move.maneuver().kind() == Kind.PACK
                    && move.useRange().contains(beast.position().subtract(target.position()).horizontalDistance())
                    && BeastRoutes.companion(beast, target, slots)) {
                beast.getNavigation().stop();
                return false;
            }
        }
        if (beast.distanceToSqr(target) > Math.pow(beast.getBbWidth() + TacticalRules.get().close() * 2, 2))
            return true;
        if (slots.claim(target, 0, false, false, 0)) return true;
        Vec3 wait = beast.onGround() ? slots.waitingPoint(target,
                beast.getBbWidth() / 2 + TacticalRules.get().waitDistance()) : null;
        if (wait == null || !beast.tacticalPoint(wait) || !beast.getNavigation().moveTo(wait.x, wait.y, wait.z,
                beast.definition().chase().speedModifier() * TacticalRules.get().waitSpeed()))
            beast.getNavigation().stop();
        return false;
    }

    private boolean eligible() {
        return enabled && !busy() && !beast.isSiegeMove() && !beast.isNoAi()
                && beast.level().getGameTime() >= retry && !DungeonRuntime.scriptedBoss(beast)
                && Footwork.movable(beast);
    }

    boolean ready(BeastManeuver v) {
        long now = beast.level().getGameTime();
        return eligible() && (air(v.kind()) ? riseAfterLanding == 0 && now >= nextRise : now >= nextStep);
    }

    private static boolean air(Kind kind) {
        return kind == Kind.STAR_RISE || kind == Kind.MIST_RISE || kind == Kind.UPPERCUT;
    }

    private boolean prepare(BeastMoveDefinition move, LivingEntity target, int index) {
        var v = move.maneuver();
        if (!ready(v) || target != beast.getTarget() || !target.isAlive() || !beast.canAttack(target)
                || !CombatActors.mayHarm(beast, target)) return false;
        if (!BeastRoutes.trigger(beast, move, target, trail, slots, hit)) return false;
        var rules = TacticalRules.get();
        int rank = TacticalRules.rank(beast);
        int preferred = BeastRoutes.preferred(v.kind(), trail, rank, slots.preferred());
        boolean attack = v.kind().timing() == Timing.BEFORE;
        boolean charge = attack && BeastRoutes.rush(v.kind());
        int[] candidates = v.kind() == Kind.VULTURE_ARC ? new int[]{preferred, -preferred, 0}
                : new int[]{preferred, -preferred};
        for (int chosen : candidates) {
            var path = chosen == 0 ? BeastRoutes.climbOut(beast, v) : BeastRoutes.plan(beast, move, target, chosen);
            if (path == null || !path.valid() || !beast.tacticalDestination(path.end())) continue;
            boolean activeSlot = attack || v.kind().timing() == Timing.APPROACH;
            if (activeSlot && !slots.claim(target, chosen, charge, boss, path.size() + (attack ? move.totalTicks() : 1)))
                continue;
            route = path;
            variant = v;
            queued = index;
            side = chosen;
            climbingOut = chosen == 0;
            rush = charge;
            sequence++;
            startYaw = beast.getYRot();
            groundEnd = BeastRoutes.groundEnd(v.kind());
            if (attack || v.kind().timing() == Timing.RECOVERY) {
                if (!boss || v.kind() == Kind.TIGER_BOUND) plainNext.add(move.id());
            }
            if (!boss) nextStep = beast.level().getGameTime() + beast.maneuverInterval(v, rules.beastTicks().get(rank));
            else if (v.gap() > 0) nextStep = beast.level().getGameTime() + v.gap();
            Footwork.halt(beast);
            beast.setDeltaMovement(Vec3.ZERO);
            beast.showMotion(climbingOut ? MotionCue.RISE : BeastRoutes.cue(v),
                    v.prepareTicks() > 0 && !climbingOut ? v.prepareTicks() : path.size(), side);
            beast.onManeuver(v, target, chosen);
            return true;
        }
        retry = beast.level().getGameTime() + rules.retryTicks();
        return false;
    }

    void tick(LivingEntity target) {
        if (!busy()) return;
        boolean recovery = variant.kind().timing() == Timing.RECOVERY;
        if (!Footwork.movable(beast) || !recovery && (target == null || !target.getUUID().equals(targetId)
                || !target.isAlive() || !beast.canAttack(target) || !CombatActors.mayHarm(beast, target))) {
            abort();
            return;
        }
        if (route.done()) {
            int pending = queued;
            boolean wasRush = rush;
            clearPath();
            if (pending >= 0) {
                if (beast.startPrepared(pending, target)) {
                    changedMove = true;
                    rush = wasRush;
                    var move = beast.definition().move(pending);
                    if (move.maneuver().kind() == Kind.FROST_BOUND) {
                        beast.showMotion(MotionCue.CROUCH, move.turnLockTick() * 2, side);
                    }
                } else {
                    if (beast instanceof HumanBossEntity human)
                        usedHumanStep(beast.definition().move(pending).maneuver(), human);
                    beast.abandonPreparation(pending);
                    slots.release();
                }
            } else slots.release();
            return;
        }
        int current = sequence;
        int tick = route.cursor();
        if (variant.kind() == Kind.FOX_FEINT && route.size() == variant.ticks() && tick == variant.ticks() / 2) {
            if (!beast.hasLineOfSight(target)) {
                abort();
                return;
            }
            Vec3 heading = Footwork.direction(beast.position(), target.position());
            Vec3 headingIn = heading.subtract(Footwork.left(heading).scale(side)).normalize();
            Vec3 end = beast.position().add(headingIn.scale(variant.distance()));
            route = new CombatRoute(beast).line(end, variant.ticks() - tick, Footwork.Medium.GROUND);
            if (!route.valid()) {
                abort();
                return;
            }
        }
        if (tick == variant.prepareTicks() && (variant.kind() == Kind.STAR_RISE || variant.kind() == Kind.MIST_RISE))
            beast.showMotion(MotionCue.RISE, variant.ticks(), side);
        if (tick == variant.prepareTicks() && variant.kind() == Kind.APE_STEP)
            beast.showMotion(MotionCue.STEP, variant.ticks(), side);
        if (variant.kind() == Kind.APE_STEP && tick == variant.prepareTicks() + variant.ticks())
            beast.showMotion(MotionCue.BRACE, variant.finishTicks(), side);
        if (!beast.tacticalPoint(route.next()) || !route.advance()) {
            if (current == sequence) {
                if (variant.kind() == Kind.VULTURE_ARC && !climbingOut) {
                    var escape = BeastRoutes.climbOut(beast, variant);
                    if (escape != null && escape.valid()) {
                        route = escape;
                        climbingOut = true;
                        beast.showMotion(MotionCue.RISE, route.size(), side);
                        beast.takeMovement();
                        return;
                    }
                }
                abort();
            }
            return;
        }
        if (current != sequence) return;
        moved = true;
        if (groundEnd && route.done() && Footwork.fits(beast, beast.position(), Footwork.Medium.SHORE)) {
            beast.setOnGround(true);
            beast.fallDistance = 0;
        }
        if (variant.kind() == Kind.ARMOR_TURN) {
            float yaw = Footwork.yaw(target.position().subtract(beast.position()));
            beast.faceYaw(Mth.approachDegrees(startYaw, yaw, (float) (variant.angle() * (tick + 1) / variant.ticks())));
        } else if (steeringFlight() && !climbingOut) {
            if (!route.done() && route.next().subtract(beast.position()).horizontalDistanceSqr() > 1e-6)
                Footwork.face(beast, route.next());
            if (tick == variant.prepareTicks() && variant.kind() == Kind.VULTURE_ARC)
                beast.showMotion(MotionCue.BANK, variant.ticks(), side);
            if (tick == variant.prepareTicks() + variant.ticks() && variant.finishTicks() > 0)
                beast.showMotion(MotionCue.RISE, variant.finishTicks(), side);
        } else if (target != null && !recovery && beast.getSensing().hasLineOfSight(target)) {
            Footwork.face(beast, target.position());
        }
    }

    void started() {
        hit = false;
        changedMove = false;
        rush = false;
    }

    void locked() { if (rush) slots.lockRush(); }

    void finished(BeastMoveDefinition move) {
        if (changedMove && beast instanceof HumanBossEntity human) usedHumanStep(move.maneuver(), human);
        changedMove = false;
        if (!busy()) slots.release();
        rush = false;
    }

    void usedHumanStep(BeastManeuver v, HumanBossEntity boss) {
        long now = boss.level().getGameTime();
        var timing = HumanBossRules.get().mobility();
        if (air(v.kind())) {
            if (boss.onGround() || boss.isInWater()) nextRise = now + timing.airGap();
            else riseAfterLanding = timing.airGap();
        } else nextStep = now + timing.groundGap();
    }

    private void clearPath() {
        sequence++;
        route = null;
        queued = -1;
        variant = null;
        climbingOut = false;
        beast.showMotion(MotionCue.NONE, 0, 0);
    }

    void abort() {
        if (queued >= 0) {
            if (beast instanceof HumanBossEntity human) usedHumanStep(variant, human);
            beast.abandonPreparation(queued);
        }
        if (busy()) clearPath();
        slots.release();
        rush = false;
    }

    void save(CompoundTag tag) {
        if (!enabled) return;
        long now = beast.level().getGameTime();
        long ground = Math.max(0, nextStep - now), rise = Math.max(0, nextRise - now);
        int landing = riseAfterLanding;
        if (beast instanceof HumanBossEntity && (queued >= 0 || changedMove)) {
            var active = variant != null ? variant : beast.shownMove().map(BeastMoveDefinition::maneuver).orElse(null);
            if (active != null) {
                var rules = HumanBossRules.get().mobility();
                if (air(active.kind())) landing = rules.airGap();
                else ground = Math.max(ground, rules.groundGap());
            }
        }
        tag.putLong("NextManeuver", ground);
        tag.putLong("NextRise", rise);
        tag.putInt("RiseAfterLanding", landing);
        var original = new CompoundTag();
        for (var id : plainNext) original.putBoolean(id.toString(), true);
        tag.put("PlainNext", original);
    }

    void load(CompoundTag tag) {
        if (!enabled) return;
        long now = beast.level().getGameTime();
        nextStep = now + Math.max(0, tag.getLong("NextManeuver"));
        nextRise = now + Math.max(0, tag.getLong("NextRise"));
        riseAfterLanding = Math.max(0, tag.getInt("RiseAfterLanding"));
        plainNext.clear();
        var original = tag.getCompound("PlainNext");
        for (var move : beast.definition().moves()) {
            if (original.getBoolean(move.id().toString())) plainNext.add(move.id());
        }
    }
}
