package com.example.yuanxian.worldplan;

import com.example.yuanxian.entity.beast.BeastDefinitions;
import com.example.yuanxian.entity.beast.ProvincialFauna;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.example.yuanxian.wilderness.habitat.HabitatLayout;
import com.example.yuanxian.worldplan.mine.StarterMineGeneration;
import com.example.yuanxian.worldplan.roads.RoadLayout;
import com.example.yuanxian.worldplan.roads.RoadRules;
import com.example.yuanxian.worldplan.wonder.FieldEncounterSites;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ProvincialBiomeTest {
    @Test void initialCreaturesIgnoreVisitTimeButNaturalSpawnsKeepActivityAndRainRules() {
        for (var rule : ProvincialFauna.rules()) {
            long inactive = switch (rule.activity()) {
                case DAY -> 18000;
                case DUSK, TWILIGHT, RAIN_NIGHT -> 6000;
                case ANY -> -1;
            };
            if (inactive < 0) continue;
            assertEquals(rule.category() == MobCategory.CREATURE,
                    rule.activeAt(MobSpawnType.CHUNK_GENERATION, inactive, false), rule.id());
            assertFalse(rule.activeAt(MobSpawnType.NATURAL, inactive, false), rule.id());
            assertTrue(rule.activeAt(MobSpawnType.NATURAL, 24000 + 12000, false), rule.id());
            assertEquals(rule.activity() == ProvincialFauna.Activity.RAIN_NIGHT,
                    rule.activeAt(MobSpawnType.NATURAL, inactive, true), rule.id());
        }
    }
    @Test void sampleConnectedAreasAcrossSmallMapSeeds() throws Exception {
        var generator = json("data/yuanxian/worldgen/world_preset/cultivation_small.json")
                .getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld").getAsJsonObject("generator");
        var rules = new WorldPlanRules(FrozenRulesEncoding.decode(generator.get("rules").getAsString()));
        for (long seed : new long[]{0, 42, 173}) {
            var world = new WorldPlan(seed, rules);
            var roads = RoadLayout.empty(world, RoadRules.load());
            var mines = new StarterMineGeneration(Optional.empty(), Optional.of(List.of()));
            mines.bind(world, roads);
            var habitats = new HabitatLayout(rules.habitats, List.of(), Map.of());
            var survey = new FieldBiomeLayout(world, roads, mines, habitats);
            var arenas = FieldEncounterSites.plan(survey, roads, RoadRules.load(), mines, habitats, null, null, -64, 320);
            assertEquals(2, arenas.size(), "缺少潮峡或风槽首领场地 " + seed);
            var fields = survey.withProvincial(List.copyOf(arenas.values()), null, null);
            for (var arena : arenas.values()) {
                var home = arena.home();
                var column = fields.surface(home.getX(), home.getZ());
                assertEquals(arena.domain().biome(), column.biome());
                assertEquals(survey.surveyHeight(arena.domain(), home.getX(), home.getZ()), column.height());
                for (var exit : arena.exits())
                    assertEquals(exit.getY(), fields.height(exit.getX(), exit.getZ()), "首领出口高度 " + exit);
            }
            assertEquals(14, rules.provincialBiomes.profiles.size());
            for (var profile : rules.provincialBiomes.profiles)
                assertEquals(2, fields.provincialSites().stream().filter(s -> s.profile() == profile).count(), profile.biome());
            assertFalse(fields.waterfalls().isEmpty(), "层瀑石海没有落水口 " + seed);
            for (var fall : fields.waterfalls()) {
                assertTrue(fall.width() == 2 || fall.width() == 3);
                for (int i = 0; i < fall.width(); i++) {
                    int x = fall.x() - i * fall.dz(), z = fall.z() + i * fall.dx();
                    assertTrue(fields.flowsOverLip(x, z));
                    assertEquals(fall.top() - 1, fields.height(x, z));
                    assertEquals(fall.bottom(), fields.surface(x + fall.dx(), z + fall.dz()).liquidY());
                    assertTrue(fall.bottom() < fall.top());
                }
            }
            for (var site : fields.provincialSites()) {
                int area = connectedArea(fields, site);
                assertTrue(area >= 350_000, seed + " " + site.profile().biome() + " " + area);
                if (site.profile().terrain().fluid() == ProvincialBiomeRules.Fluid.ICE)
                    assertTrue(iceBasinSamples(fields, site) >= 8, "冰盆的实际积水样点不足，种子 " + seed);
                checkBanks(fields, site, rules);
                System.out.printf("%d %s %d %d area=%d%n", seed, site.profile().biome(), site.x(), site.z(), area);
            }
        }
    }

    private static void checkBanks(FieldBiomeLayout fields, ProvincialBiomeLayout.Site site, WorldPlanRules rules) {
        var t = site.profile().terrain();
        if (t.fluid() == ProvincialBiomeRules.Fluid.NONE || t.fluid() == ProvincialBiomeRules.Fluid.SEA) return;
        int samples = 0;
        for (int dz = -416; dz <= 416; dz += 16) for (int dx = -416; dx <= 416; dx += 16) {
            int x = site.x() + dx, z = site.z() + dz;
            var column = fields.surface(x, z);
            int level = column.liquidY();
            if (column.provincial() != site.profile() || level <= rules.seaLevel || column.height() >= level) continue;
            samples++;
            assertTrue(level - column.height() <= t.cut() + rules.provincialBiomes.water.depthAllowance());
            if (fields.flowsOverLip(x, z)) continue;
            for (var next : List.of(fields.surface(x - 1, z), fields.surface(x + 1, z),
                    fields.surface(x, z - 1), fields.surface(x, z + 1))) {
                assertTrue(Math.max(next.height(), next.liquidY()) >= level,
                        () -> site.profile().biome() + " 水沿悬空 " + x + "," + z);
            }
        }
        assertTrue(samples > 0, () -> "水体消失 " + site);
    }

    private static int iceBasinSamples(FieldBiomeLayout fields, ProvincialBiomeLayout.Site site) {
        int samples = 0;
        for (int dz = -320; dz <= 320; dz += 32) for (int dx = -320; dx <= 320; dx += 32) {
            var surface = fields.surface(site.x() + dx, site.z() + dz);
            if (site.profile().biome().equals(surface.biome()) && surface.liquidY() - surface.height() >= 2) samples++;
        }
        return samples;
    }

    private static int connectedArea(FieldBiomeLayout fields, ProvincialBiomeLayout.Site site) {
        int half = 18, step = 64, edge = 2 * half + 1;
        boolean[][] belongs = new boolean[edge][edge];
        for (int z = 0; z < edge; z++) for (int x = 0; x < edge; x++) {
            var region = fields.surface(site.x() + (x - half) * step, site.z() + (z - half) * step);
            belongs[z][x] = site.profile().biome().equals(region.biome());
        }
        var queue = new ArrayDeque<Integer>();
        if (belongs[half][half]) queue.add(half * edge + half);
        belongs[half][half] = false;
        int area = 0;
        final int[] dx = {1, 0, -1, 0}, dz = {0, 1, 0, -1};
        while (!queue.isEmpty()) {
            int cell = queue.removeFirst();
            area += step * step;
            for (int dir = 0; dir < 4; dir++) {
                int x = cell % edge + dx[dir], z = cell / edge + dz[dir];
                if (x < 0 || z < 0 || x >= edge || z >= edge || !belongs[z][x]) continue;
                belongs[z][x] = false;
                queue.add(z * edge + x);
            }
        }
        return area;
    }

    @Test void everyNewPresetOwnsTwoDistinctBiomeIdsPerProvince() throws Exception {
        for (String preset : new String[]{"cultivation", "cultivation_medium", "cultivation_small"}) {
            var generator = json("data/yuanxian/worldgen/world_preset/" + preset + ".json")
                    .getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld").getAsJsonObject("generator");
            var rules = new WorldPlanRules(FrozenRulesEncoding.decode(generator.get("rules").getAsString()));
            assertNotNull(rules.provincialBiomes);
            assertTrue(rules.provincialBiomes.vanillaWeight > 0 && rules.provincialBiomes.vanillaWeight < 1);
            Map<String, Integer> totals = new HashMap<>();
            for (var group : rules.fieldBiomes.domains) totals.merge(group.region(), 1, Integer::sum);
            for (var group : rules.provincialBiomes.profiles) {
                totals.merge(group.region(), 1, Integer::sum);
                var entry = generator.getAsJsonObject("field_biomes").get(group.biome());
                assertNotNull(entry, group.biome());
                assertEquals(group.biome(), entry.getAsString());
                var id = ResourceLocation.parse(group.biome());
                json("data/" + id.getNamespace() + "/worldgen/biome/" + id.getPath() + ".json");
            }
            assertEquals(8, totals.size());
            assertTrue(totals.values().stream().allMatch(value -> value == 2));
            assertEquals(16, generator.getAsJsonObject("field_biomes").size());
            assertEquals("yuanxian:folded_ridge", generator.get("folded_ridge_biome").getAsString());
            assertTrue(rules.profiles.stream().flatMap(profile -> profile.biomes().stream()).allMatch(id -> id.startsWith("minecraft:")));
        }
    }

    @Test void nativeFaunaBindingsPointToTheMatchingBiomeAndBothLootPools() throws Exception {
        assertEquals(14, ProvincialFauna.rules().size());
        for (var rule : ProvincialFauna.rules()) {
            var species = ResourceLocation.fromNamespaceAndPath("yuanxian", rule.id());
            assertEquals(species, BeastDefinitions.bundled().require(species).entity());
            var modifier = json("data/yuanxian/neoforge/biome_modifier/" + rule.id() + ".json");
            assertEquals(rule.biome().toString(), modifier.get("biomes").getAsString());
            assertEquals(species.toString(), modifier.getAsJsonObject("spawners").get("type").getAsString());
            var pools = json("data/yuanxian/loot_table/entities/" + rule.id() + ".json").getAsJsonArray("pools");
            assertEquals(2, pools.size());
            for (int i = 0; i < 2; ++i) {
                var item = pools.get(i).getAsJsonObject().getAsJsonArray("entries").get(0).getAsJsonObject();
                assertEquals("yuanxian:" + rule.materials().get(i), item.get("name").getAsString());
            }
        }
    }

    private JsonObject json(String path) throws Exception {
        try (var stream = getClass().getResourceAsStream("/" + path)) {
            assertNotNull(stream, path);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
}
