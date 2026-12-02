package com.example.yuanxian.logistics;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;

final class LogisticsInterfaceBlock extends TransportPipeBlock implements EntityBlock {
    static final DirectionProperty FACING = BlockStateProperties.FACING;
    static final BooleanProperty EXTRACTING = BooleanProperty.create("extracting");

    LogisticsInterfaceBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(EXTRACTING, false));
    }

    @Override protected MapCodec<? extends Block> codec() { return simpleCodec(LogisticsInterfaceBlock::new); }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(FACING, EXTRACTING);
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return placement(context, defaultBlockState().setValue(FACING, context.getClickedFace().getOpposite()));
    }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new LogisticsInterfaceEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (!(level instanceof ServerLevel server) || type != LogisticsContent.INTERFACE_ENTITY.get()) return null;
        return (world, pos, current, entity) -> ((LogisticsInterfaceEntity) entity).tick(server, current);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty() || player.isSpectator() || !player.mayBuild()) return InteractionResult.PASS;
        if (!level.isClientSide()) {
            if (player instanceof ServerPlayer server && level.getBlockEntity(pos) instanceof LogisticsInterfaceEntity port) {
                if (player.isShiftKeyDown()) port.claimBuffer(player);
                else server.openMenu(new SimpleMenuProvider(
                        (id, inventory, owner) -> new LogisticsMenu(id, inventory, port),
                        Component.translatable("block.yuanxian.logistics_interface")));
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState replacement, boolean moved) {
        if (!replacement.is(this) && !level.isClientSide() && level.getBlockEntity(pos) instanceof LogisticsInterfaceEntity port) {
            port.dropContents();
        }
        super.onRemove(state, level, pos, replacement, moved);
    }
}
