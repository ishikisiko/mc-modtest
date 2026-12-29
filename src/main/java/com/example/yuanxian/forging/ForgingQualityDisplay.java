package com.example.yuanxian.forging;

import com.example.yuanxian.item.ModDataComponents;
import com.example.yuanxian.item.QualityDisplay;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;

/** Presentation only: zero is an unmarked weapon, never a saved ForgeMark quality. */
public final class ForgingQualityDisplay {
    private ForgingQualityDisplay() {}

    public static int quality(ItemStack stack) {
        var mark = stack.get(ModDataComponents.FORGE_MARK.get());
        return mark == null ? 0 : mark.quality();
    }

    public static int color(int quality) {
        return QualityDisplay.color(quality);
    }

    public static Component coloredName(Component base, ItemStack stack) {
        return Component.empty().append(base.copy().withStyle(style -> style.withColor(color(quality(stack)))));
    }

    public static void armorTooltip(ItemStack stack, List<Component> lines) {
        int quality = quality(stack);
        if (!lines.isEmpty()) lines.set(0, lines.getFirst().copy().withStyle(style -> style.withColor(color(quality))));
        lines.add(name(quality));
        var mark = stack.get(ModDataComponents.FORGE_MARK.get());
        if (mark != null && mark.infused()) {
            double value = ForgingRules.get().trait(mark.trait()).value(quality);
            lines.add(Component.translatable("tooltip.yuanxian.forging." + mark.trait(), WorkshopEquipment.amount(value)));
        }
    }

    public static MutableComponent name(int quality) {
        return Component.translatable("forging.yuanxian.quality." + quality)
                .withStyle(style -> style.withColor(color(quality)));
    }
}
