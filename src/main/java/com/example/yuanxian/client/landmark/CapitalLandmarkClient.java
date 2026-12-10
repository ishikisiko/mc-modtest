package com.example.yuanxian.client.landmark;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.worldplan.landmark.CapitalLandmarkContent;
import com.example.yuanxian.worldplan.landmark.LandmarkSurfaceBlock;
import com.example.yuanxian.worldplan.landmark.DonghuangTransferMenu;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.jetbrains.annotations.Nullable;

@EventBusSubscriber(modid=YuanxianMod.MOD_ID,value=Dist.CLIENT)
public final class CapitalLandmarkClient {
    @SubscribeEvent
    public static void models(ModelEvent.ModifyBakingResult event) {
        List<List<BakedQuad>> pieces = new ArrayList<>(LandmarkSurfaceBlock.partCount());
        for (var art : LandmarkMesh.LANDMARKS) {
            var location = ResourceLocation.fromNamespaceAndPath(YuanxianMod.MOD_ID,"block/capital_landmark/"+art.id());
            var sprite = event.getTextureGetter().apply(new Material(TextureAtlas.LOCATION_BLOCKS,location));
            for (var part : art.parts()) {
                pieces.add(part.faces().stream().map(face -> bake(face,sprite)).toList());
            }
        }
        List<List<BakedQuad>> quads = List.copyOf(pieces);
        event.getModels().replaceAll((key,model) -> key.id().equals(CapitalLandmarkContent.SURFACE.getId())
                ? new SurfaceModel(model,quads) : model);
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(CapitalLandmarkContent.ENTITY.get(),LandmarkLights::new);
    }

    @SubscribeEvent
    public static void screens(RegisterMenuScreensEvent event) {
        event.register(DonghuangTransferMenu.TYPE.get(), DonghuangTransferScreen::new);
    }

    private static BakedQuad bake(LandmarkMesh.Face face, TextureAtlasSprite sprite) {
        int[] values = new int[32];
        Direction normal = face.direction();
        int packedNormal = (normal.getStepX()*127 & 255)
                | (normal.getStepY()*127 & 255)<<8 | (normal.getStepZ()*127 & 255)<<16;
        for (int vertex = 0; vertex < 4; vertex++) {
            var point = face.vertices().get(vertex);
            int index = vertex*8;
            values[index] = Float.floatToRawIntBits(point.x());
            values[index+1] = Float.floatToRawIntBits(point.y());
            values[index+2] = Float.floatToRawIntBits(point.z());
            values[index+3] = -1;
            values[index+4] = Float.floatToRawIntBits(sprite.getU(point.u()));
            values[index+5] = Float.floatToRawIntBits(sprite.getV(point.v()));
            values[index+7] = packedNormal;
        }
        return new BakedQuad(values,-1,normal,sprite,true,false);
    }

    /** 整件纹理按世界方块分格，交给原生区块渲染。 */
    private static final class SurfaceModel extends BakedModelWrapper<BakedModel> {
        private final List<List<BakedQuad>> pieces;

        private SurfaceModel(BakedModel original, List<List<BakedQuad>> pieces) {
            super(original);
            this.pieces = pieces;
        }

        @Override public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random) {
            if (state == null || side != null) return List.of();
            return pieces.get(state.getValue(LandmarkSurfaceBlock.PART));
        }

        @Override public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side,
                                                  RandomSource random, ModelData data, @Nullable RenderType layer) {
            return getQuads(state,side,random);
        }
    }

    private CapitalLandmarkClient() {}
}
