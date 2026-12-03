package com.example.yuanxian.talisman.array;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;

final class TalismanArrayPort extends BlockEntity implements MenuProvider {
    private int route;

    TalismanArrayPort(BlockPos pos, BlockState state) {
        super(TalismanArrayContent.PORT.get(), pos, state);
    }

    boolean output() { return getBlockState().getValue(TalismanArrayBlock.OUTPUT); }
    int route() { return route; }
    private Direction outward() { return getBlockState().getValue(TalismanArrayBlock.FACING); }

    IItemHandler access(Direction side) {
        // Keep the capability stable while pipe networks cache it. Each transfer resolves live membership.
        return side == outward() ? handler : null;
    }

    TalismanArrayEntity owner() {
        return level == null || isRemoved() ? null : TalismanArrayPattern.portOwner(level, worldPosition);
    }

    private TalismanArrayEntity active() {
        var core = owner();
        return core != null && (!output() || route == 0 || core.tier() == 3) ? core : null;
    }

    private final IItemHandler handler = new IItemHandler() {
        @Override public int getSlots() { return TalismanArrayEntity.INPUTS + TalismanArrayEntity.LANES; }

        @Override public ItemStack getStackInSlot(int slot) {
            var core = active();
            if (core == null || slot < 0 || slot >= getSlots()) return ItemStack.EMPTY;
            boolean shown = output() ? eligibleResult(core, slot) : slot < TalismanArrayEntity.INPUTS;
            return shown ? core.inventory.getStackInSlot(slot) : ItemStack.EMPTY;
        }

        @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (!isItemValid(slot, stack)) return stack;
            var core = active();
            return core == null ? stack : core.inventory.insertItem(slot, stack, simulate);
        }

        @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (!output() || amount <= 0 || slot < 0 || slot >= getSlots()) return ItemStack.EMPTY;
            var core = active();
            return core != null && eligibleResult(core, slot)
                    ? core.inventory.extractItem(slot, amount, simulate) : ItemStack.EMPTY;
        }

        @Override public int getSlotLimit(int slot) { return 64; }

        @Override public boolean isItemValid(int slot, ItemStack stack) {
            return !output() && TalismanArrayEntity.accepts(slot, stack);
        }

        private boolean eligibleResult(TalismanArrayEntity core, int slot) {
            int lane = slot - TalismanArrayEntity.INPUTS;
            return lane >= 0 && lane < TalismanArrayEntity.laneCount(core.tier()) && core.routeFor(lane) == route;
        }
    };

    boolean configure(ServerPlayer player, int button) {
        if (!TalismanArrayEntity.usable(this, player)) return false;
        if (button == 0) {
            level.setBlock(worldPosition, getBlockState().cycle(TalismanArrayBlock.OUTPUT),
                    net.minecraft.world.level.block.Block.UPDATE_ALL);
        } else if (button == 1 && output()) {
            var core = owner();
            if (core == null || core.tier() != 3) return false;
            route = (route + 1) % (TalismanArrayLayout.settings().routes() + 1);
        } else return false;
        setChanged();
        return true;
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registry) {
        super.saveAdditional(tag, registry);
        tag.putInt("Route", route);
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registry) {
        super.loadAdditional(tag, registry);
        route = Math.clamp(tag.getInt("Route"), 0, TalismanArrayLayout.settings().routes());
    }

    @Override public Component getDisplayName() { return Component.literal("拓符物料口"); }
    @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return TalismanArrayEntity.usable(this, player) ? new TalismanArrayPortMenu(id, inventory, this) : null;
    }
}
