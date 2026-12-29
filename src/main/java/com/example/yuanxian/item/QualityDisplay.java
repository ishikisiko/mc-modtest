package com.example.yuanxian.item;

import com.example.yuanxian.alchemy.PillQuality;
import com.example.yuanxian.cultivation.meditation.StageBreakthroughPillItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Shared presentation only; each item family retains its own saved quality rules. */
public final class QualityDisplay {
    private QualityDisplay() {}

    public static boolean supports(Item item) {
        return item instanceof com.example.yuanxian.equipment.EquipmentArmorItem
                || item instanceof com.example.yuanxian.equipment.immortal.ImmortalArmorItem
                || item instanceof com.example.yuanxian.forging.WorkshopTool || item instanceof CombatWeaponItem || item instanceof AlchemyPillItem || item instanceof FoundationPillItem || item instanceof NascentPillItem || item instanceof TribulationPillItem || item instanceof NingyuanFruitItem
                || item instanceof StageBreakthroughPillItem;
    }

    public static int quality(ItemStack stack) {
        if (stack.getItem() instanceof NingyuanFruitItem fruit) return fruit.quality();
        if (stack.getItem() instanceof FoundationPillItem) return Math.min(3,PillQuality.get(stack));
        if (stack.getItem() instanceof NascentPillItem || stack.getItem() instanceof TribulationPillItem) return PillQuality.get(stack);
        if (stack.getItem() instanceof AlchemyPillItem || stack.getItem() instanceof StageBreakthroughPillItem) return PillQuality.get(stack);
        var mark = stack.get(ModDataComponents.FORGE_MARK.get());
        return mark == null ? 0 : mark.quality();
    }

    public static int color(int quality) {
        return switch (quality) {
            case 0 -> 0xFFFFFF;
            case 1 -> 0x55FF55;
            case 2 -> 0x5555FF;
            case 3 -> 0xAA55FF;
            case 4 -> 0xFFAA00;
            default -> throw new IllegalArgumentException("Invalid displayed quality: " + quality);
        };
    }
}
