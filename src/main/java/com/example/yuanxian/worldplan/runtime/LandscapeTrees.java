package com.example.yuanxian.worldplan.runtime;

import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.BambooStalkBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BambooLeaves;
import net.minecraft.world.level.levelgen.feature.configurations.TreeConfiguration;
import net.minecraft.world.level.levelgen.feature.foliageplacers.FoliagePlacer;
import net.minecraft.world.level.levelgen.feature.trunkplacers.MegaJungleTrunkPlacer;

/** 只替换规划世界中已登记树种的树干和树冠。选址、蜂巢、藤蔓、可可和相邻叶距更新由原版继续处理。 */
public final class LandscapeTrees {
    private static final Rotation[] TURNS = Rotation.values();
    private LandscapeTrees() {}

    public static boolean place(WorldGenLevel level, RandomSource random, BlockPos origin,
                                BiConsumer<BlockPos, BlockState> trunk, FoliagePlacer.FoliageSetter foliage,
                                TreeConfiguration config) {
        if (!(level.getLevel().getChunkSource().getGenerator() instanceof PlannedChunkGenerator generator)) return false;
        String kind = generator.treeKind(level, config);
        if (kind == null || !level.getBlockState(origin.below()).is(BlockTags.DIRT)) return false;
        // 单株丛林树苗不长出四格粗的榕树。水中的红树继续按原版生成水下根系。
        if (level instanceof ServerLevel && kind.equals("jungle") && !(config.trunkPlacer instanceof MegaJungleTrunkPlacer))
            return false;
        TreeForms forms = TreeForms.get();
        int turn = random.nextInt(4);
        if (level instanceof WorldGenRegion && kind.equals("oak") && random.nextFloat() < forms.mapleShare
                && generator.sample(origin.getX(), origin.getZ()).regionId().equals("donghuang")) {
            kind = "maple";
        }
        if (level instanceof WorldGenRegion && kind.equals("spruce")) {
            int slope = cliff(level, origin, forms.cliffDrop);
            if (slope >= 0) {
                turn = slope;
                kind = "cliff";
            }
        }
        var choices = forms.choices(kind);
        var form = choices.get(random.nextInt(choices.size()));
        boolean thick = kind.equals("dark_oak") || kind.equals("jungle");
        // 围绕粗干中心旋转，保持四棵树苗的位置。预检和写入共用同一个旋转原点。
        var anchor = thick ? switch (turn) {
            case 1 -> origin.east();
            case 2 -> origin.east().south();
            case 3 -> origin.south();
            default -> origin;
        } : origin;
        for (var cells : form.sizes()) {
            if (!fits(level, anchor, TURNS[turn], cells)) continue;
            for (var cell : cells) {
                var pos = anchor.offset(cell.offset().rotate(TURNS[turn]));
                if (cell.leaf()) {
                    foliage.set(pos, cell.state());
                } else {
                    if (cell.offset().getY() == 0) {
                        var soil = pos.below();
                        if (config.forceDirt || level.getBlockState(soil).is(Blocks.GRASS_BLOCK))
                            trunk.accept(soil, config.dirtProvider.getState(random, soil));
                    }
                    trunk.accept(pos, cell.state());
                }
            }
            return true;
        }
        return false;
    }

    static boolean fits(WorldGenLevel level, BlockPos anchor, Rotation turn, List<TreeForms.Cell> cells) {
        for (var cell : cells) {
            BlockPos pos = anchor.offset(cell.offset().rotate(turn));
            if (level.isOutsideBuildHeight(pos) || !WorldPlanGuard.insideSlice(level, pos)) return false;
            if (level instanceof WorldGenRegion region) {
                if (region.getCenter().getChessboardDistance(pos.getX() >> 4, pos.getZ() >> 4) > 1) return false;
            } else if (!level.hasChunkAt(pos) || !level.ensureCanWrite(pos)) return false;
            var old = level.getBlockState(pos);
            if (!old.isAir() && (!old.is(BlockTags.REPLACEABLE_BY_TREES) || old.hasBlockEntity()
                    || !old.getFluidState().isEmpty() || old.hasProperty(LeavesBlock.PERSISTENT)
                    && (old.getValue(LeavesBlock.PERSISTENT) || old.getBlock().getClass() != LeavesBlock.class)))
                return false;
            if (!cell.leaf() && cell.offset().getY() == 0 && !level.getBlockState(pos.below()).is(BlockTags.DIRT))
                return false;
        }
        return true;
    }

    private static int cliff(WorldGenLevel level, BlockPos root, int drop) {
        for (int turn = 0; turn < TURNS.length; turn++) {
            var edge = root.relative(TURNS[turn].rotate(Direction.EAST), 3);
            if (level.isEmptyBlock(edge.below()) && level.isEmptyBlock(edge.below(drop))) return turn;
        }
        return -1;
    }

    /** 保留原版竹林的疏密、随机竿高、灰化土和顶端生长状态，只在本次新生的竹竿中段加叶。 */
    public static void bambooLeaves(WorldGenRegion level, BlockPos root, RandomSource random) {
        int height = 0;
        while (true) {
            var state = WorldPlanVegetationPlacement.stagedState(level, root.above(height));
            if (state == null || !state.is(Blocks.BAMBOO)) break;
            height++;
        }
        var forms = TreeForms.get();
        for (int y = height - 5; y > height * forms.firstBambooLeaf; y -= 2) {
            if (random.nextFloat() < forms.bambooLeafChance) {
                var pos = root.above(y);
                level.setBlock(pos, level.getBlockState(pos).setValue(BambooStalkBlock.LEAVES, BambooLeaves.SMALL), 2);
            }
        }
    }
}
