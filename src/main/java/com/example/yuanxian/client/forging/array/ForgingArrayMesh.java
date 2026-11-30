package com.example.yuanxian.client.forging.array;

import com.example.yuanxian.forging.array.ForgingArrayRules.Tier;
import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** 三档鼎体都由同一套资源加载流程管理。 */
final class ForgingArrayMesh implements ResourceManagerReloadListener {
    static final ForgingArrayMesh INSTANCE = new ForgingArrayMesh();

    enum Group { BODY, RING, FIRE }
    record Face(float[][] points, float[] normal, int material, boolean glow) { }
    record Appearance(ResourceLocation texture, int grid, double displayY, Map<Group, List<Face>> faces) { }

    private volatile Map<Tier, Appearance> appearances = Map.of();

    Appearance get(Tier tier) { return appearances.get(tier); }

    @Override public void onResourceManagerReload(ResourceManager manager) {
        var loaded = new EnumMap<Tier, Appearance>(Tier.class);
        for (var tier : Tier.FORMED) loaded.put(tier, read(manager, tier));
        appearances = Map.copyOf(loaded);
    }

    private static Appearance read(ResourceManager manager, Tier tier) {
        var location = ResourceLocation.fromNamespaceAndPath("yuanxian", "forging_array/" + tier.meshFile());
        try (var stream = manager.getResourceOrThrow(location).open();
             var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            var root = JsonParser.parseReader(reader).getAsJsonObject();
            if (root.get("version").getAsInt() != 1) throw new IllegalArgumentException("Unsupported mesh version");
            var texture = ResourceLocation.parse(root.get("texture").getAsString());
            int grid = root.has("atlas_grid") ? root.get("atlas_grid").getAsBigDecimal().intValueExact() : 4;
            double displayY = root.has("display_y") ? root.get("display_y").getAsDouble() : 3.5;
            if ((grid != 4 && grid != 8) || !Double.isFinite(displayY) || displayY < 1 || displayY > 6)
                throw new IllegalArgumentException("Invalid atlas or display height");
            var groups = new EnumMap<Group, List<Face>>(Group.class);
            for (var group : Group.values()) groups.put(group, new ArrayList<>());
            var source = root.getAsJsonArray("faces");
            if (source.isEmpty() || source.size() > 10000) throw new IllegalArgumentException("Invalid face count");
            for (var item : source) {
                var face = item.getAsJsonObject();
                var points = face.getAsJsonArray("p");
                if (points.size() != 4) throw new IllegalArgumentException("Forging array mesh requires quads");
                float[][] vertices = new float[4][];
                for (int i = 0; i < 4; i++) vertices[i] = vector(points.get(i).getAsJsonArray(), 8f);
                float[] normal = vector(face.getAsJsonArray("n"), 1.001f);
                float lengthSquared = normal[0] * normal[0] + normal[1] * normal[1] + normal[2] * normal[2];
                if (Math.abs(lengthSquared - 1f) > .01f) throw new IllegalArgumentException("Invalid mesh normal");
                int material = face.get("m").getAsBigDecimal().intValueExact();
                if (material < 0 || material >= grid * grid) throw new IllegalArgumentException("Invalid mesh material");
                var group = switch (face.get("g").getAsString()) {
                    case "body" -> Group.BODY;
                    case "ring" -> Group.RING;
                    case "fire" -> Group.FIRE;
                    default -> throw new IllegalArgumentException("Unknown mesh group");
                };
                groups.get(group).add(new Face(vertices, normal, material, face.get("glow").getAsBoolean()));
            }
            groups.replaceAll((group, faces) -> List.copyOf(faces));
            return new Appearance(texture, grid, displayY, Map.copyOf(groups));
        } catch (Exception error) {
            throw new IllegalStateException("Cannot load forging array mesh " + location, error);
        }
    }

    private static float[] vector(JsonArray array, float limit) {
        if (array.size() != 3) throw new IllegalArgumentException("Expected forging array vector");
        float[] result = new float[3];
        for (int axis = 0; axis < 3; axis++) {
            float value = array.get(axis).getAsFloat();
            if (!Float.isFinite(value) || Math.abs(value) > limit)
                throw new IllegalArgumentException("Invalid forging array coordinate");
            result[axis] = value;
        }
        return result;
    }
}
