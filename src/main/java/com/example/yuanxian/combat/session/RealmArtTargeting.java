package com.example.yuanxian.combat.session;

import com.example.yuanxian.combat.art.RealmArtTimeline;
import com.example.yuanxian.combat.art.RealmArtTimeline.Strike;
import com.example.yuanxian.combat.runtime.CombatAim;
import com.example.yuanxian.combat.runtime.CombatCaster;
import com.example.yuanxian.combat.runtime.CombatTargetLock;
import com.example.yuanxian.combat.runtime.CombatTargetingRules;
import com.example.yuanxian.combat.runtime.CombatTargets;
import com.example.yuanxian.cultivation.growth.TechniqueCombatGrowth;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import static com.example.yuanxian.combat.runtime.CombatTargetingRules.Mode.*;

/** Resolves authored stage rules against server snapshots. A later player lock never changes this cast. */
final class RealmArtTargeting {
    record Frame(Vec3 offset, double yaw, double pitch, Entity enemy, Vec3 point) {
        RealmArtGeometry.Plane apply(RealmArtGeometry.Plane plane) {
            return new RealmArtGeometry.Plane(plane.origin().add(offset), yaw, pitch);
        }
    }
    private record SplitGroup(int phase, int batch) {}

    private final LivingEntity caster;
    private final RealmArtTimeline art;
    private final Vec3 eye, look;
    private final Vec3 manualGround;
    private final double range;
    private final CombatTargetingRules.Tuning tuning;
    private final Entity primary;
    private final double baseYaw;
    private Entity lastHit;
    private final Map<SplitGroup, List<Entity>> splitGroups = new HashMap<>();
    private final Map<Strike, Frame> strikes = new HashMap<>();
    private final Map<Integer, Frame> phases = new HashMap<>();

    RealmArtTargeting(LivingEntity caster, RealmArtTimeline art, TechniqueCombatGrowth growth) {
        this.caster = caster;
        this.art = art;
        eye = caster.getEyePosition();
        look = caster.getLookAngle();
        baseYaw = caster.getYRot();
        range = Math.min(112, growth.reach(art.range()));
        tuning = CombatTargetingRules.tuning(art.realm() + growth.steps());
        boolean selects = false;
        for (int i = 0; i < art.phases().size(); i++) selects |= rule(i).findsEnemy();
        Entity manual = selects ? CombatTargetLock.selected(caster) : null;
        primary = CombatTargetLock.visible(caster, manual, range) ? manual : selects && !CombatTargetLock.hasSelection(caster)
                ? candidates().stream().findFirst().orElse(null) : null;
        var hit = selects ? GoldenCoreGeometry.clip(caster, eye, eye.add(look.scale(range))) : null;
        manualGround = hit != null && hit.getType() == HitResult.Type.BLOCK && hit.getDirection() == Direction.UP
                ? hit.getLocation() : null;
    }

    CombatTargetingRules.Phase rule(int phase) { return CombatTargetingRules.phase(art.id(), phase); }
    Frame get(Strike strike) { return strikes.get(strike); }
    Frame phase(int phase) { return phases.get(phase); }
    void contact(Entity target) { if (lastHit == null) lastHit = CombatTargets.owner(target); }
    CombatTargetingRules.Tuning tuning() { return tuning; }
    double range() { return range; }

    boolean due(Strike strike, int age) {
        if (strikes.containsKey(strike)) return false;
        int contact = strike.tick() < 0 ? art.phases().get(strike.phase()).startTick() : strike.tick();
        int lead = art.realm() >= 2 ? CombatTargetingRules.telegraphTicks() : 2;
        if (art.id().getPath().equals("jiuyao_zhuitian") && strike.phase() == 1) {
            int first = strike.wave() / 3 * 3;
            contact = art.strikes().stream().filter(row -> row.phase() == 1 && row.wave() == first)
                    .mapToInt(Strike::tick).findFirst().orElse(contact);
        }
        return age >= Math.max(0, contact - lead);
    }

    Frame prepare(Strike strike, int phaseIndex, RealmArtGeometry.Plane base) {
        var rule = rule(phaseIndex);
        var phase = art.phases().get(phaseIndex);
        Frame earlier = preceding(phaseIndex);
        Entity enemy = rule.has(REAIM) && lastHit != null ? lastHit : primary;
        if (rule.has(SPLIT)) {
            List<Entity> distinct = splitCandidates(strike, phaseIndex, base);
            int wave = strike == null ? 0 : splitIndex(strike);
            enemy = wave < distinct.size() ? distinct.get(wave) : null;
        }
        if (!CombatTargetLock.visible(caster, enemy, range)) enemy = null;
        Vec3 at = enemy == null ? null : CombatTargetLock.point(enemy);
        if (rule.has(ALLY)) {
            at = CombatCaster.level(caster).getEntitiesOfClass(LivingEntity.class, caster.getBoundingBox().inflate(range),
                    e -> e != caster && e.isAlive() && com.example.yuanxian.combat.runtime.CombatActors.allied(caster, e)
                            && CombatTargetLock.clear(caster, caster.getEyePosition(), CombatTargetLock.point(e))).stream()
                    .filter(e -> CombatTargetLock.point(e).subtract(eye).normalize().dot(look) > .55)
                    .min(java.util.Comparator.<LivingEntity>comparingDouble(e -> e.getHealth() / e.getMaxHealth())
                            .thenComparingDouble(caster::distanceToSqr)).map(Entity::position).orElse(null);
        }
        if (rule.has(PLACE) && rule.geometry() == CombatTargetingRules.Geometry.GROUND && manualGround != null) at = manualGround;
        if ((rule.geometry() == CombatTargetingRules.Geometry.GROUND || rule.has(ALLY)) && at != null) {
            at = ground(at);
        }
        Vec3 offset = Vec3.ZERO;
        double yaw = base.yaw(), pitch = 0;
        if (rule.has(INHERIT) || rule.geometry() == CombatTargetingRules.Geometry.INHERIT
                || rule.geometry() == CombatTargetingRules.Geometry.ENDPOINT) {
            if (earlier != null) {
                offset = earlier.offset();
                yaw = earlier.yaw();
                pitch = rule.geometry() == CombatTargetingRules.Geometry.GROUND ? 0 : earlier.pitch();
            }
        }
        boolean placed = rule.has(PLACE) || rule.has(ALLY)
                || rule.has(TRACK) && (phase.area().form() == RealmArtTimeline.Form.DISC
                                       || phase.area().form() == RealmArtTimeline.Form.RING);
        if (placed && at != null) {
            Vec3 center = base.world(phase.area().center());
            Vec3 delta = at.subtract(center);
            boolean useHeight = rule.geometry() == CombatTargetingRules.Geometry.SPACE;
            offset = useHeight || rule.geometry() == CombatTargetingRules.Geometry.GROUND || rule.has(ALLY)
                    ? delta : new Vec3(delta.x, 0, delta.z);
        }
        boolean tether = rule.has(LOCK) && switch (art.id().getPath()) {
            case "jiejia_jinsuo", "yuanshen_zhaiyue", "yunbeng_erzhi" -> true;
            default -> false;
        };
        if (rule.tilted() || rule.has(AIM) || rule.has(REAIM) || rule.has(TRACK) && !placed || rule.has(GUIDE) || tether) {
            Vec3 origin = base.origin().add(0, 1.05, 0);
            Vec3 direction = at == null ? look : at.subtract(origin).normalize();
            yaw = CombatAim.yaw(direction, (float) baseYaw);
            if (rule.tilted() || rule.has(GUIDE) || tether) {
                float limit = rule.geometry() == CombatTargetingRules.Geometry.MELEE ? 45 : 80;
                pitch = Math.clamp(CombatAim.pitch(direction), -limit, limit);
                offset = offset.add(0, 1.05 * (1 - Math.cos(Math.toRadians(pitch))), 0)
                        .subtract(Vec3.directionFromRotation(0, (float) yaw).scale(1.05 * Math.sin(Math.toRadians(pitch))));
            }
        }
        if (rule.has(SPLIT) && at != null && !rule.has(GUIDE)) {
            ArenaShift shift = divide(phase, base, at, yaw, offset);
            offset = shift.offset();
            yaw = shift.yaw();
        }
        var entry = new Frame(offset, yaw, pitch, enemy, at);
        if (strike != null) strikes.put(strike, entry);
        phases.put(phaseIndex, entry);
        return entry;
    }

    List<Entity> splitCandidates(Strike strike, int phase, RealmArtGeometry.Plane base) {
        boolean stars = art.id().getPath().equals("jiuyao_zhuitian") && phase == 1;
        int batch = stars && strike != null ? strike.wave() / 3 : 0;
        return splitGroups.computeIfAbsent(new SplitGroup(phase, batch),
                ignored -> orderedSplitCandidates(stars, base));
    }

    private List<Entity> orderedSplitCandidates(boolean stars, RealmArtGeometry.Plane base) {
        var arena = phases.get(0);
        var arenaPlane = arena == null ? base : arena.apply(base);
        var bounds = art.phases().getFirst().area();
        boolean groundEnemies = art.id().getPath().equals("dingjun_sanzhuang");
        var result = new java.util.ArrayList<>(candidates());
        result.remove(primary);
        if (CombatTargetLock.visible(caster, primary, range)) result.addFirst(primary);
        return result.stream()
                .filter(enemy -> !groundEnemies || GoldenCoreGeometry.isGrounded(enemy))
                .filter(enemy -> !stars || bounds.contains(arenaPlane.local(CombatTargetLock.point(enemy)), 0))
                .toList();
    }

    private int splitIndex(Strike strike) {
        if (art.id().getPath().equals("jiuyao_zhuitian")) return strike.wave() % 3;
        int index = 0;
        for (var other : art.strikes()) {
            if (other.equals(strike)) return index;
            if (other.phase() == strike.phase()) index++;
        }
        return 0;
    }

    private record ArenaShift(Vec3 offset, double yaw) {}

    private ArenaShift divide(RealmArtTimeline.Phase phase, RealmArtGeometry.Plane base,
            Vec3 target, double yaw, Vec3 offset) {
        Frame field = phases.get(0);
        Vec3 center = (field == null ? base : field.apply(base)).world(phase.area().center());
        Vec3 difference = target.subtract(center).multiply(1, 0, 1);
        double displacement = Math.min(4, phase.area().radius() * .25);
        if (phase.area().form() == RealmArtTimeline.Form.LINE || phase.area().form() == RealmArtTimeline.Form.FAN) {
            double candidate = CombatAim.yaw(target.subtract(base.origin()), (float) yaw);
            double turn = net.minecraft.util.Mth.wrapDegrees(candidate - yaw);
            return new ArenaShift(offset, yaw + Math.clamp(turn, -18, 18));
        }
        if (difference.length() <= phase.area().radius() * 1.4)
            offset = offset.add(difference.normalize().scale(Math.min(displacement, difference.length())));
        return new ArenaShift(offset, yaw);
    }

    Frame preceding(int ordinal) {
        for (int i = ordinal - 1; i >= 0; i--) {
            var frame = phases.get(i);
            if (frame != null) return frame;
        }
        return null;
    }

    private List<Entity> candidates() {
        return CombatTargetLock.candidates(caster, eye, look, range, tuning.halfAngle());
    }

    private Vec3 ground(Vec3 at) {
        var level = CombatCaster.level(caster);
        var hit = GoldenCoreGeometry.clip(caster, at.add(0, .35, 0), at.add(0, -Math.min(32, range), 0));
        if (hit == null || hit.getType() != HitResult.Type.BLOCK || hit.getDirection() != Direction.UP
                || !level.hasChunkAt(hit.getBlockPos())) return null;
        return hit.getLocation();
    }
}
