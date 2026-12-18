package com.example.yuanxian.worldplan.roads;

import com.example.yuanxian.worldplan.roads.RoadPlan.Fixture;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

final class RoadHubStoneBlock extends Block {
    private static final MapCodec<RoadHubStoneBlock> CODEC = simpleCodec(RoadHubStoneBlock::new);
    static final EnumProperty<Fixture> CARVING = EnumProperty.create("carving", Fixture.class,
            Fixture.BOLLARD, Fixture.WALL_X, Fixture.WALL_Z, Fixture.BENCH_X, Fixture.BENCH_Z);

    RoadHubStoneBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(CARVING, Fixture.BOLLARD));
    }

    @Override protected MapCodec<? extends Block> codec() { return CODEC; }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(CARVING);
    }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return RoadFittings.shape(state.getValue(CARVING).getSerializedName());
    }

    @Override protected BlockState rotate(BlockState state, Rotation rotation) {
        if (rotation == Rotation.NONE || rotation == Rotation.CLOCKWISE_180) return state;
        return state.setValue(CARVING, switch (state.getValue(CARVING)) {
            case BENCH_X -> Fixture.BENCH_Z;
            case BENCH_Z -> Fixture.BENCH_X;
            case WALL_X -> Fixture.WALL_Z;
            case WALL_Z -> Fixture.WALL_X;
            default -> Fixture.BOLLARD;
        });
    }

    @Override protected BlockState updateShape(BlockState state, Direction side, BlockState neighbor,
                                                LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        if (side == Direction.DOWN && !neighbor.isFaceSturdy(level, neighborPos, Direction.UP))
            return Blocks.AIR.defaultBlockState();
        return super.updateShape(state, side, neighbor, level, pos, neighborPos);
    }
}
