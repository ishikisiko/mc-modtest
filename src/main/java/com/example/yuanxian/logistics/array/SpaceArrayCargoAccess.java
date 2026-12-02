package com.example.yuanxian.logistics.array;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;

final class SpaceArrayCargoAccess implements IItemHandler {
    private record Access(SpaceArrayCargoEntity port, IItemHandler goods) {}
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

    private Access live(int slot) {
        if (slot < 0 || slot >= getSlots() || !level.hasChunkAt(pos) || !matches(level.getBlockState(pos), side)) return null;
        if (!(level.getBlockEntity(pos) instanceof SpaceArrayCargoEntity port)) return null;
        var core = SpaceArrayPattern.owner(level, pos);
        return core == null ? null : new Access(port, core.goods);
    }

    @Override public int getSlots() { return SpaceArrayCoreEntity.CARGO_SLOTS; }
    @Override public ItemStack getStackInSlot(int slot) {
        var access = live(slot);
        return access == null ? ItemStack.EMPTY : access.goods().getStackInSlot(slot).copy();
    }
    @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        var access = live(slot);
        return acceptsInput(access, slot, stack) ? access.goods().insertItem(slot, stack, simulate) : stack;
    }
    @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
        var access = live(slot);
        if (access == null || access.port().mode() == SpaceArrayCargoEntity.INPUT) return ItemStack.EMPTY;
        var stack = access.goods().getStackInSlot(slot);
        return !stack.isEmpty() && access.port().accepts(stack)
                ? access.goods().extractItem(slot, amount, simulate) : ItemStack.EMPTY;
    }
    @Override public int getSlotLimit(int slot) {
        var access = live(slot);
        return access == null ? 0 : access.goods().getSlotLimit(slot);
    }
    @Override public boolean isItemValid(int slot, ItemStack stack) {
        return acceptsInput(live(slot), slot, stack);
    }

    private static boolean acceptsInput(Access access, int slot, ItemStack stack) {
        return access != null && access.port().mode() != SpaceArrayCargoEntity.OUTPUT
                && access.port().accepts(stack) && access.goods().isItemValid(slot, stack);
    }
}
