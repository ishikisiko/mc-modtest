package com.example.yuanxian.client.alchemy.array;

import com.example.yuanxian.alchemy.array.AlchemyArrayRules;
import com.example.yuanxian.alchemy.array.AlchemyArrayRules.Tier;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;

/** Packed, centered casting geometry generated alongside the block blueprints. */
final class AlchemyArrayMesh implements ResourceManagerReloadListener {
    static final AlchemyArrayMesh INSTANCE = new AlchemyArrayMesh();

    record Face(float[] xyz, float nx, float ny, float nz, int material) { }
    record Bay(List<Face> cover, List<Face> fitted) { }
    record Orbit(double radius, double height, double sweep, double period, double phase, double direction,
                 double wave, double scale, int palette) { }
    record Flight(List<Face> head, List<Face> limbs, List<Face> fin) { }
    record Geometry(ResourceLocation texture, List<Face> body, List<Face> fire, List<Bay> bays,
                    List<Orbit> orbits, float height, float fireFloor) { }
    private record Models(Map<Tier, Geometry> castings, Flight flight) { }

    private volatile Models meshes = new Models(Map.of(), null);

    Geometry geometry(Tier tier) { return meshes.castings().get(tier); }
    Flight flight() { return meshes.flight(); }

    @Override public void onResourceManagerReload(ResourceManager manager) {
        var parsed = new EnumMap<Tier, Geometry>(Tier.class);
        for (Tier tier : AlchemyArrayRules.FORMATIONS) {
            String name = tier.name().toLowerCase(Locale.ROOT);
            var root = read(manager, name);
            if (root.get("version").getAsInt() != 2) throw new IllegalArgumentException("Unknown furnace mesh format");
            var bays = new ArrayList<Bay>();
            for (var value : root.getAsJsonArray("bays")) {
                var alternatives = value.getAsJsonArray();
                bays.add(new Bay(decode(alternatives.get(0).getAsString()), decode(alternatives.get(1).getAsString())));
            }
            if (bays.size() != AlchemyArrayRules.get().cells(tier).stream().filter(AlchemyArrayRules.Cell::modular).count())
                throw new IllegalArgumentException("Furnace mesh bay count does not match blueprint");
            var orbits = new ArrayList<Orbit>();
            for (var value : root.getAsJsonArray("orbits")) {
                var a = value.getAsJsonArray();
                orbits.add(new Orbit(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble(),
                        a.get(3).getAsDouble(), a.get(4).getAsDouble(), a.get(5).getAsDouble(),
                        a.get(6).getAsDouble(), a.get(7).getAsDouble(), a.get(8).getAsInt()));
            }
            var texture = ResourceLocation.fromNamespaceAndPath("yuanxian", "textures/block/alchemy_casting_" + name + ".png");
            parsed.put(tier, new Geometry(texture, faces(root, "body"), faces(root, "fire"), List.copyOf(bays),
                    List.copyOf(orbits), root.get("height").getAsFloat(), root.get("fire_floor").getAsFloat()));
        }
        var flight = read(manager, "flight");
        meshes = new Models(Map.copyOf(parsed), new Flight(faces(flight, "head"), faces(flight, "limbs"), faces(flight, "fin")));
    }

    private static JsonObject read(ResourceManager manager, String name) {
        var location = ResourceLocation.fromNamespaceAndPath("yuanxian", "alchemy_array/casting_" + name + ".json");
        try (var stream = manager.getResourceOrThrow(location).open();
             var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        } catch (IOException error) {
            throw new IllegalStateException("Cannot load alchemy array mesh " + location, error);
        }
    }

    private static List<Face> faces(JsonObject root, String key) {
        return decode(root.get(key).getAsString());
    }

    private static List<Face> decode(String encoded) {
        byte[] bytes = Base64.getDecoder().decode(encoded);
        if (bytes.length == 0 || bytes.length % 29 != 0 || bytes.length > 29 * 20000)
            throw new IllegalArgumentException("Invalid alchemy casting face count");
        var input = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        var result = new ArrayList<Face>(bytes.length / 29);
        while (input.hasRemaining()) {
            var xyz = new float[12];
            for (int i = 0; i < xyz.length; i++) xyz[i] = input.getShort() / 1024f;
            float nx = input.get() / 127f, ny = input.get() / 127f, nz = input.get() / 127f;
            int material = Byte.toUnsignedInt(input.get());
            if (material >= 63) throw new IllegalArgumentException("Invalid alchemy casting material");
            input.get(); // Reserved face flags.
            result.add(new Face(xyz, nx, ny, nz, material));
        }
        return List.copyOf(result);
    }
}
