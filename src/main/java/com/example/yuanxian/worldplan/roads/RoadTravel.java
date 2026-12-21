package com.example.yuanxian.worldplan.roads;

import com.example.yuanxian.entity.RideableFlyingSwordEntity;
import com.example.yuanxian.worldplan.runtime.WorldPlanRuntime;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** 只查询已加载区块；离开道路后不主动清除药水或其他来源的效果。 */
public final class RoadTravel {
    private static final int INTERVAL = 10;
    private static final int DURATION = 40;
    private static final ModConfigSpec SPEC;
    private static final ModConfigSpec.BooleanValue ENABLED;
    private static final ModConfigSpec.IntValue LEVEL;

    static {
        var builder = new ModConfigSpec.Builder();
        ENABLED = builder.comment("在官道和州城街巷上为玩家、坐骑和飞剑加速。").define("enabled", true);
        LEVEL = builder.comment("道路速度等级。每级增加 20% 水平速度。").defineInRange("level", 2, 1, 5);
        SPEC = builder.build();
    }

    private RoadTravel() {}

    public static void register(ModContainer container) {
        container.registerConfig(ModConfig.Type.SERVER, SPEC, "yuanxian-road-travel-server.toml");
        NeoForge.EVENT_BUS.addListener(RoadTravel::tick);
    }

    private static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % INTERVAL != 0
                || !ENABLED.get() || !player.isAlive() || player.isSpectator()
                || player.getAbilities().flying || player.isFallFlying()) return;
        Entity traveler = player.getRootVehicle();
        boolean flying = traveler instanceof RideableFlyingSwordEntity;
        if (!flying && !(traveler instanceof LivingEntity)) return;
        ServerLevel level = player.serverLevel();
        if (!onRoad(level, traveler.getBlockX(), traveler.getY(), traveler.getBlockZ(), flying)) return;
        int rank = LEVEL.get();
        grant(player, rank);
        if (traveler instanceof RideableFlyingSwordEntity sword) {
            sword.grantRoadSpeed(rank, level.getGameTime() + DURATION);
        } else if (traveler != player) {
            grant((LivingEntity) traveler, rank);
        }
    }

    private static void grant(LivingEntity entity, int rank) {
        var current = entity.getEffect(MobEffects.MOVEMENT_SPEED);
        if (current != null && current.getAmplifier() >= rank - 1
                && (current.isInfiniteDuration() || current.getDuration() >= DURATION)) return;
        entity.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, DURATION, rank - 1, false, false, true));
    }

    static boolean withinHeight(double y, double surface, boolean flying) {
        double delta = y - surface;
        return flying ? delta >= 0 && delta <= 16 : Math.abs(delta) <= 1.5;
    }

    static boolean onRoad(ServerLevel level, int x, double y, int z, boolean flying) {
        var generator = WorldPlanRuntime.generator(level).orElse(null);
        if (generator == null || !level.getServer().getWorldData().worldGenOptions().generateStructures()) return false;
        var chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
        if (chunk == null) return false;
        var world = generator.plan();
        var city = world.capitalAt(x, z).orElse(null);
        if (city != null) {
            int feet2 = city.bundle().streetFeet2(x - city.x(), z - city.z());
            if (feet2 > 0 && withinHeight(y, city.originY() + feet2 * .5, flying)) {
                var floor = new BlockPos(x, city.originY() + (feet2 - 1) / 2, z);
                if (!chunk.getBlockState(floor).getCollisionShape(level, floor).isEmpty()) return true;
            }
        }
        var layout = generator.roads().snapshot().orElse(null);
        if (layout == null) return false;
        var rules = generator.roads().rules();
        return layout.hasTread(x, z, cell -> {
            if (!withinHeight(y, cell.top2() * .5, flying)) return false;
            var actual = chunk.getBlockState(new BlockPos(x, cell.floorY(), z));
            if (actual.isAir()) return false;
            var section = layout.construction(world, rules, cell);
            return actual.is(section.surface(world, rules, cell).getBlock());
        });
    }
}
