package com.example.yuanxian.cultivation.growth;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

public final class TechniqueVariantData {
    private TechniqueVariantData() { }

    public record Rule(String shape, Map<String, Double> values) {
        public Rule { values = Map.copyOf(values); }
        public double get(String key) { return values.getOrDefault(key, 0.0); }
        public int whole(String key) { return (int) get(key); }
    }
    public record Route(String family, String form) { }
    private record Data(Map<ResourceLocation, Route> routes, Map<String, Rule> rules) { }

    private static Data load() {
        try (var input = TechniqueVariantData.class.getResourceAsStream("/data/yuanxian/cultivation/technique_variants.json")) {
            if (input == null) throw new IllegalStateException("Missing technique variants");
            var root = JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject();
            var rules = new HashMap<String, Rule>();
            root.getAsJsonObject("rules").entrySet().forEach(family -> family.getValue().getAsJsonObject().entrySet()
                    .forEach(form -> rules.put(family.getKey() + "/" + form.getKey(), read(form.getValue().getAsJsonObject()))));
            root.getAsJsonObject("legacy").entrySet().forEach(rule -> rules.put("legacy/" + rule.getKey(),
                    read(rule.getValue().getAsJsonObject())));
            var ids = new HashMap<ResourceLocation, Route>();
            for (var entry : root.getAsJsonObject("techniques").entrySet()) {
                var values = entry.getValue().getAsJsonArray();
                var route = new Route(values.get(0).getAsString(), values.get(1).getAsString());
                if (!rules.containsKey(route.family() + "/" + route.form())) throw new IllegalArgumentException("Unknown technique variant");
                ids.put(ResourceLocation.parse(entry.getKey()), route);
            }
            return new Data(Map.copyOf(ids), Map.copyOf(rules));
        } catch (Exception failure) { throw new IllegalStateException("Invalid technique variant rules", failure); }
    }

    private static Rule read(JsonObject row) {
        var values = new HashMap<String, Double>();
        for (var item : row.entrySet()) if (!item.getKey().equals("shape")) {
            double value = item.getValue().getAsDouble();
            if (!Double.isFinite(value) || value < 0) throw new IllegalArgumentException("Invalid variant value");
            values.put(item.getKey(), value);
        }
        return new Rule(row.has("shape") ? row.get("shape").getAsString() : "", values);
    }

    private static class Holder { private static final Data DATA = load(); }
    public static Optional<Route> route(ResourceLocation id) { return Optional.ofNullable(Holder.DATA.routes().get(id)); }
    public static Rule rule(Route route) { return Holder.DATA.rules().get(route.family() + "/" + route.form()); }
    public static Rule legacy(String key) { return rule(new Route("legacy", key)); }
}
