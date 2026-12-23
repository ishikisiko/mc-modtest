package com.example.yuanxian.industry;

import com.example.yuanxian.drops.BeastMaterialRules;
import com.example.yuanxian.forging.ForgingCosts;
import com.example.yuanxian.forging.ForgingIngredients;
import com.example.yuanxian.golem.GolemInventory;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;

/** The working store never exports a partly assembled order. Ports only expose the final tray and safe returns. */
final class MachineBuffer extends SimpleContainer {
    static final int INPUTS = 27, OUTPUT = INPUTS, FUEL = 36, BOOST = 37, CORE = 38, SIZE = 39;
    static final List<String> ELEMENTS = List.of("earth", "metal", "water", "wood", "fire");
    private final MachineEntity root;

    MachineBuffer(MachineEntity root) {
        super(SIZE);
        this.root = root;
        addListener(ignored -> root.setChanged());
    }

    private static final class Tags {
        static final Set<String> KEYS = IndustryRules.recipes().stream().flatMap(r -> r.inputs().keySet().stream())
                .filter(k -> k.startsWith("#")).collect(Collectors.toUnmodifiableSet());
    }

    static Set<String> tags() { return Tags.KEYS; }

    static boolean protectedCore(ItemStack stack) {
        return BeastMaterialRules.bundled().find(IndustryRules.id(stack)).filter(v -> v.family().equals("beast_core")
                && (v.rarity().equals("rare") || v.rarity().equals("legendary"))).isPresent();
    }

    static boolean core(ItemStack stack, int element) {
        return BeastMaterialRules.bundled().find(IndustryRules.id(stack))
                .filter(v -> v.family().equals("beast_core") && v.element().equals(ELEMENTS.get(element))).isPresent();
    }

    static boolean input(int slot, ItemStack item, int element) {
        if (item.isEmpty() || item.has(DataComponents.BLOCK_ENTITY_DATA)) return false;
        if (slot < OUTPUT) return slot >= 0;
        if (slot == FUEL) return IndustryRules.FUEL.equals(IndustryRules.id(item));
        if (slot == BOOST) return IndustryRules.config().upgrades().containsKey(IndustryRules.id(item).split(":")[1])
                && IndustryRules.id(item).startsWith("yuanxian:");
        return slot == CORE && core(item, element);
    }

    @Override public boolean canPlaceItem(int slot, ItemStack stack) { return input(slot, stack, root.spec().element()); }

    private static boolean store(List<ItemStack> slots, int start, int end, ItemStack item) {
        int left = item.getCount();
        for (int pass = 0; pass < 2 && left > 0; pass++) {
            for (int i = start; i < end && left > 0; i++) {
                var old = slots.get(i);
                if (pass == 0 ? !ItemStack.isSameItemSameComponents(old, item) : !old.isEmpty()) continue;
                int count = Math.min(item.getMaxStackSize() - old.getCount(), left);
                if (count <= 0) continue;
                slots.set(i, item.copyWithCount(old.getCount() + count));
                left -= count;
            }
        }
        return left == 0;
    }

    static boolean fits(List<ItemStack> slots, List<ItemStack> stacks, boolean finished) {
        for (int i = 0; i < stacks.size(); i++) {
            var item = stacks.get(i);
            boolean export = finished && i == 0 || item.is(net.minecraft.world.item.Items.BUCKET)
                    || item.is(net.minecraft.world.item.Items.BOWL) || item.is(net.minecraft.world.item.Items.POTION);
            if (!store(slots, export ? OUTPUT : 0, export ? FUEL : OUTPUT, item)) return false;
        }
        return true;
    }

    boolean deliver(List<ItemStack> stacks, boolean finished, Container warehouse) {
        if (finished && warehouse != null && GolemInventory.deliver(warehouse, stacks)) return true;
        var proposed = GolemInventory.copy(this);
        if (!fits(proposed, stacks, finished)) return false;
        GolemInventory.commit(this, proposed);
        return true;
    }

    /** Floors are removed from the spendable snapshot, then restored to their original slots on commit. */
    static final class Supply {
        final List<ItemStack> slots = new ArrayList<>();
        final Map<String,Integer> counts = new HashMap<>();
        private final MachineBuffer buffer;
        private final Container warehouse;
        private final List<Integer> withheld = new ArrayList<>();

        Supply(MachineBuffer buffer, Container warehouse, Map<String,Integer> floors) {
            this.buffer = buffer;
            this.warehouse = warehouse;
            var left = new HashMap<>(floors);
            for (int i = 0; i < INPUTS; i++) add(buffer.getItem(i), left);
            if (warehouse != null)
                for (int i = 0; i < warehouse.getContainerSize(); i++) add(warehouse.getItem(i), left);
        }

        private void add(ItemStack item, Map<String,Integer> left) {
            int keep = 0;
            if (!item.isEmpty()) {
                String id = IndustryRules.id(item);
                keep = Math.min(item.getCount(), left.getOrDefault(id, 0));
                if (keep > 0) left.put(id, left.get(id) - keep);
                if (protectedCore(item) || item.has(DataComponents.BLOCK_ENTITY_DATA)) keep = item.getCount();
                int free = item.getCount() - keep;
                if (free > 0) {
                    counts.merge(id, free, Integer::sum);
                    for (var tag : Tags.KEYS) if (ForgingIngredients.matches(tag, item)) counts.merge(tag, free, Integer::sum);
                }
            }
            withheld.add(keep);
            slots.add(item.copyWithCount(item.getCount() - keep));
        }

        boolean hasWarehouse() { return warehouse != null; }

        ForgingCosts.Reservation reserve(Map<String,Integer> inputs) {
            for (var entry : inputs.entrySet()) if (counts.getOrDefault(entry.getKey(), 0) < entry.getValue()) return null;
            return ForgingCosts.reserve(slots, inputs).orElse(null);
        }

        void commit(ForgingCosts.Reservation paid) {
            for (int i = 0; i < slots.size(); i++) {
                Container target = i < INPUTS ? buffer : warehouse;
                int slot = i < INPUTS ? i : i - INPUTS;
                var prior = target.getItem(slot);
                var after = paid.remaining().get(i);
                if (withheld.get(i) > 0) after = prior.copyWithCount(withheld.get(i) + after.getCount());
                if (!ItemStack.matches(prior, after)) target.setItem(slot, after);
            }
            buffer.setChanged();
            if (warehouse != null) warehouse.setChanged();
        }
    }

    IItemHandler port(Direction side) {
        return new IItemHandler() {
            @Override public int getSlots() { return FUEL + 1; }
            @Override public ItemStack getStackInSlot(int slot) {
                return slot >= 0 && slot <= FUEL && !root.isRemoved() ? getItem(slot).copy() : ItemStack.EMPTY;
            }
            @Override public int getSlotLimit(int slot) { return 64; }
            @Override public boolean isItemValid(int slot, ItemStack stack) {
                if (root.isRemoved() || side == Direction.DOWN || slot < 0 || slot > FUEL) return false;
                if (IndustryRules.FUEL.equals(IndustryRules.id(stack)) && slot != FUEL && getItem(FUEL).getCount() < 4)
                    return false;
                return canPlaceItem(slot, stack);
            }
            @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                if (!isItemValid(slot, stack)) return stack;
                var old = getItem(slot);
                if (!old.isEmpty() && !ItemStack.isSameItemSameComponents(old, stack)) return stack;
                int amount = Math.min(stack.getMaxStackSize() - old.getCount(), stack.getCount());
                if (amount <= 0) return stack;
                if (!simulate) setItem(slot, stack.copyWithCount(old.getCount()+amount));
                return stack.copyWithCount(stack.getCount() - amount);
            }
            @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
                if (root.isRemoved() || slot < 0 || slot >= FUEL || amount <= 0) return ItemStack.EMPTY;
                var item = getItem(slot);
                if (item.isEmpty()) return ItemStack.EMPTY;
                int keep = 0;
                if (slot < OUTPUT) {
                    if (side != root.sidePort() || !root.canExport(IndustryRules.id(item))) return ItemStack.EMPTY;
                    keep = root.floor(IndustryRules.id(item));
                }
                int count = Math.min(amount, item.getCount()-keep);
                if (count <= 0) return ItemStack.EMPTY;
                return simulate ? item.copyWithCount(count) : removeItem(slot, count);
            }
        };
    }
}
