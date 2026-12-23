package com.example.yuanxian.logistics;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

public final class LogisticsInterfaceEntity extends BlockEntity {
    final SimpleContainer settings = new SimpleContainer(LogisticsMenu.PORT_SLOTS) {
        @Override public void setChanged() { LogisticsInterfaceEntity.this.setChanged(); }
    };
    boolean blacklist;
    private ItemStack cargo = ItemStack.EMPTY;
    private int sourceCursor;
    private int storageCursor;

    private record Destination(LogisticsNetwork.Port port, IItemHandler handler, LogisticsInterfaceEntity endpoint) {}
    private record Offer(Destination destination, int amount) {}

    LogisticsInterfaceEntity(BlockPos pos, BlockState state) {
        super(LogisticsContent.INTERFACE_ENTITY.get(), pos, state);
    }

    boolean isExtracting() { return getBlockState().getValue(LogisticsInterfaceBlock.EXTRACTING); }

    void setExtracting(boolean requested) {
        if (level instanceof ServerLevel server && isExtracting() != requested) {
            server.setBlock(worldPosition, getBlockState().setValue(LogisticsInterfaceBlock.EXTRACTING, requested), Block.UPDATE_ALL);
        }
    }

    int interval() {
        int base = LogisticsConfig.INTERVAL.get();
        return hasSpeedPlugin() ? Math.max(1, base / 2) : base;
    }

    int batch() {
        var upgrade = settings.getItem(LogisticsMenu.UPGRADE_SLOT);
        if (upgrade.getItem() instanceof LogisticsSpeedItem speed) return speed.batch();
        int base = LogisticsConfig.BATCH.get();
        return upgrade.is(LogisticsContent.CAPACITY.get()) ? Math.min(64, base * 2) : base;
    }

    private boolean hasSpeedPlugin() {
        return settings.getItem(LogisticsMenu.UPGRADE_SLOT).getItem() instanceof LogisticsSpeedItem;
    }

    boolean accepts(ItemStack stack) {
        if (!settings.getItem(LogisticsMenu.FILTER_SLOT).is(LogisticsContent.FILTER.get())) return true;
        for (int i = LogisticsMenu.FIRST_RULE; i < LogisticsMenu.PORT_SLOTS; i++) {
            if (LogisticsFilter.matches(settings.getItem(i), stack)) return !blacklist;
        }
        return blacklist;
    }

    void tick(ServerLevel level, BlockState state) {
        boolean hasCargo = !cargo.isEmpty();
        if (!hasCargo && !state.getValue(LogisticsInterfaceBlock.EXTRACTING)) return;
        int interval = interval();
        if (Math.floorMod(level.getGameTime() + worldPosition.hashCode(), interval) != 0) return;

        var origin = new LogisticsNetwork.Port(worldPosition, state.getValue(LogisticsInterfaceBlock.FACING));
        IItemHandler source = hasCargo ? null : origin.handler(level);
        if (!hasCargo && (source == null || source.getSlots() == 0)) return;

        var destinations = new ArrayList<Destination>();
        for (var port : LogisticsNetwork.storagePorts(level, worldPosition, state, LogisticsConfig.SEARCH_LIMIT.get())) {
            if (LogisticsNetwork.sameInventory(level, origin.device(), port.device())) continue;
            IItemHandler handler = port.handler(level);
            if (handler != null && handler != source && level.getBlockEntity(port.pos()) instanceof LogisticsInterfaceEntity endpoint) {
                destinations.add(new Destination(port, handler, endpoint));
            }
        }
        if (destinations.isEmpty()) return;

        if (hasCargo) {
            Offer offer = findOffer(destinations, cargo);
            if (offer != null) deliver(level, offer);
        } else {
            int boost = getPersistentData().getInt("YxParallel");
            extract(level, source, destinations);
            if (boost > 0 && cargo.isEmpty() && boost > getPersistentData().getInt("YxParallel"))
                extract(level, source, destinations);
        }
    }

    public boolean expand() {
        if (!isExtracting() || getPersistentData().getInt("YxParallel") != 0) return false;
        getPersistentData().putInt("YxParallel", com.example.yuanxian.industry.IndustryRules.config().extraTransfers());
        setChanged();
        return true;
    }

    private boolean deliver(ServerLevel level, Offer offer) {
        var port = offer.destination().port();
        if (!port.canReceive(level) || !(level.getBlockEntity(port.pos()) instanceof LogisticsInterfaceEntity endpoint)
                || !endpoint.accepts(cargo)) return false;
        IItemHandler live = port.handler(level);
        if (live == null) return false;

        ItemStack remainder = ItemHandlerHelper.insertItemStacked(live, cargo.copy(), false);
        if (remainder.getCount() != cargo.getCount()) {
            cargo = remainder;
            int boost = getPersistentData().getInt("YxParallel");
            if (cargo.isEmpty() && boost > 0) getPersistentData().putInt("YxParallel", boost - 1);
            setChanged();
        }
        return cargo.isEmpty();
    }

    private void extract(ServerLevel level, IItemHandler source, List<Destination> destinations) {
        int slots = source.getSlots();
        int first = sourceCursor;
        int remaining = batch();
        boolean multipleStacks = hasSpeedPlugin();
        for (int i = 0; i < slots && remaining > 0; i++) {
            int slot = (first + i) % slots;
            while (remaining > 0) {
                ItemStack sample = source.extractItem(slot, remaining, true);
                if (sample.isEmpty() || !accepts(sample)) break;
                sample = sample.copyWithCount(Math.min(sample.getCount(), Math.min(remaining, sample.getMaxStackSize())));
                Offer offer = findOffer(destinations, sample);
                if (offer == null) break;

                ItemStack moved = source.extractItem(slot, offer.amount(), false);
                if (moved.isEmpty()) break;
                // Keep ownership here until insertion returns what the receiver could not accept.
                cargo = moved;
                setChanged();
                remaining -= moved.getCount();
                sourceCursor = (slot + 1) % slots;
                if (!deliver(level, offer) || !multipleStacks) return;
            }
        }
    }

    private Offer findOffer(List<Destination> destinations, ItemStack stack) {
        int size = destinations.size();
        for (int i = 0; i < size; i++) {
            int index = (storageCursor + i) % size;
            Destination target = destinations.get(index);
            if (!target.endpoint().accepts(stack)) continue;
            var leftover = ItemHandlerHelper.insertItemStacked(target.handler(), stack.copy(), true);
            int accepted = stack.getCount() - leftover.getCount();
            if (accepted > 0) {
                storageCursor = (index + 1) % size;
                return new Offer(target, accepted);
            }
        }
        return null;
    }

    void claimBuffer(Player player) {
        if (cargo.isEmpty()) {
            player.displayClientMessage(Component.translatable("message.yuanxian.logistics.empty"), true);
            return;
        }
        int before = cargo.getCount();
        player.getInventory().add(cargo);
        int removed = before - cargo.getCount();
        if (removed > 0) {
            if (cargo.isEmpty()) cargo = ItemStack.EMPTY;
            setChanged();
        }
        player.displayClientMessage(removed > 0
                ? Component.translatable("message.yuanxian.logistics.claimed", removed)
                : Component.translatable("message.yuanxian.logistics.inventory_full"), true);
    }

    void dropContents() {
        if (level == null) return;
        drop(cargo);
        cargo = ItemStack.EMPTY;
        for (int slot = 0; slot < LogisticsMenu.FIRST_RULE; slot++) drop(settings.removeItemNoUpdate(slot));
    }

    private void drop(ItemStack drop) {
        if (drop.isEmpty()) return;
        Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), drop);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        cargo = ItemStack.parseOptional(registries, tag.getCompound("Cargo"));
        blacklist = tag.getBoolean("Blacklist");
        var items = NonNullList.withSize(LogisticsMenu.PORT_SLOTS, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag, items, registries);
        for (int slot = 0; slot < items.size(); slot++) {
            var stack = items.get(slot);
            if (slot < LogisticsMenu.FIRST_RULE && !LogisticsMenu.validPlugin(slot, stack)) stack = ItemStack.EMPTY;
            settings.setItem(slot, stack.copyWithCount(1));
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!cargo.isEmpty()) tag.put("Cargo", cargo.save(registries));
        if (blacklist) tag.putBoolean("Blacklist", true);
        var items = NonNullList.withSize(LogisticsMenu.PORT_SLOTS, ItemStack.EMPTY);
        for (int slot = 0; slot < items.size(); slot++) items.set(slot, settings.getItem(slot));
        ContainerHelper.saveAllItems(tag, items, registries);
    }
}
