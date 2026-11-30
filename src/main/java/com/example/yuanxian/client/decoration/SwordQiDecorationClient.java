package com.example.yuanxian.client.decoration;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.decoration.SwordQiDecorationContent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(modid = YuanxianMod.MOD_ID, value = Dist.CLIENT)
public final class SwordQiDecorationClient {
    @SubscribeEvent public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(SwordQiDecorationContent.ENTITY.get(), SwordQiPedestalRenderer::new);
    }
    private SwordQiDecorationClient() { }
}
