package com.example.yuanxian.client.manor;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.worldplan.roads.RoadCutBlock;
import com.example.yuanxian.worldplan.roads.RoadRules;
import com.example.yuanxian.worldplan.roads.RoadTile;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.jetbrains.annotations.Nullable;

/** 道路表面直接烘焙为四个三角形；只有相邻三角形高度不同时才画中间的斜立面。 */
@EventBusSubscriber(modid = YuanxianMod.MOD_ID, value = Dist.CLIENT)
public final class RoadCutModel extends BakedModelWrapper<BakedModel> {
    private record Point(float x, float z) {}
    private static final Point CENTER = new Point(.5f, .5f);
    private static final Point[] CORNERS = {new Point(0, 0), new Point(1, 0), new Point(1, 1), new Point(0, 1)};
    private static final Direction[] SIDES = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
    private static final RoadTile INVENTORY = RoadCutBlock.inventoryTile();
    private final Map<RoadTile, Mesh> meshes;

    @SubscribeEvent
    public static void models(ModelEvent.ModifyBakingResult event) {
        var rules = RoadRules.load();
        var id = ResourceLocation.fromNamespaceAndPath(YuanxianMod.MOD_ID, rules.diagonal.id());
        var textures = new Textures(rules, event.getTextureGetter());
        Map<RoadTile, Mesh> meshes = new HashMap<>();
        for (var tile : RoadTile.TILES) meshes.put(tile, new Mesh(tile, textures));
        event.getModels().replaceAll((key, model) -> key.id().equals(id) ? new RoadCutModel(model, meshes) : model);
    }

    private RoadCutModel(BakedModel base, Map<RoadTile, Mesh> meshes) {
        super(base);
        this.meshes = meshes;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random,
                                    ModelData data, @Nullable RenderType layer) {
        var mesh = meshes.get(state == null ? INVENTORY : RoadCutBlock.tile(state));
        return side == null ? mesh.free : mesh.faces.getOrDefault(side, List.of());
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random) {
        return getQuads(state, side, random, ModelData.EMPTY, null);
    }

    @Override public List<BakedModel> getRenderPasses(ItemStack stack, boolean fabulous) { return List.of(this); }

    @Override
    public BakedModel applyTransform(ItemDisplayContext context, PoseStack poses, boolean leftHand) {
        originalModel.applyTransform(context, poses, leftHand);
        return this;
    }

    private static final class Textures {
        private final TextureAtlasSprite[] top, side, bottom;

        Textures(RoadRules rules, Function<Material, TextureAtlasSprite> sprites) {
            Function<String, TextureAtlasSprite> sprite = name -> sprites.apply(
                    new Material(TextureAtlas.LOCATION_BLOCKS, ResourceLocation.parse(name)));
            var stone = new HashMap<String, TextureAtlasSprite>();
            for (var slab : rules.style.slabs()) stone.put(slab.full(), sprite.apply(slab.texture()));
            top = new TextureAtlasSprite[] {stone.get(rules.surface), stone.get(rules.style.edgeSurface()),
                    stone.get(rules.style.curbSurface()), sprite.apply("minecraft:block/grass_block_top"),
                    sprite.apply("minecraft:block/sand"), sprite.apply("minecraft:block/snow"),
                    sprite.apply("minecraft:block/deepslate_top")};
            side = top.clone();
            side[RoadTile.GRASS] = sprite.apply("minecraft:block/grass_block_side");
            side[RoadTile.DEEPSLATE] = sprite.apply("minecraft:block/deepslate");
            bottom = top.clone();
            bottom[RoadTile.GRASS] = sprite.apply("minecraft:block/dirt");
        }
    }

    private static final class Mesh {
        private final List<BakedQuad> free = new ArrayList<>();
        private final Map<Direction, List<BakedQuad>> faces = new EnumMap<>(Direction.class);

        Mesh(RoadTile tile, Textures textures) {
            for (int i = 0; i < 4; i++) {
                float height = tile.height(i) * .5f;
                if (height == 0) continue;
                int material = tile.material(i);
                Point a = CORNERS[i], b = CORNERS[(i + 1) % 4];
                var top = triangle(a, CENTER, b, height, Direction.UP, textures.top[material],
                        material == RoadTile.GRASS ? 0 : -1);
                if (height == 1) face(Direction.UP, top);
                else free.add(top);
                face(Direction.DOWN, triangle(a, b, CENTER, 0, Direction.DOWN, textures.bottom[material], -1));
                face(SIDES[i], wall(a, b, 0, height, textures.side[material]));
                float previous = tile.height((i + 3) % 4) * .5f;
                float next = tile.height((i + 1) % 4) * .5f;
                if (height > previous) free.add(wall(CENTER, a, previous, height, textures.side[material]));
                if (height > next) free.add(wall(b, CENTER, next, height, textures.side[material]));
            }
        }

        private void face(Direction side, BakedQuad quad) {
            faces.computeIfAbsent(side, ignored -> new ArrayList<>()).add(quad);
        }
    }

    private static BakedQuad triangle(Point a, Point b, Point c, float y, Direction face,
                                      TextureAtlasSprite sprite, int tint) {
        int[] data = new int[32];
        Point[] points = {a, b, c, c};
        int normal = (face.getStepY() * 127 & 255) << 8;
        for (int i = 0; i < 4; i++) {
            Point p = points[i];
            vertex(data, i, p, y, p.x, face == Direction.UP ? p.z : 1 - p.z, sprite, normal);
        }
        return new BakedQuad(data, tint, face, sprite, true, false);
    }

    private static BakedQuad wall(Point a, Point b, float low, float high, TextureAtlasSprite sprite) {
        float nx = b.z - a.z, nz = a.x - b.x;
        float factor = 127f / (float) Math.sqrt(nx * nx + nz * nz);
        int normal = (Math.round(nx * factor) & 255) | (Math.round(nz * factor) & 255) << 16;
        // 同一条斜边两半使用同一明暗方向，着色器仍能取得真实法线。
        Direction face = nz == 0 ? (nx < 0 ? Direction.WEST : Direction.EAST)
                : (nz < 0 ? Direction.NORTH : Direction.SOUTH);
        int[] data = new int[32];
        for (int i = 0; i < 4; i++) {
            Point p = i < 2 ? a : b;
            float y = i == 0 || i == 3 ? low : high;
            float u = switch (face) {
                case NORTH -> 1 - p.x;
                case EAST -> 1 - p.z;
                case WEST -> p.z;
                default -> p.x;
            };
            vertex(data, i, p, y, u, 1 - y, sprite, normal);
        }
        return new BakedQuad(data, -1, face, sprite, true, false);
    }

    private static void vertex(int[] data, int i, Point point, float y, float u, float v,
                               TextureAtlasSprite sprite, int normal) {
        int offset = i * 8;
        data[offset] = Float.floatToRawIntBits(point.x);
        data[offset + 1] = Float.floatToRawIntBits(y);
        data[offset + 2] = Float.floatToRawIntBits(point.z);
        data[offset + 3] = -1;
        data[offset + 4] = Float.floatToRawIntBits(sprite.getU(u));
        data[offset + 5] = Float.floatToRawIntBits(sprite.getV(v));
        data[offset + 7] = normal;
    }
}
