package com.example.yuanxian.combat.session;

import com.example.yuanxian.combat.art.RealmArtTimeline;
import com.example.yuanxian.combat.art.RealmArtTimeline.Strike;
import com.example.yuanxian.combat.runtime.CombatAim;
import com.example.yuanxian.combat.runtime.AirMovement;
import com.example.yuanxian.combat.runtime.AirMovementRules;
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
    private final TechniqueCombatGrowth growth;
    private final boolean missedLock;
    private final SwordSpell sword;
    private final List<Entity> initialCandidates;
    final AirArtAim air;
    private final Map<Integer, Integer> assigned = new HashMap<>();
    private final double baseYaw;
    private Entity lastHit;
    private final Map<SplitGroup, List<Entity>> splitGroups = new HashMap<>();
    private final Map<Strike, Frame> strikes = new HashMap<>();
    private final Map<Integer, Frame> phases = new HashMap<>();

    RealmArtTargeting(LivingEntity caster, RealmArtTimeline art, TechniqueCombatGrowth growth, SwordSpell sword) {
        this.caster = caster;
        this.art = art;
        this.growth = growth;
        this.sword = sword;
        eye = sword == null ? caster.getEyePosition() : sword.focus();
        look = sword == null ? caster.getLookAngle() : sword.direction();
        baseYaw = sword == null ? caster.getYRot() : sword.yaw();
        range = Math.min(112, growth.reach(art.range()));
        tuning = CombatTargetingRules.tuning(art.realm() + growth.steps());
        if (sword != null) {
            // 剑灵的目标独立于玩家当前的锁定，施法期间不可借用主人的空中身法。
            primary = sword.target();
            missedLock = false;
            air = null;
            manualGround = null;
            initialCandidates = List.of(primary);
            return;
        }
        boolean above = AirMovement.airborne(caster) && !art.id().getPath().equals("wanmu_tongxian")
                && !art.id().getPath().equals("hetu_cangfeng");
        boolean selects = above, split = false;
        for (int i = 0; i < art.phases().size(); i++) {
            selects |= rule(i).findsEnemy();
            split |= rule(i).has(SPLIT);
        }
        Entity manual = selects ? CombatTargetLock.selected(caster) : null;
        var hit = selects ? GoldenCoreGeometry.clip(caster, eye, eye.add(look.scale(range))) : null;
        manualGround = hit != null && hit.getType() == HitResult.Type.BLOCK && hit.getDirection() == Direction.UP
                ? hit.getLocation() : null;
        air = above ? new AirArtAim((net.minecraft.server.level.ServerPlayer) caster, art, growth, look,
                hit != null && hit.getType() == HitResult.Type.BLOCK ? hit.getLocation() : null, manualGround, range) : null;
        missedLock = CombatTargetLock.hasSelection(caster) && !CombatTargetLock.visible(caster, manual, range);
        initialCandidates = selects && (manual == null || above && split) ? candidates() : List.of();
        primary = CombatTargetLock.visible(caster, manual, range) ? manual : initialCandidates.stream().findFirst().orElse(null);
    }

    CombatTargetingRules.Phase rule(int phase) { return CombatTargetingRules.phase(art.id(), phase); }
    Frame get(Strike strike) { return strikes.get(strike); }
    Frame phase(int phase) { return phases.get(phase); }
    void contact(Entity target) { if (lastHit == null) lastHit = CombatTargets.owner(target); }
    CombatTargetingRules.Tuning tuning() { return tuning; }
    double range() { return range; }
    private boolean visible(Entity enemy) {
        return sword == null ? CombatTargetLock.visible(caster, enemy, range) : sword.visible(enemy, range);
    }

    Entity visiblePrimary() { return visible(primary) ? primary : null; }

    boolean due(Strike strike, int age) {
        if (strikes.containsKey(strike)) return false;
        int contact = strike.tick() < 0 ? art.phases().get(strike.phase()).startTick() : strike.tick();
        int lead = art.realm() >= 2 ? CombatTargetingRules.telegraphTicks() : 2;
        if (air == null && art.id().getPath().equals("jiuyao_zhuitian") && strike.phase() == 1) {
            int first = strike.wave() / 3 * 3;
            contact = art.strikes().stream().filter(row -> row.phase() == 1 && row.wave() == first)
                    .mapToInt(Strike::tick).findFirst().orElse(contact);
        }
        return age >= Math.max(0, contact - lead);
    }

    Frame prepare(Strike strike, int phaseIndex, RealmArtGeometry.Plane base) {
        var entry = locate(strike, phaseIndex, base);
        if (strike != null) strikes.put(strike, entry);
        if (air == null || !art.splitFx(phaseIndex)) phases.put(phaseIndex, entry);
        else if (phaseIndex == 0) phases.putIfAbsent(phaseIndex, entry);
        return entry;
    }

    Frame locate(Strike strike, int phaseIndex, RealmArtGeometry.Plane base) {
        var rule = rule(phaseIndex);
        var phase = art.phases().get(phaseIndex);
        Frame earlier = preceding(phaseIndex);
        Entity enemy = air == null && rule.has(REAIM) && lastHit != null ? lastHit : primary;
        if (rule.has(SPLIT)) {
            List<Entity> distinct = splitCandidates(strike, phaseIndex, base);
            int wave = strike == null ? 0 : splitIndex(strike);
            enemy = wave < distinct.size() ? distinct.get(wave) : null;
        }
        if (!visible(enemy)) enemy = null;
        Vec3 at = enemy == null ? null : CombatTargetLock.point(enemy);
        if (rule.has(ALLY) && (air == null || enemy == null)) {
            at = CombatCaster.level(caster).getEntitiesOfClass(LivingEntity.class, caster.getBoundingBox().inflate(range),
                    e -> e != caster && e.isAlive() && com.example.yuanxian.combat.runtime.CombatActors.allied(caster, e)
                            && CombatTargetLock.clear(caster, caster.getEyePosition(), CombatTargetLock.point(e))).stream()
                    .filter(e -> CombatTargetLock.point(e).subtract(eye).normalize().dot(look) > (air == null ? .55
                            : Math.cos(Math.toRadians(AirMovementRules.get().aim().halfAngle()))))
                    .min(java.util.Comparator.<LivingEntity>comparingDouble(e -> e.getHealth() / e.getMaxHealth())
                            .thenComparingDouble(caster::distanceToSqr)).map(Entity::position).orElse(null);
        }
        if (air != null) {
            if (art.splitFx(phaseIndex) && enemy == null) {
                var field = earlier == null ? phases.get(phaseIndex) : earlier;
                if (field != null) return field;
            }
            return air.prepare(strike, phaseIndex, base, enemy, at, earlier);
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
            Vec3 center = base.world(art.id().getPath().equals("dimai_helong")
                    ? AirArtAim.focus("dimai_helong", strike, phase.area(), growth) : phase.area().center());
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
        return new Frame(offset, yaw, pitch, enemy, at);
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
        var result = new java.util.ArrayList<>(air == null ? candidates() : initialCandidates);
        result.removeIf(enemy -> !visible(enemy));
        result.remove(primary);
        if (visible(primary)) result.addFirst(primary);
        var available = result.stream()
                .filter(enemy -> !groundEnemies || GoldenCoreGeometry.isGrounded(enemy))
                .filter(enemy -> !stars || bounds.contains(arenaPlane.local(CombatTargetLock.point(enemy)), 0))
                .filter(enemy -> !stars || air == null || assigned.getOrDefault(enemy.getId(), 0) < art.perEnemy())
                .toList();
        if (!stars || air == null) return available;
        var group = available.stream().limit(3).toList();
        for (var enemy : group) assigned.merge(enemy.getId(), 1, Integer::sum);
        return group;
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
        if (missedLock) return List.of();
        if (sword != null) return List.of(primary);
        return CombatTargetLock.candidates(caster, eye, look, range,
                air == null ? tuning.halfAngle() : AirMovementRules.get().aim().halfAngle());
    }

    private Vec3 ground(Vec3 at) {
        var level = CombatCaster.level(caster);
        var hit = GoldenCoreGeometry.clip(caster, at.add(0, .35, 0), at.add(0, -Math.min(32, range), 0));
        if (hit == null || hit.getType() != HitResult.Type.BLOCK || hit.getDirection() != Direction.UP
                || !level.hasChunkAt(hit.getBlockPos())) return null;
        return hit.getLocation();
    }
}
