package com.example.yuanxian.wilderness.landmark;

import com.example.yuanxian.qianji.QianjiCatalog;
import com.example.yuanxian.qianji.QianjiComponentBlock;
import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;

/** 野外小结构的单格细构件。脚步声跟随该格的主要材质。 */
class LandmarkBlock extends QianjiComponentBlock {
    private final List<SoundType> sounds;
    private final MapCodec<? extends Block> codec;

    LandmarkBlock(QianjiCatalog.Bank bank, List<SoundType> sounds, Properties properties) {
        super(bank, properties);
        this.sounds = sounds;
        this.codec = simpleCodec(p -> create(bank, sounds, p));
    }

    /** 水岸和水下的构件，插在水中时保留水体。 */
    static final class Waterside extends LandmarkBlock implements SimpleWaterloggedBlock {
        static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;

        Waterside(QianjiCatalog.Bank bank, List<SoundType> sounds, Properties properties) {
            super(bank, sounds, properties);
            registerDefaultState(defaultBlockState().setValue(WATERLOGGED, false));
        }

        @Override
        LandmarkBlock create(QianjiCatalog.Bank bank, List<SoundType> sounds, Properties properties) {
            return new Waterside(bank, sounds, properties);
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(WATERLOGGED);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            boolean water = context.getLevel().getFluidState(context.getClickedPos()).isSourceOfType(Fluids.WATER);
            return super.getStateForPlacement(context).setValue(WATERLOGGED, water);
        }

        @Override
        protected FluidState getFluidState(BlockState state) {
            return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
        }

        @Override
        protected BlockState updateShape(BlockState state, Direction side, BlockState neighbor, LevelAccessor level,
                                         BlockPos pos, BlockPos neighborPos) {
            if (state.getValue(WATERLOGGED)) level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
            return super.updateShape(state, side, neighbor, level, pos, neighborPos);
        }
    }

    LandmarkBlock create(QianjiCatalog.Bank bank, List<SoundType> sounds, Properties properties) {
        return new LandmarkBlock(bank, sounds, properties);
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return codec;
    }

    @Override
    @SuppressWarnings("deprecation")
    protected SoundType getSoundType(BlockState state) {
        return sounds.get(state.getValue(SHAPE));
    }
}
