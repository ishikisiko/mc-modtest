package com.example.yuanxian.forging;

import com.example.yuanxian.block.IngotBlockContent;
import com.google.gson.JsonParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public final class IngotRecipes {
    private static final String RESOURCE = "/data/yuanxian/forging/ingots.json";
    private static final int STORAGE_SIZE = 9;

    public enum Operation { MELT, PACK, UNPACK }

    public record Recipe(Operation operation, ResourceLocation output, int count,
                         Optional<ResourceLocation> realm, boolean needsArray, Map<String, Integer> costs) {
        public ItemStack result() { return new ItemStack(BuiltInRegistries.ITEM.get(output), count); }
    }

    private static final class Builtin {
        private static final List<Recipe> RECIPES = load();
    }

    private IngotRecipes() { }

    public static List<Recipe> all() { return Builtin.RECIPES; }

    private static List<Recipe> load() {
        var recipes = new ArrayList<Recipe>();
        var outputs = new HashSet<ResourceLocation>();
        var stream = Objects.requireNonNull(IngotRecipes.class.getResourceAsStream(RESOURCE), RESOURCE);
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            var data = JsonParser.parseReader(reader).getAsJsonObject();
            int batch = data.get("batch_size").getAsInt();
            if (data.get("version").getAsInt() != 1 || batch < 1 || batch > 64) {
                throw new IllegalArgumentException("Invalid ingot recipe version or batch size");
            }
            for (var element : data.getAsJsonArray("tiers")) {
                var tier = element.getAsJsonObject();
                var realm = ResourceLocation.parse(tier.get("realm").getAsString());
                boolean needsArray = tier.get("array").getAsBoolean();
                for (var entry : tier.getAsJsonObject("recipes").entrySet()) {
                    var output = ResourceLocation.parse(entry.getKey());
                    if (!BuiltInRegistries.ITEM.containsKey(output) || !outputs.add(output)) {
                        throw new IllegalArgumentException("Unknown or duplicate ingot: " + output);
                    }
                    var costs = new LinkedHashMap<String, Integer>();
                    for (var input : entry.getValue().getAsJsonObject().entrySet()) {
                        int count = input.getValue().getAsInt();
                        String material = ForgingIngredients.validate(input.getKey());
                        if (count < 1 || count > 64 || !material.startsWith("#")
                                && !BuiltInRegistries.ITEM.containsKey(ResourceLocation.parse(material))) {
                            throw new IllegalArgumentException("Invalid ingot ingredient: " + material);
                        }
                        costs.put(material, count);
                    }
                    if (costs.isEmpty()) throw new IllegalArgumentException("Missing ingot ingredients: " + output);
                    recipes.add(new Recipe(Operation.MELT, output, batch, Optional.of(realm), needsArray,
                            Collections.unmodifiableMap(costs)));
                }
            }
        } catch (Exception failure) {
            throw new IllegalStateException("Cannot load " + RESOURCE, failure);
        }
        for (var pair : IngotBlockContent.storage()) {
            recipes.add(new Recipe(Operation.PACK, pair.block(), 1, Optional.empty(), false,
                    Map.of(pair.ingot().toString(), STORAGE_SIZE)));
            recipes.add(new Recipe(Operation.UNPACK, pair.ingot(), STORAGE_SIZE, Optional.empty(), false,
                    Map.of(pair.block().toString(), 1)));
        }
        return List.copyOf(recipes);
    }
}
