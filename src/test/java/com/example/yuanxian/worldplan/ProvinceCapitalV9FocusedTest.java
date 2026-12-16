package com.example.yuanxian.worldplan;

import com.example.yuanxian.region.runtime.RegionQueries;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** 当前预设、城市清单和保存往返。 */
class ProvinceCapitalV9FocusedTest {

    private static JsonObject json(String resource) throws Exception {
        try (var input = ProvinceCapitalV9FocusedTest.class.getResourceAsStream(resource)) {
            assertNotNull(input, resource);
            return JsonParser.parseString(new String(input.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test void regionCityAndManifestIdsAreUnique() throws Exception {
        var rules = new WorldPlanRules(json(WorldPlanRules.RESOURCE).toString());
        assertTrue(WorldPlanRules.compressed(rules.algorithm));
        assertNull(rules.city);
        assertNotNull(rules.settlements);
        var bundles = rules.capitals.bundles;
        assertEquals(8, bundles.size());
        assertEquals(8, bundles.stream().map(b -> b.cityId).distinct().count());
        assertEquals(8, bundles.stream().map(b -> b.regionId).distinct().count());
        assertEquals(8, bundles.stream().map(b -> b.manifestHash).distinct().count());
    }

    @Test void savedPlanPreservesTheEightEntryVolumes() throws Exception {
        var rules = new WorldPlanRules(json(WorldPlanRules.RESOURCE).toString());
        for (long seed : new long[]{0, 20261029, -42}) {
            var plan = new WorldPlan(seed, rules);
            var restored = new WorldPlan(seed, new WorldPlanRules(FrozenRulesEncoding.decode(FrozenRulesEncoding.encode(rules.json()))));
            assertEquals(plan.fingerprint(), restored.fingerprint()); assertEquals(plan.manifest(), restored.manifest());
            assertEquals(8, plan.cities().size());
            assertEquals(Set.of("beiyuan", "donghai", "donghuang", "lingyue", "moyu", "nanjiang", "ximo", "zhongzhou"),
                    Set.copyOf(plan.cities().stream().map(c -> c.regionId()).toList()));
            for (var city : plan.cities()) {
                var entry = city.entrance(); int x = entry.x(), z = entry.z();
                assertEquals(city.regionId(), RegionQueries.regionAt(plan.graph(), x, z).orElseThrow());
                assertEquals(city.cityId(), plan.capitalAt(x, z).orElseThrow().cityId());
                assertTrue(plan.reserved(x, entry.y(), z));
                assertTrue(city.originY() >= rules.capitals.minY);
                assertTrue(city.originY() + city.bundle().height <= rules.capitals.maxY);
            }
        }
    }

    @Test void runtimeHasOneCurrentDefault() throws Exception {
        for (int version = 1; version <= 10; version++)
            assertNull(getClass().getResource("/data/yuanxian/worldplan/frozen_v" + version + ".json"));
        String preset = "data/yuanxian/worldgen/world_preset/cultivation.json";
        assertEquals(1, Collections.list(getClass().getClassLoader().getResources(preset)).size(), "默认预设源必须唯一");
        var generator = json("/" + preset).getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld").getAsJsonObject("generator");
        assertEquals("yuanxian:planned_v11", generator.get("type").getAsString());
        assertEquals(json(WorldPlanRules.RESOURCE), JsonParser.parseString(FrozenRulesEncoding.decode(generator.get("rules").getAsString())));
    }

    @Test void wrongLayoutOrMissingAssetsAreRejected() throws Exception {
        JsonObject current = json(WorldPlanRules.RESOURCE);
        var wrong = current.deepCopy();
        wrong.getAsJsonObject("capitals").getAsJsonObject("assets").getAsJsonArray("cities").get(0).getAsJsonObject().addProperty("layout_family_id", "province_capitals/wrong");
        assertThrows(IllegalArgumentException.class, () -> new WorldPlanRules(wrong.toString()));
        var missing = current.deepCopy(); missing.getAsJsonObject("capitals").remove("assets");
        assertThrows(IllegalArgumentException.class, () -> new WorldPlanRules(missing.toString()));
    }
}
