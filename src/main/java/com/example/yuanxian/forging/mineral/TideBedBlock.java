package com.example.yuanxian.forging.mineral;

import com.example.yuanxian.forging.ForgingMinerals;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.AmethystClusterBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** The non-portable bed remains below the harvestable, waterlogged cluster. */
public final class TideBedBlock extends Block {
    public TideBedBlock(Properties properties) {
        super(properties);
    }

    static boolean submerged(BlockGetter level, BlockPos pos) {
        return source(level.getBlockState(pos.above())) && source(level.getBlockState(pos.above(2)));
    }

    private static boolean source(BlockState state) {
        return state.is(Blocks.WATER) && state.getFluidState().isSource();
    }

    static BlockState cluster() {
        return ForgingMinerals.TIDE_CLUSTER.get().defaultBlockState()
                .setValue(AmethystClusterBlock.FACING, Direction.UP)
                .setValue(AmethystClusterBlock.WATERLOGGED, true);
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (random.nextInt(MineralRules.get().regrow_chance()) == 0 && submerged(level, pos)) {
            level.setBlockAndUpdate(pos.above(), cluster());
        }
    }
}
