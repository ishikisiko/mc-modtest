package com.example.yuanxian.worldplan.wonder;

import com.example.yuanxian.worldplan.runtime.WorldPlanGuard;
import com.example.yuanxian.worldplan.runtime.WorldPlanVegetationPlacement;
import com.mojang.brigadier.StringReader;
import java.util.ArrayList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;

/** 装饰阶段写入，只碰当前区块。噪声阶段已按同一份地面把山体填实。 */
public final class HeavenStairPlacement {
    private record Palette(HeavenStairModel model, Rotation rotation, BlockState[] states) {}
    private record Root(BlockPos pos, ResourceLocation feature) {}
    private static volatile Palette palette;

    private HeavenStairPlacement() {}

    public static boolean touches(HeavenStair stair, ChunkAccess chunk) {
        var pos = chunk.getPos();
        return stair != null && stair.intersects(pos.getMinBlockX(), pos.getMinBlockZ(), pos.getMaxBlockX(), pos.getMaxBlockZ(), 0);
    }

    public static void place(HeavenStair stair, WorldGenLevel level, ChunkAccess chunk, ChunkGenerator generator) {
        if (!touches(stair, chunk)) return;
        var model = stair.model();
        var states = states(level.registryAccess().lookupOrThrow(Registries.BLOCK), model, Rotation.values()[stair.rotation()]);
        var at = new BlockPos.MutableBlockPos();
        int base = stair.baseY();
        var roots = new ArrayList<Root>();
        for (int dz = 0; dz < 16; dz++) for (int dx = 0; dx < 16; dx++) {
            int x = chunk.getPos().getMinBlockX() + dx, z = chunk.getPos().getMinBlockZ() + dz;
            int lx = stair.localX(x, z), lz = stair.localZ(x, z), field = model.field(lx, lz);
            if (field < 0 || model.edge(field) < HeavenStairModel.INSIDE) continue;
            int column = model.column(lx, lz), ground = base + model.ground(field), y = base + model.start(column);
            boolean soft = stair.soft(field, column);
            var tree = model.trees.get(column);
            if (tree != null) roots.add(new Root(new BlockPos(x, base + tree.y(), z), tree.feature()));
            for (int n = model.runs(column), offset = model.offset(column); n > 0; n--, offset += 3) {
                var state = states[model.state(offset)];
                for (int end = y + model.length(offset); y < end; y++) {
                    at.set(x, y, z);
                    var before = chunk.getBlockState(at);
                    if (before == state || soft && y >= ground && (state.isAir() || !before.isAir())) continue;
                    if (before.hasBlockEntity()) chunk.removeBlockEntity(at);
                    chunk.setBlockState(at, state, false);
                }
            }
            if (soft) continue;
            for (int top = chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG, dx, dz) + 1; y < top; y++) {
                at.set(x, y, z);
                if (!chunk.getBlockState(at).isAir()) chunk.setBlockState(at, Blocks.AIR.defaultBlockState(), false);
            }
        }
        if (roots.isEmpty()) return;
        // 山体在装饰阶段才落砖。只接受整株都能长在当前已完工区块里的树，邻区块以后施工不会截掉树冠。
        var pos = chunk.getPos();
        var bounds = new BoundingBox(pos.getMinBlockX(), chunk.getMinBuildHeight(), pos.getMinBlockZ(),
                pos.getMaxBlockX(), chunk.getMaxBuildHeight()-1, pos.getMaxBlockZ());
        try (var scope = WorldPlanGuard.ownSlice(level, bounds)) {
            for (var root : roots) WorldPlanVegetationPlacement.plant(level, chunk, generator, root.pos(), root.feature());
        }
    }

    /** 注册表在生成器解码时还不可用，第一次施工再解析。 */
    private static synchronized BlockState[] states(HolderLookup<Block> blocks, HeavenStairModel model, Rotation rotation) {
        var known = palette;
        if (known != null && known.model == model && known.rotation == rotation) return known.states;
        var states = new BlockState[model.palette.size()];
        for (int i = 0; i < states.length; i++) {
            String key = model.palette.get(i);
            try {
                states[i] = BlockStateParser.parseForBlock(blocks, new StringReader(key), false).blockState().rotate(rotation);
            } catch (Exception e) {
                throw new IllegalArgumentException("无效的通天之阶方块 " + key, e);
            }
        }
        palette = new Palette(model, rotation, states);
        return states;
    }
}
