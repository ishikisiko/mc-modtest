package com.example.yuanxian.logistics.array;

import com.example.yuanxian.spiritstone.SpiritStoneInterfaceContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.wrapper.InvWrapper;

final class SpaceArrayCoreEntity extends BlockEntity {
    static final int CARGO_SLOTS = 27;
    private final SimpleContainer cargo = new SimpleContainer(CARGO_SLOTS) {
        @Override public void setChanged() {
            super.setChanged();
            SpaceArrayCoreEntity.this.setChanged();
        }

        @Override public boolean stillValid(Player player) {
            return player.mayBuild() && !player.isSpectator()
                    && Container.stillValidBlockEntity(SpaceArrayCoreEntity.this, player);
        }
    };
    final IItemHandler goods = new InvWrapper(cargo);
    private final ItemStackHandler fuel = new ItemStackHandler(1) {
        @Override public boolean isItemValid(int slot, ItemStack stack) { return slot == 0 && SpiritStoneInterfaceContent.accepts(stack); }
        @Override protected void onContentsChanged(int slot) { setChanged(); }
    };

    SpaceArrayCoreEntity(BlockPos pos, BlockState state) { super(SpaceArrayContent.CORE.get(), pos, state); }

    void tick(ServerLevel level, BlockState state) {
        if (Math.floorMod(level.getGameTime() + worldPosition.hashCode(), 10) != 0) return;
        boolean formed = SpaceArrayPattern.mismatch(level, worldPosition) == null;
        if (state.getValue(SpaceArrayBlock.FORMED) != formed) {
            level.setBlock(worldPosition, state.setValue(SpaceArrayBlock.FORMED, formed), Block.UPDATE_CLIENTS);
        }
        if (!formed) return;
        for (var cell : SpaceArrayPattern.INTERFACE_CELLS) {
            var position = worldPosition.offset(cell.offset());
            if (level.getBlockEntity(position) instanceof SpiritStoneInterfaceContent.PortEntity port
                    && SpaceArrayPattern.owner(level, position) == this) feedFrom(port);
        }
    }

    private void feedFrom(SpiritStoneInterfaceContent.PortEntity port) {
        ItemStack sample = port.takeForHost(64, true);
        if (sample.isEmpty()) return;
        int accepted = sample.getCount() - fuel.insertItem(0, sample, true).getCount();
        if (accepted <= 0) return;
        fuel.insertItem(0, port.takeForHost(accepted, false), false);
    }

    void insertHeld(Player player, ItemStack stack) {
        if (level == null || SpaceArrayPattern.mismatch(level, worldPosition) != null) {
            player.displayClientMessage(text("unformed"), true);
            return;
        }
        var remainder = fuel.insertItem(0, stack.copy(), false);
        if (!player.getAbilities().instabuild) stack.shrink(stack.getCount() - remainder.getCount());
        player.displayClientMessage(text("fuel", fuel.getStackInSlot(0).getCount()), true);
    }

    void inspect(ServerPlayer player) {
        if (level == null) return;
        if (player.isShiftKeyDown()) {
            player.getInventory().placeItemBackInInventory(fuel.extractItem(0, 64, false));
            player.displayClientMessage(text("fuel", fuel.getStackInSlot(0).getCount()), true);
            return;
        }
        player.openMenu(new SimpleMenuProvider((id, inventory, owner) -> new SpaceArrayMenu(id, inventory, this),
                Component.translatable("gui.yuanxian.space_array.title")));
    }

    int fuelCount() { return fuel.getStackInSlot(0).getCount(); }

    void openCargo(ServerPlayer player) {
        player.openMenu(new SimpleMenuProvider((id, inventory, owner) -> ChestMenu.threeRows(id, inventory, cargo),
                text("cargo")));
    }

    private static Component text(String kind, Object... args) {
        return Component.translatable("message.yuanxian.space_array." + kind, args);
    }

    void dropContents() {
        if (level == null) return;
        Containers.dropContents(level, worldPosition, cargo);
        cargo.clearContent();
        ItemStack remaining = fuel.getStackInSlot(0).copy();
        fuel.setStackInSlot(0, ItemStack.EMPTY);
        if (!remaining.isEmpty())
            Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), remaining);
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        var items = NonNullList.withSize(CARGO_SLOTS, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag, items, registries);
        for (int i = 0; i < CARGO_SLOTS; i++) cargo.setItem(i, items.get(i));
        fuel.setStackInSlot(0, ItemStack.parseOptional(registries, tag.getCompound("Fuel")));
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        var items = NonNullList.withSize(CARGO_SLOTS, ItemStack.EMPTY);
        for (int i = 0; i < CARGO_SLOTS; i++) items.set(i, cargo.getItem(i));
        ContainerHelper.saveAllItems(tag, items, registries);
        var stack = fuel.getStackInSlot(0);
        if (!stack.isEmpty()) tag.put("Fuel", stack.save(registries));
    }
}
