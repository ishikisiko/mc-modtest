package com.example.yuanxian.entity.npc;

import com.example.yuanxian.combat.art.ArtDefinition;
import com.example.yuanxian.combat.definition.BasicCombat;
import com.example.yuanxian.combat.runtime.CombatActors;
import com.example.yuanxian.combat.runtime.CombatAim;
import com.example.yuanxian.combat.runtime.CombatDodgeService;
import com.example.yuanxian.combat.runtime.CombatReactionService;
import com.example.yuanxian.combat.runtime.CombatTargetLock;
import com.example.yuanxian.combat.session.CombatArtActions;
import com.example.yuanxian.combat.session.CombatSessionManager;
import com.example.yuanxian.combat.session.NpcBasicPlan;
import com.example.yuanxian.entity.tactics.ApproachSlots;
import com.example.yuanxian.entity.tactics.CombatRoute;
import com.example.yuanxian.entity.tactics.Footwork;
import com.example.yuanxian.entity.tactics.Footwork.Medium;
import com.example.yuanxian.entity.tactics.MotionCue;
import com.example.yuanxian.entity.tactics.TacticalRules;
import com.example.yuanxian.entity.tactics.TargetTrail;
import com.example.yuanxian.stats.runtime.StatsRuntime;
import java.util.UUID;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** A single prepaid flight. Only its landing debt survives unprojection, never the route or attack. */
final class NpcIntercept {
    private enum Stage { IDLE, PREPARE, ASCEND, AIM, CAST, DESCEND, LAND }
    private static final ResourceLocation AIR = ResourceLocation.parse("yuanxian:tactics/air");
    private static final ResourceLocation TRAVEL = ResourceLocation.parse("yuanxian:tactics/travel");
    private static final String DEBT = "yuanxian:pending_landing";
    private final NpcEntity npc;
    private final ApproachSlots slots;
    private Stage stage = Stage.IDLE;
    private TacticalRules.Flight flight;
    private CombatRoute route;
    private UUID targetId;
    private Vec3 lockedDirection;
    private double lineLength;
    private int remaining;
    private int warning;
    private Item held;
    private ArtDefinition spell;
    private NpcBasicPlan opener;
    private long retryAt;
    private boolean moved;

    NpcIntercept(NpcEntity npc, ApproachSlots slots) {
        this.npc = npc;
        this.slots = slots;
    }

    boolean active() { return stage != Stage.IDLE || debt() > 0; }
    boolean airborne() { return debt() > 0; }
    boolean moved() { return moved; }
    boolean fixedAim() { return stage == Stage.AIM || stage == Stage.CAST; }
    int debt() { return npc.getPersistentData().getInt(DEBT); }
    void restoreLanding(int value) {
        if (value > 0) npc.getPersistentData().putInt(DEBT, value);
        else npc.getPersistentData().remove(DEBT);
    }

    boolean travelReady() { return !active() && NpcSkillRuntime.cooldown(npc, TRAVEL) == 0; }

    void afterTravel() {
        long until = npc.level().getGameTime() + TacticalRules.get().travelGap();
        NpcSkillRuntime.cooldown(npc, AIR, Math.max(until,
                npc.level().getGameTime() + NpcSkillRuntime.cooldown(npc, AIR)));
    }

    private TacticalRules.Flight limits() {
        return StatsRuntime.assignedRealm(npc)
                .map(key -> TacticalRules.get().air().get(ResourceLocation.parse(key.realmId()).getPath()))
                .orElse(null);
    }

    double threshold() {
        var rule = limits();
        return rule == null ? Double.POSITIVE_INFINITY : rule.minHeight();
    }

    boolean prepare(LivingEntity target, TargetTrail trail) {
        var rules = TacticalRules.get();
        long now = npc.level().getGameTime();
        if (active() || now < retryAt || trail.age(now) > rules.airMemory() || !npc.onGround()
                || Footwork.siege(npc) || !Footwork.movable(npc) || CombatSessionManager.busy(npc)
                || CombatDodgeService.isDodging(npc) || NpcSkillRuntime.cooldown(npc, AIR) > 0) return false;
        flight = limits();
        if (flight == null || !flight.accepts(trail.lastSeen().y - npc.getY())
                || flight.leap() && trail.elevatedTicks() < rules.hoverAimTicks()) return false;
        retryAt = now + rules.retryTicks();
        spell = flight.leap() ? null : NpcSkillRuntime.rangedSpell(npc, true, flight.cost());
        if (!canPay() || flight.leap() && npc.getMainHandItem().isEmpty() && NpcSkillRuntime.rangedSpell(npc, false, 0) == null)
            return false;
        Vec3 seen = trail.lastSeen();
        Vec3 forward = Footwork.direction(npc.position(), seen);
        if (forward.horizontalDistanceSqr() < .01) forward = Vec3.directionFromRotation(0, npc.getYRot());
        Vec3 side = Footwork.left(forward);
        for (int lane : new int[]{slots.preferred(), -slots.preferred(), 0}) {
            CombatRoute candidate = path(seen, forward, side, lane, target);
            if (candidate == null) continue;
            if (!slots.claim(target, lane, true, false, flight.prepare() + flight.travel() + rules.reservationTicks()))
                continue;
            route = candidate;
            targetId = target.getUUID();
            held = npc.getMainHandItem().getItem();
            remaining = flight.prepare();
            stage = Stage.PREPARE;
            npc.showMotion(MotionCue.BRACE, remaining);
            Footwork.halt(npc);
            Footwork.face(npc, seen);
            return true;
        }
        return false;
    }

    private boolean hasOpener() {
        return BasicCombat.style(npc.getMainHandItem(), BasicCombat.tier(npc))
                .filter(BasicCombat::projected).isPresent();
    }

    private boolean canPay() {
        return NpcCultivationRuntime.current(npc) >= flight.cost()
                && (flight.leap() || (spell == null ? hasOpener() : NpcSkillRuntime.readyArt(npc, spell, flight.cost())));
    }

    private CombatRoute path(Vec3 seen, Vec3 forward, Vec3 side, int lane, LivingEntity target) {
        Vec3 start = npc.position();
        double distance = seen.subtract(start).horizontalDistance();
        double standoff = flight.leap() ? 0 : TacticalRules.get().band("sword", TacticalRules.rank(npc)).getFirst();
        double across = flight.reach() * (flight.leap() ? .5 : .3) * lane;
        Vec3 shift = forward.scale(Math.max(0, distance - standoff)).add(side.scale(across));
        if (shift.length() > flight.reach()) shift = shift.normalize().scale(flight.reach());
        if (shift.lengthSqr() < .25 && flight.leap()) return null;
        Vec3 end = start.add(shift);
        if (flight.leap()) {
            end = Footwork.surface(npc, end, flight.climb(), TacticalRules.get().footingDepth());
            if (end == null) return null;
        } else {
            end = end.add(0, Math.min(flight.climb(), seen.y - start.y), 0);
        }
        if (!npc.tactics().withinPursuit(end)
                || !CombatTargetLock.clear(npc, end.add(0, npc.getEyeHeight(), 0), seen.add(0, target.getBbHeight() * .5, 0)))
            return null;
        if (!flight.leap() && !canAimFrom(end, seen, target)) return null;
        Vec3 finish = end;
        var path = new CombatRoute(npc).append(flight.travel(), Medium.AIR, i -> {
            double f = (double) i / flight.travel();
            double rise = finish.y - start.y;
            double height = flight.leap() ? f * rise + 4 * f * (1 - f) * (flight.climb() - Math.max(0, rise))
                    : rise * Math.min(1, f * 2);
            return start.lerp(finish, f).add(0, height - rise * f, 0);
        });
        if (!path.valid()) return null;
        if (flight.leap()) return path.lands(Medium.GROUND) ? path : null;
        return canLand(finish) ? path : null;
    }

    private boolean canLand(Vec3 finish) {
        if (flight.leap()) return Footwork.fits(npc, finish, Medium.GROUND);
        Vec3 floor = Footwork.surface(npc, finish, .05, flight.climb() + TacticalRules.get().footingDepth());
        return floor != null && Footwork.fits(npc, floor, Medium.GROUND)
                && Footwork.clear(npc, finish, floor, Medium.AIR);
    }

    private boolean canAimFrom(Vec3 end, Vec3 seen, LivingEntity target) {
        if (spell != null) return end.distanceToSqr(seen) <= Math.pow(NpcSkillRuntime.range(spell), 2);
        if (npc.hasLineOfSight(target)) return NpcBasicPlan.find(npc, target, end, true) != null;
        var tier = BasicCombat.tier(npc);
        var style = BasicCombat.style(npc.getMainHandItem(), tier).orElseThrow();
        return end.distanceToSqr(seen) <= Math.pow(BasicCombat.weapon(style).reach(style.move(0), 0, tier), 2);
    }

    void tick(TargetTrail trail) {
        moved = false;
        if (!active() || CombatReactionService.isFrozen(npc)) return;
        if (stage == Stage.LAND) {
            Footwork.halt(npc);
            if (--remaining <= 0) reset();
            return;
        }
        if (stage == Stage.IDLE || stage == Stage.DESCEND) {
            descend();
            return;
        }
        var target = npc.getTarget();
        long now = npc.level().getGameTime();
        boolean lost = target == null || !target.getUUID().equals(targetId) || !target.isAlive()
                || target.level() != npc.level() || !CombatActors.mayHarm(npc, target);
        if (lost && stage != Stage.CAST || !Footwork.movable(npc) || npc.getMainHandItem().getItem() != held
                || !npc.tactics().withinPursuit(npc.position()) || !flight.equals(limits())) {
            cancel();
            return;
        }
        Footwork.halt(npc);
        if (stage == Stage.PREPARE) {
            if (trail.age(now) > TacticalRules.get().airMemory() || !flight.accepts(trail.lastSeen().y - npc.getY())
                    || !npc.onGround() || CombatSessionManager.busy(npc)) {
                cancel();
                return;
            }
            if (remaining-- > 0) {
                if (remaining % 2 == 0) ((ServerLevel) npc.level()).sendParticles(ParticleTypes.CLOUD,
                        npc.getX(), npc.getY() + .1, npc.getZ(), 3, .25, .08, .25, .015);
                return;
            }
            if (!canPay() || !route.stillClear() || !canLand(route.end())
                    || !NpcCultivationRuntime.trySpend(npc, flight.cost())) {
                cancel();
                return;
            }
            restoreLanding(flight.gap());
            stage = Stage.ASCEND;
            npc.showMotion(flight.leap() ? MotionCue.BOUND : MotionCue.RISE, route.size());
            NpcCombatRuntime.checkpoint(npc);
        }
        if (stage == Stage.ASCEND) {
            if (!route.done()) {
                moved = true;
                if (!route.advance()) cancel();
                return;
            }
            if (flight.leap()) {
                if (Footwork.fits(npc, npc.position(), Medium.GROUND)) land();
                else cancel();
                return;
            }
            if (!lock(target)) {
                cancel();
                return;
            }
        }
        moved = true;
        npc.setDeltaMovement(Vec3.ZERO);
        npc.fallDistance = 0;
        if (stage == Stage.AIM) {
            if (!npc.hasLineOfSight(target) || !aimStillLegal()) {
                cancel();
                return;
            }
            if (remaining-- > 0) {
                warn();
                return;
            }
            if (!fire()) {
                cancel();
                return;
            }
            stage = Stage.CAST;
        }
        if (stage == Stage.CAST) {
            if (!CombatSessionManager.hasAction(npc)) {
                startDescent();
            } else if (warning-- > 0) {
                warn();
            }
        }
    }

    private boolean lock(LivingEntity target) {
        if (!npc.hasLineOfSight(target)) return false;
        int windup;
        if (spell == null) {
            opener = NpcBasicPlan.find(npc, target, npc.position(), true);
            if (opener == null) return false;
            lockedDirection = Vec3.directionFromRotation(opener.pitch(), opener.yaw());
            windup = opener.style().move(0).activeStartTick();
        } else {
            if (!NpcSkillRuntime.readyArt(npc, spell, 0) || npc.distanceToSqr(target) > Math.pow(NpcSkillRuntime.range(spell), 2))
                return false;
            lockedDirection = target.getBoundingBox().getCenter().subtract(npc.getEyePosition()).normalize();
            windup = spell.elemental().orElseThrow().windup();
        }
        lineLength = npc.getEyePosition().distanceTo(target.getBoundingBox().getCenter());
        remaining = Math.max(0, TacticalRules.get().airWarning() - windup);
        warning = windup;
        slots.lockRush();
        stage = Stage.AIM;
        Footwork.face(npc, npc.position().add(lockedDirection));
        npc.setXRot(CombatAim.pitch(lockedDirection));
        npc.showMotion(MotionCue.AIM, remaining + windup);
        return true;
    }

    private boolean aimStillLegal() {
        return spell == null ? hasOpener() : NpcSkillRuntime.readyArt(npc, spell, 0);
    }

    private void warn() {
        Vec3 eye = spell == null ? npc.position().add(0, 1.05, 0) : npc.getEyePosition();
        var color = spell == null ? new Vector3f(.65f, .8f, 1) : new Vector3f(spell.red(), spell.green(), spell.blue());
        var dust = new DustParticleOptions(color, .85f);
        for (int i = 1; i <= 12; i++) {
            Vec3 p = eye.add(lockedDirection.scale(lineLength * i / 12));
            if (!CombatTargetLock.clear(npc, eye, p)) break;
            ((ServerLevel) npc.level()).sendParticles(dust, p.x, p.y, p.z, 1, .01, .01, .01, 0);
        }
    }

    private boolean fire() {
        if (spell == null) return CombatSessionManager.attack(npc, opener, true);
        float yaw = CombatAim.yaw(lockedDirection, npc.getYRot());
        npc.setYRot(yaw);
        npc.setYHeadRot(yaw);
        npc.setYBodyRot(yaw);
        npc.setXRot(CombatAim.pitch(lockedDirection));
        if (!CombatSessionManager.handleArtIntent(npc, spell.id())) return false;
        npc.tactics().artStarted(spell.id().toString(), false);
        return true;
    }

    private void startDescent() {
        stage = Stage.DESCEND;
        route = null;
        slots.release();
        int duration = flight == null ? 0 : flight.descend();
        npc.showMotion(MotionCue.DESCEND, duration);
        if (duration == 0) return;
        Vec3 floor = Footwork.surface(npc, npc.position(), .05, flight.climb() + TacticalRules.get().footingDepth());
        if (floor != null && Footwork.fits(npc, floor, Medium.GROUND))
            route = new CombatRoute(npc).line(floor, duration, Medium.AIR);
    }

    private void descend() {
        Footwork.halt(npc);
        if (npc.onGround() || npc.isInWater()) {
            land();
            return;
        }
        if (route != null && route.valid() && !route.done() && route.advance()) {
            moved = true;
            if (route.done() && Footwork.fits(npc, npc.position(), Medium.GROUND)) {
                npc.setOnGround(true);
                land();
            }
            return;
        }
        route = null;
        // Gravity and vanilla collision find the first real support after an interruption or reload.
        npc.setDeltaMovement(0, Math.max(-.6, Math.min(-.1, npc.getDeltaMovement().y)), 0);
        npc.fallDistance = 0;
    }

    private void land() {
        long now = npc.level().getGameTime();
        NpcSkillRuntime.cooldown(npc, AIR, now + debt());
        NpcSkillRuntime.cooldown(npc, TRAVEL, now + TacticalRules.get().travelGap());
        restoreLanding(0);
        slots.release();
        remaining = flight == null ? TacticalRules.get().turnTicks() : flight.land();
        stage = Stage.LAND;
        npc.showMotion(MotionCue.BRACE, remaining);
        NpcCombatRuntime.checkpoint(npc);
    }

    private void reset() {
        if (stage != Stage.IDLE) npc.showMotion(MotionCue.NONE, 0);
        stage = Stage.IDLE;
        targetId = null;
        lockedDirection = null;
        route = null;
        opener = null;
        spell = null;
        flight = null;
        held = null;
    }

    void cancel() {
        slots.release();
        if (stage == Stage.LAND) return;
        if (airborne()) {
            if (stage != Stage.DESCEND) startDescent();
        } else reset();
    }
}
