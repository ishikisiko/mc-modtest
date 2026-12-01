package com.example.yuanxian.forging;

import com.example.yuanxian.resources.BuiltinResources;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import net.minecraft.resources.ResourceLocation;

/** Presentation settings compiled from the reviewed material motions. */
public final class ImplementMotion {
    public record Profile(String kind, int ticks, double radius) {
        public boolean weapon() {
            return kind.equals("sword") || kind.equals("spear") || kind.equals("gauntlet");
        }
    }

    private static final String RESOURCE = "data/yuanxian/forging/implement_motion.json";
    private static final class Builtin {
        private static final Map<ResourceLocation, Profile> PROFILES = load();
    }

    private ImplementMotion() {}

    public static Profile get(ResourceLocation item) { return Builtin.PROFILES.get(item); }

    private static Map<ResourceLocation, Profile> load() {
        try (var stream = Objects.requireNonNull(BuiltinResources.open(RESOURCE), RESOURCE);
             var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            var profiles = new LinkedHashMap<ResourceLocation, Profile>();
            for (var entry : JsonParser.parseReader(reader).getAsJsonArray()) {
                var data = entry.getAsJsonObject();
                var id = ResourceLocation.parse(data.get("item").getAsString());
                var profile = new Profile(data.get("kind").getAsString(), data.get("ticks").getAsInt(),
                        data.get("radius").getAsDouble());
                if (!id.getNamespace().equals("yuanxian") || !WorkshopRules.KINDS.contains(profile.kind())
                        || profile.ticks() < 1 || profile.ticks() > 64
                        || !Double.isFinite(profile.radius()) || profile.radius() <= 0 || profile.radius() > 4
                        || profiles.putIfAbsent(id, profile) != null) {
                    throw new IllegalArgumentException("Invalid implement effect " + id);
                }
            }
            return Map.copyOf(profiles);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read implement effects", e);
        }
    }
}
