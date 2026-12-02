package com.example.yuanxian.logistics;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

final class LogisticsInterfaceEntity extends BlockEntity {
    private ItemStack cargo = ItemStack.EMPTY;
    private int sourceCursor;
    private int storageCursor;

    private record Destination(LogisticsNetwork.Port port, IItemHandler handler) {}
    private record Offer(Destination destination, int index, int amount) {}

    LogisticsInterfaceEntity(BlockPos pos, BlockState state) {
        super(LogisticsContent.INTERFACE_ENTITY.get(), pos, state);
    }

    void tick(ServerLevel level, BlockState state) {
        boolean hasCargo = !cargo.isEmpty();
        if (!hasCargo && !state.getValue(LogisticsInterfaceBlock.EXTRACTING)) return;
        int interval = LogisticsConfig.INTERVAL.get();
        if (Math.floorMod(level.getGameTime() + worldPosition.hashCode(), interval) != 0) return;

        var origin = new LogisticsNetwork.Port(worldPosition, state.getValue(LogisticsInterfaceBlock.FACING));
        IItemHandler source = hasCargo ? null : origin.handler(level);
        if (!hasCargo && (source == null || source.getSlots() == 0)) return;

        var destinations = new ArrayList<Destination>();
        for (var port : LogisticsNetwork.storagePorts(level, worldPosition, state, LogisticsConfig.SEARCH_LIMIT.get())) {
            if (LogisticsNetwork.sameInventory(level, origin.device(), port.device())) continue;
            IItemHandler handler = port.handler(level);
            if (handler != null && handler != source) destinations.add(new Destination(port, handler));
        }
        if (destinations.isEmpty()) return;

        Offer offer = hasCargo ? findOffer(destinations, cargo) : extract(source, destinations);
        if (offer == null) return;
        storageCursor = (offer.index() + 1) % destinations.size();
        var port = offer.destination().port();
        if (!port.canReceive(level)) return;
        IItemHandler live = port.handler(level);
        if (live == null) return;

        ItemStack remainder = ItemHandlerHelper.insertItemStacked(live, cargo.copy(), false);
        if (remainder.getCount() != cargo.getCount()) {
            cargo = remainder;
            setChanged();
        }
    }

    private Offer extract(IItemHandler source, List<Destination> destinations) {
        int slots = source.getSlots();
        int batch = LogisticsConfig.BATCH.get();
        for (int i = 0; i < slots; i++) {
            int slot = (sourceCursor + i) % slots;
            ItemStack sample = source.extractItem(slot, batch, true);
            if (sample.isEmpty()) continue;
            Offer offer = findOffer(destinations, sample);
            if (offer == null) continue;

            ItemStack moved = source.extractItem(slot, offer.amount(), false);
            if (moved.isEmpty()) continue;
            // Keep ownership here until insertion returns what the receiver could not accept.
            cargo = moved;
            setChanged();
            sourceCursor = (slot + 1) % slots;
            return offer;
        }
        return null;
    }

    private Offer findOffer(List<Destination> destinations, ItemStack stack) {
        int size = destinations.size();
        for (int i = 0; i < size; i++) {
            int index = (storageCursor + i) % size;
            Destination target = destinations.get(index);
            var leftover = ItemHandlerHelper.insertItemStacked(target.handler(), stack.copy(), true);
            int accepted = stack.getCount() - leftover.getCount();
            if (accepted > 0) return new Offer(target, index, accepted);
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

    void dropBuffer() {
        if (cargo.isEmpty() || level == null) return;
        ItemStack drop = cargo;
        cargo = ItemStack.EMPTY;
        Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), drop);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        cargo = ItemStack.parseOptional(registries, tag.getCompound("Cargo"));
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!cargo.isEmpty()) tag.put("Cargo", cargo.save(registries));
    }
}
