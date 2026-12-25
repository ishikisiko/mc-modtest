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
import java.util.Map;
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
                int value = DungeonPlacement.slope(bed,63,72,weight,true);
                assertTrue(value >= last && value <= 72);
                last = value;
            }
            assertEquals(63,DungeonPlacement.slope(bed,63,72,128,true));
            assertEquals(72,last);
        }
        assertEquals(78,DungeonPlacement.slope(78,63,89,0,false));
    }

    @Test void aDrySandbarDoesNotMakeAStepAtTheSecondCoastalTower() throws Exception {
        var rules = preset("cultivation_small").dungeons;
        var tower = rules.forms().getFirst();
        var volume = rules.volume(tower);
        // Seed 42: the dry strip ends 21 blocks before the door. It previously rose to 67 then fell to 63.
        int last = 63;
        for (int distance = 32; distance > 0; distance--) {
            var point = tower.entry().north(distance);
            int offset = volume.offset(point.getX(),point.getZ());
            int weight = volume.weight(offset);
            if (weight == 255) break;
            int natural = distance >= 21 ? 63 : 62;
            int height = DungeonPlacement.slope(natural,63,72,weight,true);
            assertTrue(Math.abs(height-last) <= 1,"distance=" + distance);
            last = height;
        }
        assertEquals(72,last);
        assertEquals(67,DungeonPlacement.slope(63,63,72,106,false));
    }

    private static List<List<String>> lampPairs(DungeonRules.Form form) {
        var order = form.objectives();
        return order.subList(0,3).stream().flatMap(west ->
                order.subList(3,6).stream().map(east -> List.of(west, east))).toList();
    }

    @Test void tombOverlaysMoveBothFloorsAndCarryTheRoomsGuardsRunesAndChestNumbers() throws Exception {
        var rules = preset("cultivation_small").dungeons;
        var base = rules.tombs().getFirst();
        assertEquals(Set.of("well", "rift", "tide", "spire"),
                rules.tombs().stream().map(DungeonRules.Form::layout).collect(Collectors.toSet()));
        var digests = new HashSet<String>();
        var landings = new HashSet<List<Integer>>();
        var vaults = new HashSet<List<Integer>>();
        for (var form : rules.tombs()) {
            assertTrue(digests.add(form.columnsSha256()));
            assertTrue(landings.add(form.room("well").bounds()));
            assertTrue(vaults.add(form.room("boss").relic()));
            assertEquals(base.entry(), form.entry());
            assertEquals(base.sharedChests(), form.sharedChests());
            assertEquals(base.study(), form.study());
            assertEquals(9,form.routes().size());
            var grid = rules.volume(form);
            for (String id : form.objectives()) {
                var room = form.room(id);
                assertEquals(base.room(id).waves(), room.waves());
                assertEquals(base.room(id).boxes(), room.boxes());
                assertTrue(room.contains(form.signals().get(id).getFirst().above(), 0));
                for (int n : room.boxes()) assertTrue(room.contains(form.chest(n).pos(), 0));
            }
            for (int n = 1; n <= 17; n++) {
                var chest = form.chest(n);
                assertEquals(base.chest(n).tier(), chest.tier());
                int offset = grid.offset(chest.pos().getX(),chest.pos().getZ());
                int cell = offset + 4 + 2 * (chest.pos().getY() - grid.start(offset));
                assertTrue(form.palette().get(grid.state(cell)).startsWith("yuanxian:" + chest.tier() + "_treasure_chest["));
                // 神道东阙后方的箱子就是该列的顶格。
                if (chest.pos().getY()+1 < grid.end(offset)) assertEquals(0, grid.state(cell+2));
            }
        }
        // 东荒临水落点曾在剑冢内保留海水。室内的空气必须由模板负责。
        var grid = rules.volume(base);
        int column = grid.offset(-43,58);
        assertEquals(255, grid.weight(column));
        int y = base.room("grave").marker().getY() + 1;
        assertEquals(0, grid.state(column + 4 + 2 * (y - grid.start(column))));
    }

    @Test void openShaftOwnsTheAirAboveItsBridgeAndDoesNotPourWaterOntoTheWalkway() throws Exception {
        var rules = preset("cultivation_small").dungeons;
        for (var form : rules.tombs()) {
            var grid = rules.volume(form);
            for (int z = 0; z < form.size().get(2); z++) for (int x = 0; x < form.size().get(0); x++) {
                int column = grid.offset(x + form.origin().get(0),z + form.origin().get(1));
                if (grid.weight(column) == 255) assertTrue(grid.end(column) >= grid.ground(column));
            }
            if (form.layout().equals("rift")) {
                // 种子 0 的东海断谷原来在第 59、60 层残留海水。
                int column = grid.offset(-3,23);
                for (int y = form.entry().getY() - 11; y <= form.entry().getY() - 10; y++) {
                    assertEquals(0, grid.state(column + 4 + 2 * (y - grid.start(column))));
                }
            }
            if (form.layout().equals("well")) {
                int column = grid.offset(11,23);
                for (int y = form.entry().getY() - 11; y <= form.entry().getY(); y++) {
                    int state = grid.state(column + 4 + 2 * (y - grid.start(column)));
                    assertEquals("yuanxian:dungeon_aqua", form.palette().get(state));
                }
            }
        }
    }

    @Test void mainStairsKeepAllFiveLanesOpenAfterCarvingAndRestoringTheVolume() throws Exception {
        var rules = preset("cultivation_small").dungeons;
        for (var form : rules.tombs()) {
            var grid = rules.volume(form);
            for (int lane = -2; lane <= 2; lane++) {
                // 实机曾在桥头铜桩、上闸转角和藏楼檐柱处被挡住。
                switch (form.layout()) {
                    case "rift" -> assertPassage(form, grid, lane, form.entry().getY()-24, 14, null);
                    case "tide" -> assertPassage(form, grid, 3, form.entry().getY()-14, 7 + lane, "west");
                    case "spire" -> assertPassage(form, grid, -13, form.entry().getY()-20, 10 + lane, "east");
                }
            }
        }
    }

    private static void assertPassage(DungeonRules.Form form, DungeonVolume grid, int x, int y, int z, String uphill) {
        int column = grid.offset(x, z);
        assertTrue(grid.start(column) < y && grid.end(column) >= y + 4);
        int feet = column + 4 + 2 * (y - grid.start(column));
        assertNotEquals(0, grid.state(feet - 2));
        String state = form.palette().get(grid.state(feet));
        if (uphill == null) assertEquals("minecraft:air", state);
        else assertTrue(state.startsWith("yuanxian:dungeon_carved_") && state.contains("facing=" + uphill), state);
        for (int dy = 1; dy <= 3; dy++) assertEquals(0, grid.state(feet + 2 * dy));
    }

    @Test void tombRoomCountAndPhysicalBranchesUseTheSameSeededPlan() throws Exception {
        for (var form : preset("cultivation_small").dungeons.tombs()) {
            int baseline = form.expansion().original();
            var counts = new HashSet<Integer>();
            for (int seed = 0; seed < 32; seed++) {
                var plan = DungeonLayout.planRooms(form, seed, "donghuang_tomb_1");
                assertEquals(plan, DungeonLayout.planRooms(form, seed, "donghuang_tomb_1"));
                var open = plan.open().stream().map(DungeonRules.Room::id).collect(Collectors.toSet());
                assertTrue(open.size() * 2 >= baseline * 3 && open.size() <= baseline * 3);
                counts.add(open.size());
                assertTrue(open.containsAll(form.objectives()));
                assertTrue(open.contains("boss"));
                for (var wing : form.expansion().wings()) {
                    assertEquals(!open.contains(wing.room()), plan.closed().contains(wing));
                    if (open.contains(wing.room()) && !wing.parent().isEmpty()) assertTrue(open.contains(wing.parent()));
                }
            }
            assertTrue(counts.size() > 1);
            var boss = form.room("boss");
            assertEquals(List.of(List.of(DungeonRules.Guard.parse("@tomb_corpse_king"))), boss.waves());
            assertEquals(DungeonRules.Guard.parse("+corpse"), form.lampGuard());
            assertTrue(boss.automatic(boss.marker().above()));
            assertTrue(boss.contains(form.chest(form.red().get(1)).pos(), 0));
        }
    }

    @Test void lampDrawsNeverRepeatEitherRoomAcrossTheTwelveOrderedPairsOfTombs() throws Exception {
        var forms = preset("cultivation_small").dungeons.tombs();
        for (var a : forms) for (var b : forms) {
            if (a == b) continue;
            for (var first : lampPairs(a)) for (var desired : lampPairs(b)) {
                var chosen = DungeonLayout.pairedObjectives(first, b, desired);
                assertTrue(lampPairs(b).contains(chosen));
                for (String id : chosen) {
                    assertFalse(first.contains(id));
                    assertTrue(first.stream().noneMatch(old -> a.room(old).bounds().equals(b.room(id).bounds())));
                }
                if (first.stream().noneMatch(desired::contains)) assertEquals(desired, chosen);
            }
        }
    }

    @Test void allPresetsUseTwoCompleteGroupsPerProvince() throws Exception {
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
        assertEquals(48,layout.sites().size());
        assertEquals(48,layout.sites().stream().map(DungeonLayout.Site::id).distinct().count());
        assertEquals(48,layout.manifest(world,true).getAsJsonArray("sites").size());
        assertTrue(layout.manifest(world,false).getAsJsonArray("sites").isEmpty());
        var replay = new DungeonPlanner(world,terrain,roads,mines,habitats,null,null,List.of(),
                LandmarkLayout.empty(),-64,320).plan();
        assertEquals(layout.sites(),replay.sites());
        var positions = new HashSet<>();
        var tables = new HashSet<>();
        var combinations = new HashSet<Set<String>>();
        for (var region : world.regions()) {
            var sites = layout.sites().stream().filter(s -> s.region().equals(region.id())).toList();
            assertEquals(6,sites.size());
            var tombs = sites.stream().filter(s -> s.form().id().equals("tomb")).toList();
            var a = tombs.getFirst();
            var b = tombs.getLast();
            assertNotEquals(a.form().layout(), b.form().layout());
            combinations.add(Set.of(a.form().layout(), b.form().layout()));
            assertEquals(DungeonLayout.objectives(a.form(),world.seed(),a.id()), a.objectives());
            assertTrue(a.objectives().stream().noneMatch(b.objectives()::contains));
            assertEquals(DungeonLayout.pairedObjectives(a.objectives(), b.form(),
                    DungeonLayout.objectives(b.form(),world.seed(),b.id())), b.objectives());
            for (int group : List.of(1,2)) {
                var kinds = sites.stream().filter(s -> s.group() == group)
                        .map(s -> s.form().id()).collect(Collectors.toSet());
                assertEquals(Set.of("pagoda","tomb","fort"),kinds);
            }
            assertEquals(6,sites.stream().map(DungeonLayout.Site::title).distinct().count());
            assertEquals(51,sites.stream().mapToInt(s -> s.sharedChests().size()).sum());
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
                int number = site.form().number(chest.pos());
                var table = site.sharedTable(pos);
                if (site.sharedChests().containsKey(number)) {
                    assertNotNull(table);
                    assertEquals("chests/dungeons/" + site.region() + "/" + site.sharedChests().get(number),table.getPath());
                    if (tables.add(table)) {
                        assertNotNull(getClass().getResource("/data/" + table.getNamespace() + "/loot_table/" + table.getPath() + ".json"));
                    }
                } else assertNull(table);
            }
            if (site.form().lampGuard() != null) {
                assertEquals(2,site.objectives().size());
                var rooms = site.form().objectives();
                assertTrue(rooms.subList(0,3).contains(site.objectives().getFirst()));
                assertTrue(rooms.subList(3,6).contains(site.objectives().getLast()));
            }
        }
        assertEquals(6,combinations.size());
        for (var form : layout.rules().tombs()) {
            assertEquals(4, layout.sites().stream().filter(site -> site.form() == form).count());
        }
        assertEquals(816,positions.size());
        assertEquals(40,tables.size());
    }

    @Test void sharedSlotsKeepAllThreePersonalTiersAndNeverConsumeAStudyOrSetPiece() throws Exception {
        var rules = preset("cultivation_small").dungeons;
        for (var form : rules.forms()) {
            assertEquals(17,form.sharedChests().stream().mapToInt(Map::size).sum());
            for (var shared : form.sharedChests()) {
                Set<String> tiers = new HashSet<>();
                for (int n = 1; n <= form.chests().size(); n++) {
                    if (!shared.containsKey(n)) {
                        tiers.add(form.chest(n).tier());
                        continue;
                    }
                    assertFalse(form.study().contains(n) || form.red().contains(n));
                    for (int other : shared.keySet()) if (other != n)
                        assertTrue(form.chest(n).pos().distManhattan(form.chest(other).pos()) > 1);
                }
                assertEquals(Set.of("common","rare","legendary"),tiers);
            }
        }
    }
}
