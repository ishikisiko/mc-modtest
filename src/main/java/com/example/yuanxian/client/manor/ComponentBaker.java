package com.example.yuanxian.client.manor;

import com.example.yuanxian.client.qianji.ProceduralBooksModel;
import com.example.yuanxian.manor.ArchitectureCatalog;
import com.example.yuanxian.manor.ArchitectureCatalog.Box;
import com.example.yuanxian.manor.ArchitectureCatalog.Layer;
import com.example.yuanxian.manor.ArchitectureCatalog.Part;
import com.example.yuanxian.manor.ManorCatalog;
import com.example.yuanxian.qianji.ProceduralBooks;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockElement;
import net.minecraft.client.renderer.block.model.BlockElementFace;
import net.minecraft.client.renderer.block.model.BlockFaceUV;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.NamedRenderTypeManager;
import net.neoforged.neoforge.client.RenderTypeGroup;
import net.neoforged.neoforge.client.model.CompositeModel;
import net.neoforged.neoforge.client.model.ExtraFaceData;
import org.joml.Vector3f;

/** 每次资源重载创建一份。只绑定本轮图集；可见面在首次使用时烘焙，并跨楼宇共用。 */
final class ComponentBaker {
    // 顺序与 tools/lord_manors/surfaces.py 的 FACES 一致。
    private static final Direction[] SIDES = {Direction.WEST, Direction.EAST, Direction.DOWN,
            Direction.UP, Direction.NORTH, Direction.SOUTH};
    private record Key(Part part, BlockModelRotation rotation) {}
    private record Face(Direction cull, BakedQuad quad) {}

    private final Map<ResourceLocation, TextureAtlasSprite> sprites = new HashMap<>();
    private final Map<String, TextureAtlasSprite> books = new HashMap<>();
    private final Map<Layer, RenderTypeGroup> layers = new EnumMap<>(Layer.class);
    private final Map<Key, List<Face>> quads = new ConcurrentHashMap<>();

    ComponentBaker(Function<Material, TextureAtlasSprite> getter) {
        var catalog = ArchitectureCatalog.get();
        for (var name : catalog.textures())
            sprites.put(name, getter.apply(new Material(TextureAtlas.LOCATION_BLOCKS, name)));
        var roles = ProceduralBooks.rules().roles();
        for (int i = 0; i < roles.size(); ++i) {
            var name = catalog.bookTextures().get(i);
            books.put(roles.get(i), getter.apply(new Material(TextureAtlas.LOCATION_BLOCKS, name)));
        }
        for (var layer : Layer.values()) {
            var id = ResourceLocation.withDefaultNamespace(layer.name().toLowerCase(java.util.Locale.ROOT));
            layers.put(layer, NamedRenderTypeManager.get(id));
        }
    }

    TextureAtlasSprite particle(ManorCatalog.Profile profile) {
        return sprites.get(profile.model().particle());
    }

    BakedModel bake(ManorCatalog.Profile profile, BlockModelRotation rotation, ItemTransforms transforms) {
        var builders = new EnumMap<Layer, SimpleBakedModel.Builder>(Layer.class);
        var particle = particle(profile);
        for (Part part : profile.model().parts()) {
            var builder = builders.computeIfAbsent(part.finish().layer(), layer ->
                    new SimpleBakedModel.Builder(layer != Layer.TRANSLUCENT, true, true, transforms, ItemOverrides.EMPTY)
                            .particle(particle));
            for (var face : quads.computeIfAbsent(new Key(part, rotation), this::bakePart)) {
                if (face.cull == null) builder.addUnculledFace(face.quad);
                else builder.addCulledFace(face.cull, face.quad);
            }
        }
        BakedModel model;
        if (builders.isEmpty()) {
            // 只包含书册区域的格子没有静态木框。
            builders.put(Layer.SOLID, new SimpleBakedModel.Builder(true, true, true, transforms, ItemOverrides.EMPTY)
                    .particle(particle));
        }
        if (builders.size() == 1) {
            var entry = builders.entrySet().iterator().next();
            model = entry.getValue().build(layers.get(entry.getKey()));
        } else {
            var composite = CompositeModel.Baked.builder(true, true, true, particle, ItemOverrides.EMPTY, transforms);
            builders.forEach((layer, builder) -> composite.addLayer(builder.build(layers.get(layer))));
            model = composite.build();
        }
        if (!profile.books().isEmpty())
            model = new ProceduralBooksModel(model, profile.books(), books, rotation);
        return model;
    }

    private List<Face> bakePart(Key key) {
        var base = key.part.base();
        var finish = key.part.finish();
        var b = base.box();
        var sprite = sprites.get(finish.texture());
        var faces = new EnumMap<Direction, BlockElementFace>(Direction.class);
        for (int i = 0; i < SIDES.length; i++) {
            if ((base.mask() & (1 << i)) == 0) continue;
            var side = SIDES[i];
            var uv = finish.uv();
            BlockFaceUV region;
            if (uv != null) {
                region = new BlockFaceUV(new float[]{uv.u(), uv.v(), uv.u1(), uv.v1()}, uv.rotation());
            } else {
                var area = defaultUv(b, side);
                // 与 tools/lord_manors/surfaces.py 的 turned_uv 一致。
                region = finish.lengthwise()
                        ? new BlockFaceUV(new float[]{area[1], 16-area[2], area[3], 16-area[0]}, 90)
                        : new BlockFaceUV(area, 0);
            }
            Direction cull = finish.layer() == Layer.SOLID && onBoundary(b, side) ? side : null;
            faces.put(side, new BlockElementFace(cull, -1, "#surface", region));
        }
        int light = finish.light();
        var faceData = light == 0 ? ExtraFaceData.DEFAULT : new ExtraFaceData(-1, light, light, false);
        var element = new BlockElement(new Vector3f(b.x(), b.y(), b.z()),
                new Vector3f(b.x1(), b.y1(), b.z1()), faces, null, light == 0, faceData);
        var result = new ArrayList<Face>(faces.size());
        faces.forEach((side, face) -> {
            Direction cull = face.cullForDirection() == null ? null : key.rotation.getRotation().rotateTransform(side);
            result.add(new Face(cull, BlockModel.bakeFace(element, face, sprite, side, key.rotation)));
        });
        return List.copyOf(result);
    }

    static boolean onBoundary(Box box, Direction side) {
        return switch (side) {
            case WEST -> box.x() == 0;
            case EAST -> box.x1() == 16;
            case DOWN -> box.y() == 0;
            case UP -> box.y1() == 16;
            case NORTH -> box.z() == 0;
            case SOUTH -> box.z1() == 16;
        };
    }

    static float[] defaultUv(Box b, Direction side) {
        return switch (side) {
            case NORTH -> new float[]{16-b.x1(), 16-b.y1(), 16-b.x(), 16-b.y()};
            case SOUTH -> new float[]{b.x(), 16-b.y1(), b.x1(), 16-b.y()};
            case WEST -> new float[]{b.z(), 16-b.y1(), b.z1(), 16-b.y()};
            case EAST -> new float[]{16-b.z1(), 16-b.y1(), 16-b.z(), 16-b.y()};
            case DOWN, UP -> new float[]{b.x(), b.z(), b.x1(), b.z1()};
        };
    }
}
