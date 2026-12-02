package com.example.yuanxian.logistics.array;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;

final class SpaceArrayCargoAccess implements IItemHandler {
    private final Level level;
    private final BlockPos pos;
    private final Direction side;

    private SpaceArrayCargoAccess(Level level, BlockPos pos, Direction side) {
        this.level = level;
        this.pos = pos.immutable();
        this.side = side;
    }

    static IItemHandler get(Level level, BlockPos pos, BlockState state, Direction side) {
        return level.isClientSide() || side == null || !matches(state, side) ? null
                : new SpaceArrayCargoAccess(level, pos, side);
    }

    private static boolean matches(BlockState state, Direction side) {
        return state.getBlock() instanceof SpaceArrayBlock.Cargo && state.getValue(SpaceArrayBlock.FACING) == side;
    }

    private IItemHandler live(int slot) {
        if (slot < 0 || slot >= getSlots() || !level.hasChunkAt(pos) || !matches(level.getBlockState(pos), side)) return null;
        var core = SpaceArrayPattern.owner(level, pos);
        return core == null ? null : core.goods;
    }

    @Override public int getSlots() { return SpaceArrayCoreEntity.CARGO_SLOTS; }
    @Override public ItemStack getStackInSlot(int slot) {
        var handler = live(slot);
        return handler == null ? ItemStack.EMPTY : handler.getStackInSlot(slot).copy();
    }
    @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        var handler = live(slot);
        return handler == null ? stack : handler.insertItem(slot, stack, simulate);
    }
    @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
        var handler = live(slot);
        return handler == null ? ItemStack.EMPTY : handler.extractItem(slot, amount, simulate);
    }
    @Override public int getSlotLimit(int slot) {
        var handler = live(slot);
        return handler == null ? 0 : handler.getSlotLimit(slot);
    }
    @Override public boolean isItemValid(int slot, ItemStack stack) {
        var handler = live(slot);
        return handler != null && handler.isItemValid(slot, stack);
    }
}
