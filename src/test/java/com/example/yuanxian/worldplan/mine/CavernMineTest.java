package com.example.yuanxian.worldplan.mine;

import com.example.yuanxian.worldplan.WorldPlan;
import com.example.yuanxian.worldplan.WorldPlanRules;
import com.example.yuanxian.worldplan.roads.RoadLayout;
import com.example.yuanxian.worldplan.roads.RoadRules;
import com.mojang.serialization.JsonOps;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CavernMineTest {
    private static NoiseBasedChunkGenerator terrain;
    private static RandomState noise;
    private static WorldPlan world;
    private static RoadLayout roads;

    @BeforeAll static void setup() throws Exception {
        if (LoadingModList.get() == null)
            LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var lookup = VanillaRegistries.createLookup();
        var settings = lookup.lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(NoiseGeneratorSettings.OVERWORLD);
        terrain = new NoiseBasedChunkGenerator(
                new FixedBiomeSource(lookup.lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.PLAINS)), settings);
        noise = RandomState.create(settings.value(), lookup.lookupOrThrow(Registries.NOISE), 42L);
        try (var in = CavernMineTest.class.getResourceAsStream(WorldPlanRules.RESOURCE)) {
            assertNotNull(in);
            world = new WorldPlan(42L, new WorldPlanRules(new String(in.readAllBytes(), StandardCharsets.UTF_8)));
        }
        // 单元检查故意让城郊矿场缺位；完整道路和区块落地由新世界检查。
        roads = RoadLayout.empty(world, RoadRules.load());
    }

    @Test void fastSurveyMatchesColumnsAtNegativeChunkBoundariesAndLava() {
        var samples = new CavernTerrain(noise, terrain.generatorSettings().value(), 49);
        var height = LevelHeightAccessor.create(-64, 384);
        for (int x : new int[]{-4033, -4032, -4024, -4017, -4016, -3981}) {
            for (int z : new int[]{303, 304, 316, 319, 320, 324}) {
                var column = terrain.getBaseColumn(x, z, height, noise);
                for (int y = -60; y <= 49; y++) {
                    var block = column.getBlock(y);
                    byte expected = block.isAir() ? CavernTerrain.AIR
                            : block.getFluidState().isEmpty() ? CavernTerrain.SOLID : CavernTerrain.FLUID;
                    assertEquals(expected, samples.at(x,y,z));
                }
            }
        }
        // 独立注册表还没加载 fluid tags，也必须识别熔岩。
        assertSame(Fluids.LAVA, terrain.getBaseColumn(-4024,316,height,noise).getBlock(-55).getFluidState().getType());
        assertEquals(CavernTerrain.FLUID, samples.at(-4024,-55,316));
    }

    @Test void storedSiteSurvivesRestartWithoutSearchingAndRejectsMovedCoordinates() {
        var mines = new StarterMineGeneration(Optional.empty(), Optional.of(List.of()));
        mines.bind(world, roads);
        mines.bindCavern(roads, terrain, noise);
        var site = mines.cavern().orElseThrow();
        var def = mines.definition().cavern;
        assertEquals(def.region, world.coreRegionAt(site.arrival().getX(),site.arrival().getZ()).orElseThrow().id());
        assertTrue(site.plot().area() >= def.requiredArea);
        assertEquals(site.arrival(), site.plot().at(def.arrival));
        assertTrue(site.reserved(site.waystone().getX(), site.waystone().getY(), site.waystone().getZ()));
        var json = CavernSite.Selection.CODEC.encodeStart(JsonOps.INSTANCE, mines.cavernSnapshot().orElseThrow()).getOrThrow();
        var saved = CavernSite.Selection.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        var reload = new StarterMineGeneration(mines.snapshot(), mines.regionalSnapshot(), Optional.of(saved));
        reload.bind(world, roads);
        reload.bindCavern(roads, null, null);
        assertEquals(site.plot(), reload.cavern().orElseThrow().plot());
        var p = site.plot();
        var moved = new CavernSite.Plot(p.origin().east(), p.rotation(), p.area(), p.spanX(), p.spanZ());
        var invalid = new CavernSite.Selection(Optional.of(moved), saved.attempted(), saved.surveyed(), saved.hash());
        var broken = new StarterMineGeneration(mines.snapshot(), mines.regionalSnapshot(), Optional.of(invalid));
        broken.bind(world, roads);
        assertThrows(IllegalArgumentException.class, () -> broken.bindCavern(roads, null, null));
    }

    @Test void noEligibleRegionRecordsShortfallWithoutLoadingChunksOrRetrying() {
        var def = world.rules().starterMine.cavern;
        var result = new CavernPlanner(def, terrain, noise).search(world.seed(), 0, 0, (x,z) -> false,
                bounds -> fail("区域外不应复查施工范围"));
        assertEquals(def.attempts, result.attempted());
        assertEquals(0, result.surveyed());
        var saved = CavernSite.Selection.create(world, roads, result.plot(), result.attempted(), result.surveyed());
        var mines = new StarterMineGeneration(Optional.empty(), Optional.of(List.of()), Optional.of(saved));
        mines.bind(world, roads);
        mines.bindCavern(roads, null, null);
        assertTrue(mines.cavern().isEmpty());
    }
}
