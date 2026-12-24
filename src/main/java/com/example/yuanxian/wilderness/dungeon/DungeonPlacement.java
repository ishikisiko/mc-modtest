package com.example.yuanxian.wilderness.dungeon;

import com.example.yuanxian.block.TreasureChestBlock;
import com.example.yuanxian.wilderness.WildernessRules;
import com.example.yuanxian.worldplan.FieldBiomeLayout;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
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
        boolean coastal = site.approach() != DungeonLayout.Approach.LAND;
        var cursor = new BlockPos.MutableBlockPos();
        int base = site.origin().getY();
        for (int dz = 0; dz < 16; dz++) for (int dx = 0; dx < 16; dx++) {
            int x = chunk.getPos().getMinBlockX() + dx, z = chunk.getPos().getMinBlockZ() + dz;
            var local = site.local(cursor.set(x,base,z));
            int offset = volume.offset(local.getX(),local.getZ());
            if (offset < 0 || volume.weight(offset) == 0) continue;
            int start = volume.start(offset), end = volume.end(offset);
            var surface = terrain.surface(x,z);
            int natural = surface.height();
            boolean wet = natural < surface.liquidY() && !surface.lava();
            int top = chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG,dx,dz) + 1;
            boolean core = volume.weight(offset) == 255;
            int floor = core ? base+start : slope(natural,surface.liquidY(),base+volume.ground(offset),
                    volume.weight(offset),coastal);
            if (!core && end == 0 && floor == natural) continue;
            // Fill under the cut face, including the tapered lower rim of the authored mountain.
            int bottom = Math.max(chunk.getMinBuildHeight(),Math.min(natural,floor) - foundation);
            for (int y = bottom; y < floor; y++) {
                BlockState state = Blocks.STONE.defaultBlockState();
                if (!core && y >= floor-3) {
                    if (wet && floor <= surface.liquidY()) state = Blocks.GRAVEL.defaultBlockState();
                    else state = y == floor-1 ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.DIRT.defaultBlockState();
                }
                put(chunk,cursor.set(x,y,z),state);
            }
            for (int y = floor; y < top; y++) {
                if (y >= base+start && y < base+end) continue;
                var block = wet && y < surface.liquidY() ? Blocks.WATER : Blocks.AIR;
                put(chunk,cursor.set(x,y,z),block.defaultBlockState());
            }
            int index = offset + 4;
            for (int y = start; y < end; y++, index += 2) {
                BlockState state = states[volume.state(index)];
                if (!core && state.isAir() && base+y < floor) continue;
                cursor.set(x,base+y,z);
                if (state.getBlock() instanceof TreasureChestBlock) {
                    var table = site.sharedTable(cursor);
                    if (table != null) {
                        placeShared(chunk,cursor.immutable(),state,table,level.getSeed());
                        continue;
                    }
                }
                put(chunk,cursor,state);
                if (state.getBlock() instanceof EntityBlock factory) {
                    var entity = factory.newBlockEntity(cursor.immutable(),state);
                    if (entity == null) throw new IllegalStateException("无法放置古迹箱体 " + cursor);
                    chunk.setBlockEntity(entity);
                }
            }
        }
        for (var wing : site.chambers().closed()) leaveRock(site, wing, chunk, cursor);
        DungeonSignals.place(site,chunk);
    }

    /** 空室也属于模板的显式空气，未抽到的支室连同入口整段回填，严格裁切在当前区块内。 */
    private static void leaveRock(DungeonLayout.Site site, DungeonRules.Wing wing, ChunkAccess chunk,
                                  BlockPos.MutableBlockPos cursor) {
        var bounds = wing.seal();
        BlockPos a = site.block(cursor.set(bounds.get(0), bounds.get(1), bounds.get(2)));
        BlockPos b = site.block(cursor.set(bounds.get(3), bounds.get(4), bounds.get(5)));
        var pos = chunk.getPos();
        int x0 = Math.max(pos.getMinBlockX(), Math.min(a.getX(), b.getX()));
        int x1 = Math.min(pos.getMaxBlockX(), Math.max(a.getX(), b.getX()));
        int z0 = Math.max(pos.getMinBlockZ(), Math.min(a.getZ(), b.getZ()));
        int z1 = Math.min(pos.getMaxBlockZ(), Math.max(a.getZ(), b.getZ()));
        for (int z = z0; z <= z1; z++) for (int x = x0; x <= x1; x++)
            for (int y = a.getY(); y <= b.getY(); y++) put(chunk, cursor.set(x,y,z), Blocks.TUFF.defaultBlockState());
    }

    // The template already has the correct rotation. Only this instance changes, never its shared palette.
    private static void placeShared(ChunkAccess chunk, BlockPos pos, BlockState template,
                                    ResourceLocation table, long seed) {
        var state = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING,template.getValue(ChestBlock.FACING));
        put(chunk,pos,state);
        var chest = new ChestBlockEntity(pos,state);
        long lootSeed = WildernessRules.mix(seed ^ pos.asLong());
        // Vanilla treats zero as an unspecified seed when the inventory is first read.
        chest.setLootTable(ResourceKey.create(Registries.LOOT_TABLE,table),lootSeed == 0 ? 1L : lootSeed);
        chunk.setBlockEntity(chest);
    }

    /** At a shoreline, dry and submerged columns share the same ramp above sea level. */
    static int slope(int natural, int sea, int target, int weight, boolean coastal) {
        float t = weight / 255f;
        if (target > sea && natural < target && (coastal || natural < sea)) {
            // Raising a dry sandbar from the outer edge leaves a cliff where it meets the seabed.
            if (t < .5f) return natural + Math.round(Math.max(0,sea-natural)*t*2);
            return Math.max(natural,sea + Math.round((target-sea)*(t*2-1)));
        }
        return natural + Math.round((target-natural)*t);
    }

    private static void put(ChunkAccess chunk, BlockPos pos, BlockState state) {
        if (chunk.getBlockState(pos) != state) chunk.setBlockState(pos,state,false);
    }
}
