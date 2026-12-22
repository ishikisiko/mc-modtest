package com.example.yuanxian.worldplan.mine;

import com.example.yuanxian.worldplan.WorldPlan;
import com.example.yuanxian.worldplan.WorldPlanRules;
import com.example.yuanxian.worldplan.FrozenRulesEncoding;
import com.example.yuanxian.worldplan.roads.RoadLayout;
import com.example.yuanxian.worldplan.roads.RoadRules;
import com.mojang.serialization.JsonOps;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Rotation;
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
        mines.bindCavern(roads, terrain, noise, box -> fail("新世界不读已生成区块"));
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
        reload.bindCavern(roads, null, null, box -> fail("矿场不应重新选址"));
        assertEquals(site.plot(), reload.cavern().orElseThrow().plot());
        var p = site.plot();
        var moved = new CavernSite.Plot(p.origin().east(), p.rotation(), p.area(), p.spanX(), p.spanZ(), p.lift(), p.sealFluids(), p.shaft());
        var invalid = new CavernSite.Selection(Optional.of(moved), saved.attempted(), saved.surveyed(), saved.shelves(), saved.hash());
        var broken = new StarterMineGeneration(mines.snapshot(), mines.regionalSnapshot(), Optional.of(invalid));
        broken.bind(world, roads);
        assertThrows(IllegalArgumentException.class, () -> broken.bindCavern(roads, null, null, box -> true));
    }

    @Test void noEligibleRegionRecordsShortfallWithoutLoadingChunksOrRetrying() {
        var def = world.rules().starterMine.cavern;
        var result = new CavernPlanner(def, terrain, noise).search(world.seed(), 0, 0, (x,z) -> false,
                bounds -> fail("区域外不应复查施工范围"), plot -> fail("没有洞厅时不找井位"));
        assertEquals(0, result.attempted(), "州界以外的点不占用地形列预算");
        assertEquals(0, result.surveyed());
        var saved = CavernSite.Selection.create(world, roads, result.plot(), result.attempted(), result.surveyed());
        var mines = new StarterMineGeneration(Optional.empty(), Optional.of(List.of()), Optional.of(saved));
        mines.bind(world, roads);
        mines.bindCavern(roads, null, null, box -> fail("已完成岩台勘测，不应重试"));
        assertTrue(mines.cavern().isEmpty());
    }

    @Test void largeDryHallOutranksSmallDryHallAndWaterIsTheLastChoice() {
        var def = world.rules().starterMine.cavern;
        var shafts = world.rules().starterMine.shaft.template;
        var dry = new CavernSite.Plot(BlockPos.ZERO, Rotation.NONE, def.requiredArea, 60, 60, 0, false);
        var small = new CavernSite.Plot(BlockPos.ZERO, Rotation.NONE, def.fallbackArea, 60, 60, 0, false);
        var wet = new CavernSite.Plot(BlockPos.ZERO, Rotation.NONE, def.requiredArea, 60, 60, 0, true);
        assertTrue(CavernPlanner.preferred(wet, null, def));
        assertTrue(CavernPlanner.preferred(small, wet, def));
        assertTrue(CavernPlanner.preferred(dry, small, def));
        assertFalse(CavernPlanner.preferred(wet, small, def));
        assertFalse(CavernPlanner.preferred(small, dry, def));
        assertFalse(CavernPlanner.preferred(wet, dry, def));
        var site = new CavernSite(def, shafts, wet);
        var edge = new BlockPos(def.bounds.maxX() + 1, -1, def.mainFace.getZ());
        var slice = site.slice(new ChunkPos(edge));
        assertTrue(slice.seal.contains(edge));
        assertTrue(site.reserved(edge.getX(), edge.getY(), edge.getZ()));
        assertFalse(site.slice(new ChunkPos(site.arrival())).seal.contains(site.arrival()));
        assertFalse(new CavernSite(def, shafts, dry).reserved(edge.getX(), edge.getY(), edge.getZ()));
    }

    @Test void shallowShelfReopensOnlyAnUnresolvedSurveyOnTheReportedSeed() throws Exception {
        long seed = -6991720167915126246L;
        WorldPlan plan;
        try (var in = getClass().getResourceAsStream("/data/yuanxian/worldgen/world_preset/cultivation_small.json")) {
            var generator = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject()
                    .getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld").getAsJsonObject("generator");
            plan = new WorldPlan(seed, new WorldPlanRules(FrozenRulesEncoding.decode(generator.get("rules").getAsString())));
        }
        var roads = RoadLayout.empty(plan, RoadRules.load());
        var state = RandomState.create(terrain.generatorSettings().value(),
                VanillaRegistries.createLookup().lookupOrThrow(Registries.NOISE), seed);
        var def = plan.rules().starterMine;
        String signature = plan.fingerprint() + ":" + roads.hash() + ":" + def.hash + ":768:3:-";
        var missed = new CavernSite.Selection(Optional.empty(), 768, 3, false, WorldPlanRules.sha256(signature));
        var mines = new StarterMineGeneration(Optional.empty(), Optional.of(List.of()), Optional.of(missed));
        mines.bind(plan, roads);
        mines.bindCavern(roads, terrain, state, box -> true);
        var site = mines.cavern().orElseThrow();
        assertTrue(site.plot().lift() > 0);
        assertEquals(CavernSite.Tier.STANDARD, site.tier());
        assertEquals(site.plot().at(def.cavern.bottomExit.above(site.plot().lift())), site.bottomExit());
        var raw = CavernSite.Selection.CODEC.encodeStart(JsonOps.INSTANCE, mines.cavernSnapshot().orElseThrow()).getOrThrow();
        var saved = CavernSite.Selection.CODEC.parse(JsonOps.INSTANCE, raw).getOrThrow();
        var restored = new StarterMineGeneration(mines.snapshot(), mines.regionalSnapshot(), Optional.of(saved));
        restored.bind(plan, roads);
        restored.bindCavern(roads, null, null, box -> fail("补查结果必须冻结"));
        assertEquals(site.bottomExit(), restored.cavern().orElseThrow().bottomExit());
    }
}
