package com.example.yuanxian.client.forging;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.equipment.traits.InnateGearRules;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

@EventBusSubscriber(modid = YuanxianMod.MOD_ID, value = Dist.CLIENT)
public final class InnateGearTooltip {
    private InnateGearTooltip() { }

    @SubscribeEvent
    public static void tooltip(ItemTooltipEvent event) {
        var traits = InnateGearRules.traits(event.getItemStack());
        if (traits.isEmpty()) return;
        boolean details = Screen.hasShiftDown();
        var lines = event.getToolTip();
        lines.add(Component.literal(details ? "本体特性" : "本体特性 · 按住 Shift 查看详情").withStyle(ChatFormatting.DARK_AQUA));
        for (var trait : traits) {
            lines.add(Component.literal(trait.name()).withStyle(ChatFormatting.AQUA));
            if (details) {
                var font = net.minecraft.client.Minecraft.getInstance().font;
                for (var line : font.split(Component.literal(trait.text()).withStyle(ChatFormatting.GRAY), 240))
                    lines.add(Component.literal(read(line)).withStyle(ChatFormatting.GRAY));
            }
        }
    }

    private static String read(net.minecraft.util.FormattedCharSequence text) {
        var builder = new StringBuilder();
        text.accept((index, style, codePoint) -> { builder.appendCodePoint(codePoint); return true; });
        return builder.toString();
    }
}
