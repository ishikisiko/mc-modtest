package com.example.yuanxian.sim.commerce;

import com.example.yuanxian.sim.data.SimResources;
import com.google.gson.Gson;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Authored prices and eligibility for the two provincial production boards. */
public record ProductionOrderRules(
        Map<String, Equipment> equipment, Map<String, Pill> pills, Map<String, Integer> materials,
        List<Integer> equipmentQuality, List<Integer> pillQuality, int equipmentOrderRate,
        int pharmacyOrderRate, int pillRetailRate, int maxChoices, int specialEvery,
        Map<String, List<Integer>> pillTerms, AptitudeBonus aptitudeBonus) {
    public static final List<String> WEAPONS = List.of("sword", "spear", "gauntlet");
    public static final List<String> ARMOR = List.of("helmet", "chestplate", "leggings", "boots");
    private static final String DATA = "/data/yuanxian/world_sim/";

    public record Equipment(int realm, String kind, String set, int base) { }
    public record Pill(int realm, int base, String kind) { }
    public record Terms(int quantity, int days, int retailLimit, int retailDays) { }
    public record AptitudeBonus(List<Integer> chanceByQuality, int researchPercent) {
        public AptitudeBonus {
            chanceByQuality = List.copyOf(chanceByQuality);
            if (chanceByQuality.size() != 4 || chanceByQuality.getFirst() != 0
                    || chanceByQuality.stream().anyMatch(percent -> percent < 0 || percent > 100)
                    || researchPercent < 0 || researchPercent > 100)
                throw new IllegalArgumentException("订单资质奖励概率无效");
        }
    }

    public ProductionOrderRules {
        equipment = Map.copyOf(equipment);
        pills = Map.copyOf(pills);
        materials = Map.copyOf(materials);
        equipmentQuality = List.copyOf(equipmentQuality);
        pillQuality = List.copyOf(pillQuality);
        pillTerms = Map.copyOf(pillTerms);
        if (equipment.isEmpty() || pills.isEmpty() || materials.isEmpty() || aptitudeBonus == null
                || equipmentQuality.size() != 4 || pillQuality.size() != 4
                || equipmentOrderRate < 100 || pharmacyOrderRate < 100 || pillRetailRate < 100
                || maxChoices < 2 || maxChoices > 3 || specialEvery < 2) {
            throw new IllegalArgumentException("Production order catalogue");
        }
        equipment.forEach((id, item) -> {
            if (!id.startsWith("yuanxian:") || item.realm < 0 || item.realm > 4 || item.base < 1
                    || !(WEAPONS.contains(item.kind) || ARMOR.contains(item.kind))) {
                throw new IllegalArgumentException("Production equipment " + id);
            }
        });
        for (var entry : pills.entrySet()) {
            String id = entry.getKey();
            Pill item = entry.getValue();
            if (!id.startsWith("yuanxian:") || item.realm < 0 || item.realm > 4 || item.base < 1
                    || !pillTerms.containsKey(item.kind)) throw new IllegalArgumentException("Production pill " + id);
        }
        if (materials.values().stream().anyMatch(price -> price <= 0)
                || equipmentQuality.stream().anyMatch(rate -> rate <= 0)
                || pillQuality.stream().anyMatch(rate -> rate <= 0)
                || pillTerms.values().stream().anyMatch(terms -> terms.size() != 4 || terms.stream().anyMatch(n -> n < 1)))
            throw new IllegalArgumentException("订单价格、品质倍率和交付条件必须为正数");
    }

    public Terms terms(Pill pill) {
        var values = pillTerms.get(pill.kind());
        return new Terms(values.get(0), values.get(1), values.get(2), values.get(3));
    }

    /** Hundredths of a hundredth of a lower spirit stone. Round once after summing the invoice. */
    public List<Integer> prices(String id) {
        var equipmentItem = equipment.get(id);
        var pill = pills.get(id);
        var quality = equipmentItem == null ? pillQuality : equipmentQuality;
        int base = equipmentItem != null ? equipmentItem.base() : pill != null ? pill.base() : materials.get(id);
        int rate = equipmentItem == null ? pharmacyOrderRate : equipmentOrderRate;
        var result = new ArrayList<Integer>(4);
        for (int q : quality) result.add(Math.multiplyExact(Math.multiplyExact(base, rate), pill == null && equipmentItem == null ? 100 : q));
        return List.copyOf(result);
    }

    public int retail(String item, int quality) {
        return Math.toIntExact((prices(item).get(quality - 1) * (long) pillRetailRate + 999_999L) / 1_000_000L);
    }

    public static int realm(String region) { return Data.REGIONS.getOrDefault(region, -1); }
    public static ProductionOrderRules get() {
        var trade = SimResources.trade();
        return trade == null ? Data.RULES : trade.orders();
    }

    private static final class Data {
        private static final ProductionOrderRules RULES;
        private static final Map<String, Integer> REGIONS;
        static {
            try (var book = new InputStreamReader(SimResources.open(DATA + "production_orders.json"), StandardCharsets.UTF_8);
                 var provinces = new InputStreamReader(SimResources.open(DATA + "tianheng_trade.json"), StandardCharsets.UTF_8)) {
                RULES = new Gson().fromJson(book, ProductionOrderRules.class);
                var realms = List.of("qi_refining", "foundation_establishment", "golden_core", "nascent_soul", "spirit_transformation");
                var result = new java.util.TreeMap<String, Integer>();
                JsonParser.parseReader(provinces).getAsJsonObject().getAsJsonObject("regions").entrySet()
                        .forEach(entry -> result.put(entry.getKey(), realms.indexOf(entry.getValue().getAsString())));
                REGIONS = Map.copyOf(result);
            } catch (Exception error) {
                throw new IllegalStateException("Cannot load provincial production orders", error);
            }
        }
    }
}
