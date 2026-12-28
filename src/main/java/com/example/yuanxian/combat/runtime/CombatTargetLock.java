package com.example.yuanxian.combat.runtime;

import com.example.yuanxian.combat.CombatMode;
import com.example.yuanxian.combat.CombatService;
import com.example.yuanxian.combat.network.CombatTargetState;
import com.example.yuanxian.combat.network.CombatTargetIntent.TargetSelection;
import com.example.yuanxian.combat.session.CombatSession;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/** Session-scoped player preference. Each cast takes its own snapshot of the accepted target. */
public final class CombatTargetLock {
    private static final long OBSCURED_TICKS = 10;
    private static final Map<UUID, Lock> LOCKS = new HashMap<>();
    private static final Map<UUID, Long> NEXT_INTENT = new HashMap<>();

    private record Lock(Entity target, long lastSeen, boolean shown) {}

    private CombatTargetLock() {}

    public static void intent(ServerPlayer player, TargetSelection selection) {
        if (!enabled(player)) return;
        int direction = switch (selection) {
            case TOGGLE -> 0;
            case LEFT -> -1;
            case RIGHT -> 1;
        };
        long now = player.serverLevel().getGameTime();
        if (now < NEXT_INTENT.getOrDefault(player.getUUID(), 0L)) return;
        NEXT_INTENT.put(player.getUUID(), now + 2);
        var previous = LOCKS.get(player.getUUID());
        if (direction == 0 && previous != null) {
            clear(player);
            return;
        }
        if (direction != 0 && previous == null) return;
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Vec3 right = Vec3.directionFromRotation(0, player.getYRot() + 90);
        double reference = previous == null ? 0 : side(eye, look, right, previous.target());
        var candidates = candidates(player, eye, look, CombatTargetingRules.range(), direction == 0 ? 50 : 85);
        Entity target = direction == 0 ? candidates.stream().findFirst().orElse(null) : candidates.stream()
                .filter(e -> e != previous.target() && (side(eye, look, right, e) - reference) * direction > .01)
                .min(Comparator.comparingDouble(e -> Math.abs(side(eye, look, right, e) - reference))).orElse(null);
        if (target == null) {
            player.displayClientMessage(Component.translatable("combat.yuanxian.target.none"), true);
            return;
        }
        LOCKS.put(player.getUUID(), new Lock(target, now, true));
        send(player, target.getId());
    }

    private static double side(Vec3 eye, Vec3 look, Vec3 right, Entity target) {
        Vec3 delta = point(target).subtract(eye);
        return Math.atan2(delta.dot(right), delta.dot(look));
    }

    public static boolean hasSelection(LivingEntity caster) {
        return LOCKS.containsKey(caster.getUUID());
    }

    public static Entity selected(LivingEntity caster) {
        Lock lock = LOCKS.get(caster.getUUID());
        return lock != null && lock.shown() && visible(caster, lock.target(), CombatTargetingRules.range()) ? lock.target() : null;
    }

    /** 手动锁定失效时只取准心方向，不能再从其他敌人中挑选。 */
    public static Entity airTarget(LivingEntity caster, double range) {
        if (hasSelection(caster)) {
            var target = selected(caster);
            return visible(caster, target, range) ? target : null;
        }
        return candidates(caster, caster.getEyePosition(), caster.getLookAngle(), range,
                AirMovementRules.get().aim().halfAngle()).stream().findFirst().orElse(null);
    }

    public static Vec3 airDirection(LivingEntity caster, Vec3 origin, double range) {
        var target = airTarget(caster, range);
        if (target == null) return caster.getLookAngle();
        var delta = point(target).subtract(origin);
        return delta.lengthSqr() < 1e-8 ? caster.getLookAngle() : delta.normalize();
    }

    public static Entity preferred(LivingEntity caster, CombatSession session, double range) {
        Entity target = selected(caster);
        if (!visible(caster, target, range)) return null;
        if (CombatHitResolver.legalTarget(caster, target, session)) return target;
        if (!target.isMultipartEntity() || target.getParts() == null) return null;
        var eye = caster.getEyePosition();
        var look = caster.getLookAngle();
        return java.util.Arrays.stream(target.getParts()).filter(part -> CombatHitResolver.legalTarget(caster, part, session))
                .filter(part -> eye.distanceToSqr(point(part)) <= range * range && clear(caster, eye, point(part)))
                .min(Comparator.comparingDouble(part -> -point(part).subtract(eye).normalize().dot(look)))
                .orElse(null);
    }

    public static List<Entity> candidates(LivingEntity caster, Vec3 eye, Vec3 look, double range, double halfAngle) {
        double dot = Math.cos(Math.toRadians(halfAngle));
        return caster.level().getEntities(caster, caster.getBoundingBox().inflate(range), e -> eligible(caster, e, range))
                .stream().filter(e -> point(e).subtract(eye).normalize().dot(look) >= dot)
                .sorted(Comparator.<Entity, Boolean>comparing(e -> e.getBoundingBox().clip(eye, eye.add(look.scale(range))).isEmpty())
                        .thenComparingDouble(e -> -point(e).subtract(eye).normalize().dot(look))
                        .thenComparingDouble(caster::distanceToSqr).thenComparingInt(Entity::getId))
                .limit(72).filter(e -> clear(caster, eye, point(e))).limit(24).toList();
    }

    public static Vec3 point(Entity target) { return target.getBoundingBox().getCenter(); }

    public static boolean visible(LivingEntity caster, Entity target, double range) {
        return eligible(caster, target, range) && clear(caster, caster.getEyePosition(), point(target));
    }

    public static boolean clear(LivingEntity caster, Vec3 from, Vec3 to) {
        if (from.distanceToSqr(to) > 128 * 128 || !caster.level().hasChunksAt(
                BlockPos.containing(Math.min(from.x, to.x), Math.min(from.y, to.y), Math.min(from.z, to.z)),
                BlockPos.containing(Math.max(from.x, to.x), Math.max(from.y, to.y), Math.max(from.z, to.z)))) return false;
        return caster.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, caster)).getType() == HitResult.Type.MISS;
    }

    private static boolean eligible(LivingEntity caster, Entity target, double range) {
        return target != null && target != caster && target.isAlive() && !target.isRemoved() && target.isAttackable()
                && target instanceof LivingEntity && target.level() == caster.level()
                && caster.distanceToSqr(target) <= range * range && !target.skipAttackInteraction(caster)
                && CombatActors.mayHarm(caster, target);
    }

    private static boolean enabled(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && !player.isPassenger()
                && CombatService.getMode(player) == CombatMode.CULTIVATION;
    }

    public static void tick(MinecraftServer server) {
        for (var player : server.getPlayerList().getPlayers()) {
            var lock = LOCKS.get(player.getUUID());
            if (lock == null) continue;
            long now = player.serverLevel().getGameTime();
            if (!enabled(player) || !eligible(player, lock.target(), CombatTargetingRules.range())) {
                clear(player);
            } else if (clear(player, player.getEyePosition(), point(lock.target()))) {
                if (!lock.shown()) send(player, lock.target().getId());
                LOCKS.put(player.getUUID(), new Lock(lock.target(), now, true));
            } else if (now - lock.lastSeen() >= OBSCURED_TICKS) {
                clear(player);
            } else if (lock.shown()) {
                send(player, -1);
                LOCKS.put(player.getUUID(), new Lock(lock.target(), lock.lastSeen(), false));
            }
        }
    }

    public static void clear(ServerPlayer player) {
        if (LOCKS.remove(player.getUUID()) != null) send(player, -1);
    }

    public static void forget(UUID id) {
        LOCKS.remove(id);
        NEXT_INTENT.remove(id);
    }

    public static void clearAll() {
        LOCKS.clear();
        NEXT_INTENT.clear();
    }

    private static void send(ServerPlayer player, int entityId) {
        PacketDistributor.sendToPlayer(player, new CombatTargetState(entityId));
    }
}
