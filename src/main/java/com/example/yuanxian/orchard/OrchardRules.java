package com.example.yuanxian.orchard;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;

/** Shared tuning for saplings, adult grafts, fruit, basic herbs and wild encounters. */
public record OrchardRules(List<Tier> tiers, Map<String, Odds> byCeiling, Guard guard, WildTreeSites sites,
        int minimumLight, int fruitChanceTicks, int newClusterChance, int harvestCount,
        int lanternLight, double basicHerbBonemealChance) {
    public record Tier(int saplingChance, int fertileSaplingChance, float bonemealChance,
                       double wildMatureChance, String guardian, OptionalDouble eliteScale,
                       String lowItem, String highItem) {
        public int growthRoll(boolean fertile) { return fertile ? fertileSaplingChance : saplingChance; }
        public String fruit(boolean enriched) { return enriched ? highItem : lowItem; }
    }

    public record Odds(double second, double third) {
        public Odds {
            if (third > second || second >= 1 - second - third) {
                throw new IllegalArgumentException("Orchard odds must favour lower tiers");
            }
        }
        public int choose(double roll) {
            if (roll < third) return 3;
            return roll < third + second ? 2 : 1;
        }
    }

    public record Guard(int checkTicks, int triggerRadius, int spawnInner, int spawnOuter,
                        int patrolRadius, int leashRadius) {}

    private static class Holder {
        private static final OrchardRules VALUE = parse(read("rules"));
    }
    public static OrchardRules get() { return Holder.VALUE; }
    public Tier tier(int number) { return tiers.get(number - 1); }
    public int wildTier(String ceiling, double roll) {
        Odds odds = byCeiling.get(ceiling);
        return odds == null ? 1 : odds.choose(roll);
    }

    static JsonObject read(String name) {
        try (var stream = OrchardRules.class.getResourceAsStream("/data/yuanxian/orchard/" + name + ".json")) {
            if (stream == null) throw new IllegalStateException("Missing orchard " + name);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (java.io.IOException e) { throw new IllegalStateException(e); }
    }

    public static OrchardRules parse(JsonObject root) {
        if (root.get("schema").getAsInt() != 5) throw new IllegalArgumentException("Unsupported orchard rules");
        var tiers = new ArrayList<Tier>();
        var fruits = new HashSet<String>();
        for (var element : root.getAsJsonArray("tiers")) {
            var row = element.getAsJsonObject();
            var tier = new Tier(integer(row, "sapling_tick_chance", 1, 1000),
                    integer(row, "fertile_sapling_tick_chance", 1, 1000),
                    (float)fraction(row, "bonemeal_success"), fraction(row, "mature_fruit_chance"),
                    id(row, "guardian"), eliteScale(row, tiers.size() + 1),
                    id(row, "low_item"), id(row, "high_item"));
            if (!fruits.add(tier.lowItem) || !fruits.add(tier.highItem))
                throw new IllegalArgumentException("Each orchard tier and grade needs a distinct fruit");
            if (tier.fertileSaplingChance >= tier.saplingChance || tier.bonemealChance <= 0
                    || !tiers.isEmpty() && (tier.saplingChance <= tiers.getLast().saplingChance
                    || tier.fertileSaplingChance <= tiers.getLast().fertileSaplingChance)) {
                throw new IllegalArgumentException("Invalid orchard tier growth");
            }
            tiers.add(tier);
        }
        if (tiers.size() != 3) throw new IllegalArgumentException("Expected three orchard tiers");
        var world = root.getAsJsonObject("worldgen");
        var odds = new HashMap<String, Odds>();
        world.getAsJsonObject("by_beast_ceiling").entrySet().forEach(entry -> {
            var row = entry.getValue().getAsJsonObject();
            odds.put(entry.getKey(), new Odds(fraction(row, "second"), fraction(row, "third")));
        });
        var g = root.getAsJsonObject("growth");
        var h = root.getAsJsonObject("harvest");
        var guard = root.getAsJsonObject("guard");
        int inner = integer(guard, "spawn_inner", 1, 12);
        int outer = integer(guard, "spawn_outer", inner, 16);
        int leash = integer(guard, "leash_radius", outer, 48);
        return new OrchardRules(List.copyOf(tiers), Map.copyOf(odds),
                new Guard(integer(guard, "check_ticks", 1, 1200), integer(guard, "trigger_radius", outer, 64),
                        inner, outer, integer(guard, "patrol_radius", inner, leash), leash),
                new WildTreeSites(integer(world, "rarity", 1, Integer.MAX_VALUE), integer(world, "minimum_spacing", 1, 256)),
                integer(g, "minimum_light", 0, 15), integer(g, "fruit_tick_chance", 1, 1000),
                integer(g, "new_cluster_tick_chance", 1, 10000), integer(h, "count", 1, 4),
                integer(root, "lantern_light", 0, 15),
                fraction(g, "basic_herb_bonemeal_success"));
    }
    private static OptionalDouble eliteScale(JsonObject row, int tier) {
        var field = row.get("elite_scale");
        if (tier == 1 && field == null) return OptionalDouble.empty();
        if (tier == 1 || field == null || !field.isJsonPrimitive() || !field.getAsJsonPrimitive().isNumber())
            throw new IllegalArgumentException("Only second- and third-tier trees require elite guards");
        double value = field.getAsDouble();
        if (!(value > 1 && value <= 2)) throw new IllegalArgumentException("Invalid elite guard scale");
        return OptionalDouble.of(value);
    }
    private static int integer(JsonObject o, String key, int min, int max) {
        double value = o.get(key).getAsDouble();
        if (!Double.isFinite(value) || value != Math.rint(value) || value < min || value > max)
            throw new IllegalArgumentException("Invalid orchard " + key);
        return (int)value;
    }
    private static double fraction(JsonObject o, String key) {
        if (!o.has(key) || !o.get(key).isJsonPrimitive() || !o.getAsJsonPrimitive(key).isNumber())
            throw new IllegalArgumentException("Invalid orchard " + key);
        double value = o.get(key).getAsDouble();
        if (!Double.isFinite(value) || value < 0 || value > 1) throw new IllegalArgumentException("Invalid orchard " + key);
        return value;
    }
    private static String id(JsonObject o, String key) {
        var field = o.get(key);
        if (field == null || !field.isJsonPrimitive() || !field.getAsJsonPrimitive().isString())
            throw new IllegalArgumentException("Expected an orchard resource ID for " + key);
        String value = field.getAsString();
        if (!value.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) throw new IllegalArgumentException("Invalid orchard id");
        return value;
    }
}
