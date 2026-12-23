package com.example.yuanxian.forging;

import com.example.yuanxian.block.IngotBlockContent;
import com.example.yuanxian.industry.IndustryRules;
import com.example.yuanxian.equipment.immortal.ImmortalEquipmentCatalogue;
import com.example.yuanxian.forging.array.ForgingArrayRules.Tier;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class IngotRecipes {
    private static final String RESOURCE = "/data/yuanxian/forging/ingots.json";
    private static final int STORAGE_SIZE = 9;

    public enum Operation { MELT, PACK, UNPACK, EXPAND, PATTERN }

    public record Recipe(Operation operation, ResourceLocation output, int count,
                         Optional<ResourceLocation> realm, Tier minimumTier, Map<String, Integer> costs,
                         String variant, Map<String,Integer> returns) {
        public Recipe(Operation operation, ResourceLocation output, int count, Optional<ResourceLocation> realm,
                      Tier minimumTier, Map<String,Integer> costs) {
            this(operation, output, count, realm, minimumTier, costs, "", Map.of());
        }
        public String label() {
            if (!variant.isEmpty()) return IndustryRules.recipe(variant).variant();
            var grade = MaterialGrades.forIngot(output.toString());
            return operation == Operation.MELT && grade != null && grade.rank() == 1 ? "直炼" : "";
        }
        public ItemStack result() { return new ItemStack(BuiltInRegistries.ITEM.get(output), count); }
    }

    private record Config(JsonObject data, Map<ResourceLocation, Tier> realmTiers, List<ResourceLocation> realmOrder) { }
    private static final class Definition { private static final Config CONFIG = readConfig(); }
    private static final class Builtin { private static final List<Recipe> RECIPES = load(); }

    private IngotRecipes() { }

    public static List<Recipe> all() { return Builtin.RECIPES; }

    static Recipe metal(String item) {
        var id = ResourceLocation.parse(item);
        return all().stream().filter(recipe -> recipe.operation() == Operation.MELT && recipe.output().equals(id))
                .findFirst().orElseThrow(() -> new IllegalArgumentException("Unknown weapon upgrade metal " + item));
    }

    static boolean nextRealm(ResourceLocation original, ResourceLocation target) {
        var order = Definition.CONFIG.realmOrder();
        int index = order.indexOf(original);
        return index >= 0 && index + 1 < order.size() && order.get(index + 1).equals(target);
    }

    public static Tier refiningTier(ItemStack equipment) {
        var recast = WeaponUpgrade.recastMetal(equipment);
        if (recast != null) return recast.minimumTier() == Tier.NONE ? Tier.BASE : recast.minimumTier();
        return WorkshopEquipment.craft(equipment)
                .flatMap(craft -> ForgingRules.get().recipe(craft.recipe()))
                .map(IngotRecipes::refiningTier).orElse(Tier.BASE);
    }

    public static Tier refiningTier(ForgingRules.Recipe recipe) {
        var tier = Definition.CONFIG.realmTiers().getOrDefault(ResourceLocation.parse(recipe.qualityTier()), Tier.BASE);
        return tier == Tier.NONE ? Tier.BASE : tier;
    }

    private static Config readConfig() {
        var stream = Objects.requireNonNull(IngotRecipes.class.getResourceAsStream(RESOURCE), RESOURCE);
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            var data = JsonParser.parseReader(reader).getAsJsonObject();
            if (data.get("version").getAsBigDecimal().intValueExact() != 2)
                throw new IllegalArgumentException("Invalid furnace recipe version");
            var realmTiers = new LinkedHashMap<ResourceLocation, Tier>();
            for (var element : data.getAsJsonArray("tiers")) {
                var tier = element.getAsJsonObject();
                var realm = ResourceLocation.parse(tier.get("realm").getAsString());
                if (realmTiers.putIfAbsent(realm, minimumTier(tier)) != null)
                    throw new IllegalArgumentException("Duplicate furnace realm " + realm);
            }
            return new Config(data, Map.copyOf(realmTiers), List.copyOf(realmTiers.keySet()));
        } catch (Exception failure) {
            throw new IllegalStateException("Cannot load " + RESOURCE, failure);
        }
    }

    private static List<Recipe> load() {
        var recipes = new ArrayList<Recipe>();
        var outputs = new HashSet<ResourceLocation>();
        var data = Definition.CONFIG.data();
        var realmTiers = Definition.CONFIG.realmTiers();
        try {
            int batch = count(data, "batch_size");
            for (var element : data.getAsJsonArray("tiers")) {
                var tier = element.getAsJsonObject();
                var realm = ResourceLocation.parse(tier.get("realm").getAsString());
                var minimum = realmTiers.get(realm);
                for (var entry : tier.getAsJsonObject("recipes").entrySet()) {
                    recipes.add(make(Operation.MELT, entry.getKey(), batch, realm, minimum,
                            entry.getValue().getAsJsonObject(), outputs));
                }
            }
            for (var line : IndustryRules.config().recipes()) {
                if (!line.furnace()) continue;
                var output = ResourceLocation.parse(line.product());
                var realm = ResourceLocation.parse(IndustryRules.config().classes().get(line.realm()));
                var returns = new LinkedHashMap<>(line.outputs());
                returns.remove(line.product());
                recipes.add(new Recipe(Operation.MELT, output, line.count(), Optional.of(realm), realmTiers.get(realm),
                        line.inputs(), line.id(), Map.copyOf(returns)));
            }
            for (var element : data.getAsJsonArray("expansion_recipes")) {
                var spec = element.getAsJsonObject();
                var minimum = minimumTier(spec);
                if (minimum == Tier.NONE) throw new IllegalArgumentException("Expansion recipe requires a formed array");
                recipes.add(make(Operation.EXPAND, spec.get("output").getAsString(), count(spec, "count"),
                        ResourceLocation.parse(spec.get("realm").getAsString()), minimum,
                        spec.getAsJsonObject("costs"), outputs));
            }
            for (var element : data.getAsJsonArray("utility_recipes")) {
                var spec = element.getAsJsonObject();
                recipes.add(make(Operation.EXPAND, spec.get("output").getAsString(), count(spec, "count"), null,
                        Tier.NONE, spec.getAsJsonObject("costs"), outputs));
            }
            var patternCosts = data.getAsJsonObject("armor_pattern_costs");
            int books = count(patternCosts, "books");
            int ingots = count(patternCosts, "set_ingots");
            for (var set : ImmortalEquipmentCatalogue.sets()) {
                for (var armor : set.armor()) {
                    var forging = ForgingRules.bundled().forOutput(armor.id().toString()).orElseThrow();
                    recipes.add(pattern(forging, books, ingots, realmTiers, outputs));
                }
            }
            for (var craft : WorkshopRules.bundled().crafts()) {
                if (craft.armor() || !craft.requires_pattern()) continue;
                var forging = ForgingRules.bundled().recipe(craft.recipe()).orElseThrow();
                if (WorkshopToolSets.hasImplementMaterial(forging.infusionMaterial())
                        || craft.recipe().equals("jindan_jinwu_gauntlet")) {
                    recipes.add(pattern(forging, books, ingots, realmTiers, outputs));
                }
            }
        } catch (Exception failure) {
            throw new IllegalStateException("Cannot load " + RESOURCE, failure);
        }
        for (var pair : IngotBlockContent.storage()) {
            recipes.add(new Recipe(Operation.PACK, pair.block(), 1, Optional.empty(), Tier.NONE,
                    Map.of(pair.ingot().toString(), STORAGE_SIZE)));
            recipes.add(new Recipe(Operation.UNPACK, pair.ingot(), STORAGE_SIZE, Optional.empty(), Tier.NONE,
                    Map.of(pair.block().toString(), 1)));
        }
        return List.copyOf(recipes);
    }

    private static Recipe pattern(ForgingRules.Recipe recipe, int books, int ingots,
                                  Map<ResourceLocation, Tier> realmTiers, Set<ResourceLocation> outputs) {
        var realm = ResourceLocation.parse(recipe.qualityTier());
        var minimum = Objects.requireNonNull(realmTiers.get(realm), "Missing pattern furnace tier: " + realm);
        var costs = new JsonObject();
        costs.addProperty("minecraft:book", books);
        costs.addProperty(recipe.infusionMaterial(), ingots);
        return make(Operation.PATTERN, recipe.pattern(), 1, realm, minimum, costs, outputs);
    }

    private static Recipe make(Operation operation, String id, int amount, ResourceLocation realm,
                               Tier minimum, JsonObject inputs, Set<ResourceLocation> outputs) {
        var output = ResourceLocation.parse(id);
        if (!BuiltInRegistries.ITEM.containsKey(output) || !outputs.add(output))
            throw new IllegalArgumentException("Unknown or duplicate furnace output: " + output);
        if (inputs.isEmpty()) throw new IllegalArgumentException("Missing furnace ingredients: " + output);
        var costs = new LinkedHashMap<String, Integer>();
        for (var key : inputs.keySet()) {
            String material = ForgingIngredients.validate(key);
            if (!material.startsWith("#") && !BuiltInRegistries.ITEM.containsKey(ResourceLocation.parse(material)))
                throw new IllegalArgumentException("Invalid furnace ingredient: " + material);
            costs.put(material, count(inputs, key));
        }
        return new Recipe(operation, output, amount, Optional.ofNullable(realm), minimum, Collections.unmodifiableMap(costs));
    }

    private static int count(JsonObject obj, String key) {
        int count = obj.get(key).getAsBigDecimal().intValueExact();
        if (count < 1 || count > 64) throw new IllegalArgumentException("Invalid furnace count: " + key);
        return count;
    }

    private static Tier minimumTier(JsonObject obj) {
        return Tier.valueOf(obj.get("array_tier").getAsString().toUpperCase(Locale.ROOT));
    }
}
