package com.example.yuanxian.golem;

import com.example.yuanxian.alchemy.array.AlchemyArrayBlock;
import com.example.yuanxian.alchemy.array.AlchemyArrayBlockEntity;
import com.example.yuanxian.forging.array.ForgingArrayBlock;
import com.example.yuanxian.forging.array.ForgingArrayBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

public final class GolemSocket extends Block {
    public GolemSocket(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
    }

    public static boolean cell(int x, int y, int z) { return x == 1 && y == -1 && z == 0; }

    public static BlockPos position(BlockPos root, Direction front) {
        return root.below().relative(front.getClockWise());
    }

    public static boolean matches(BlockState state, Direction front) {
        return state.getBlock() instanceof GolemSocket
                && state.getValue(BlockStateProperties.HORIZONTAL_FACING) == front;
    }

    static BlockEntity controller(Level level, BlockPos socket) {
        if (!level.hasChunkAt(socket)) return null;
        var state = level.getBlockState(socket);
        if (!(state.getBlock() instanceof GolemSocket)) return null;
        var facing = state.getValue(BlockStateProperties.HORIZONTAL_FACING);
        var root = socket.above().relative(facing.getCounterClockWise());
        if (!level.hasChunkAt(root)) return null;
        var entity = level.getBlockEntity(root);
        if (entity instanceof AlchemyArrayBlockEntity array
                && entity.getBlockState().getValue(AlchemyArrayBlock.FACING) == facing && array.freshCheck().formed()) return entity;
        if (entity instanceof ForgingArrayBlockEntity array
                && entity.getBlockState().getValue(ForgingArrayBlock.FACING) == facing && array.freshCheck().formed()) return entity;
        return null;
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(BlockStateProperties.HORIZONTAL_FACING);
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, context.getHorizontalDirection().getOpposite());
    }
    @Override protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(BlockStateProperties.HORIZONTAL_FACING, rotation.rotate(state.getValue(BlockStateProperties.HORIZONTAL_FACING)));
    }
    @Override protected BlockState mirror(BlockState state, Mirror mirror) {
        return rotate(state, mirror.getRotation(state.getValue(BlockStateProperties.HORIZONTAL_FACING)));
    }
}
