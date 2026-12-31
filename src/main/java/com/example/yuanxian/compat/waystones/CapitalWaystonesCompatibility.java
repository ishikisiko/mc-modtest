package com.example.yuanxian.compat.waystones;

import com.example.yuanxian.worldplan.capital.CapitalCity;
import com.example.yuanxian.worldplan.runtime.WorldPlanRuntime;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.blay09.mods.balm.api.Balm;
import net.blay09.mods.waystones.api.MutableWaystone;
import net.blay09.mods.waystones.api.WaystoneOrigin;
import net.blay09.mods.waystones.api.WaystoneStyles;
import net.blay09.mods.waystones.api.WaystonesAPI;
import net.blay09.mods.waystones.api.event.WaystoneInitializedEvent;
import net.blay09.mods.waystones.block.WaystoneBlock;
import net.blay09.mods.waystones.block.WaystoneBlockBase;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/** 只在已安装 Waystones 时加载；生成线程只写本区块，不修改全服石碑数据库。 */
public final class CapitalWaystonesCompatibility {
    private CapitalWaystonesCompatibility() { }

    public static void register() {
        Balm.getEvents().onEvent(WaystoneInitializedEvent.class, CapitalWaystonesCompatibility::name);
    }

    public static void place(CapitalCity city, WorldGenLevel level, ChunkAccess chunk) {
        int minX = chunk.getPos().getMinBlockX(), minZ = chunk.getPos().getMinBlockZ();
        for (var station : city.bundle().waystones) {
            if (!station.inSlice(minX-city.x(), minZ-city.z())) continue;
            var at = new BlockPos(city.x()+station.x(), city.originY()+station.y(), city.z()+station.z());
            placeStone(chunk, at, Direction.byName(station.facing()), station.block(), station.id());
        }
    }

    static void placeStone(ChunkAccess chunk, BlockPos at, Direction facing, String blockId, String name) {
        var id = ResourceLocation.parse(blockId);
        if (!BuiltInRegistries.BLOCK.containsKey(id)
                || !(BuiltInRegistries.BLOCK.get(id) instanceof WaystoneBlock block)) {
            throw new IllegalStateException("已安装的 Waystones 缺少石碑方块 " + id);
        }
        if (!chunk.getBlockState(at).isAir() || !chunk.getBlockState(at.above()).isAir()
                || chunk.getBlockState(at.below()).isAir()
                || !chunk.getBlockState(at.below()).getFluidState().isEmpty()) {
            throw new IllegalStateException("传送石碑支撑或净空不符 " + name + " " + at);
        }
        var base = block.defaultBlockState().setValue(WaystoneBlockBase.ORIGIN, WaystoneOrigin.VILLAGE)
                .setValue(WaystoneBlockBase.FACING, facing);
        for (var half : DoubleBlockHalf.values()) {
            var pos = half == DoubleBlockHalf.LOWER ? at : at.above();
            chunk.setBlockState(pos, base.setValue(WaystoneBlockBase.HALF, half), false);
            // 原生 BE 在区块完成并加载时初始化一次；上半块复用下半块身份。
            var data = new CompoundTag();
            data.putString("id", "DUMMY");
            data.putInt("x", pos.getX()); data.putInt("y", pos.getY()); data.putInt("z", pos.getZ());
            chunk.setBlockEntityNbt(data);
        }
    }

    private static void name(WaystoneInitializedEvent event) {
        var waystone = event.getWaystone();
        if (waystone.getOrigin() != WaystoneOrigin.VILLAGE
                || !(waystone instanceof MutableWaystone mutable)) return;
        var server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        var level = server.getLevel(waystone.getDimension());
        if (level == null) return;
        var generator = WorldPlanRuntime.generator(level).orElse(null);
        if (generator == null) return;
        var pos = waystone.getPos();
        var mine = generator.starterMine().cavern().orElse(null);
        if (mine != null && (pos.equals(mine.waystone()) || pos.equals(mine.waystone().above()))) {
            mutable.setName(Component.literal(mine.name()));
            return;
        }
        var city = generator.plan().capitalAt(pos.getX(), pos.getZ()).orElse(null);
        if (city == null) return;
        for (var station : city.bundle().waystones) {
            if (pos.getX() == city.x()+station.x() && pos.getY() == city.originY()+station.y()
                    && pos.getZ() == city.z()+station.z()) {
                // 延迟 BE 初始化不调用随机命名器；在首次注册回调中修改同一存档对象。
                mutable.setName(Component.literal(station.name()));
                return;
            }
        }
    }

    static boolean ensureDongtianStone(ServerLevel level, BlockPos preferred, List<BlockPos> fallbacks,
                                       String name, @Nullable ServerPlayer owner, boolean allowPlace) {
        var candidates = new ArrayList<BlockPos>(fallbacks.size() + 1);
        candidates.add(preferred);
        candidates.addAll(fallbacks);
        for (var pos : candidates) {
            if (!level.hasChunkAt(pos)) continue;
            var existing = WaystonesAPI.getWaystoneAt(level, pos)
                    .filter(stone -> stone.isValidInLevel(level));
            if (existing.isEmpty()) continue;
            var stone = existing.get();
            if (owner != null) {
                if (stone instanceof MutableWaystone mutable
                        && ("洞天浮岛".equals(stone.getName().getString()) || stone.getName().getString().isBlank())) {
                    mutable.setName(Component.literal(name));
                }
                WaystonesAPI.activateWaystone(owner, stone);
            }
            return true;
        }
        if (!allowPlace) return false;
        for (var pos : candidates) {
            if (!level.hasChunkAt(pos) || !level.isInWorldBounds(pos)
                    || !level.getWorldBorder().isWithinBounds(pos)) continue;
            if (!level.isEmptyBlock(pos) || !level.isEmptyBlock(pos.above())) continue;
            var floor = level.getBlockState(pos.below());
            if (floor.isAir() || !floor.getFluidState().isEmpty()
                    || floor.getCollisionShape(level, pos.below()).isEmpty()) continue;
            var placed = WaystonesAPI.placeWaystone(level, pos, WaystoneStyles.DEFAULT);
            if (placed.isEmpty()) continue;
            var stone = placed.get();
            if (stone instanceof MutableWaystone mutable) {
                mutable.setName(Component.literal(name));
            }
            if (owner != null) WaystonesAPI.activateWaystone(owner, stone);
            return true;
        }
        return false;
    }
}
