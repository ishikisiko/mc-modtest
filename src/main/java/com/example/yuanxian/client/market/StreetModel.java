package com.example.yuanxian.client.market;

import com.example.yuanxian.resources.AppearanceResources;
import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.market.StreetBlock;
import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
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
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import org.jetbrains.annotations.Nullable;

/** 仅在区块编网时展开当前格的构件，材质重载会连同有界缓存一起替换。 */
@EventBusSubscriber(modid = YuanxianMod.MOD_ID, value = Dist.CLIENT)
public final class StreetModel extends BakedModelWrapper<BakedModel> {
    private static final ModelProperty<Integer> CELL = new ModelProperty<>();
    static final Direction[] NORMALS = {Direction.WEST, Direction.EAST, Direction.DOWN,
            Direction.UP, Direction.NORTH, Direction.SOUTH};
    // 低三位依次选择 X、Y、Z 的上下界，从每个外表面向内看均逆时针排列。
    static final int[][] CORNERS = {{0,4,6,2}, {5,1,3,7}, {0,1,5,4}, {6,7,3,2}, {1,0,2,3}, {4,5,7,6}};

    private final TextureAtlasSprite atlas;
    private final int[] offsets;
    private final byte[] boxes;
    private final Cache<Integer,List<BakedQuad>> cache = CacheBuilder.newBuilder().maximumSize(2048).build();

    @SubscribeEvent
    public static void models(ModelEvent.ModifyBakingResult event) {
        Map<ResourceLocation, String> regions = new HashMap<>();
        for (String region : StreetBlock.regions()) {
            regions.put(ResourceLocation.fromNamespaceAndPath(YuanxianMod.MOD_ID, "capital_street_" + region), region);
        }
        Map<String, StreetModel> models = new HashMap<>();
        event.getModels().replaceAll((key, model) -> {
            String id = regions.get(key.id());
            if (id == null) return model;
            return models.computeIfAbsent(id, region -> {
                var texture = ResourceLocation.fromNamespaceAndPath(YuanxianMod.MOD_ID, "block/capital_street/" + region);
                var sprite = event.getTextureGetter().apply(new Material(TextureAtlas.LOCATION_BLOCKS, texture));
                return new StreetModel(model, region, sprite);
            });
        });
    }

    private StreetModel(BakedModel original, String region, TextureAtlasSprite atlas) {
        super(original);
        this.atlas = atlas;
        String path = "assets/yuanxian/capital_street/" + region + ".bin.gz";
        try (var in = new DataInputStream(new GZIPInputStream(AppearanceResources.open(path)))) {
            int count = StreetBlock.cellCount(region);
            if (in.readInt() != 0x59584d31 || in.readInt() != count) throw new IOException("街坊模型与碰撞格不匹配");
            offsets = new int[count + 1];
            for (int i = 0; i < count; i++) {
                int size = in.readInt();
                if (size < 0 || size > 65536 || offsets[i] + size > 32 * 1024 * 1024)
                    throw new IOException("街坊构件长度异常");
                offsets[i + 1] = offsets[i] + size;
            }
            boxes = new byte[offsets[count]];
            in.readFully(boxes);
            if (in.read() != -1) throw new IOException("街坊构件末尾有冗余数据");
        } catch (IOException e) {
            throw new UncheckedIOException("无法读取街坊模型 " + region, e);
        }
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        return data.derive().with(CELL, StreetBlock.address(state, pos)).build();
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random,
                                    ModelData data, @Nullable RenderType layer) {
        if (side != null) return List.of();
        Integer cell = data.get(CELL);
        if (cell == null || cell >= offsets.length - 1 || offsets[cell] == offsets[cell+1]) return List.of();
        return cache.asMap().computeIfAbsent(cell, this::build);
    }

    private List<BakedQuad> build(int cell) {
        List<BakedQuad> result = new ArrayList<>();
        int end = offsets[cell+1];
        for (int at = offsets[cell]; at < end;) {
            int descriptor = (boxes[at+6] & 255) << 8 | (boxes[at+7] & 255);
            boolean letter = (descriptor & 512) != 0;
            int material = descriptor & 511;
            if (descriptor >>> 10 == 0) {
                // 斜放构件的一个面：首字节为顶点数，其后每点三字节，单位 1/192 格。
                int count = boxes[at] & 255;
                float[] points = new float[count * 3];
                for (int i = 0; i < points.length; i++) points[i] = (boxes[at + 8 + i] & 255) / 192f;
                polygon(points, material, result);
                at += 8 + points.length;
                continue;
            }
            for (int side = 0; side < NORMALS.length; side++) {
                if ((descriptor & (1024 << side)) != 0) result.add(quad(at, side, material, letter));
            }
            at += letter ? 12 : 8;
        }
        return List.copyOf(result);
    }

    /** 凸多边形按扇形拆成四边形，三角形补一个重合点；贴图沿最接近的轴向投影，与直角面同一套规则。 */
    private void polygon(float[] points, int material, List<BakedQuad> result) {
        int count = points.length / 3;
        float[] normal = newell(points);
        float length = (float) Math.sqrt(normal[0]*normal[0] + normal[1]*normal[1] + normal[2]*normal[2]);
        if (count < 3 || length == 0) return;
        int side = nearest(normal);
        int packed = ((int) (normal[0] / length * 127) & 255) | ((int) (normal[1] / length * 127) & 255) << 8
                | ((int) (normal[2] / length * 127) & 255) << 16;
        for (int[] corners : fan(count)) {
            int[] data = new int[32];
            for (int j = 0; j < 4; j++) {
                int index = corners[j];
                float x = points[index*3], y = points[index*3+1], z = points[index*3+2];
                float u = side < 2 ? z : x;
                float v = side == 2 ? z : side == 3 ? 1 - z : y;
                if (side == 1 || side == 4) u = 1 - u;
                vertex(data, j, x, y, z, u, v, material, packed);
            }
            result.add(new BakedQuad(data, -1, NORMALS[side], atlas, true, false));
        }
    }

    /** 以首点为扇心，每两条边合成一个四边形，剩一条边时末点重复成三角形。 */
    static int[][] fan(int count) {
        int[][] quads = new int[Math.max(0, (count - 1) / 2)][];
        for (int i = 0; i < quads.length; i++) {
            int first = 1 + 2 * i;
            quads[i] = new int[] {0, first, first + 1, Math.min(first + 2, count - 1)};
        }
        return quads;
    }

    /** 右手定则的面积向量；顶点逆时针朝外时指向外侧。 */
    static float[] newell(float[] points) {
        float[] n = new float[3];
        int count = points.length / 3;
        for (int i = 0; i < count; i++) {
            int a = i * 3, b = (i + 1) % count * 3;
            n[0] += (points[a+1] - points[b+1]) * (points[a+2] + points[b+2]);
            n[1] += (points[a+2] - points[b+2]) * (points[a] + points[b]);
            n[2] += (points[a] - points[b]) * (points[a+1] + points[b+1]);
        }
        return n;
    }

    /** 法向分量绝对值最大的轴，返回 NORMALS 下标。 */
    static int nearest(float[] n) {
        float x = Math.abs(n[0]), y = Math.abs(n[1]), z = Math.abs(n[2]);
        if (x >= y && x >= z) return n[0] < 0 ? 0 : 1;
        if (y >= z) return n[1] < 0 ? 2 : 3;
        return n[2] < 0 ? 4 : 5;
    }

    private void vertex(int[] data, int j, float x, float y, float z, float u, float v, int material, int packed) {
        int k = j * 8;
        data[k] = Float.floatToRawIntBits(x);
        data[k+1] = Float.floatToRawIntBits(y);
        data[k+2] = Float.floatToRawIntBits(z);
        data[k+3] = -1;
        data[k+4] = Float.floatToRawIntBits(atlas.getU(((material % 16)*40 + 4 + u*32) / 640f));
        data[k+5] = Float.floatToRawIntBits(atlas.getV(((material / 16)*40 + 4 + (1-v)*32) / 640f));
        data[k+7] = packed;
    }

    private BakedQuad quad(int at, int side, int material, boolean letter) {
        Direction normal = NORMALS[side];
        int packed = (normal.getStepX() * 127 & 255) | (normal.getStepY() * 127 & 255) << 8
                | (normal.getStepZ() * 127 & 255) << 16;
        int[] data = new int[32];
        for (int j = 0; j < 4; j++) {
            int corner = CORNERS[side][j];
            float x = boxes[at + 3 * (corner & 1)] / 64f;
            float y = boxes[at + 1 + 3 * (corner >> 1 & 1)] / 64f;
            float z = boxes[at + 2 + 3 * (corner >> 2)] / 64f;
            float u = side < 2 ? z : x;
            float v = side == 2 ? z : side == 3 ? 1 - z : y;
            if (letter && side != 2 && side != 3) {
                u = (boxes[at+8+(side < 2 ? corner >> 2 : corner & 1)] & 255) / 255f;
                v = (boxes[at+10+(corner >> 1 & 1)] & 255) / 255f;
            }
            if (side == 1 || side == 4) u = 1 - u;
            vertex(data, j, x, y, z, u, v, material, packed);
        }
        return new BakedQuad(data, -1, normal, atlas, true, false);
    }
}
