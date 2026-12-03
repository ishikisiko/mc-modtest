package com.example.yuanxian.client.talisman.array;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.talisman.array.TalismanArrayBlock;
import com.example.yuanxian.talisman.array.TalismanArrayContent;
import com.example.yuanxian.talisman.array.TalismanArrayPattern;
import java.util.List;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import org.jetbrains.annotations.Nullable;

@EventBusSubscriber(modid = YuanxianMod.MOD_ID, value = Dist.CLIENT)
public final class TalismanArrayClient {
    private TalismanArrayClient() {}

    @SubscribeEvent public static void resources(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener(TalismanArrayRenderer.RELOAD);
    }

    @SubscribeEvent public static void models(ModelEvent.ModifyBakingResult event) {
        var ids = TalismanArrayContent.maskedModels();
        event.getModels().replaceAll((key, model) -> ids.contains(key.id()) && !key.variant().equals("inventory")
                ? new FormedComponentModel(model) : model);
    }

    @SubscribeEvent public static void screens(RegisterMenuScreensEvent event) {
        event.register(TalismanArrayContent.MENU.get(), TalismanArrayScreen::new);
        event.register(TalismanArrayContent.PORT_MENU.get(), TalismanArrayPortScreen::new);
    }

    @SubscribeEvent public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(TalismanArrayContent.CORE.get(), TalismanArrayRenderer::new);
    }

    private static final class FormedComponentModel extends BakedModelWrapper<BakedModel> {
        private static final ModelProperty<Boolean> FORMED = new ModelProperty<>();
        FormedComponentModel(BakedModel parent) { super(parent); }

        @Override public ModelData getModelData(BlockAndTintGetter view, BlockPos pos, BlockState state, ModelData data) {
            boolean formed = state.getBlock() instanceof TalismanArrayBlock part
                    && TalismanArrayPattern.presentationOwner(view, pos, part.role());
            return originalModel.getModelData(view, pos, state, data).derive().with(FORMED, formed).build();
        }

        @Override public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side,
                                                  RandomSource random, ModelData data, @Nullable RenderType layer) {
            return Boolean.TRUE.equals(data.get(FORMED)) ? List.of() : originalModel.getQuads(state, side, random, data, layer);
        }
    }
}
