package com.example.yuanxian.item;

import com.example.yuanxian.alchemy.AlchemyRules;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

public final class NingyuanFruitItem extends Item {
    private final int quality;

    public NingyuanFruitItem(Properties properties, int quality) {
        super(properties);
        this.quality = quality;
    }

    public int quality() { return quality; }

    @Override public Component getName(ItemStack stack) {
        return super.getName(stack).copy().withColor(QualityDisplay.color(quality));
    }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        String id = BuiltInRegistries.ITEM.getKey(this).toString();
        var pills = AlchemyRules.get().recipes().stream().filter(recipe -> recipe.ingredients().contains(id))
                .map(AlchemyRules.Recipe::output).distinct().toList();
        if (pills.isEmpty()) return;
        var hint = Component.literal("可炼制：").withStyle(ChatFormatting.GRAY);
        for (int i = 0; i < pills.size(); i++) {
            if (i > 0) hint.append("、");
            hint.append(BuiltInRegistries.ITEM.get(ResourceLocation.parse(pills.get(i))).getDescription());
        }
        lines.add(hint);
    }
}
