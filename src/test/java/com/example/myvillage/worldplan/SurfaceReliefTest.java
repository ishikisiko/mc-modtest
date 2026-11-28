package com.example.myvillage.worldplan;

import com.example.myvillage.wilderness.habitat.HabitatLayout;
import com.example.myvillage.worldplan.mine.StarterMineGeneration;
import com.example.myvillage.worldplan.roads.RoadLayout;
import com.example.myvillage.worldplan.roads.RoadRules;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class SurfaceReliefTest {
    @Test
    void smallMapWildLandHasMoreLevelGroundAndSharpChanges() throws Exception {
        var adjusted = new WorldPlan(0, new WorldPlanRules(presetRules("cultivation_small")));
        var baseline = JsonParser.parseString(adjusted.rules().json()).getAsJsonObject();
        baseline.getAsJsonObject("surface_relief").addProperty("strength", 0);
        var original = new WorldPlan(0, new WorldPlanRules(baseline.toString()));
        var oldFields = fields(original);
        var newFields = fields(adjusted);
        int[] before = new int[3], after = new int[3];
        int radius = adjusted.rules().coreRadius;
        int sea = adjusted.rules().seaLevel;
        for (int z = -radius; z <= radius; z += 80) {
            for (int x = -radius; x <= radius; x += 80) {
                int end = x + 16;
                if (Math.hypot(x, z) > radius || Math.hypot(end, z) > radius) continue;
                if (original.graph().geometry().reserved(x, z, 0) || original.graph().geometry().reserved(end, z, 0)
                        || adjusted.graph().geometry().reserved(x, z, 0) || adjusted.graph().geometry().reserved(end, z, 0))
                    continue;
                var from = oldFields.surface(x, z);
                var to = oldFields.surface(end, z);
                var newFrom = newFields.surface(x, z);
                var newTo = newFields.surface(end, z);
                if (from.biome() != null) assertEquals(from, newFrom);
                if (to.biome() != null) assertEquals(to, newTo);
                if (from.height() < from.liquidY()) assertEquals(from, newFrom);
                if (to.height() < to.liquidY()) assertEquals(to, newTo);
                if (from.biome() != null || to.biome() != null) continue;
                int oldStart = from.height(), oldEnd = to.height();
                int newStart = newFrom.height(), newEnd = newTo.height();
                if (oldStart <= sea || oldEnd <= sea) continue;
                assertTrue(newStart > sea && newEnd > sea);
                before[category(oldStart, oldEnd)]++;
                after[category(newStart, newEnd)]++;
            }
        }
        assertTrue(after[0] > before[0], "连续平地的样点应当增多");
        assertTrue(after[2] > before[2], "短距离大高差的样点应当增多");
        assertTrue(after[1] < after[0] + after[2], "小坡不应占多数");
    }

    @Test
    void allPresetsShareTheAuthoredRelief() throws Exception {
        var relief = new WorldPlanRules(presetRules("cultivation")).surfaceRelief;
        for (String preset : new String[]{"cultivation_medium", "cultivation_small"}) {
            assertEquals(relief, new WorldPlanRules(presetRules(preset)).surfaceRelief, preset);
        }
    }

    private static FieldBiomeLayout fields(WorldPlan world) {
        var roads = RoadLayout.empty(world, RoadRules.load());
        var mines = new StarterMineGeneration(Optional.empty(), Optional.of(List.of()));
        mines.bind(world, roads);
        var habitats = new HabitatLayout(world.rules().habitats, List.of(), Map.of());
        return new FieldBiomeLayout(world, roads, mines, habitats).withProvincial(List.of(), null, null);
    }

    private static int category(int from, int to) {
        int rise = Math.abs(to - from);
        return rise == 0 ? 0 : rise < 8 ? 1 : 2;
    }

    private static String presetRules(String name) throws Exception {
        String resource = "/data/yuanxian/worldgen/world_preset/" + name + ".json";
        try (var stream = SurfaceReliefTest.class.getResourceAsStream(resource)) {
            assertNotNull(stream, resource);
            var data = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            var generator = data.getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld")
                    .getAsJsonObject("generator");
            return FrozenRulesEncoding.decode(generator.get("rules").getAsString());
        }
    }
}
