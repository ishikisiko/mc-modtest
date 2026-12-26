package com.example.yuanxian.client.sect;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.manor.ArchitectureCatalog;
import com.example.yuanxian.manor.ManorCatalog;
import com.example.yuanxian.resources.AppearanceResources;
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
import net.minecraft.client.renderer.LightTexture;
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
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.jetbrains.annotations.Nullable;

/** 原位家具在区块编网时展开。每个方块状态独立描述自己的切面，不依赖相邻区块或方块实体。 */
@EventBusSubscriber(modid = YuanxianMod.MOD_ID, value = Dist.CLIENT)
public final class SectFurnitureModel extends BakedModelWrapper<BakedModel> {
    private static final int FACE_BYTES = 7;
    private static final Direction[] NORMALS = {Direction.WEST, Direction.EAST, Direction.DOWN,
            Direction.UP, Direction.NORTH, Direction.SOUTH};
    private final TextureAtlasSprite atlas;
    record Pose(byte[] faces, int turns) {}
    private final Pose pose;
    private final Cache<Pose, List<BakedQuad>> cache;

    private SectFurnitureModel(BakedModel base, TextureAtlasSprite atlas, Pose pose,
                               Cache<Pose, List<BakedQuad>> cache) {
        super(base);
        this.atlas = atlas;
        this.pose = pose;
        this.cache = cache;
    }

    @SubscribeEvent
    public static void models(ModelEvent.ModifyBakingResult event) {
        var id = ResourceLocation.fromNamespaceAndPath(YuanxianMod.MOD_ID, "block/sect_furniture/materials");
        var atlas = event.getTextureGetter().apply(new Material(TextureAtlas.LOCATION_BLOCKS, id));
        var parts = read();
        // 经架、画屏和小件的面数差别很大，按面数控制缓存。每次资源重载重新取图集坐标。
        Cache<Pose, List<BakedQuad>> cache = CacheBuilder.newBuilder().maximumWeight(96 * 1024)
                .weigher((Pose key, List<BakedQuad> value) -> Math.max(1, value.size())).build();
        event.getModels().replaceAll((key, model) -> {
            var states = parts.get(key.id());
            if (states == null || key.variant().equals("inventory")) return model;
            var pose = states.get(key.variant());
            if (pose == null) throw new IllegalStateException("宗门陈设缺少模型：" + key);
            return new SectFurnitureModel(model, atlas, pose, cache);
        });
    }

    static Map<ResourceLocation, Map<String, Pose>> read() {
        var catalog = ArchitectureCatalog.get();
        String path = "assets/yuanxian/models/block/sect_furniture/mesh.bin.gz";
        try (var in = new DataInputStream(new GZIPInputStream(AppearanceResources.open(path)))) {
            if (in.readInt() != 0x59584632) throw new IOException("宗门陈设模型头无效");
            int banks = in.readUnsignedShort();
            if (banks == 0 || banks > 1024) throw new IOException("宗门陈设组数越界");
            int remaining = 32 * 1024 * 1024;
            var result = new HashMap<ResourceLocation, Map<String, Pose>>();
            for (int i = 0; i < banks; i++) {
                String name = in.readUTF();
                var key = ResourceLocation.fromNamespaceAndPath(YuanxianMod.MOD_ID, name);
                var states = new HashMap<String, Pose>();
                if (catalog.mesh(name) == null || result.put(key, states) != null)
                    throw new IOException("宗门陈设组名无效：" + name);
                int count = in.readUnsignedShort();
                if (count != catalog.profiles(name).size()) throw new IOException("宗门陈设切格数不符：" + name);
                var sides = catalog.facings(name);
                for (int shape = 0; shape < count; shape++) {
                    int size = in.readUnsignedShort() * FACE_BYTES;
                    remaining -= size;
                    if (remaining < 0) throw new IOException("宗门陈设数据量越界");
                    byte[] data = new byte[size];
                    in.readFully(data);
                    validate(data);
                    for (var side : sides) {
                        String variant = sides.size() == 1 ? "" : "facing=" + side.getSerializedName();
                        if (count > 1) variant += (variant.isEmpty() ? "" : ",") + "shape=" + shape;
                        states.put(variant, new Pose(data, ManorCatalog.turn(side)));
                    }
                }
            }
            if (in.read() != -1) throw new IOException("宗门陈设模型尾部有多余数据");
            return result;
        } catch (IOException e) {
            throw new UncheckedIOException("无法读取宗门陈设模型", e);
        }
    }

    // 每面：三个局部起点、两个切向跨度、材质格和朝向。坐标单位为 1/128 格。
    private static void validate(byte[] data) throws IOException {
        for (int at = 0; at < data.length; at += FACE_BYTES) {
            int code = data[at + 5] & 255;
            int axis = (code >> 3) & 3;
            int width = data[at + 3] & 255, height = data[at + 4] & 255;
            if ((code & 192) != 0 || axis >= 3 || width == 0 || height == 0
                    || (data[at + axis] & 255) > 128
                    || (data[at + (axis + 1) % 3] & 255) + width > 128
                    || (data[at + (axis + 2) % 3] & 255) + height > 128)
                throw new IOException("宗门陈设切面越界");
        }
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random,
                                    ModelData data, @Nullable RenderType layer) {
        return side == null ? cache.asMap().computeIfAbsent(pose, this::bake) : List.of();
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random) {
        return getQuads(state, side, random, ModelData.EMPTY, null);
    }

    static void rotate(int[] pos, int turns) {
        for (int turn = 0; turn < turns; turn++) {
            int x = pos[0];
            pos[0] = 128 - pos[2];
            pos[2] = x;
        }
    }

    private List<BakedQuad> bake(Pose pose) {
        byte[] data = pose.faces();
        var quads = new ArrayList<BakedQuad>(data.length / FACE_BYTES);
        int[] pos = new int[3];
        for (int at = 0; at < data.length; at += FACE_BYTES) {
            int code = (data[at + 5] & 255) << 8 | (data[at + 6] & 255);
            int side = (code >> 10) & 7;
            boolean glow = (code & 8192) != 0;
            int u = (side / 2 + 1) % 3, v = (side / 2 + 2) % 3;
            Direction normal = NORMALS[side];
            if (normal.getAxis().isHorizontal()) {
                for (int turn = 0; turn < pose.turns(); turn++) normal = normal.getClockWise();
            }
            int packed = (normal.getStepX() * 127 & 255) | (normal.getStepY() * 127 & 255) << 8
                    | (normal.getStepZ() * 127 & 255) << 16;
            int[] vertices = new int[32];
            for (int i = 0; i < 4; i++) {
                for (int n = 0; n < 3; n++) pos[n] = data[at + n] & 255;
                int corner = (side & 1) == 1 ? i : (4 - i) % 4;
                if (corner == 1 || corner == 2) pos[u] += data[at + 3] & 255;
                if (corner >= 2) pos[v] += data[at + 4] & 255;
                int k = i * 8;
                vertices[k+3] = -1;
                // 木纹和图案粘在原表面上，先取本地 UV，再绕方块中心转顶点。
                vertices[k+4] = Float.floatToRawIntBits(atlas.getU(uv(code & 31, pos[u])));
                vertices[k+5] = Float.floatToRawIntBits(atlas.getV(uv((code >> 5) & 31, pos[v])));
                rotate(pos, pose.turns());
                for (int n = 0; n < 3; n++) vertices[k+n] = Float.floatToRawIntBits(pos[n] / 128f);
                vertices[k+6] = glow ? LightTexture.FULL_BRIGHT : 0;
                vertices[k+7] = packed;
            }
            quads.add(new BakedQuad(vertices, -1, normal, atlas, !glow, false));
        }
        return List.copyOf(quads);
    }

    private static float uv(int tile, int coordinate) {
        return (tile * 32 + 4 + coordinate * (24 / 128f)) / 1024f;
    }
}
