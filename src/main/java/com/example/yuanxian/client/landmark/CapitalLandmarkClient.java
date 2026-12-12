package com.example.yuanxian.client.landmark;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.worldplan.landmark.CapitalLandmarkContent;
import com.example.yuanxian.worldplan.landmark.DonghuangTransferMenu;
import com.example.yuanxian.worldplan.landmark.LandmarkAnchor;
import com.example.yuanxian.worldplan.landmark.LandmarkMenu;
import com.example.yuanxian.worldplan.landmark.LandmarkPattern;
import com.example.yuanxian.worldplan.landmark.LandmarkSurfaceBlock;
import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import org.jetbrains.annotations.Nullable;

@EventBusSubscriber(modid=YuanxianMod.MOD_ID,value=Dist.CLIENT)
public final class CapitalLandmarkClient {
    private static final ModelProperty<Integer> CELL = new ModelProperty<>();
    private static final Direction[] SIDES = {Direction.WEST, Direction.EAST, Direction.DOWN,
            Direction.UP, Direction.NORTH, Direction.SOUTH};

    @SubscribeEvent
    public static void models(ModelEvent.ModifyBakingResult event) {
        var location = ResourceLocation.fromNamespaceAndPath(YuanxianMod.MOD_ID, "block/capital_landmark/atlas");
        var sprite = event.getTextureGetter().apply(new Material(TextureAtlas.LOCATION_BLOCKS, location));
        var models = new java.util.HashMap<ResourceLocation, SurfaceModel>();
        event.getModels().replaceAll((key,model) -> {
            if (!key.id().equals(CapitalLandmarkContent.SURFACE.getId())
                    && !key.id().equals(CapitalLandmarkContent.DISPLAY.getId())) return model;
            return models.computeIfAbsent(key.id(), ignored -> new SurfaceModel(model,sprite));
        });
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(CapitalLandmarkContent.ENTITY.get(),LandmarkLights::new);
    }

    @SubscribeEvent
    public static void screens(RegisterMenuScreensEvent event) {
        event.register(DonghuangTransferMenu.TYPE.get(), DonghuangTransferScreen::new);
        event.register(LandmarkMenu.TYPE.get(), LandmarkScreen::create);
    }

    private static BakedQuad bake(LandmarkMesh.Face face, TextureAtlasSprite sprite) {
        int[] values = new int[32];
        Direction normal = face.direction();
        int packedNormal = (normal.getStepX()*127 & 255)
                | (normal.getStepY()*127 & 255)<<8 | (normal.getStepZ()*127 & 255)<<16;
        for (int vertex = 0; vertex < 4; vertex++) {
            var point = face.vertex(vertex);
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

    private static final class SurfaceModel extends BakedModelWrapper<BakedModel> {
        private final TextureAtlasSprite atlas;
        private final LandmarkMesh mesh = LandmarkMesh.INSTANCE;
        private final Cache<Integer,List<BakedQuad>> pieces = CacheBuilder.newBuilder().maximumSize(4096).build();

        private SurfaceModel(BakedModel original, TextureAtlasSprite sprite) {
            super(original);
            atlas = sprite;
        }

        @Override public ModelData getModelData(BlockAndTintGetter world, BlockPos pos, BlockState state, ModelData data) {
            var cell = LandmarkPattern.cell(state, pos);
            if (cell == null) return data;
            var form = LandmarkAnchor.clientForm(cell,pos);
            if (form == LandmarkAnchor.Form.ASSEMBLING) return data;
            if (form == LandmarkAnchor.Form.FORMED) {
                if (mesh.start(cell.index()) == mesh.end(cell.index())) return data;
                return data.derive().with(CELL,cell.index()).build();
            }
            // 未成形时露出原料整格，包括被移去的方块周围原本没有雕面的侧壁。
            int exposed = 0;
            for (int i = 0; i < SIDES.length; i++) {
                if (!(world.getBlockState(pos.relative(SIDES[i])).getBlock() instanceof LandmarkSurfaceBlock))
                    exposed |= 1 << i;
            }
            return exposed == 0 ? data : data.derive().with(CELL, -((cell.role() << 6) | exposed)).build();
        }

        @Override public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side,
                                                  RandomSource random, ModelData data, @Nullable RenderType layer) {
            Integer index = data.get(CELL);
            if (side != null || index == null) return List.of();
            return pieces.asMap().computeIfAbsent(index,this::build);
        }

        private List<BakedQuad> build(int index) {
            var quads = new ArrayList<BakedQuad>();
            if (index >= 0) {
                for (int at = mesh.start(index); at < mesh.end(index); at += LandmarkMesh.FACE_BYTES)
                    quads.add(bake(mesh.face(at),atlas));
            } else {
                int key = -index;
                for (int i = 0; i < SIDES.length; i++) {
                    if ((key & (1 << i)) != 0) quads.add(bake(mesh.rough(key >> 6,i),atlas));
                }
            }
            return List.copyOf(quads);
        }
    }

    private CapitalLandmarkClient() {}
}
