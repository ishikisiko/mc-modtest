package com.example.yuanxian.entity.beast;

import com.example.yuanxian.combat.runtime.CombatDodgeService;
import com.example.yuanxian.combat.runtime.CombatImpact;
import com.example.yuanxian.entity.beast.HumanBossRules.Art;
import com.example.yuanxian.entity.beast.HumanBossRules.Kind;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** One server-side action. A miss costs just that contact; it never gates the next beat. */
final class HumanBossAttack {
    private final HumanBossEntity owner;
    private final BeastMoveDefinition move;
    private final Art art;
    private final HumanBossFootwork footwork;
    private final @Nullable UUID opponent;
    private final List<Set<UUID>> touched = new ArrayList<>();
    private final Set<UUID> hurt = new HashSet<>();
    private final List<Vec3> track = new ArrayList<>();
    private Vec3 lastAim;
    private Vec3 previousFeet;
    private boolean stepBlocked;
    private boolean tookPill;

    HumanBossAttack(HumanBossEntity owner, BeastMoveDefinition move, Art art) {
        this.owner = owner;
        this.move = move;
        this.art = art;
        footwork = new HumanBossFootwork(owner, move, art);
        var target = owner.getTarget();
        opponent = target == null ? null : target.getUUID();
        lastAim = target == null ? owner.position().add(owner.getLookAngle().scale(move.hit().far()))
                : target.getBoundingBox().getCenter();
        for (int i = 0; i < art.kind().stages; i++) touched.add(new HashSet<>());
    }

    @Nullable LivingEntity opponent() {
        if (opponent == null) return null;
        var entity = ((ServerLevel) owner.level()).getEntity(opponent);
        return entity instanceof LivingEntity living && living.isAlive() && owner.canAttack(living)
                && owner.hasLineOfSight(living) ? living : null;
    }

    private Vec3 aim() {
        var target = opponent();
        if (target != null) lastAim = target.getBoundingBox().getCenter();
        return lastAim;
    }

    void tick(int tick) {
        previousFeet = owner.position();
        if (art.kind() == Kind.STAR_SWORDS && tick < art.beats().getLast()) aim();
        if (tick == move.turnLockTick()) {
            aim();
            owner.mark(HumanBossMotion.lock(owner.position(), owner.lockedMoveYaw()));
        }
        for (var step : art.steps()) {
            if (tick == step.start()) {
                stepBlocked = false;
                footwork.startStep(step, opponent(), opponent != null && hurt.contains(opponent));
            }
            if (tick > step.start() && tick <= step.end() && !stepBlocked) {
                Vec3 delta = footwork.step(step, tick);
                Vec3 proposed = previousFeet.add(delta);
                if (insideWorld(proposed) && com.example.yuanxian.entity.tactics.Footwork.movable(owner)
                        && com.example.yuanxian.entity.tactics.Footwork.inBounds(owner, proposed)) {
                    owner.move(MoverType.SELF, delta);
                    // MoveControl ticks after the attack. Its old hold point is now behind us,
                    // which would turn the body back toward the start of a forward step.
                    owner.getMoveControl().setWantedPosition(owner.getX(), owner.getY(), owner.getZ(), 0);
                    stepBlocked = owner.position().subtract(proposed).horizontalDistanceSqr() > 1e-7;
                } else {
                    stepBlocked = true;
                }
            }
        }
        if (art.kind()==Kind.SHOULDER_RUSH && (stepBlocked || !previousFeet.equals(owner.position())))
            com.example.yuanxian.wilderness.arena.ArenaRuntime.impact(owner,owner.getBoundingBox().getCenter());
        footwork.tick(tick, opponent());
        switch (art.kind()) {
            case LINGERING_CUT -> {
                if (tick >= art.beat(1) && tick <= art.beat(2)) {
                    if (track.isEmpty() || owner.position().distanceToSqr(track.getLast()) > 1e-7)
                        track.add(owner.position());
                    if (tick == art.beat(2)) owner.mark(owner.motion().withPath(track));
                }
            }
            case SWALLOW_RETURN -> {
                if (tick == art.beat(1)) launch(0, owner.motion().release(move, art), lastAim);
            }
            case STAR_SWORDS -> {
                for (int i = 0; i < art.kind().stages; i++) {
                    if (tick == HumanBossMotion.launch(art, i)) launch(i, owner.motion().star(i), aim());
                }
            }
            case TRIPLE_BREAK -> {
                if (tick == art.beat(3)) {
                    Vec3 direction = aim().subtract(owner.position());
                    if (direction.horizontalDistanceSqr() > 1e-6)
                        owner.redirectMove(BeastGeometry.yawToward(direction.x, direction.z));
                    owner.mark(HumanBossMotion.lock(owner.position(), owner.lockedMoveYaw()));
                }
                if (tick == art.beat(4)) releaseForward(0);
            }
            case SKY_PUNCH -> {
                if (tick == art.beat(1)) releaseForward(HumanBossRules.get().uppercut().degrees());
            }
            case FIRE_LOTUS -> {
                if (tick >= art.beat(1) && tick <= art.beat(2) && !owner.stopped(0)) {
                    var pose = owner.motion();
                    Vec3 start = tick == art.beat(1) ? center(pose.origin()) : pose.lotusSeed(move, art, tick - 1);
                    Vec3 end = pose.lotusSeed(move, art, tick);
                    if (!clear(start, end)) owner.stopLanes(-1);
                }
            }
            case RESTORE_PILL -> {
                if (tick == art.beat(0)) tookPill = owner.takePill();
                if (tick == art.beat(2) && tookPill)
                    owner.heal(owner.getMaxHealth() * HumanBossRules.get().pill().restore());
            }
            default -> { }
        }
        owner.playBeat(art, tick);
    }

    private void launch(int lane, Vec3 from, Vec3 target) {
        Vec3 delta = target.subtract(from);
        Vec3 direction = delta.lengthSqr() < 1e-8 ? owner.motion().forward() : delta.normalize();
        owner.mark(owner.motion().fire(from, direction));
        if (!clear(owner.getEyePosition(), from)) owner.stopLanes(1 << lane);
    }

    private void releaseForward(double degrees) {
        var pose = HumanBossMotion.lock(owner.position(), owner.lockedMoveYaw());
        double angle = Math.toRadians(degrees);
        Vec3 direction = pose.forward().scale(Math.cos(angle)).add(0, Math.sin(angle), 0);
        var start = pose.release(move, art);
        owner.mark(pose.fire(start, direction));
        if (!clear(center(owner.position()), start)) owner.stopLanes(1);
    }

    private Vec3 center(Vec3 feet) { return HumanBossMotion.center(feet, move); }

    /** An attack segment is swept between ticks; testing just its endpoint tunnels through narrow targets. */
    private record Stroke(int stage, Vec3 from, Vec3 to, double radius, float yaw, boolean ranged) {
        Stroke(int stage, Vec3 from, Vec3 to, double radius, float yaw) {
            this(stage, from, to, radius, yaw, false);
        }
        AABB bounds() { return new AABB(from, to).inflate(radius); }

        boolean crosses(AABB target) {
            var box = target.inflate(radius);
            return box.contains(from) || box.contains(to) || box.clip(from, to).isPresent();
        }
    }

    void strike(int tick, @Nullable LivingEntity target) {
        var pose = owner.motion();
        if (art.kind() == Kind.RESTORE_PILL) return;
        if (art.kind() == Kind.BRONZE_WAVE) {
            wave(pose, tick, target);
            return;
        }
        List<Stroke> strokes = new ArrayList<>();
        switch (art.kind()) {
            case LINGERING_CUT -> {
                if (tick <= art.beat(2)) {
                    strokes.add(new Stroke(0, center(previousFeet), center(owner.position()), move.hit().halfWidth(), pose.yaw()));
                } else if (tick == art.beat(3)) {
                    for (int i = 1; i < track.size(); i++)
                        strokes.add(new Stroke(1, center(track.get(i - 1)), center(track.get(i)),
                                move.hit().halfWidth(), pose.yaw() + 180));
                }
            }
            case RETURNING_WIND -> {
                int stage = tick < art.beat(2) ? 0 : 1;
                if (tick <= art.beat(1) || stage == 1)
                    sweep(strokes, stage, pose.bladeYaw(art, stage, tick - 1), pose.bladeYaw(art, stage, tick),
                            move.hit().far(), move.hit().halfWidth());
            }
            case SHOULDER_RUSH -> {
                Vec3 leading = pose.forward().scale(art.offset());
                strokes.add(new Stroke(0, center(previousFeet), center(owner.position()).add(leading),
                        move.hit().halfWidth(), pose.yaw()));
            }
            case TRIPLE_BREAK -> {
                var combo = HumanBossRules.get().combo();
                if (tick == art.beat(1))
                    sweep(strokes, 0, pose.yaw(), pose.yaw(), combo.jabReach(), combo.meleeRadius());
                if (tick == art.beat(2))
                    sweep(strokes, 1, pose.yaw() + combo.elbowArc() / 2, pose.yaw() - combo.elbowArc() / 2,
                            combo.elbowReach(), combo.meleeRadius());
                if (tick >= art.beat(4)) moving(strokes, pose, tick);
            }
            case SKY_PUNCH -> {
                if (tick <= art.beat(1)) {
                    var upper = HumanBossRules.get().uppercut();
                    Vec3 low = owner.position().add(0, upper.liftStart(), 0);
                    Vec3 high = center(owner.position()).add(pose.forward().scale(upper.liftReach()));
                    strokes.add(new Stroke(0, low, high, move.hit().halfWidth(), pose.yaw()));
                }
                if (tick >= art.beat(1)) moving(strokes, pose, tick);
            }
            default -> moving(strokes, pose, tick);
        }
        if (strokes.isEmpty()) return;
        for (var stroke : strokes) {
            CombatDodgeService.shadows(owner, stroke.from(), (actor, box) ->
                    owner.isVictim(actor, target) && !touched(stroke.stage(), actor) && stroke.crosses(box));
        }
        AABB bounds = strokes.getFirst().bounds();
        for (int i = 1; i < strokes.size(); i++) bounds = bounds.minmax(strokes.get(i).bounds());
        for (var victim : victims(bounds, target)) {
            for (var stroke : strokes) {
                if (touched(stroke.stage(), victim) || !stroke.crosses(victim.getBoundingBox())) continue;
                if (clear(stroke.from(), victim.getBoundingBox().getCenter()))
                    hit(victim, stroke.stage(), stroke.yaw(), stroke.ranged() ? stroke.from() : null);
            }
        }
    }

    private void sweep(List<Stroke> strokes, int stage, double from, double to, double reach, double radius) {
        int samples = Math.max(1, (int) Math.ceil(Math.abs(Math.toRadians(to - from)) * reach / radius));
        Vec3 base = center(owner.position());
        for (int i = 0; i <= samples; i++) {
            float yaw = (float) (from + (to - from) * i / samples);
            strokes.add(new Stroke(stage, base, base.add(BeastGeometry.forward(yaw).scale(reach)), radius, yaw));
        }
    }

    private void moving(List<Stroke> strokes, HumanBossMotion pose, int tick) {
        int blocked = 0;
        for (int lane = 0; lane < pose.lanes(art.kind()); lane++) {
            int start = HumanBossMotion.launch(art, lane);
            if (owner.stopped(lane) || tick < start || tick > HumanBossMotion.end(art, lane)) continue;
            int stage = switch (art.kind()) {
                case STAR_SWORDS -> lane;
                case TRIPLE_BREAK -> 2;
                case TWIN_FLAMES -> tick > art.beat(2) ? 1 : 0;
                default -> 0;
            };
            Vec3 from = pose.point(move, art, lane, tick - 1);
            Vec3 to = pose.point(move, art, lane, tick);
            if (tick == start && art.kind() == Kind.TWIN_FLAMES && !clear(center(pose.origin()), from)) {
                blocked |= 1 << lane;
                continue;
            }
            if (tick == start && (art.kind() == Kind.TRIPLE_BREAK || art.kind() == Kind.JADE_MIST))
                from = center(pose.origin());
            if (!insideWorld(to)) {
                blocked |= 1 << lane;
                continue;
            }
            var collision = trace(from, to);
            if (collision.getType() != HitResult.Type.MISS) {
                blocked |= 1 << lane;
                to = collision.getLocation();
                if (art.kind()==Kind.STAR_SWORDS)
                    com.example.yuanxian.wilderness.arena.ArenaRuntime.impact(owner,to);
            }
            Vec3 direction = to.subtract(from);
            float yaw = direction.horizontalDistanceSqr() > 1e-8
                    ? BeastGeometry.yawToward(direction.x, direction.z) : pose.yaw();
            strokes.add(new Stroke(stage, from, to, move.hit().halfWidth(), yaw, true));
        }
        if (blocked != 0) owner.stopLanes(blocked);
    }

    private void wave(HumanBossMotion pose, int tick, @Nullable LivingEntity target) {
        Vec3 center = center(pose.origin());
        double inner = HumanBossMotion.waveRadius(move, art, tick - 1);
        double outer = HumanBossMotion.waveRadius(move, art, tick);
        double radius = move.hit().halfWidth();
        AABB bounds = new AABB(center, center).inflate(outer + radius, radius, outer + radius);
        CombatDodgeService.shadows(owner, center, (actor, box) ->
                owner.isVictim(actor, target) && !touched(0, actor)
                        && HumanBossMotion.waveIntersects(center, inner, outer, radius, box));
        for (var victim : victims(bounds, target)) {
            if (touched(0, victim) || !HumanBossMotion.waveIntersects(center, inner, outer, radius, victim.getBoundingBox()))
                continue;
            if (clear(center, victim.getBoundingBox().getCenter()))
                hit(victim, 0, BeastGeometry.yawToward(victim.getX() - center.x, victim.getZ() - center.z), center);
        }
    }

    private List<LivingEntity> victims(AABB bounds, @Nullable LivingEntity target) {
        var result = owner.level().getEntitiesOfClass(LivingEntity.class, bounds, other ->
                other != owner && owner.isVictim(other, target));
        result.sort(Comparator.comparingDouble(owner::distanceToSqr));
        return result;
    }

    private boolean touched(int stage, LivingEntity victim) {
        var seen = touched.get(stage);
        return seen.size() >= move.maximumTargets() || seen.contains(victim.getUUID());
    }

    private void hit(LivingEntity victim, int stage, float yaw, @Nullable Vec3 origin) {
        touched.get(stage).add(victim.getUUID());
        var push = move.knockback();
        if (art.kind() == Kind.TRIPLE_BREAK && stage < 2)
            push = new BeastMoveDefinition.Knockback(HumanBossRules.get().combo().tapPush(), 0);
        // Only a scheduled follow-up from this same cast may overlap the previous hurt timer.
        // Shields, dodge invulnerability and all common incoming damage hooks still run.
        int remaining = victim.invulnerableTime;
        if (hurt.contains(victim.getUUID())) victim.invulnerableTime = 0;
        try {
            var source = origin == null ? owner.damageSources().mobAttack(owner)
                    : new CombatImpact.RangedMob(owner, origin);
            if (owner.hitVictim(move, victim, art.multiplier(move, stage), push, yaw, source)) hurt.add(victim.getUUID());
        } finally {
            victim.invulnerableTime = Math.max(remaining, victim.invulnerableTime);
        }
    }

    private boolean insideWorld(Vec3 point) {
        var pos = BlockPos.containing(point);
        return owner.level().getWorldBorder().isWithinBounds(pos) && owner.level().hasChunkAt(pos);
    }

    private boolean clear(Vec3 from, Vec3 to) {
        return insideWorld(from) && insideWorld(to) && trace(from, to).getType() == HitResult.Type.MISS;
    }

    private HitResult trace(Vec3 from, Vec3 to) {
        return owner.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner));
    }
}
