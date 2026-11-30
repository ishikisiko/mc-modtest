package com.example.yuanxian.alchemy.array;

import com.example.yuanxian.alchemy.array.AlchemyArrayRules.Role;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;

/** A side-limited view of the controller. A port never owns items. */
public final class AlchemyArrayPortBlockEntity extends BlockEntity {
    public AlchemyArrayPortBlockEntity(BlockPos pos, BlockState state) {
        super(AlchemyArrayContent.PORT_ENTITY.get(), pos, state);
    }

    public IItemHandler handler(Direction side) {
        if (!available(side)) return null;
        var initial = AlchemyArrayPattern.port(level, worldPosition);
        if (initial == null) return null;

        var identity = initial.controller().identity();
        var cell = initial.cell();
        Role role = cell.role();
        boolean output = role.output();
        int lane = role == Role.RETORT && cell.x() < 0 ? 1 : 0;
        // From the furnace front, local +X is the player's left.
        int outlet = role == Role.SORTING_TRAY ? (cell.x() > 0 ? 1 : 2) : 0;
        return new IItemHandler() {
            private AlchemyArrayPattern.Port resolve() {
                if (!available(side)) return null;
                var live = AlchemyArrayPattern.port(level, worldPosition);
                return live != null && cell.equals(live.cell()) && identity.equals(live.controller().identity())
                        ? live : null;
            }

            @Override public int getSlots() { return output ? 4 : role == Role.FUEL ? 1 : 3; }

            private boolean valid(int slot) { return slot >= 0 && slot < getSlots(); }

            private int mapped(int slot) {
                if (output) return AlchemyArrayBlockEntity.OUTPUT_START + slot;
                if (role == Role.FUEL) return AlchemyArrayBlockEntity.FUEL_SLOT;
                return AlchemyArrayBlockEntity.herbSlot(lane, slot);
            }

            @Override public ItemStack getStackInSlot(int slot) {
                var live = valid(slot) ? resolve() : null;
                if (live == null) return ItemStack.EMPTY;
                var root = live.controller();
                return (output ? root.outputForPort(mapped(slot), outlet, live.tier()) : root.getItem(mapped(slot))).copy();
            }

            @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                var live = !output && valid(slot) ? resolve() : null;
                return live == null ? stack.copy() : live.controller().insertPort(mapped(slot), stack, simulate);
            }

            @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
                var live = output && valid(slot) ? resolve() : null;
                return live == null ? ItemStack.EMPTY
                        : live.controller().extractPort(mapped(slot), outlet, live.tier(), amount, simulate);
            }

            @Override public int getSlotLimit(int slot) {
                var live = valid(slot) ? resolve() : null;
                return live == null ? 0 : live.controller().getMaxStackSize();
            }

            @Override public boolean isItemValid(int slot, ItemStack stack) {
                var live = !output && valid(slot) ? resolve() : null;
                return live != null && live.controller().accepts(mapped(slot), stack);
            }
        };
    }

    private boolean available(Direction side) {
        if (side == null || level == null || level.isClientSide() || isRemoved() || !level.hasChunkAt(worldPosition)
                || level.getBlockEntity(worldPosition) != this) return false;
        BlockState state = getBlockState();
        return state.getBlock() instanceof AlchemyArrayBlock block
                && (side == state.getValue(AlchemyArrayBlock.FACING) || (block.role().output() && side == Direction.DOWN));
    }
}
