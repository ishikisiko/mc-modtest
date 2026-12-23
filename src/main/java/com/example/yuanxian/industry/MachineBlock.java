package com.example.yuanxian.industry;

import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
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
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;

public final class MachineBlock extends Block implements EntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final IntegerProperty PART = IntegerProperty.create("part", 0, 2);
    final IndustryRules.Machine spec;

    MachineBlock(Properties props, IndustryRules.Machine spec) {
        super(props);
        this.spec = spec;
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(PART, 0));
    }

    @Override protected MapCodec<? extends Block> codec() { return simpleCodec(p -> new MachineBlock(p, spec)); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(FACING, PART); }
    @Override protected BlockState rotate(BlockState state, Rotation rotation) { return state.setValue(FACING, rotation.rotate(state.getValue(FACING))); }
    @Override protected BlockState mirror(BlockState state, Mirror mirror) { return state.rotate(mirror.getRotation(state.getValue(FACING))); }

    BlockPos offset(BlockPos pos, Direction front, int amount) {
        return pos.relative(spec.horizontal() ? front.getClockWise() : Direction.UP, amount);
    }

    static MachineEntity root(Level level, BlockPos pos) {
        if (!level.hasChunkAt(pos)) return null;
        var state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof MachineBlock block)) return null;
        var base = block.offset(pos, state.getValue(FACING), -state.getValue(PART));
        if (!level.hasChunkAt(base) || !(level.getBlockEntity(base) instanceof MachineEntity machine)) return null;
        return machine.getBlockState().is(block) && machine.getBlockState().getValue(FACING) == state.getValue(FACING)
                ? machine : null;
    }

    public static boolean mayReuse(ServerPlayer player, BlockPos pos) {
        var existing = root(player.level(), pos);
        return existing != null && existing.ownedBy(player) && !existing.busy();
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        var state = defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
        var level = ctx.getLevel();
        for (int i = 1; i < spec.size(); i++) {
            var pos = offset(ctx.getClickedPos(), state.getValue(FACING), i);
            if (!level.hasChunkAt(pos) || !level.getWorldBorder().isWithinBounds(pos) || level.isOutsideBuildHeight(pos)
                    || !level.getBlockState(pos).isAir() || !level.isUnobstructed(state, pos, net.minecraft.world.phys.shapes.CollisionContext.empty())
                    || ctx.getPlayer() instanceof ServerPlayer player && (!level.mayInteract(player, pos)
                    || !player.mayUseItemAt(pos, ctx.getClickedFace(), ctx.getItemInHand()))) return null;
        }
        return state;
    }

    @Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity actor, ItemStack stack) {
        if (level.isClientSide()) return;
        for (int i = 1; i < spec.size(); i++)
            level.setBlock(offset(pos, state.getValue(FACING), i), state.setValue(PART, i), UPDATE_ALL);
        if (actor instanceof ServerPlayer player && root(level, pos) != null) root(level, pos).placed(player);
    }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(PART) == 0 ? new MachineEntity(pos, state) : null;
    }

    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (!(level instanceof ServerLevel server) || type != IndustryContent.ENTITY.get()) return null;
        return (world, pos, current, entity) -> ((MachineEntity) entity).tick(server);
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                                         Player player, BlockHitResult hit) {
        var machine = root(level, pos);
        if (player instanceof ServerPlayer server && machine != null && machine.canUse(server)) {
            if (server.isShiftKeyDown()) machine.quick(server, InteractionHand.MAIN_HAND);
            else server.openMenu(machine);
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                                        Player player, InteractionHand hand, BlockHitResult hit) {
        if (stack.getItem() instanceof WorkshopBlueprint) return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        if (!player.isShiftKeyDown()) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        var machine = root(level, pos);
        if (player instanceof ServerPlayer server && machine != null && machine.canUse(server)) machine.quick(server, hand);
        return ItemInteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        if (state.getValue(PART) != 0) return List.of();
        var stack = new ItemStack(this);
        if (params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof MachineEntity machine && machine.packed())
            machine.saveToItem(stack, params.getLevel().registryAccess());
        return List.of(stack);
    }

    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState replacement, boolean moved) {
        if (!level.isClientSide() && !level.restoringBlockSnapshots && !replacement.is(this)) {
            var facing = state.getValue(FACING);
            int index = state.getValue(PART);
            var anchor = offset(pos, facing, -index);
            if (index != 0) {
                if (root(level, anchor) != null && level.getBlockState(anchor) == state.setValue(PART, 0))
                    level.destroyBlock(anchor, true);
            } else {
                for (int i = 1; i < spec.size(); i++) {
                    var part = offset(anchor, facing, i);
                    if (level.hasChunkAt(part) && level.getBlockState(part) == state.setValue(PART, i))
                        level.removeBlock(part, false);
                }
            }
        }
        super.onRemove(state, level, pos, replacement, moved);
    }
}
