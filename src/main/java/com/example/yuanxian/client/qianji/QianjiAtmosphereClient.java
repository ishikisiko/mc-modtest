package com.example.yuanxian.client.qianji;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.qianji.QianjiContent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(modid=YuanxianMod.MOD_ID,value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
public final class QianjiAtmosphereClient {
    @SubscribeEvent public static void renderers(EntityRenderersEvent.RegisterRenderers event){event.registerBlockEntityRenderer(QianjiContent.ENTITY.get(),QianjiAtmosphereRenderer::new);}
    private QianjiAtmosphereClient(){}
}
