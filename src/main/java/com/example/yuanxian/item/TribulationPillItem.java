package com.example.yuanxian.item;

import com.example.yuanxian.alchemy.PillQuality;
import com.example.yuanxian.cultivation.tribulation.TribulationPillRules;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** A pill paid from the inventory when the corresponding trial starts. */
public final class TribulationPillItem extends Item {
    private final String id;

    public TribulationPillItem(Properties properties, String id) {
        super(properties.stacksTo(16));
        this.id = id;
    }

    public ItemStack findDose(Inventory inventory) {
        ItemStack selected = inventory.getSelected();
        if (selected.is(this)) return selected;
        for (ItemStack stack : inventory.items) {
            if (stack.is(this)) return stack;
        }
        return ItemStack.EMPTY;
    }

    @Override
    public Component getName(ItemStack stack) {
        int quality = PillQuality.get(stack);
        return PillQuality.name(quality).copy().append(super.getName(stack)).withColor(QualityDisplay.color(quality));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.yuanxian.alchemy.pill_" + id));
        lines.add(Component.literal("优先消耗主手丹药，其次按背包顺序取用。"));
        int reduction = TribulationPillRules.get().higherReduction(PillQuality.get(stack));
        if (reduction > 0) lines.add(Component.literal("引劫时原始雷伤降低 " + reduction + "%。"));
    }
}
