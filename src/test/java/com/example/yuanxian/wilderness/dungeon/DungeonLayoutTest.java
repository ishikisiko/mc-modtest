package com.example.yuanxian.wilderness.dungeon;

import com.example.yuanxian.wilderness.habitat.HabitatLayout;
import com.example.yuanxian.wilderness.landmark.LandmarkLayout;
import com.example.yuanxian.worldplan.FieldBiomeLayout;
import com.example.yuanxian.worldplan.FrozenRulesEncoding;
import com.example.yuanxian.worldplan.WorldPlan;
import com.example.yuanxian.worldplan.WorldPlanRules;
import com.example.yuanxian.worldplan.mine.StarterMineGeneration;
import com.example.yuanxian.worldplan.roads.RoadLayout;
import com.example.yuanxian.worldplan.roads.RoadRules;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class DungeonLayoutTest {
    static WorldPlanRules preset(String name) throws Exception {
        try (var in = DungeonLayoutTest.class.getResourceAsStream("/data/yuanxian/worldgen/world_preset/" + name + ".json")) {
            assertNotNull(in);
            var generator = JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld")
                    .getAsJsonObject("generator");
            return new WorldPlanRules(FrozenRulesEncoding.decode(generator.get("rules").getAsString()));
        }
    }

    @Test void shoreRisesFromTheBedAndRetainsAnAboveWaterApproach() {
        for (int bed : List.of(21,40,62)) {
            int last = bed;
            for (int weight = 0; weight <= 255; weight++) {
                int value = DungeonPlacement.slope(bed,63,72,weight);
                assertTrue(value >= last && value <= 72);
                last = value;
            }
            assertEquals(63,DungeonPlacement.slope(bed,63,72,128));
            assertEquals(72,last);
        }
        assertEquals(78,DungeonPlacement.slope(78,63,89,0));
    }

    @Test void allPresetsUseOneCompleteGroupPerProvince() throws Exception {
        for (String name : List.of("cultivation_small","cultivation_medium","cultivation")) {
            var rules = preset(name);
            long[] seeds = name.equals("cultivation_small") ? new long[]{0,42,173,-1} : new long[]{42};
            for (long seed : seeds) checkPlan(new WorldPlan(seed,rules));
        }
    }

    // Lightweight sweeps use empty roads. The real compact road network is verified during server generation.
    private void checkPlan(WorldPlan world) {
        var roads = RoadLayout.empty(world,RoadRules.load());
        var mines = new StarterMineGeneration(Optional.empty(), Optional.of(List.of()));
        mines.bind(world,roads);
        var habitats = HabitatLayout.plan(world,roads,mines);
        var terrain = new FieldBiomeLayout(world,roads,mines,habitats).withProvincial(List.of(),null,null);
        var layout = new DungeonPlanner(world,terrain,roads,mines,habitats,null,null,List.of(),
                LandmarkLayout.empty(),-64,320).plan();
        assertEquals(24,layout.sites().size());
        var replay = new DungeonPlanner(world,terrain,roads,mines,habitats,null,null,List.of(),
                LandmarkLayout.empty(),-64,320).plan();
        assertEquals(layout.sites(),replay.sites());
        var positions = new HashSet<>();
        for (var region : world.regions()) {
            var kinds = layout.sites().stream().filter(s -> s.region().equals(region.id()))
                    .map(s -> s.form().id()).collect(Collectors.toSet());
            assertEquals(Set.of("pagoda","tomb","fort"),kinds);
        }
        for (var site : layout.sites()) {
            int x = site.origin().getX(), z = site.origin().getZ(), r = site.radius();
            assertTrue(world.ownsCoreRectangle(world.coreRegionAt(x,z).orElseThrow(),x-r,z-r,x+r,z+r));
            var entrance = site.entrance();
            var arrival = terrain.surface(entrance.getX(),entrance.getZ());
            assertTrue(entrance.getY() >= arrival.liquidY());
            assertFalse(world.intersectsCity(x-r,z-r,x+r,z+r));
            assertFalse(world.intersectsSects(x-r,z-r,x+r,z+r));
            assertFalse(world.intersectsSettlements(x-r,z-r,x+r,z+r));
            for (var other : layout.sites()) if (other != site) {
                assertTrue(Math.hypot(x-other.origin().getX(),z-other.origin().getZ())
                        >= layout.rules().placement().minimumDistance());
            }
            for (var chest : site.form().chests()) {
                var pos = site.block(chest.pos());
                assertTrue(positions.add(pos));
                assertSame(site,layout.at(pos));
                assertEquals(chest.pos(),site.local(pos));
                assertEquals(site.region(),world.coreRegionAt(pos.getX(),pos.getZ()).orElseThrow().id());
            }
            if (site.form().lampGuard() != null) {
                assertEquals(2,site.objectives().size());
                var rooms = site.form().objectives();
                assertTrue(rooms.subList(0,3).contains(site.objectives().getFirst()));
                assertTrue(rooms.subList(3,6).contains(site.objectives().getLast()));
            }
        }
        assertEquals(408,positions.size());
    }
}
