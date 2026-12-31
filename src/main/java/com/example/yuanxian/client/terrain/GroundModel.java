package com.example.yuanxian.client.terrain;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.resources.SharedResourcePack.Artwork;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockElement;
import net.minecraft.client.renderer.block.model.BlockElementFace;
import net.minecraft.client.renderer.block.model.BlockFaceUV;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.NamedRenderTypeManager;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import net.neoforged.neoforge.client.model.geometry.IGeometryBakingContext;
import net.neoforged.neoforge.client.model.geometry.IGeometryLoader;
import net.neoforged.neoforge.client.model.geometry.IUnbakedGeometry;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

/** 按世界坐标从四格宽的岩面或土层取样。所有面在资源重载时烘焙，区块建模只需选格。 */
@EventBusSubscriber(modid = YuanxianMod.MOD_ID, value = Dist.CLIENT)
public final class GroundModel extends BakedModelWrapper<BakedModel> {
    private static final ModelProperty<Integer> CELL = new ModelProperty<>();
    private static final ModelData[] CELLS = new ModelData[64];
    static {
        for (int i = 0; i < CELLS.length; i++) CELLS[i] = ModelData.EMPTY.derive().with(CELL, i).build();
    }
    private final BakedModel[] tiles;

    private GroundModel(BakedModel[] tiles) {
        super(tiles[0]);
        this.tiles = tiles;
    }

    @SubscribeEvent
    public static void loaders(ModelEvent.RegisterGeometryLoaders event) {
        event.register(ResourceLocation.fromNamespaceAndPath(YuanxianMod.MOD_ID, "terrain"),
                new Loader(Minecraft.getInstance().getResourceManager()));
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        int cell = (pos.getX() & 3) | ((pos.getY() & 3) << 2) | ((pos.getZ() & 3) << 4);
        return data == ModelData.EMPTY ? CELLS[cell] : data.derive().with(CELL, cell).build();
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random,
                                     ModelData data, @Nullable RenderType layer) {
        if (side == null) return List.of();
        Integer cell = data.get(CELL);
        int tile = cell == null ? 0 : tile(cell, side);
        return tiles[tile].getQuads(state, side, random, data, layer);
    }

    private static int tile(int cell, Direction face) {
        int x = cell & 3, y = (cell >> 2) & 3, z = cell >> 4;
        // 纹理的 V 轴朝下。北、东、底面还需翻转对应的块序，负坐标沿用同一网格。
        return switch (face) {
            case NORTH -> (3 - x) + 4 * (3 - y);
            case SOUTH -> x + 4 * (3 - y);
            case WEST -> z + 4 * (3 - y);
            case EAST -> (3 - z) + 4 * (3 - y);
            case UP -> x + 4 * z;
            case DOWN -> x + 4 * (3 - z);
        };
    }

    private record Loader(ResourceManager resources) implements IGeometryLoader<Geometry> {
        @Override
        public Geometry read(JsonObject json, JsonDeserializationContext context) {
            var textures = json.getAsJsonObject("textures");
            var path = ResourceLocation.parse(textures.get("side").getAsString())
                    .withPath(name -> "textures/" + name + ".png");
            // 玩家只覆盖了原版同名 PNG 时，要显示整张替换图，不能截取它的四分之一。
            boolean tiled = resources.getResource(path)
                    .map(resource -> Artwork.GROUND.id().equals(resource.sourcePackId())).orElse(false);
            return new Geometry(tiled, textures.has("cap"), textures.has("top0"),
                    json.has("single_face") && json.get("single_face").getAsBoolean());
        }
    }

    private record Geometry(boolean tiled, boolean cap, boolean grass, boolean singleFace)
            implements IUnbakedGeometry<Geometry> {
        @Override
        public BakedModel bake(IGeometryBakingContext context, ModelBaker baker,
                               Function<Material, TextureAtlasSprite> getter, ModelState state, ItemOverrides overrides) {
            var side = getter.apply(context.getMaterial("side"));
            var top = cap && tiled ? getter.apply(context.getMaterial("cap")) : side;
            var layers = NamedRenderTypeManager.get(ResourceLocation.withDefaultNamespace(grass ? "cutout_mipped" : "solid"));
            // 菌盖仍由原版 multipart 指定六个外面和内侧菌肉。把旋转后的法向作为取样方向。
            Direction only = singleFace ? state.getRotation().rotateTransform(Direction.NORTH) : null;
            var tiles = new BakedModel[16];
            for (int i = 0; i < tiles.length; i++) {
                var model = new SimpleBakedModel.Builder(true, true, true, context.getTransforms(), overrides).particle(side);
                int grassVariant = i % 4 + i / 4;
                for (var face : Direction.values()) {
                    if (only != null && only != face) continue;
                    if (grass && face == Direction.UP) {
                        var lawn = getter.apply(context.getMaterial("top" + grassVariant % 4));
                        addFace(model, face, lawn, 0, false, 0);
                        continue;
                    }
                    boolean horizontal = face.getAxis().isHorizontal();
                    addFace(model, face, horizontal ? side : top, i, tiled, -1);
                    if (grass && horizontal) {
                        var edge = getter.apply(context.getMaterial("edge" + grassVariant % 3));
                        addFace(model, face, edge, 0, false, 0);
                    }
                }
                tiles[i] = model.build(layers);
            }
            return new GroundModel(tiles);
        }

        private static void addFace(SimpleBakedModel.Builder model, Direction face, TextureAtlasSprite sprite,
                                    int tile, boolean tiled, int tint) {
            float size = tiled ? 4 : 16;
            int index = tiled ? tile : 0;
            float u = (index % 4) * 4, v = (index / 4) * 4;
            var uv = new BlockFaceUV(new float[]{u, v, u + size, v + size}, 0);
            var material = new BlockElementFace(face, tint, "#side", uv);
            var cube = new BlockElement(new Vector3f(), new Vector3f(16, 16, 16), Map.of(face, material), null, true);
            model.addCulledFace(face, BlockModel.bakeFace(cube, material, sprite, face, BlockModelRotation.X0_Y0));
        }
    }
}
