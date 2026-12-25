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
    /** 索道站台外侧留平的宽度。 */
    static final int APRON = 2;
    /** 天然洞口掏穿地表时，向下找实底的深度。 */
    private static final int HOLLOW = 6;

    private LandmarkGround() {}

    static void grade(LandmarkLayout.Site site, FieldBiomeLayout terrain, LandmarkRules rules, ChunkAccess chunk) {
        var mode = site.form().terrain();
        boolean chasm = mode == LandmarkRules.Terrain.CHASM;
        boolean naturalPool = chasm || mode == LandmarkRules.Terrain.FROZEN_SHORE;
        int pool = waterline(site, terrain);
        var here = chunk.getPos();
        int x0 = Math.max(site.origin().getX() - SKIRT, here.getMinBlockX());
        int z0 = Math.max(site.origin().getZ() - SKIRT, here.getMinBlockZ());
        int x1 = Math.min(site.maxX() + SKIRT, here.getMaxBlockX()), z1 = Math.min(site.maxZ() + SKIRT, here.getMaxBlockZ());
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
            var column = terrain.surface(x, z);
            int away = away(site, x, z);
            if (away > SKIRT || column.lava() != chasm) continue;
            // 冰船、铁索桥的模板自带冰壳和桥台。只整干岸，保留周围冰盖和桥下的天然熔岩。
            if (naturalPool && column.height() < column.liquidY()) continue;
            int height = settled(site, rules, x, z, away, column);
            int waterline = switch (mode) {
                case LAND, LIFT -> column.liquidY();
                case FROZEN_SHORE, CHASM -> height;
                default -> pool;
            };
            shape(chunk, x, z, column.height(), height, away == 0, waterline);
        }
    }

    /** 到占地边缘的距离，占地以内为零。索道只管两座站台，中间的崖面算在范围以外。 */
    static int away(LandmarkLayout.Site site, int x, int z) {
        if (site.form().terrain() == LandmarkRules.Terrain.LIFT) {
            var at = site.local(x, z);
            var pad = landing(site.form(), at);
            return pad == null ? SKIRT + 1 : (int) Math.round(Math.hypot(
                    at.getX() - Math.clamp(at.getX(), pad.minX(), pad.maxX()), at.getZ() - Math.clamp(at.getZ(), pad.minZ(), pad.maxZ())));
        }
        return (int) Math.round(Math.hypot(x - Math.clamp(x, site.origin().getX(), site.maxX()),
                z - Math.clamp(z, site.origin().getZ(), site.maxZ())));
    }

    /** 一列地面整地后的高度。选址和施工共用，规划时核对的坡面就是最后修出来的坡面。 */
    static int settled(LandmarkLayout.Site site, LandmarkRules rules, int x, int z, int away, FieldBiomeLayout.Column column) {
        var mode = site.form().terrain();
        int actual = column.height(), base = site.origin().getY();
        int cut = rules.terrain("maximum_terrain_cut"), fill = rules.terrain("maximum_foundation_depth");
        boolean wet = actual < column.liquidY();
        if (away > SKIRT) return actual;
        if (mode == LandmarkRules.Terrain.LIFT) {
            var at = site.local(x, z);
            var pad = landing(site.form(), at);
            int goal = landingGoal(pad, at.getX(), base, away, actual, wet);
            // 够不着的列保持原样，崖壁上不留半截土台。
            return goal < actual - cut || goal > actual + fill ? actual : goal;
        }
        int surface = site.surfaceAt(Math.clamp(x, site.origin().getX(), site.maxX()), Math.clamp(z, site.origin().getZ(), site.maxZ()));
        if (mode == LandmarkRules.Terrain.CHASM && surface < 0) {
            // 干岸伸到桥孔里时，仅削去高出桥台轮廓的岩石，最低削到熔岩面。
            int bank = Math.max(base + surface, site.marker("lava").getY() + 1);
            return away == 0 ? Math.min(actual, bank) : actual;
        }
        int goal = goal(mode, surface, base, away, actual, wet);
        // 选址按结构基准限制高差，画成土丘或溪床的列再加上它自己的高低。
        int deepest = mode == LandmarkRules.Terrain.LAND ? fill : fill + UNDERWATER_FILL;
        return Math.clamp(goal, actual - cut + Math.min(surface, 0), actual + deepest + Math.max(surface, 0));
    }

    /** 管着这一列的站台。站台朝索道一侧的崖面不归任何站台。 */
    private static LandmarkRules.Landing landing(LandmarkRules.Form form, BlockPos at) {
        for (var pad : form.landings()) if (pad.west() ? at.getX() <= pad.maxX() : at.getX() >= pad.minX()) return pad;
        return null;
    }

    /** 站台外侧先留两格平地，再每远一格放宽一格。上站悬出崖沿，檐下和两旁只削不填。 */
    static int landingGoal(LandmarkRules.Landing pad, int x, int base, int away, int actual, boolean wet) {
        int ground = base + pad.y(), slack = Math.max(0, away - APRON);
        boolean outside = pad.west() ? x < pad.minX() : x > pad.maxX();
        if (pad.y() > 0 && !outside) return Math.min(actual, ground + slack);
        if (away > 0 && wet) return actual;
        return Math.clamp(actual, ground - slack, ground + slack);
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
