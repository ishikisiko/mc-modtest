package com.example.yuanxian.golem;

import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

public final class GolemInventory {
    private GolemInventory() {}

    public static List<ItemStack> copy(Container container) {
        var items = new ArrayList<ItemStack>(container.getContainerSize());
        for (int i = 0; i < container.getContainerSize(); i++) items.add(container.getItem(i).copy());
        return items;
    }

    public static void commit(Container container, List<ItemStack> items) {
        for (int i = 0; i < items.size(); i++)
            if (!ItemStack.matches(container.getItem(i), items.get(i))) container.setItem(i, items.get(i));
        container.setChanged();
    }

    public static boolean deliver(Container container, List<ItemStack> stacks) {
        var planned = copy(container);
        for (var stack : stacks) {
            int left = stack.getCount();
            for (int pass = 0; pass < 2 && left > 0; pass++) for (int slot = 0; slot < planned.size() && left > 0; slot++) {
                var present = planned.get(slot);
                if (!container.canPlaceItem(slot, stack)
                        || (pass == 0 ? !ItemStack.isSameItemSameComponents(stack, present) : !present.isEmpty())) continue;
                int added = Math.min(left, Math.min(container.getMaxStackSize(), stack.getMaxStackSize()) - present.getCount());
                if (added <= 0) continue;
                planned.set(slot, stack.copyWithCount(present.getCount() + added));
                left -= added;
            }
            if (left > 0) return false;
        }
        commit(container, planned);
        return true;
    }
}
