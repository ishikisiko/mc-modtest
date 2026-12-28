package com.example.yuanxian.combat.runtime;

import com.example.yuanxian.combat.definition.AttackMoveDefinition;
import com.example.yuanxian.combat.definition.CombatStyleDefinition;
import com.example.yuanxian.combat.session.AscendantFields;
import com.example.yuanxian.combat.session.CombatSession;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 掠斩和俯冲使用当前兵器首式的伤害、心法、耐久及削韧。途中命中与落地一击共用记录。 */
final class AirStrike {
    private static final AirMovementRules.Strike RULES = AirMovementRules.get().strike();
    private final CombatSession session;
    private final AttackMoveDefinition move;
    private final ItemStack held;
    private final int slot;
    private final double radius;
    private Vec3 previous;
    private Vec3 dive;
    private boolean struck;
    final boolean plunge;
    int age;

    AirStrike(ServerPlayer player, CombatStyleDefinition style, boolean plunge, double radius) {
        this.plunge = plunge;
        this.radius = radius;
        previous = player.position();
        held = player.getMainHandItem();
        slot = CombatCaster.slot(player);
        session = new CombatSession(style);
        session.acceptIntent(player.level().getGameTime(), BuiltInRegistries.ITEM.getKey(held.getItem()),
                player.level().dimension().location(), player.getYRot());
        move = CombatDisciplines.scale(session.currentMove(), plunge ? RULES.plungePower() : RULES.passPower(), 0);
        if (!plunge) CombatFeedbackService.swing(player, move, false);
    }

    boolean valid(ServerPlayer player) {
        return player.getMainHandItem() == held && !held.isEmpty() && CombatCaster.slot(player) == slot
                && !player.isUsingItem() && !CombatReactionService.isStunned(player);
    }

    static Entity near(ServerPlayer player, Vec3 direction, double reach) {
        var target = CombatTargetLock.selected(player);
        if (CombatTargetLock.hasSelection(player)) return CombatTargetLock.visible(player, target, reach) ? target : null;
        return CombatTargetLock.candidates(player, player.getEyePosition(), direction, reach,
                AirMovementRules.get().aim().halfAngle()).stream().findFirst().orElse(null);
    }

    static AirStride pass(ServerPlayer player, Entity enemy) {
        if (!CombatTargetLock.visible(player, enemy, RULES.passReach())) return null;
        Vec3 toward = enemy.position().subtract(player.position());
        Vec3 side = Vec3.directionFromRotation(0, CombatAim.yaw(toward, player.getYRot()) - 90);
        Vec3 end = toward.add(toward.normalize().scale(RULES.passBeyond())).add(side.scale(RULES.passOffset()));
        end = new Vec3(end.x, Math.max(end.y, toward.y + RULES.passHeight()), end.z);
        double clear = AirStride.safeDistance(player, end.normalize(), end.length());
        if (clear + RULES.contact() < toward.length() || clear < .1) return null;
        return new AirStride(new AirStride.Plan(end.normalize(), clear, 0, null, RULES.passGlide()));
    }

    Vec3 dive(ServerPlayer player, boolean forward) {
        if (++age <= RULES.plungeWindup()) return player.getDeltaMovement().multiply(.5, 0, .5).add(0, .1, 0);
        if (dive != null) return dive;
        CombatFeedbackService.swing(player, move, false);
        Vec3 drift = Vec3.directionFromRotation(0, player.getYRot()).scale(forward ? .4 : .12);
        var enemy = near(player, player.getLookAngle(), RULES.plungeSeek());
        if (enemy != null && enemy.getY() < player.getY() - 1.5) {
            Vec3 offset = enemy.position().subtract(player.position());
            double duration = -offset.y / RULES.plungeSpeed();
            Vec3 toward = offset.multiply(1, 0, 1);
            drift = toward.normalize().scale(Math.clamp((toward.length() - 2) / duration, 0, RULES.plungeSpeed()));
        }
        dive = new Vec3(drift.x, -RULES.plungeSpeed(), drift.z);
        return dive;
    }

    void sweep(ServerPlayer player) {
        Vec3 end = player.position();
        if (!struck && (!plunge || age > RULES.plungeWindup()) && previous.distanceToSqr(end) < 16 * 16) {
            Vec3 from = previous.add(0, 1, 0), to = end.add(0, 1, 0);
            for (var target : targets(player, new AABB(from, to).inflate(RULES.contact()))) {
                var box = target.getBoundingBox().inflate(RULES.contact() * .65);
                if ((box.contains(from) || box.contains(to) || box.clip(from, to).isPresent()) && hit(player, target)) {
                    struck = true;
                    break;
                }
            }
        }
        previous = end;
    }

    void land(ServerPlayer player) {
        for (var target : targets(player, player.getBoundingBox().inflate(radius, 1, radius))) {
            if (!player.isAlive() || !valid(player)) break;
            if (target.getBoundingBox().distanceToSqr(player.position()) <= radius * radius) hit(player, target);
        }
        player.serverLevel().sendParticles(ParticleTypes.CRIT, player.getX(), player.getY() + .2, player.getZ(),
                24, radius * .5, .15, radius * .5, .06);
    }

    private List<Entity> targets(ServerPlayer player, AABB box) {
        return player.level().getEntities(player, box, other -> CombatHitResolver.legalTarget(player, other, session))
                .stream().sorted(Comparator.comparingDouble(e -> e.distanceToSqr(player))).toList();
    }

    private boolean hit(ServerPlayer player, Entity target) {
        if (!CombatTargetLock.clear(player, player.getEyePosition(), CombatTargetLock.point(target))
                || !session.markAttempted(CombatTargets.hitId(target))) return false;
        var damage = CombatDamageService.apply(player, target, move, session);
        if (damage.actualDamage() > 0) {
            AscendantFields.swordHit(player, target);
            player.serverLevel().sendParticles(ParticleTypes.SWEEP_ATTACK, target.getX(), target.getY() + 1,
                    target.getZ(), 1, 0, 0, 0, 0);
        }
        return damage.successful();
    }
}
