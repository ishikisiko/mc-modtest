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

public final class SpaceArrayCoreEntity extends BlockEntity {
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

    private static final String DESTINATION = "WorkshopReceiver";
    private static final String INBOUND = "WorkshopAddress";
    private static final String EXPRESS = "WorkshopExpress";
    private static final String STEADY = "WorkshopSteady";

    /** A receiver is identified by dimension, position and a nonce lost on replacement. */
    public boolean connect(ServerPlayer player, ItemStack tool, boolean record) {
        if (!(level instanceof ServerLevel here) || SpaceArrayPattern.mismatch(here, worldPosition) != null) return false;
        var key = net.minecraft.core.component.DataComponents.CUSTOM_DATA;
        var data = tool.getOrDefault(key, net.minecraft.world.item.component.CustomData.EMPTY).copyTag();
        if (record) {
            if (!getPersistentData().hasUUID(INBOUND)) getPersistentData().putUUID(INBOUND, java.util.UUID.randomUUID());
            var address = new CompoundTag();
            address.putLong("Pos", worldPosition.asLong());
            address.putString("World", here.dimension().location().toString());
            address.putUUID("Id", getPersistentData().getUUID(INBOUND));
            address.putUUID("Owner", player.getUUID());
            data.put(DESTINATION, address);
            tool.set(key,net.minecraft.world.item.component.CustomData.of(data));
        } else {
            var address = data.getCompound(DESTINATION);
            if (!address.hasUUID("Owner") || !player.getUUID().equals(address.getUUID("Owner"))
                    || !address.hasUUID("Id") || address.getLong("Pos") == worldPosition.asLong()
                    && address.getString("World").equals(here.dimension().location().toString())) return false;
            getPersistentData().put(DESTINATION, address.copy());
            data.remove(DESTINATION);
            tool.set(key, net.minecraft.world.item.component.CustomData.of(data));
        }
        setChanged();
        return true;
    }

    public boolean commission(boolean express) {
        if (level == null || SpaceArrayPattern.mismatch(level, worldPosition) != null) return false;
        var cfg = com.example.yuanxian.industry.IndustryRules.config();
        String key = express ? EXPRESS : STEADY;
        if (getPersistentData().getInt(key) != 0) return false;
        getPersistentData().putInt(key, express ? cfg.expressItems() : cfg.steadyBatches());
        setChanged();
        return true;
    }

    private boolean acceptsCargo(ItemStack stack, boolean sending) {
        for (var cell : SpaceArrayPattern.INTERFACE_CELLS) {
            var pos = worldPosition.offset(cell.offset());
            if (level.getBlockEntity(pos) instanceof SpaceArrayCargoEntity port
                    && port.mode() != (sending ? SpaceArrayCargoEntity.INPUT : SpaceArrayCargoEntity.OUTPUT)
                    && port.accepts(stack) && SpaceArrayPattern.owner(level, pos) == this) return true;
        }
        return false;
    }

    private void sendCargo(ServerLevel here) {
        var data = getPersistentData();
        var address = data.getCompound(DESTINATION);
        if (!address.hasUUID("Id") || !address.hasUUID("Owner") || cargo.isEmpty()) return;
        var id = net.minecraft.resources.ResourceLocation.tryParse(address.getString("World"));
        if (id == null) return;
        var dest = here.getServer().getLevel(net.minecraft.resources.ResourceKey.create(
                net.minecraft.core.registries.Registries.DIMENSION, id));
        var pos = BlockPos.of(address.getLong("Pos"));
        if (dest == null || !dest.hasChunkAt(pos) || !dest.isPositionEntityTicking(pos)
                || !(dest.getBlockEntity(pos) instanceof SpaceArrayCoreEntity other) || other == this
                || !other.getPersistentData().hasUUID(INBOUND)
                || !address.getUUID("Id").equals(other.getPersistentData().getUUID(INBOUND))
                || SpaceArrayPattern.mismatch(dest, pos) != null) return;
        var cfg = com.example.yuanxian.industry.IndustryRules.config();
        for (int pass = 0; pass < 2; pass++) {
            int fast = data.getInt(EXPRESS), steady = data.getInt(STEADY);
            if (fuelCount() < cfg.cargoStones() || pass == 1 && fast <= 0) break;
            boolean moved = false;
            int start = data.getInt("ShipmentHead");
            for (int i = 0; i < CARGO_SLOTS; i++) {
                int slot = Math.floorMod(start + i, CARGO_SLOTS);
                var stack = cargo.getItem(slot);
                if (stack.isEmpty() || !acceptsCargo(stack,true) || !other.acceptsCargo(stack,false)) continue;
                int cap = fast > 0 ? Math.min(fast,cfg.cargoBatch()) : cfg.cargoBatch();
                var offered = stack.copyWithCount(Math.min(stack.getCount(), cap));
                var remainder = net.neoforged.neoforge.items.ItemHandlerHelper.insertItemStacked(other.goods, offered.copy(), false);
                int count = offered.getCount() - remainder.getCount();
                if (count == 0) {
                    if (steady <= 0) break;
                    continue;
                }
                cargo.removeItem(slot, count);
                fuel.extractItem(0, cfg.cargoStones(), false);
                if (fast > 0) data.putInt(EXPRESS, fast-count);
                if (steady > 0) data.putInt(STEADY, steady-1);
                data.putInt("ShipmentHead", (slot+1)%CARGO_SLOTS);
                moved = true;
                setChanged();
                break;
            }
            if (!moved) break;
        }
    }

    void tick(ServerLevel level, BlockState state) {
        if (Math.floorMod(level.getGameTime() + worldPosition.hashCode(), 10) != 0) return;
        boolean formed = SpaceArrayPattern.mismatch(level, worldPosition) == null;
        if (state.getValue(SpaceArrayBlock.FORMED) != formed) {
            level.setBlock(worldPosition, state.setValue(SpaceArrayBlock.FORMED, formed), Block.UPDATE_CLIENTS);
        }
        if (!formed) return;
        if (Math.floorMod(level.getGameTime()+worldPosition.hashCode(),
                com.example.yuanxian.industry.IndustryRules.config().cargoPeriod()) == 0) sendCargo(level);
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
