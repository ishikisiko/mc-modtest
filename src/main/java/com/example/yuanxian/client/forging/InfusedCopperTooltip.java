package com.example.yuanxian.client.forging;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.forging.InfusionRules;
import com.example.yuanxian.item.ModDataComponents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

@EventBusSubscriber(modid=YuanxianMod.MOD_ID,value=Dist.CLIENT)
public final class InfusedCopperTooltip {
    @SubscribeEvent public static void tooltip(ItemTooltipEvent event){
        var stack=event.getItemStack();var progress=stack.get(ModDataComponents.COPPER_INFUSION.get());
        if(progress!=null)
            event.getToolTip().add(Component.translatable("tooltip.yuanxian.infused_copper",progress.paidQi(),InfusionRules.get().qiPerIngot()).withStyle(ChatFormatting.GOLD));
    }
}
