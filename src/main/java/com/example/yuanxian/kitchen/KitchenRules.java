package com.example.yuanxian.kitchen;

import com.example.yuanxian.resources.BuiltinResources;
import com.example.yuanxian.tuning.GameplayTuning;
import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.spiritstone.SpiritStoneDenominations;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** 注册使用配套原件。整合包调整通过校验后供菜单和加工逻辑使用。 */
public final class KitchenRules {
    public static final String RESOURCE = "/data/yuanxian/kitchen/rules.json";

    public enum Station { MILL, BOARD, TABLE, STOVE }

    public record Ingredient(ResourceLocation item, int count) {
        public Ingredient {
            if (count < 1 || count > 64) throw new IllegalArgumentException("厨房投料数量无效");
        }

        public boolean matches(ItemStack stack) {
            return !stack.isEmpty() && BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(item);
        }

        public ItemStack stack() { return new ItemStack(BuiltInRegistries.ITEM.get(item), count); }
        public boolean bowl() { return item.equals(ResourceLocation.withDefaultNamespace("bowl")); }
    }

    public record Recipe(String id, Station station, String method, List<Ingredient> ingredients,
                         int count, int ticks) {
        public Recipe {
            ingredients = List.copyOf(ingredients);
            if (ingredients.isEmpty() || count < 1 || count > 64 || ticks < 0 || ticks > 1200
                    || station == Station.STOVE && ticks == 0
                    || station == Station.STOVE && ingredients.stream().filter(i -> !i.bowl()).count() > 5
                    || (station == Station.MILL || station == Station.BOARD) && ingredients.size() != 1
                    || ingredients.stream().map(Ingredient::item).distinct().count() != ingredients.size())
                throw new IllegalArgumentException("厨房配方无效：" + id);
        }

        public boolean tiered() { return get().mealById.containsKey(id); }

        public ItemStack result() { return result(1); }

        public ItemStack result(int tier) {
            var stack = new ItemStack(KitchenContent.item(id), count);
            if (tiered()) FoodTier.apply(stack, tier);
            return stack;
        }

        public boolean servedInBowl() { return ingredients.stream().anyMatch(Ingredient::bowl); }
    }

    public record Meal(Recipe recipe, int nutrition, int saturation, List<Integer> percentages) {
        public Meal {
            percentages = List.copyOf(percentages);
            if (nutrition < 1 || nutrition > 20 || saturation < 0 || saturation > 20
                    || percentages.size() != FoodTier.MAX || percentages.stream().anyMatch(p -> p < 1 || p > 100))
                throw new IllegalArgumentException("灵膳数值超出范围：" + recipe.id());
        }
        public String id() { return recipe.id(); }
        public int percent(int tier) { return percentages.get(FoodTier.require(tier) - 1); }
    }

    public record Heat(int duration, int fireCost, @Nullable Ingredient catalyst,
                       @Nullable SpiritStoneDenominations.Tier minimumStone) {
        public Heat {
            if ((catalyst == null) != (minimumStone == null))
                throw new IllegalArgumentException("灵料引与灵石品级须同时配置");
        }

        public boolean usesCharcoal() { return catalyst == null; }

        public int units(ItemStack stack) {
            if (minimumStone == null || stack.isEmpty()) return 0;
            for (var stone : SpiritStoneDenominations.get().tiers()) {
                if (stack.is(stone.tag()))
                    return stone.units().compareTo(minimumStone.units()) >= 0 ? stone.units().intValueExact() : 0;
            }
            return 0;
        }
    }

    public final int batchLimit, knifeDurability, charcoalBatches, catalystBatches, combatDelay, recoveryDelay, recoveryInterval;
    public final float useSeconds, recoveryFraction, referenceHealth;
    public final String ginger;
    public final List<Recipe> preparations;
    public final List<Meal> meals;
    private final List<Heat> heats;
    final Map<String, Meal> mealById;
    public final List<Recipe> stove;

    private KitchenRules(JsonObject json) {
        heats = objects(json.getAsJsonArray("tiers")).stream().map(row -> new Heat(
                integer(row, "duration_ticks", 1, 72000), integer(row, "fire_cost", 0, 10000),
                row.has("catalyst") ? new Ingredient(ResourceLocation.parse(row.get("catalyst").getAsString()), 1) : null,
                row.has("minimum_stone") ? SpiritStoneDenominations.get().tier(
                        ResourceLocation.parse(row.get("minimum_stone").getAsString())) : null))
                .toList();
        if (heats.size() != FoodTier.MAX || !heats.getFirst().usesCharcoal() || heats.getFirst().fireCost() != 0
                || heats.stream().skip(1).anyMatch(h -> h.usesCharcoal() || h.fireCost() == 0)
                || heats.stream().map(Heat::catalyst).distinct().count() != FoodTier.MAX)
            throw new IllegalArgumentException("一阶须烧木炭，其余各阶须分别指定灵料引与灵火消耗");
        batchLimit = integer(json, "prep_batch_limit", 1, 64);
        knifeDurability = integer(json, "knife_durability", 1, 4096);
        charcoalBatches = integer(json, "charcoal_batches", 1, 64);
        catalystBatches = integer(json, "catalyst_batches", 1, 64);
        combatDelay = integer(json, "combat_delay_ticks", 0, 1200);
        recoveryDelay = integer(json, "recovery_delay_ticks", 1, 1200);
        recoveryInterval = integer(json, "recovery_interval_ticks", 1, 1200);
        recoveryFraction = number(json, "recovery_fraction", 0.00001F, 0.1F);
        referenceHealth = number(json, "vanilla_reference_health", 1, 1024);
        useSeconds = number(json, "food_use_seconds", 0.1F, 10);
        ginger = json.getAsJsonObject("ginger").get("id").getAsString();

        preparations = objects(json.getAsJsonArray("prep")).stream().map(value ->
                recipe(value, Station.valueOf(value.get("station").getAsString().toUpperCase(Locale.ROOT)),
                        integer(value, "count", 1, 64))).toList();
        meals = objects(json.getAsJsonArray("meals")).stream().map(value ->
                new Meal(recipe(value, Station.STOVE, 1), integer(value, "nutrition", 1, 20),
                        integer(value, "saturation", 0, 20), value.getAsJsonArray("percent").asList().stream()
                                .map(p -> p.getAsBigDecimal().intValueExact()).toList())).toList();
        mealById = meals.stream().collect(Collectors.toUnmodifiableMap(Meal::id, meal -> meal));
        List<Recipe> cooking = new ArrayList<>();
        preparations.stream().filter(recipe -> recipe.station() == Station.STOVE).forEach(cooking::add);
        meals.stream().map(Meal::recipe).forEach(cooking::add);
        stove = List.copyOf(cooking);
        Set<String> ids = new HashSet<>();
        ids.add(ginger);
        preparations.forEach(recipe -> registerId(ids, recipe.id()));
        meals.forEach(meal -> registerId(ids, meal.id()));
        if (stove.isEmpty() || stove.size() > 64) throw new IllegalArgumentException("砖灶配方数量无效");
    }

    private static void registerId(Set<String> ids, String id) {
        if (!id.startsWith("kitchen_") || !ids.add(id)) throw new IllegalArgumentException("厨房物品 ID 无效：" + id);
    }

    public static KitchenRules bundled() { return Holder.VALUE; }
    public static KitchenRules get() {
        var active = GameplayTuning.current();
        return active == null ? bundled() : active.kitchen();
    }

    public Heat heat(int tier) { return heats.get(FoodTier.require(tier) - 1); }

    private static final class Holder {
        static final KitchenRules VALUE = load();
    }

    public static KitchenRules parse(java.io.Reader reader) {
        return new KitchenRules(JsonParser.parseReader(reader).getAsJsonObject());
    }

    private static KitchenRules load() {
        try (var stream = BuiltinResources.open(RESOURCE)) {
            if (stream == null) throw new IllegalStateException("缺少厨房配置 " + RESOURCE);
            return parse(new InputStreamReader(stream, StandardCharsets.UTF_8));
        } catch (IOException exception) {
            throw new IllegalStateException("无法读取厨房配置", exception);
        }
    }

    private static List<JsonObject> objects(JsonArray array) {
        List<JsonObject> result = new ArrayList<>();
        array.forEach(value -> result.add(value.getAsJsonObject()));
        return result;
    }

    private static Recipe recipe(JsonObject value, Station station, int count) {
        return new Recipe(value.get("id").getAsString(), station, value.get("method").getAsString(),
                objects(value.getAsJsonArray("ingredients")).stream().map(input ->
                        new Ingredient(ResourceLocation.parse(input.get("item").getAsString()),
                                integer(input, "count", 1, 64))).toList(),
                count, value.has("ticks") ? integer(value, "ticks", 1, 1200) : 0);
    }

    private static int integer(JsonObject json, String key, int min, int max) {
        double value = json.get(key).getAsDouble();
        if (value != Math.rint(value) || value < min || value > max) throw new IllegalArgumentException("厨房整数无效：" + key);
        return (int) value;
    }

    private static float number(JsonObject json, String key, float min, float max) {
        float value = json.get(key).getAsFloat();
        if (!Float.isFinite(value) || value < min || value > max) throw new IllegalArgumentException("厨房数值无效：" + key);
        return value;
    }

    public Recipe prep(Station station, ItemStack stack) {
        for (Recipe recipe : preparations) {
            if (recipe.station() == station && recipe.ingredients().getFirst().matches(stack)) return recipe;
        }
        return null;
    }

    static ResourceLocation id(String name) { return ResourceLocation.fromNamespaceAndPath(YuanxianMod.MOD_ID, name); }
}
