package com.example.yuanxian.client.golem;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.golem.GolemContent;
import com.example.yuanxian.golem.WorkshopGolem;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(modid = YuanxianMod.MOD_ID, value = Dist.CLIENT)
public final class GolemRenderer extends MobRenderer<WorkshopGolem, GolemModel> {
    public GolemRenderer(EntityRendererProvider.Context context) {
        super(context, new GolemModel(), .36F);
    }

    @Override
    public ResourceLocation getTextureLocation(WorkshopGolem entity) {
        return model.texture(entity);
    }

    @SubscribeEvent
    public static void renderer(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(GolemContent.GOLEM.get(), GolemRenderer::new);
    }
}
