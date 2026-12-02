package com.example.yuanxian.golem;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** An array owns each paid batch until the bound golem delivers it to its storage. */
public final class GolemFurnace {
    private UUID worker;
    private UUID owner;
    private int remaining;
    private int minimumTier;
    private List<ItemStack> paid = List.of();
    private List<ItemStack> result = List.of();

    public boolean busy() { return worker != null; }
    public boolean ownedBy(UUID id) { return id.equals(worker); }
    public boolean ready() { return busy() && remaining == 0; }
    public boolean advancing(int tier) { return busy() && remaining > 0 && tier >= minimumTier; }

    void loadBatch(UUID worker, UUID owner, GolemOrders.Plan plan) {
        if (busy()) throw new IllegalStateException("Golem furnace already in use");
        this.worker = worker;
        this.owner = owner;
        paid = plan.paid();
        result = plan.output();
        minimumTier = plan.minimumTier();
        remaining = plan.ticks();
    }

    public void tick(int tier) {
        if (!advancing(tier)) return;
        if (--remaining == 0) paid = List.of();
    }

    boolean deliver(UUID worker, Container destination) {
        if (!ownedBy(worker) || !ready() || !GolemInventory.deliver(destination, result)) return false;
        clear();
        return true;
    }

    public boolean recover(UUID player, boolean operator, Container destination) {
        if (!busy() || !operator && !player.equals(owner) || !GolemInventory.deliver(destination, contents())) return false;
        clear();
        return true;
    }

    private List<ItemStack> contents() { return ready() ? result : paid; }

    private void clear() {
        worker = owner = null;
        remaining = minimumTier = 0;
        paid = result = List.of();
    }

    public SimpleContainer withDrops(SimpleContainer base) {
        var stacks = contents();
        if (stacks.isEmpty()) return base;
        var extended = new SimpleContainer(base.getContainerSize() + stacks.size());
        for (int i = 0; i < base.getContainerSize(); i++) extended.setItem(i, base.getItem(i).copy());
        for (int i = 0; i < stacks.size(); i++) extended.setItem(i + base.getContainerSize(), stacks.get(i).copy());
        return extended;
    }

    public void save(CompoundTag target, HolderLookup.Provider registries) {
        if (!busy()) return;
        var tag = new CompoundTag();
        tag.putUUID("Worker", worker);
        tag.putUUID("Owner", owner);
        tag.putInt("Remaining", remaining);
        tag.putInt("Tier", minimumTier);
        tag.put("Paid", list(paid, registries));
        tag.put("Result", list(result, registries));
        target.put("GolemBatch", tag);
    }

    public void load(CompoundTag target, HolderLookup.Provider registries) {
        clear();
        var tag = target.getCompound("GolemBatch");
        if (!tag.hasUUID("Worker") || !tag.hasUUID("Owner")) return;
        remaining = Math.clamp(tag.getInt("Remaining"), 0, 72000);
        minimumTier = Math.clamp(tag.getInt("Tier"), 1, 3);
        paid = read(tag, "Paid", registries);
        result = read(tag, "Result", registries);
        worker = tag.getUUID("Worker");
        owner = tag.getUUID("Owner");
    }

    private static ListTag list(List<ItemStack> items, HolderLookup.Provider registries) {
        var list = new ListTag();
        for (var item : items) if (!item.isEmpty()) list.add(item.save(registries));
        return list;
    }

    private static List<ItemStack> read(CompoundTag tag, String key, HolderLookup.Provider registries) {
        var result = new ArrayList<ItemStack>();
        for (var entry : tag.getList(key, Tag.TAG_COMPOUND)) {
            var item = ItemStack.parseOptional(registries, (CompoundTag) entry);
            if (!item.isEmpty()) result.add(item);
        }
        return List.copyOf(result);
    }
}
