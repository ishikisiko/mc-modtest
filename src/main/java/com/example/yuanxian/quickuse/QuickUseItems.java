package com.example.yuanxian.quickuse;

import com.example.yuanxian.alchemy.AlchemyRules;
import com.example.yuanxian.item.AlchemyPillItem;
import com.example.yuanxian.talisman.TalismanItem;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** 从正上方顺时针排列；缺货时不挪动相邻扇区。 */
public final class QuickUseItems {
    private static final List<ResourceLocation> WHEEL = List.of(
            "pill_qingzhang", "pill_pozhang", "pill_yuyan", "pill_qingshen",
            "pill_dingshen", "pill_humai", "talisman_home", "talisman_recall"
    ).stream().map(path -> ResourceLocation.fromNamespaceAndPath("yuanxian", path)).toList();

    private QuickUseItems() {}

    public static boolean accepts(Item item) {
        return item instanceof AlchemyPillItem || item instanceof TalismanItem;
    }

    public static Item wheelItem(int index) {
        return BuiltInRegistries.ITEM.get(WHEEL.get(index));
    }

    public static int find(Inventory inventory, Item item) {
        for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!stack.isEmpty() && stack.is(item)) return slot;
        }
        return -1;
    }

    public static int count(Inventory inventory, Item item) {
        int total = 0;
        for (var stack : inventory.items) {
            if (stack.is(item)) total += stack.getCount();
        }
        return total;
    }

    /** 优先补同一物品；基础丹药没有同阶时，才选背包中同种的最高阶。 */
    static int priority(Item wanted, Item other) {
        if (wanted == other) return Integer.MAX_VALUE;
        if (wanted instanceof AlchemyPillItem pill && other instanceof AlchemyPillItem candidate
                && AlchemyRules.medicineFamily(pill.effectId()).equals(AlchemyRules.medicineFamily(candidate.effectId()))) {
            return AlchemyRules.medicineTier(candidate.effectId());
        }
        return 0;
    }

    static int replacement(Inventory inventory, Item wanted) {
        int best = 0, found = -1;
        for (int slot = QuickSlots.SIZE; slot < Inventory.INVENTORY_SIZE; slot++) {
            var candidate = inventory.getItem(slot);
            if (candidate.isEmpty()) continue;
            int score = priority(wanted, candidate.getItem());
            if (score > best) {
                best = score;
                found = slot;
                if (score == Integer.MAX_VALUE) break;
            }
        }
        return found;
    }
}
