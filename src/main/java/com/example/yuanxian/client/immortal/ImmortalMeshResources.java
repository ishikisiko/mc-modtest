package com.example.yuanxian.client.immortal;

import com.example.yuanxian.client.cultivation.motion.MeditationSurface;
import com.example.yuanxian.equipment.EquipmentCatalogue;
import com.example.yuanxian.equipment.immortal.ImmortalEquipmentCatalogue;
import com.example.yuanxian.equipment.immortal.ImmortalMeshData;
import com.example.yuanxian.equipment.immortal.ImmortalMeshData.Material;
import com.example.yuanxian.equipment.immortal.ImmortalMeshData.Surface;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.item.ArmorItem;

/** 全部套装读完才一次替换；重载失败时保留上一份。 */
public final class ImmortalMeshResources implements ResourceManagerReloadListener {
    public static final ImmortalMeshResources INSTANCE = new ImmortalMeshResources();

    /** 一个部件。弯折袖臂和打坐用的细分面只在第一次用到时计算。 */
    static final class Mesh {
        private final Surface surface;
        private float[] arm;
        private List<MeditationSurface.Vertex> meditation;
        Mesh(Surface surface) { this.surface = surface; }
        Surface surface() { return surface; }
        float[] quads() { return surface.quads(); }
        float[] arm() {
            if (arm == null) arm = ImmortalArmTessellation.split(surface.quads());
            return arm;
        }
        List<MeditationSurface.Vertex> meditation() {
            if (meditation == null) meditation = ImmortalArmTessellation.meditation(surface.quads());
            return meditation;
        }
    }
    /** 同一部位、同一体型的部件，按绘制先后分组。 */
    record Layers(List<Mesh> opaque, List<Mesh> lights, List<Mesh> glass, List<Mesh> glassLights) {
        private static Layers of(List<Mesh> meshes) {
            List<List<Mesh>> groups = List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
            for (var mesh : meshes) {
                groups.get((mesh.surface.material() == Material.GLASS ? 2 : 0) + (mesh.surface.light() == null ? 0 : 1)).add(mesh);
            }
            return new Layers(List.copyOf(groups.get(0)), List.copyOf(groups.get(1)), List.copyOf(groups.get(2)), List.copyOf(groups.get(3)));
        }
    }
    record Loaded(ImmortalMeshData data, RenderType cutout, RenderType glass, @Nullable RenderType light,
            Map<String, Layers> standard, Map<String, Layers> slim) {
        Layers layers(String slot, boolean slim) { return (slim ? this.slim : standard).get(slot); }
    }

    private volatile Map<ResourceLocation, Loaded> snapshot = Map.of();
    Loaded get(ResourceLocation model) { return snapshot.get(model); }

    @Override public void onResourceManagerReload(ResourceManager manager) {
        Map<ResourceLocation, Loaded> next = new HashMap<>();
        for (var item : ImmortalEquipmentCatalogue.armor()) {
            var loaded = next.computeIfAbsent(item.model(), at -> load(manager, at));
            if (!loaded.data().setId().equals(item.setId()) || loaded.data().level() != item.level())
                throw new IllegalArgumentException("护甲网格的套装或境界与目录不符 " + item.id());
            check(loaded, item.id(), item.texture(), item.type());
        }
        for (var item : EquipmentCatalogue.bundled()) {
            check(next.computeIfAbsent(item.model(), at -> load(manager, at)), item.id(), item.texture(), item.type());
        }
        require(manager, ResourceLocation.fromNamespaceAndPath("yuanxian", "textures/immortal_equipment/effects.png"));
        snapshot = Map.copyOf(next);
        org.slf4j.LoggerFactory.getLogger(ImmortalMeshResources.class).info("护甲网格已加载：{} 套", next.size());
    }

    private static Loaded load(ResourceManager manager, ResourceLocation at) {
        try (var stream = manager.getResourceOrThrow(at).open(); var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            var data = ImmortalMeshData.parse(reader);
            var texture = require(manager, ResourceLocation.parse(data.texture()));
            var light = data.lightTexture() == null ? null : require(manager, ResourceLocation.parse(data.lightTexture()));
            return new Loaded(data, ImmortalRenderTypes.cutout(texture), ImmortalRenderTypes.glass(texture),
                    light == null ? null : ImmortalRenderTypes.light(light), layers(data, false), layers(data, true));
        } catch (Exception error) {
            throw new IllegalStateException("加载护甲网格失败 " + at, error);
        }
    }

    private static Map<String, Layers> layers(ImmortalMeshData data, boolean slim) {
        Map<String, List<Mesh>> slots = new HashMap<>();
        for (var surface : data.surfaces()) {
            if (surface.fits(slim)) slots.computeIfAbsent(surface.slot(), slot -> new ArrayList<>()).add(new Mesh(surface));
        }
        Map<String, Layers> result = new HashMap<>();
        slots.forEach((slot, meshes) -> result.put(slot, Layers.of(meshes)));
        return Map.copyOf(result);
    }

    private static void check(Loaded loaded, ResourceLocation id, ResourceLocation texture, ArmorItem.Type type) {
        if (!loaded.data().texture().equals(texture.toString())) throw new IllegalArgumentException("护甲贴图与目录不符 " + id);
        if (loaded.layers(type.getSlot().getName(), false) == null) throw new IllegalArgumentException("护甲网格缺少部位 " + id);
    }

    private static ResourceLocation require(ResourceManager manager, ResourceLocation texture) {
        if (manager.getResource(texture).isEmpty()) throw new IllegalArgumentException("缺少护甲贴图 " + texture);
        return texture;
    }
}
