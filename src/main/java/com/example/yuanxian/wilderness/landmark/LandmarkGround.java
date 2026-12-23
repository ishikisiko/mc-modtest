package com.example.yuanxian.wilderness.landmark;

import com.example.yuanxian.worldplan.FieldBiomeLayout;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.tags.BlockTags;

/** 把占地整成作者画的地面，四周留一圈坡面接回原地形。只改当前生成的区块。 */
final class LandmarkGround {
    /** 占地外的坡面宽度。区块索引按这个宽度外扩。 */
    static final int SKIRT = 4;
    private static final int UNDERWATER_FILL = 4;
    /** 天然洞口掏穿地表时，向下找实底的深度。 */
    private static final int HOLLOW = 6;

    private LandmarkGround() {}

    static void grade(LandmarkLayout.Site site, FieldBiomeLayout terrain, LandmarkRules rules, ChunkAccess chunk) {
        var mode = site.form().terrain();
        if (mode == LandmarkRules.Terrain.LIFT) return;
        int pool = waterline(site, terrain);
        int cut = rules.terrain("maximum_terrain_cut"), fill = rules.terrain("maximum_foundation_depth");
        var here = chunk.getPos();
        int x0 = Math.max(site.origin().getX() - SKIRT, here.getMinBlockX());
        int z0 = Math.max(site.origin().getZ() - SKIRT, here.getMinBlockZ());
        int x1 = Math.min(site.maxX() + SKIRT, here.getMaxBlockX()), z1 = Math.min(site.maxZ() + SKIRT, here.getMaxBlockZ());
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
            int nearX = Math.clamp(x, site.origin().getX(), site.maxX());
            int nearZ = Math.clamp(z, site.origin().getZ(), site.maxZ());
            int away = (int) Math.round(Math.hypot(x - nearX, z - nearZ));
            var column = terrain.surface(x, z);
            if (away > SKIRT || column.lava()) continue;
            int actual = column.height();
            int waterline = mode == LandmarkRules.Terrain.LAND ? column.liquidY() : pool;
            boolean wet = actual < column.liquidY();
            int surface = site.surfaceAt(nearX, nearZ);
            int goal = goal(mode, surface, site.origin().getY(), away, actual, wet);
            // 选址按结构基准限制高差，画成土丘或溪床的列再加上它自己的高低。
            int deepest = mode == LandmarkRules.Terrain.LAND ? fill : fill + UNDERWATER_FILL;
            shape(chunk, x, z, actual, Math.clamp(goal, actual - cut + Math.min(surface, 0), actual + deepest + Math.max(surface, 0)),
                    away == 0, waterline);
        }
    }

    /**
     * 一列地面应整到的高度。水岸结构中，作者画成水面的列只在原地形露出水面时下挖一格；
     * 占地以外的列贴着边缘每远一格放宽一格，水面和岸坡互不侵占。
     */
    static int goal(LandmarkRules.Terrain mode, int surface, int base, int away, int actual, boolean wet) {
        int ground = base + surface;
        boolean submerged = mode == LandmarkRules.Terrain.SUBMERGED;
        if (!submerged && mode != LandmarkRules.Terrain.LAND && surface < 0) {
            return away == 0 && actual > base ? base - 1 : actual;
        }
        if (away == 0) return ground;
        if (wet != submerged) return actual;
        // 溪湾画到占地边缘时，紧邻一圈留出水岸，水不会漏到坡下。
        if (mode == LandmarkRules.Terrain.LAND && surface < 0) return Math.clamp(actual, base - away + 1, base + away);
        return Math.clamp(actual, ground - away, ground + away);
    }

    private static int waterline(LandmarkLayout.Site site, FieldBiomeLayout terrain) {
        return switch (site.form().terrain()) {
            case SHORE -> site.origin().getY();
            case SUBMERGED -> site.origin().getY() + 1;
            default -> terrain.surface(site.origin().getX() + site.width() / 2, site.origin().getZ() + site.depth() / 2).liquidY();
        };
    }

    private static void shape(ChunkAccess chunk, int x, int z, int actual, int height, boolean own, int waterline) {
        var at = new BlockPos.MutableBlockPos(x, actual, z);
        int bed = actual;
        while (bed > actual - HOLLOW && !firm(chunk.getBlockState(at.setY(bed - 1)))) bed--;
        // 占地以外的深洞保留原样，占地以内封住洞口。
        if (!own && bed == actual - HOLLOW) return;
        if (height == actual && bed == actual) return;
        BlockState cover = chunk.getBlockState(at.setY(actual));
        // 树已经长在这一列时，坡面绕开树脚。
        if (height < actual && cover.is(BlockTags.LOGS)) return;
        BlockState top = bed == actual ? chunk.getBlockState(at.setY(actual - 1)) : nearby(chunk, x, z, actual);
        BlockState body = top.is(BlockTags.DIRT) ? Blocks.DIRT.defaultBlockState() : top;
        BlockState open = Blocks.AIR.defaultBlockState(), water = Blocks.WATER.defaultBlockState();
        for (int y = bed; y < height; y++) chunk.setBlockState(at.setY(y), body, false);
        // 原来长在旧地面上的草和薄雪一并清走，高草有两格。
        for (int y = Math.min(actual, height); y <= Math.max(actual, height) + 1; y++) {
            if (y < height) continue;
            var state = chunk.getBlockState(at.setY(y));
            if (y < actual || !state.blocksMotion()) chunk.setBlockState(at, y < waterline ? water : open, false);
        }
        boolean flooded = height < waterline;
        chunk.setBlockState(at.setY(height - 1), flooded && top.is(BlockTags.DIRT) ? Blocks.DIRT.defaultBlockState() : top, false);
        if (!flooded && cover.is(Blocks.SNOW)) chunk.setBlockState(at.setY(height), cover, false);
    }

    private static boolean firm(BlockState state) {
        return state.blocksMotion() && !state.is(BlockTags.LOGS) && !state.is(BlockTags.LEAVES);
    }

    /** 洞口补面沿用旁边的地表。 */
    private static BlockState nearby(ChunkAccess chunk, int x, int z, int height) {
        var here = chunk.getPos();
        var at = new BlockPos.MutableBlockPos();
        for (int reach = 1; reach <= 4; reach++) for (int dx = -reach; dx <= reach; dx++) for (int dz = -reach; dz <= reach; dz++) {
            if (Math.max(Math.abs(dx), Math.abs(dz)) != reach || x + dx >> 4 != here.x || z + dz >> 4 != here.z) continue;
            for (int y = height + 1; y >= height - 2; y--) {
                BlockState state = chunk.getBlockState(at.set(x + dx, y, z + dz));
                if (!firm(state)) continue;
                if (!chunk.getBlockState(at.setY(y + 1)).blocksMotion()) return state;
                break;
            }
        }
        return Blocks.DIRT.defaultBlockState();
    }

    /** 桩脚和石墩接到水底，构件本身只画到浅水深度。 */
    static void anchor(ChunkAccess chunk, BlockPos foot, BlockState state, int depth) {
        for (int n = 1; n <= depth; n++) {
            BlockPos below = foot.below(n);
            if (chunk.getBlockState(below).blocksMotion()) return;
            chunk.setBlockState(below, soaked(chunk, below, state), false);
        }
    }

    /** 可含水构件插进原有水体时保留水源。陆上水洼里的构件已在模板中写明含水。 */
    static BlockState soaked(ChunkAccess chunk, BlockPos pos, BlockState state) {
        return waterside(state) && chunk.getFluidState(pos).isSourceOfType(Fluids.WATER)
                ? state.setValue(LandmarkBlock.Waterside.WATERLOGGED, true) : state;
    }

    static boolean waterside(BlockState state) {
        Block block = state.getBlock();
        return block instanceof LandmarkBlock.Waterside;
    }
}
