package com.example.yuanxian.entity.beast;

import com.example.yuanxian.combat.runtime.CombatDodgeService;
import com.example.yuanxian.combat.runtime.CombatImpact;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** 真实部位、冲刺、离体法术共用的空间约束与伤害入口。 */
final class FoxArena {
    record Stop(Vec3 at, Vec3 normal, boolean blocked) {}
    private final NineTailedFoxEntity fox;

    FoxArena(NineTailedFoxEntity fox) { this.fox = fox; }

    static double ease(double t, double begin, double end) {
        double u = Math.clamp((t - begin) / (end - begin), 0, 1);
        return u * u * (3 - 2 * u);
    }

    static Vec3 offset(Vec3 forward, Vec3 local) {
        return forward.scale(-local.x).add(forward.z * local.z, local.y, -forward.x * local.z);
    }

    static Vec3 bounded(Vec3 delta, double distance) {
        return delta.lengthSqr() > distance * distance ? delta.normalize().scale(distance) : delta;
    }

    static boolean sweep(AABB box, Vec3 a, Vec3 b, double r) {
        var extent = box.inflate(r);
        return extent.contains(a) || extent.contains(b) || extent.clip(a, b).isPresent();
    }

    boolean legal(LivingEntity actor) {
        return actor != null && actor.level() == fox.level() && !actor.isRemoved() && !actor.isSpectator()
                && !actor.isInvulnerable() && fox.isVictim(actor, fox.getTarget());
    }

    List<LivingEntity> targets(AABB bounds) {
        return fox.level().getEntitiesOfClass(LivingEntity.class, bounds, this::legal);
    }

    /** 边缘未加载时只查已加载的部分，射线不会主动生成新区块。 */
    Stop trace(Vec3 from, Vec3 desired) {
        var level = fox.level();
        if (!level.hasChunkAt(BlockPos.containing(from))) return new Stop(from, Vec3.ZERO, true);
        Vec3 end = desired;
        boolean boundary = !fox.loaded(new AABB(from, desired))
                || !level.getWorldBorder().isWithinBounds(BlockPos.containing(desired));
        if (boundary) {
            end = from;
            int steps = Math.max(1, Mth.ceil(from.distanceTo(desired)));
            for (int i = 1; i <= steps; i++) {
                var p = from.lerp(desired, (double) i / steps);
                var block = BlockPos.containing(p);
                if (!level.hasChunkAt(block) || !level.getWorldBorder().isWithinBounds(block)) break;
                end = p;
            }
            boundary = end.distanceToSqr(desired) > .0001;
        }
        var hit = level.clip(new ClipContext(from, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, fox));
        if (hit.getType() == HitResult.Type.MISS) return new Stop(end, Vec3.ZERO, boundary);
        return new Stop(hit.getLocation(), Vec3.atLowerCornerOf(hit.getDirection().getNormal()), true);
    }

    boolean clear(Vec3 from, Vec3 to) {
        return trace(from, to).at.distanceToSqr(to) < .01;
    }

    /** 玩家沿原版速度包移动；服务端生物直接做碰撞位移，避免它们的 AI 或静止状态丢掉牵引。 */
    void pull(LivingEntity actor, Vec3 delta) {
        if (actor instanceof ServerPlayer) {
            actor.setDeltaMovement(delta);
        } else {
            actor.move(MoverType.SELF, delta);
            actor.setDeltaMovement(Vec3.ZERO);
        }
        actor.hasImpulse = true;
        actor.hurtMarked = true;
    }

    boolean damage(BeastMoveDefinition move, LivingEntity actor, Vec3 origin, double multiplier,
                   BeastMoveDefinition.Knockback push, boolean ranged, boolean burn) {
        if (!legal(actor)) return false;
        var source = ranged ? new CombatImpact.RangedMob(fox, origin) : fox.damageSources().mobAttack(fox);
        float yaw = BeastGeometry.yawToward(actor.getX() - origin.x, actor.getZ() - origin.z);
        boolean accepted = fox.hitVictim(move, actor, multiplier, push, yaw, source);
        if (accepted && burn && !actor.fireImmune())
            actor.setRemainingFireTicks(Math.max(actor.getRemainingFireTicks(), FoxRules.get().burnSeconds() * 20));
        return accepted;
    }

    boolean damage(BeastMoveDefinition move, LivingEntity actor, Vec3 origin, boolean ranged, boolean burn) {
        return damage(move, actor, origin, move.damageMultiplier(), move.knockback(), ranged, burn);
    }

    /** 同一波的多道刃和多个相邻尾骨共享去重表；换波时由施法者明确重置。 */
    void hit(BeastMoveDefinition move, Set<Integer> contacts, AABB bounds, Vec3 origin,
             Predicate<AABB> intersects, java.util.function.Consumer<LivingEntity> attack) {
        if (contacts.size() >= move.maximumTargets()) return;
        CombatDodgeService.shadows(fox, origin, (actor, box) -> legal(actor) && bounds.intersects(box)
                && intersects.test(box) && clear(origin, box.getCenter()));
        for (var victim : targets(bounds)) {
            if (contacts.size() >= move.maximumTargets()) break;
            var box = victim.getBoundingBox();
            if (contacts.contains(victim.getId()) || !intersects.test(box) || !clear(origin, box.getCenter())) continue;
            contacts.add(victim.getId());
            attack.accept(victim);
        }
    }

    /** 按喷流实际长度和逐点半径判断，离火吐息逐渐变宽，法相光柱全程等宽。 */
    void beam(BeastMoveDefinition move, Set<Integer> contacts, FoxFrame.Beam beam, double radius,
              FoxRules.Art giant) {
        Vec3 from = beam.from(), end = beam.to(), axis = end.subtract(from);
        double length2 = axis.lengthSqr();
        if (length2 < .01) return;
        hit(move, contacts, new AABB(from, end).inflate(radius), from, box -> {
            double f = Math.clamp(box.getCenter().subtract(from).dot(axis) / length2, 0, 1);
            double width = giant == null ? radius * (.071 + .929 * f) : radius;
            return box.distanceToSqr(from.lerp(end, f)) <= width * width;
        }, actor -> {
            if (giant != null) damage(move, actor, from, giant.damage(), giant.push(), true, true);
            else damage(move, actor, from, true, true);
        });
    }
}
