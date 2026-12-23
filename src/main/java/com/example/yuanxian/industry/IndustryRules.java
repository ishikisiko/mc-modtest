package com.example.yuanxian.industry;

import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.forging.IngotRecipes;
import com.example.yuanxian.forging.MaterialGrades;
import com.example.yuanxian.forging.array.DingCrafting;
import com.example.yuanxian.forging.array.ForgingArrayRules;
import com.example.yuanxian.resources.BuiltinResources;
import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

public final class IndustryRules {
    public static final String FUEL = "yuanxian:low_grade_spirit_stone";
    public static final String COLD = "yuanxian:quench_coolant", WARM = "yuanxian:warm_coolant";
    public static final String LIGHTNING = "yuanxian:talisman_lightning";

    public record Machine(String id, String name, int size, boolean horizontal, int element, int realm) {}
    public record Config(int energyPerStone, int baseWatts, Map<String,Integer> upgrades, int overhead,
                         int heatCapacity, int heatReduction, List<String> heatProducts, int resonanceCapacity,
                         int resonanceDistance, int resonanceDivisor, int lightningCapacity, int maxNodes,
                         int maxStations, List<Integer> orderSlots, int maintenance, int repairPercent,
                         int extraTransfers, int calibrations, int rushTicks, int loadTicks, int expressItems,
                         int steadyBatches, int wardrobeUses, int proposalMarkup, int freightMarkup, int defenseMarkup,
                         List<String> classes, List<Machine> machines, Map<String,String> items,
                         List<IndustrialRecipe> recipes, int talismanYield, int limitBlueprint, int deliveryShare,
                         int resaleNumerator, int resaleDenominator, Map<String,Integer> machinePrices,
                         int cargoBatch, int cargoPeriod, int cargoStones, int calibratedSeconds, int stopCombat) {}

    private static final Config CONFIG = read();
    private IndustryRules() {}
    public static Config config() { return CONFIG; }
    private static Config read() {
        try (var stream = BuiltinResources.open("data/yuanxian/forging/industry.json");
             var reader = new InputStreamReader(Objects.requireNonNull(stream), StandardCharsets.UTF_8)) {
            var config = new Gson().fromJson(reader, Config.class);
            if (config.energyPerStone <= 0 || config.baseWatts <= 0 || config.classes.size() != 5
                    || config.orderSlots.size() != 4 || config.resonanceDivisor <= 0
                    || config.talismanYield <= 0 || config.deliveryShare <= 0)
                throw new IllegalArgumentException("Invalid industrial limits");
            return config;
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read industrial rules", e);
        }
    }

    public static String id(ItemStack stack) { return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(); }
    public static ItemStack stack(String id, int count) {
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id))
                .orElseThrow(() -> new IllegalArgumentException("Unknown process item " + id)), count);
    }
    public static int realm(ServerPlayer player) {
        return CONFIG.classes.indexOf(CultivationService.getProfile(player).realmId().toString());
    }
    public static int tier(int realm) { return realm < 2 ? 0 : realm == 2 ? 2 : 3; }

    public static String stationName(String key) {
        for (var machine : CONFIG.machines) if (machine.id.equals(key)) return machine.name;
        return switch (key) {
            case "forge" -> "炼器鼎";
            case "blast" -> "高炉";
            case "crafter" -> "合成器";
            case "cutting" -> "砧板";
            case "stove" -> "砖灶";
            case "alchemy" -> "丹炉";
            case "mining" -> "采掘站";
            case "talisman" -> "拓符阵";
            case "packing" -> "物流接口";
            default -> throw new IllegalArgumentException("Unknown station " + key);
        };
    }

    public static String stationBlock(String key, int realm) {
        return switch (key) {
            case "forge" -> realm < 2 ? "yuanxian:forging_table" : "yuanxian:forging_array_controller";
            case "blast" -> "minecraft:blast_furnace";
            case "crafter" -> "minecraft:crafter";
            case "cutting" -> "yuanxian:kitchen_board";
            case "stove" -> "yuanxian:kitchen_stove";
            case "alchemy" -> "yuanxian:alchemy_furnace";
            case "mining" -> "yuanxian:mine_station";
            case "talisman" -> "yuanxian:talisman_array_core";
            case "packing" -> "yuanxian:logistics_interface";
            default -> "yuanxian:" + key;
        };
    }

    private static final class Book {
        static final Map<String,IndustrialRecipe> BY_ID = new LinkedHashMap<>();
        static final Map<String,DingCrafting.Recipe> EQUIPMENT = new HashMap<>();
        static final List<IndustrialRecipe> ALL = build();
        static final LinePlanner PLANNER = new LinePlanner(ALL);
        private static List<IndustrialRecipe> build() {
            var list = new ArrayList<>(CONFIG.recipes);
            for (var recipe : IngotRecipes.all()) {
                if (recipe.operation() != IngotRecipes.Operation.MELT || !recipe.variant().isEmpty()) continue;
                int realm = CONFIG.classes.indexOf(recipe.realm().orElseThrow().toString());
                String output = recipe.output().toString();
                var grade = MaterialGrades.forIngot(output);
                String route = grade != null && grade.rank() == 1 ? "direct" : "normal";
                list.add(new IndustrialRecipe(recipe.output().getPath() + "_melt", "forge", realm,
                        MaterialGrades.seconds(), MaterialGrades.all().get(3 * realm).watts(), route,
                        recipe.costs(), Map.of(output, recipe.count())));
            }
            for (var recipe : DingCrafting.recipes()) {
                String output = recipe.definition().output();
                var grade = MaterialGrades.forIngot(recipe.definition().infusionMaterial());
                if (grade == null || MaterialGrades.piece(ResourceLocation.parse(output).getPath()) == null) continue;
                var step = new IndustrialRecipe("gear_" + recipe.craft().recipe(), "forge", grade.realm(),
                        Math.max(1, Math.ceilDiv(ForgingArrayRules.get().duration(), 20)), grade.watts(),
                        "gear", recipe.ingredients(), Map.of(output, 1));
                list.add(step);
                EQUIPMENT.put(step.id(), recipe);
            }
            for (var recipe : list) {
                if (BY_ID.putIfAbsent(recipe.id(), recipe) != null)
                    throw new IllegalArgumentException("Duplicate process " + recipe.id());
                stationName(recipe.station());
                for (String id : recipe.inputs().keySet()) if (!id.startsWith("#")) stack(id, 1);
                recipe.outputs().keySet().forEach(id -> stack(id, 1));
            }
            return List.copyOf(list);
        }
    }

    public static List<IndustrialRecipe> recipes() { return Book.ALL; }
    public static IndustrialRecipe recipe(String id) { return Book.BY_ID.get(id); }
    public static DingCrafting.Recipe equipment(IndustrialRecipe step) { return Book.EQUIPMENT.get(step.id()); }
    public static LinePlanner planner() { return Book.PLANNER; }

    static List<IndustrialRecipe> suit(IndustrialRecipe selection) {
        if (!selection.equipment()) return List.of();
        var metal = equipment(selection).definition().infusionMaterial();
        return recipes().stream().filter(IndustrialRecipe::equipment)
                .filter(s -> equipment(s).craft().armor() && equipment(s).definition().infusionMaterial().equals(metal))
                .toList();
    }
}
