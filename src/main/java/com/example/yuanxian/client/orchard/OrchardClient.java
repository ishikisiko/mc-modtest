package com.example.yuanxian.client.orchard;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.orchard.OrchardContent;
import net.minecraft.client.renderer.Sheets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

@EventBusSubscriber(modid=YuanxianMod.MOD_ID,value=Dist.CLIENT)
public final class OrchardClient {
    @SubscribeEvent public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(()->Sheets.addWoodType(OrchardContent.WOOD_TYPE));
    }
    private OrchardClient() { }
}
