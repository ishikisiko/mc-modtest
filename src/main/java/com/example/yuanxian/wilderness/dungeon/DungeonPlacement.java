package com.example.yuanxian.wilderness.dungeon;

import com.example.yuanxian.worldplan.FieldBiomeLayout;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;

/** Only writes the FEATURES chunk. The entrance and basement use the same vertical origin as the chest index. */
public final class DungeonPlacement {
    private DungeonPlacement() {}

    public static void place(DungeonLayout layout, FieldBiomeLayout terrain, WorldGenLevel level, ChunkAccess chunk) {
        var site = layout.chunk(chunk.getPos());
        if (site == null) return;
        var volume = layout.rules().volume(site.form());
        var states = volume.states(level.registryAccess(),site.rotation());
        int foundation = layout.rules().placement().foundation();
        var cursor = new BlockPos.MutableBlockPos();
        int base = site.origin().getY();
        for (int dz = 0; dz < 16; dz++) for (int dx = 0; dx < 16; dx++) {
            int x = chunk.getPos().getMinBlockX() + dx, z = chunk.getPos().getMinBlockZ() + dz;
            var local = site.local(cursor.set(x,base,z));
            int offset = volume.offset(local.getX(),local.getZ());
            if (offset < 0 || volume.weight(offset) == 0) continue;
            int start = volume.start(offset), end = volume.end(offset);
            int natural = terrain.height(x,z);
            int top = chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG,dx,dz) + 1;
            boolean core = volume.weight(offset) == 255;
            int floor = core ? base+start : natural + Math.round(
                    (base + volume.ground(offset) - natural) * volume.weight(offset) / 255f);
            if (!core && end == 0 && floor == natural) continue;
            // Fill under the cut face, including the tapered lower rim of the authored mountain.
            int bottom = Math.max(chunk.getMinBuildHeight(),Math.min(natural,floor) - foundation);
            for (int y = bottom; y < floor; y++) {
                BlockState state = Blocks.STONE.defaultBlockState();
                if (!core && y >= floor-3) {
                    state = y == floor-1 ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.DIRT.defaultBlockState();
                }
                put(chunk,cursor.set(x,y,z),state);
            }
            for (int y = floor; y < top; y++) {
                if (y < base+start || y >= base+end) put(chunk,cursor.set(x,y,z),Blocks.AIR.defaultBlockState());
            }
            int index = offset + 4;
            for (int y = start; y < end; y++, index += 2) {
                BlockState state = states[volume.state(index)];
                if (!core && state.isAir() && base+y < floor) continue;
                put(chunk,cursor.set(x,base+y,z),state);
                if (state.getBlock() instanceof EntityBlock factory) {
                    var entity = factory.newBlockEntity(cursor.immutable(),state);
                    if (entity == null) throw new IllegalStateException("无法放置古迹箱体 " + cursor);
                    chunk.setBlockEntity(entity);
                }
            }
        }
        DungeonSignals.place(site,chunk);
    }

    private static void put(ChunkAccess chunk, BlockPos pos, BlockState state) {
        if (chunk.getBlockState(pos) != state) chunk.setBlockState(pos,state,false);
    }
}
