package com.example.yuanxian.industry;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** A single indivisible operation, including its container returns and co-products. */
public record IndustrialRecipe(String id, String station, int realm, int seconds, int watts,
                               String route, Map<String,Integer> inputs, Map<String,Integer> outputs) {
    public IndustrialRecipe {
        if (id == null || id.isBlank() || station == null || station.isBlank() || route == null
                || realm < 0 || realm > 4 || seconds < 1 || seconds > 3600 || watts < 0 || watts > 512)
            throw new IllegalArgumentException("Invalid process " + id);
        inputs = checked(inputs, true);
        outputs = checked(outputs, false);
    }

    private static Map<String,Integer> checked(Map<String,Integer> items, boolean inputs) {
        if (items.isEmpty() || items.size() > 16) throw new IllegalArgumentException("Invalid batch size");
        items.forEach((key, count) -> {
            if (count < 1 || count > 64 || !key.matches("#?[a-z0-9_.-]+:[a-z0-9_./-]+")
                    || !inputs && key.startsWith("#") || key.equals("minecraft:air"))
                throw new IllegalArgumentException("Invalid process item " + key);
        });
        return Collections.unmodifiableMap(new LinkedHashMap<>(items));
    }

    public String product() { return outputs.keySet().iterator().next(); }
    public int count() { return outputs.get(product()); }
    public boolean equipment() { return route.equals("gear"); }
    public boolean furnace() { return station.equals("forge"); }
    public String variant() {
        return switch (route) {
            case "sand" -> station.equals("blast") ? "精砂" : "精砂直投";
            case "substitute" -> "替料";
            case "return" -> "回冷";
            case "core" -> "拆分";
            case "direct" -> "直炼";
            case "wash" -> "浮选";
            case "gear" -> "成器";
            default -> furnace() ? "精制" : "";
        };
    }
}
