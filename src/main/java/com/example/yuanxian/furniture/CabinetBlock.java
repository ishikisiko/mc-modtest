package com.example.yuanxian.furniture;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 屋里的矮柜。造型沿用建材里的矮柜，柜门朝 FACING，上方摆着东西也能打开。 */
public final class CabinetBlock extends Block implements EntityBlock {
    public static final MapCodec<CabinetBlock> CODEC = simpleCodec(CabinetBlock::new);
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    /** 与 tools/architecture_kit/shapes.py 的 cabinet 相同，柜门朝南（+z）。 */
    private static final double[][] BOXES = {
            {0, 0, 1, 16, 2, 15}, {0, 2, 1, 16, 12, 14}, {0, 12, 1, 16, 14, 15}, {0, 14, 0, 16, 16, 16},
            {1, 3, 14, 7, 11, 15}, {9, 3, 14, 15, 11, 15}, {6, 7, 15, 10, 9, 16},
    };
    private static final VoxelShape SOUTH = shape(0), WEST = shape(1), NORTH = shape(2), EAST = shape(3);

    public CabinetBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    /** 按顺时针转 turn 次，与建材目录的转向公式一致。 */
    private static VoxelShape shape(int turn) {
        VoxelShape result = Shapes.empty();
        for (double[] b : BOXES) {
            double x = b[0], y = b[1], z = b[2], x1 = b[3], y1 = b[4], z1 = b[5];
            result = Shapes.or(result, switch (turn) {
                case 0 -> box(x, y, z, x1, y1, z1);
                case 1 -> box(16 - z1, y, x, 16 - z, y1, x1);
                case 2 -> box(16 - x1, y, 16 - z1, 16 - x, y1, 16 - z);
                default -> box(z, y, 16 - x1, z1, y1, 16 - x);
            });
        }
        return result.optimize();
    }

    @Override protected MapCodec<? extends Block> codec() { return CODEC; }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(FACING)) {
            case WEST -> WEST;
            case NORTH -> NORTH;
            case EAST -> EAST;
            default -> SOUTH;
        };
    }

    @Override protected boolean isPathfindable(BlockState state, PathComputationType type) { return false; }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new CabinetBlockEntity(pos, state); }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer server && level.getBlockEntity(pos) instanceof CabinetBlockEntity cabinet) {
            server.openMenu(cabinet);
            level.playSound(null, pos, SoundEvents.BARREL_OPEN, SoundSource.BLOCKS, 0.5F, 1.1F);
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
        if (!state.is(next.getBlock()) && !level.isClientSide() && level.getBlockEntity(pos) instanceof CabinetBlockEntity cabinet) {
            Containers.dropContents(level, pos, cabinet);
            cabinet.clearContent();
            level.updateNeighbourForOutputSignal(pos, this);
        }
        super.onRemove(state, level, pos, next, moved);
    }

    @Override protected boolean hasAnalogOutputSignal(BlockState state) { return true; }

    @Override protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return AbstractContainerMenu.getRedstoneSignalFromBlockEntity(level.getBlockEntity(pos));
    }
}
