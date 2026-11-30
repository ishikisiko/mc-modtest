package com.example.yuanxian.client.production;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.production.ProductionContent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = YuanxianMod.MOD_ID, value = Dist.CLIENT)
public final class ProductionClientEvents {
    @SubscribeEvent public static void screens(RegisterMenuScreensEvent event) {
        event.register(ProductionContent.MENU.get(), ProductionScreen::new);
    }

    private ProductionClientEvents() { }
}
