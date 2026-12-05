package com.example.yuanxian.talisman.array;

import com.example.yuanxian.talisman.array.TalismanArrayLayout.Part;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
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
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public class TalismanArrayBlock extends Block {
    public static final net.minecraft.world.level.block.state.properties.DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    static final net.minecraft.world.level.block.state.properties.BooleanProperty OUTPUT =
            net.minecraft.world.level.block.state.properties.BooleanProperty.create("output");
    private final Part role;

    TalismanArrayBlock(Part role, Properties props) {
        super(props);
        this.role = role;
    }

    public Part role() { return role; }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return TalismanArrayPattern.shape(level, pos, role);
    }

    @Override protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState previous, boolean moved) {
        super.onPlace(state, level, pos, previous, moved);
        if (state.getBlock() != previous.getBlock()) TalismanArrayPattern.componentChanged(level, pos);
    }

    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
        super.onRemove(state, level, pos, next, moved);
        if (state.getBlock() != next.getBlock() || (state.hasProperty(FACING) && state.getValue(FACING) != next.getValue(FACING)))
            TalismanArrayPattern.componentChanged(level, pos);
    }

    static class Oriented extends TalismanArrayBlock implements EntityBlock {
        Oriented(Part role, Properties props) {
            super(role, props);
            registerDefaultState(defaultBlockState().setValue(FACING, Direction.SOUTH));
        }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING);
        }

        @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) {
            return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
        }

        @Override protected BlockState rotate(BlockState state, Rotation rotation) {
            return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
        }

        @Override protected BlockState mirror(BlockState state, Mirror mirror) {
            return state.rotate(mirror.getRotation(state.getValue(FACING)));
        }

        @Override public BlockEntity newBlockEntity(BlockPos p, BlockState state) {
            return role() == Part.CORE ? new TalismanArrayEntity(p, state) : new TalismanArrayPort(p, state);
        }

        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
            if (!(level instanceof ServerLevel server) || type != TalismanArrayContent.CORE.get()) return null;
            return (world, pos, current, entity) -> ((TalismanArrayEntity) entity).tick(server);
        }

        @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                                              Player player, BlockHitResult hit) {
            if (player.isSpectator() || !player.mayBuild() || !level.mayInteract(player, pos)) return InteractionResult.PASS;
            if (player instanceof ServerPlayer server) {
                if (level.getBlockEntity(pos) instanceof TalismanArrayEntity core) server.openMenu(core);
                if (level.getBlockEntity(pos) instanceof TalismanArrayPort port) server.openMenu(port);
            }
            return InteractionResult.sidedSuccess(level.isClientSide());
        }

        @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
            if (!next.is(this) && !level.isClientSide() && !com.example.yuanxian.arrayterminal.ArrayRecovery.staged(level, pos) && level.getBlockEntity(pos) instanceof TalismanArrayEntity core) {
                for (var stack : core.drain()) Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), stack);
            }
            super.onRemove(state, level, pos, next, moved);
        }
    }

    static final class PortBlock extends Oriented {
        PortBlock(Properties props) {
            super(Part.PORT, props);
            registerDefaultState(defaultBlockState().setValue(OUTPUT, false));
        }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(OUTPUT);
        }
    }

}
