package com.example.yuanxian.combat.runtime;

import com.example.yuanxian.combat.DodgeDirection;
import com.example.yuanxian.combat.definition.CombatStyleDefinition;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** 所有长距离闪身先扫过完整身体。按刻执行时复查，经过的区块、墙和落点可能已经改变。 */
public final class AirStride {
    record Plan(Vec3 direction, double distance, double cost, Entity target, List<Double> weights) {}

    final Plan plan;
    private int index;
    private CombatStyleDefinition followup;
    private ItemStack held;
    private int slot;

    AirStride(Plan plan) { this.plan = plan; }

    void queue(ServerPlayer player, CombatStyleDefinition style) {
        followup = style;
        held = player.getMainHandItem();
        slot = CombatCaster.slot(player);
    }

    CombatStyleDefinition followup(ServerPlayer player) {
        return followup != null && held == player.getMainHandItem() && slot == CombatCaster.slot(player) && !player.isUsingItem()
                && !held.isEmpty() ? followup : null;
    }

    static Plan plan(ServerPlayer player, AirReserve reserve, DodgeDirection intent, boolean last) {
        var rules = AirMovementRules.get().dodge();
        var skill = reserve.skill;
        double reach = last ? rules.lastDistance() : skill.dash();
        Vec3 direction = intent == DodgeDirection.NONE || intent == DodgeDirection.FORWARD
                ? player.getLookAngle() : Vec3.directionFromRotation(0, intent.worldYaw(player.getYRot()));
        double cost = last ? 0 : rules.costTicks();
        var weights = rules.shortGlide();
        Entity target = null;
        if (!last && skill.pursuit() > 0 && (intent == DodgeDirection.FORWARD || intent == DodgeDirection.NONE)) {
            var locked = CombatTargetLock.selected(player);
            if (locked != null) {
                Vec3 delta = CombatTargetLock.point(locked).subtract(CombatTargetLock.point(player));
                double range = delta.length();
                if (range > rules.minChase() && range <= skill.pursuit()) {
                    target = locked;
                    direction = delta.normalize();
                    reach = Math.max(0, range - Math.max(rules.standoff(), locked.getBbWidth() * .5 + player.getBbWidth()));
                    if (range > rules.farThreshold()) cost = rules.farCostTicks();
                    if (range > rules.longThreshold()) weights = rules.longGlide();
                }
            }
        }
        double distance = reserve.ticks < cost ? 0 : safeDistance(player, direction, reach);
        return new Plan(direction, distance, cost, target, weights);
    }

    boolean advance(ServerPlayer player) {
        double part = plan.distance() * plan.weights().get(index++);
        double actual = safeDistance(player, plan.direction(), part);
        if (actual > 0) {
            Vec3 dest = player.position().add(plan.direction().scale(actual));
            player.connection.teleport(dest.x, dest.y, dest.z, player.getYRot(), player.getXRot());
            player.setDeltaMovement(Vec3.ZERO);
        }
        return actual < part - 1e-6 || index == plan.weights().size();
    }

    public static double safeDistance(ServerPlayer player, Vec3 direction, double distance) {
        var level = player.serverLevel();
        var body = player.getBoundingBox();
        double clear = 0;
        while (clear < distance) {
            double step = Math.min(.5, distance - clear);
            var swept = body.move(direction.scale(clear)).expandTowards(direction.scale(step)).deflate(1e-5);
            if (swept.minY < level.getMinBuildHeight() || swept.maxY > level.getMaxBuildHeight()
                    || !level.getWorldBorder().isWithinBounds(swept)
                    || !level.hasChunksAt(BlockPos.containing(swept.minX, swept.minY, swept.minZ),
                        BlockPos.containing(swept.maxX, swept.maxY, swept.maxZ))
                    || !level.noCollision(player, swept)) break;
            clear += step;
        }
        return clear;
    }
}
