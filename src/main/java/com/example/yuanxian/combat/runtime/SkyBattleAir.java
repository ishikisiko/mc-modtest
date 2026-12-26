package com.example.yuanxian.combat.runtime;

import com.example.yuanxian.combat.DodgeDirection;
import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.cultivation.fate.WindStepRuntime;
import com.example.yuanxian.cultivation.meditation.MeditationManager;
import com.example.yuanxian.cultivation.tribulation.TribulationManager;
import com.example.yuanxian.entity.beast.FinalBossEntity;
import com.example.yuanxian.entity.beast.SkyBattleRules;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForgeMod;

/** 化神首领附近临时授予御空。沿用原闪身的灵力、无敌窗口、完美判定和出招暂停。 */
public final class SkyBattleAir {
    private static final ResourceLocation FLIGHT = ResourceLocation.parse("yuanxian:sky_battle_flight");
    private static final Map<UUID, FinalBossEntity> BATTLES = new HashMap<>();
    private static final Set<UUID> ON_SUPPORT = new HashSet<>();

    private SkyBattleAir() {}

    private static boolean eligible(ServerPlayer player, FinalBossEntity boss) {
        return boss != null && boss.isAlive() && !boss.isRemoved() && player.level() == boss.level()
                && (boss.getTarget() != null || boss.isMoveRunning())
                && player.isAlive() && !player.isRemoved() && !player.isSpectator() && !player.isPassenger()
                && !player.isSleeping() && !player.isFallFlying() && CombatCaster.active(player)
                && player.distanceToSqr(boss) <= Mth.square(SkyBattleRules.get().viewerRange())
                && CultivationService.getProfile(player).realmId().toString().equals(SkyBattleRules.get().realm())
                && !TribulationManager.isActive(player) && !MeditationManager.active(player);
    }

    public static boolean offer(ServerPlayer player, FinalBossEntity boss) {
        if (!eligible(player, boss)) return false;
        var other = BATTLES.get(player.getUUID());
        if (other != null && other != boss && eligible(player, other) && player.distanceToSqr(other) < player.distanceToSqr(boss)) return false;
        BATTLES.put(player.getUUID(), boss);
        var attribute = player.getAttribute(NeoForgeMod.CREATIVE_FLIGHT);
        if (!attribute.hasModifier(FLIGHT)) {
            attribute.addTransientModifier(new AttributeModifier(FLIGHT, 1, AttributeModifier.Operation.ADD_VALUE));
            player.displayClientMessage(Component.translatable("hud.yuanxian.sky_boss.air"), true);
        }
        return true;
    }

    static boolean airborne(LivingEntity actor) {
        return actor instanceof ServerPlayer player && player.getAbilities().flying
                && eligible(player, BATTLES.get(actor.getUUID()));
    }

    public static void tick(MinecraftServer server) {
        if (BATTLES.isEmpty()) return;
        for (var player : server.getPlayerList().getPlayers()) {
            UUID id = player.getUUID();
            var boss = BATTLES.get(id);
            if (boss == null) continue;
            if (!eligible(player, boss)) {
                leave(player);
                continue;
            }
            var body = player.getBoundingBox();
            var feet = new AABB(body.minX, body.minY - .28, body.minZ, body.maxX, body.minY + .08, body.maxZ);
            if (player.getAbilities().flying && boss.foothold(feet)) {
                if (ON_SUPPORT.add(id)) WindStepRuntime.shortenCooldown(player, server.overworld().getGameTime());
            } else ON_SUPPORT.remove(id);
        }
    }

    public static void leave(ServerPlayer player) {
        ON_SUPPORT.remove(player.getUUID());
        if (BATTLES.remove(player.getUUID()) == null) return;
        player.getAttribute(NeoForgeMod.CREATIVE_FLIGHT).removeModifier(FLIGHT);
        if (!player.mayFly() && player.getAbilities().flying) {
            player.getAbilities().flying = false;
            player.onUpdateAbilities();
            if (player.isAlive() && !player.onGround()) {
                player.fallDistance = 0;
                player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING,
                        SkyBattleRules.get().air().landingTicks(), 0, false, false));
            }
        }
    }

    public static void stop(MinecraftServer server) {
        server.getPlayerList().getPlayers().forEach(SkyBattleAir::leave);
        ON_SUPPORT.clear();
        BATTLES.clear();
    }

    static int cooldown(int standard) { return Math.min(standard, SkyBattleRules.get().air().cooldown()); }

    record Step(Vec3 direction, double distance) {}

    static Step plan(ServerPlayer player, DodgeDirection intent) {
        var air = SkyBattleRules.get().air();
        Vec3 direction = Vec3.directionFromRotation(0, intent.worldYaw(player.getYRot()));
        double distance = air.dash();
        if (intent == DodgeDirection.FORWARD || intent == DodgeDirection.NONE) {
            direction = player.getLookAngle();
            if (CombatTargetLock.selected(player) instanceof FinalBossEntity boss) {
                Vec3 delta = boss.getBoundingBox().getCenter().subtract(player.getBoundingBox().getCenter());
                double approach = delta.length() - boss.getBbWidth() * .5 - air.standoff();
                if (approach > 0) {
                    distance = Math.min(air.pursuit(), approach);
                    direction = delta.normalize();
                } else distance = 0;
            }
        }
        return new Step(direction, safeDistance(player, direction, distance));
    }

    /** 长斜线逐半格扫完整身体；不因斜线旁边的墙拒绝一整段，也不跨越未加载区块。 */
    private static double safeDistance(ServerPlayer player, Vec3 direction, double distance) {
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
