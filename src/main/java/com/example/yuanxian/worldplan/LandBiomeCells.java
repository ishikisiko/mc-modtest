package com.example.yuanxian.worldplan;

import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.Map;

import static com.example.yuanxian.region.runtime.RegionGeometry.hash;
import static com.example.yuanxian.region.runtime.RegionGeometry.mix;
import static com.example.yuanxian.region.runtime.RegionGeometry.noise;
import static com.example.yuanxian.region.runtime.RegionGeometry.unit;
import static com.example.yuanxian.worldplan.WorldPlanRules.number;

/** Each warped cell picks an independent land biome; ocean, altitude and climate transitions remain separate. */
final class LandBiomeCells {
    private final double size, jitter, warpScale, warp, detailScale, detail, variantChance;
    final Map<String, String> variants;

    LandBiomeCells(JsonObject rules) {
        if (rules == null) throw new IllegalArgumentException("缺少陆地群系分区规则");
        size = number(rules, "size", 128, 2048);
        jitter = number(rules, "jitter", 0, .64);
        warpScale = number(rules, "warp_scale", 32, size);
        warp = number(rules, "warp", 0, warpScale);
        detailScale = number(rules, "detail_scale", 8, warpScale);
        detail = number(rules, "detail", 0, detailScale);
        variantChance = number(rules, "variant_chance", 0, 1);
        var ids = new HashMap<String, String>();
        rules.getAsJsonObject("variants").entrySet().forEach(entry -> {
            String from = entry.getKey(), to = entry.getValue().getAsString();
            if (!from.matches("[a-z_0-9]+") || !to.matches("[a-z_0-9]+") || from.equals(to))
                throw new IllegalArgumentException("无效的陆地群系变体 " + entry);
            ids.put("minecraft:" + from, "minecraft:" + to);
        });
        variants = Map.copyOf(ids);
    }

    String biome(long seed, WorldPlanRules.Profile profile, int x, int z) {
        double u = (x + noise(seed ^ 81, x / warpScale, z / warpScale) * warp
                + noise(seed ^ 82, x / detailScale, z / detailScale) * detail) / size;
        double v = (z + noise(seed ^ 83, x / warpScale, z / warpScale) * warp
                + noise(seed ^ 84, x / detailScale, z / detailScale) * detail) / size;
        int cx = (int)Math.floor(u), cz = (int)Math.floor(v);
        long cell = 0;
        double nearest = Double.POSITIVE_INFINITY;
        // With jitter <= .64 even the farthest point in this cell is closer than a center two cells away.
        for (int i = cx - 1; i <= cx + 1; i++) for (int j = cz - 1; j <= cz + 1; j++) {
            long key = hash(seed, i, j, 85);
            double dx = i + .5 + (unit(key) - .5) * jitter - u;
            double dz = j + .5 + (unit(Long.rotateLeft(key, 32)) - .5) * jitter - v;
            double squared = dx * dx + dz * dz;
            if (squared < nearest) {
                nearest = squared;
                cell = key;
            }
        }
        long choice = mix(cell ^ profile.id().hashCode());
        String base = profile.biomes().get((int)Long.remainderUnsigned(choice, profile.biomes().size()));
        return unit(mix(choice)) < variantChance ? variants.getOrDefault(base, base) : base;
    }
}
