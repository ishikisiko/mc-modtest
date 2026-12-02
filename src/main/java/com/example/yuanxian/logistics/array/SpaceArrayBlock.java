package com.example.yuanxian.logistics.array;

import com.example.yuanxian.spiritstone.SpiritStoneInterfaceContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

class SpaceArrayBlock extends Block {
    static final DirectionProperty FACING = BlockStateProperties.FACING;
    static final BooleanProperty FORMED = BooleanProperty.create("formed");
    private static final VoxelShape POST_SHAPE = Block.box(4.77, 0, 4.77, 11.23, 11.64, 11.23);
    private static final VoxelShape FOCUS_SHAPE = Block.box(4.09, 0, 4.09, 11.91, 13.73, 11.91);
    private final SpaceArrayContent.Part part;

    SpaceArrayBlock(SpaceArrayContent.Part part, Properties properties) {
        super(properties);
        this.part = part;
    }

    SpaceArrayContent.Part part() { return part; }

    private boolean control() { return part == SpaceArrayContent.Part.CORE || part == SpaceArrayContent.Part.FOCUS; }

    private SpaceArrayCoreEntity findCore(Level level, BlockPos pos) {
        BlockPos origin = part == SpaceArrayContent.Part.FOCUS ? pos.below() : pos;
        return level.getBlockEntity(origin) instanceof SpaceArrayCoreEntity core ? core : null;
    }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return switch (part) {
            case POST -> POST_SHAPE;
            case FOCUS -> FOCUS_SHAPE;
            default -> super.getShape(state, level, pos, ctx);
        };
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
            Player player, BlockHitResult hit) {
        if (!control() || !player.getMainHandItem().isEmpty() || player.isSpectator() || !player.mayBuild())
            return InteractionResult.PASS;
        if (player instanceof ServerPlayer server) {
            var core = findCore(level, pos);
            if (core != null) core.inspect(server);
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        if (!control() || player.isSpectator() || !player.mayBuild() || player.isShiftKeyDown()
                || !SpiritStoneInterfaceContent.accepts(stack)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!level.isClientSide()) {
            var core = findCore(level, pos);
            if (core == null) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            core.insertHeld(player, stack);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide());
    }

    static final class Core extends SpaceArrayBlock implements EntityBlock {
        Core(Properties properties) {
            super(SpaceArrayContent.Part.CORE, properties);
            registerDefaultState(defaultBlockState().setValue(FORMED, false));
        }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FORMED);
        }

        @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new SpaceArrayCoreEntity(pos, state);
        }

        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
            if (!(level instanceof ServerLevel server) || type != SpaceArrayContent.CORE.get()) return null;
            return (world, pos, current, entity) -> ((SpaceArrayCoreEntity) entity).tick(server, current);
        }

        @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
            if (!next.is(this) && !level.isClientSide() && level.getBlockEntity(pos) instanceof SpaceArrayCoreEntity core)
                core.dropContents();
            super.onRemove(state, level, pos, next, moved);
        }
    }

    static final class Cargo extends SpaceArrayBlock implements EntityBlock {
        Cargo(Properties properties) {
            super(SpaceArrayContent.Part.PORT, properties);
            registerDefaultState(defaultBlockState().setValue(FACING, Direction.SOUTH));
        }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING);
        }

        @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
            return defaultBlockState().setValue(FACING, context.getNearestLookingDirection().getOpposite());
        }

        @Override protected BlockState rotate(BlockState state, Rotation rotation) {
            return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
        }

        @Override protected BlockState mirror(BlockState state, Mirror mirror) {
            return state.setValue(FACING, mirror.mirror(state.getValue(FACING)));
        }

        @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new SpaceArrayCargoEntity(pos, state);
        }

        @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
            if (!next.is(this) && !level.isClientSide() && level.getBlockEntity(pos) instanceof SpaceArrayCargoEntity port) {
                port.dropPlugin();
            }
            super.onRemove(state, level, pos, next, moved);
        }
    }
}
