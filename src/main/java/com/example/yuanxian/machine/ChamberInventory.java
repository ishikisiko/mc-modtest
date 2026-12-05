package com.example.yuanxian.machine;

import java.util.function.IntPredicate;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import net.neoforged.neoforge.items.wrapper.InvWrapper;

/** Exposes selected controller slots without creating a second inventory. */
public record ChamberInventory(IItemHandlerModifiable backing, IntPredicate visible, int... slots)
        implements IItemHandlerModifiable {

    public ChamberInventory(Container backing, IntPredicate visible, int... slots) {
        this(new InvWrapper(backing), visible, slots);
    }

    public ChamberInventory(Container backing, int... slots) { this(backing, slot -> true, slots); }

    private boolean valid(int slot) { return slot >= 0 && slot < slots.length && visible.test(slots[slot]); }
    @Override public int getSlots() { return slots.length; }
    @Override public ItemStack getStackInSlot(int slot) {
        return valid(slot) ? backing.getStackInSlot(slots[slot]) : ItemStack.EMPTY;
    }
    @Override public void setStackInSlot(int slot, ItemStack stack) {
        if (valid(slot)) backing.setStackInSlot(slots[slot], stack);
    }
    @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        return valid(slot) ? backing.insertItem(slots[slot], stack, simulate) : stack;
    }
    @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
        return valid(slot) ? backing.extractItem(slots[slot], amount, simulate) : ItemStack.EMPTY;
    }
    @Override public int getSlotLimit(int slot) { return valid(slot) ? backing.getSlotLimit(slots[slot]) : 0; }
    @Override public boolean isItemValid(int slot, ItemStack stack) {
        return valid(slot) && backing.isItemValid(slots[slot], stack);
    }
}
