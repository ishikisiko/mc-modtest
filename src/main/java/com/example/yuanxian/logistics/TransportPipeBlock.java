package com.example.yuanxian.logistics;

import com.mojang.serialization.MapCodec;
import java.util.function.UnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

class TransportPipeBlock extends Block {
    static final Direction[] DIRECTIONS = Direction.values();
    private static final VoxelShape[] PIPE_SHAPES = shapes(3.18);
    private static final VoxelShape[] INTERFACE_SHAPES = shapes(3.89);
    private static final VoxelShape[] DEVICE_ARMS = new VoxelShape[DIRECTIONS.length];

    static {
        for (Direction direction : DIRECTIONS) {
            DEVICE_ARMS[direction.ordinal()] = arm(direction, 4.46, 3.89);
        }
    }

    TransportPipeBlock(Properties properties) {
        super(properties);
        BlockState initial = defaultBlockState();
        for (Direction direction : DIRECTIONS) initial = initial.setValue(connection(direction), false);
        registerDefaultState(initial);
    }

    @Override protected MapCodec<? extends Block> codec() { return simpleCodec(TransportPipeBlock::new); }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        for (Direction direction : DIRECTIONS) builder.add(connection(direction));
    }

    static BooleanProperty connection(Direction direction) {
        return switch (direction) {
            case DOWN -> BlockStateProperties.DOWN;
            case UP -> BlockStateProperties.UP;
            case NORTH -> BlockStateProperties.NORTH;
            case SOUTH -> BlockStateProperties.SOUTH;
            case WEST -> BlockStateProperties.WEST;
            case EAST -> BlockStateProperties.EAST;
        };
    }

    static boolean joins(BlockState state, Direction side, BlockState neighbor) {
        return neighbor.getBlock() instanceof TransportPipeBlock
                && deviceSide(state) != side && deviceSide(neighbor) != side.getOpposite();
    }

    static Direction deviceSide(BlockState state) {
        return state.getBlock() instanceof LogisticsInterfaceBlock ? state.getValue(LogisticsInterfaceBlock.FACING) : null;
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return placement(context, defaultBlockState());
    }

    final BlockState placement(BlockPlaceContext context, BlockState state) {
        for (Direction direction : DIRECTIONS) {
            BlockPos neighborPos = context.getClickedPos().relative(direction);
            var level = context.getLevel();
            state = state.setValue(connection(direction),
                    level.hasChunkAt(neighborPos) && joins(state, direction, level.getBlockState(neighborPos)));
        }
        return state;
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbor,
                                     LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        return state.setValue(connection(direction), joins(state, direction, neighbor));
    }

    @Override protected BlockState rotate(BlockState state, Rotation rotation) {
        return remap(state, rotation::rotate);
    }

    @Override protected BlockState mirror(BlockState state, Mirror mirror) {
        return remap(state, mirror::mirror);
    }

    private static BlockState remap(BlockState state, UnaryOperator<Direction> directionMap) {
        BlockState rotated = state;
        for (Direction direction : DIRECTIONS) {
            rotated = rotated.setValue(connection(directionMap.apply(direction)), state.getValue(connection(direction)));
        }
        Direction deviceSide = deviceSide(state);
        return deviceSide == null ? rotated : rotated.setValue(LogisticsInterfaceBlock.FACING, directionMap.apply(deviceSide));
    }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        int mask = 0;
        for (Direction direction : DIRECTIONS) {
            if (state.getValue(connection(direction))) mask |= 1 << direction.ordinal();
        }
        Direction deviceSide = deviceSide(state);
        return deviceSide == null ? PIPE_SHAPES[mask] : Shapes.or(INTERFACE_SHAPES[mask], DEVICE_ARMS[deviceSide.ordinal()]);
    }

    private static VoxelShape[] shapes(double radius) {
        double lo = 8 - radius, hi = 8 + radius;
        VoxelShape[] shapes = new VoxelShape[1 << DIRECTIONS.length];
        for (int mask = 0; mask < shapes.length; mask++) {
            VoxelShape shape = Block.box(lo, lo, lo, hi, hi, hi);
            for (Direction direction : DIRECTIONS) {
                if ((mask & 1 << direction.ordinal()) != 0) shape = Shapes.or(shape, arm(direction, 3.18, radius));
            }
            shapes[mask] = shape;
        }
        return shapes;
    }

    private static VoxelShape arm(Direction direction, double radius, double centerRadius) {
        double lo = 8 - radius, hi = 8 + radius, near = 8 - centerRadius, far = 8 + centerRadius;
        return switch (direction) {
            case DOWN -> Block.box(lo, 0, lo, hi, near, hi);
            case UP -> Block.box(lo, far, lo, hi, 16, hi);
            case NORTH -> Block.box(lo, lo, 0, hi, hi, near);
            case SOUTH -> Block.box(lo, lo, far, hi, hi, 16);
            case WEST -> Block.box(0, lo, lo, near, hi, hi);
            case EAST -> Block.box(far, lo, lo, 16, hi, hi);
        };
    }
}
