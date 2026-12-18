package com.example.yuanxian.worldplan.roads;

import com.example.yuanxian.worldplan.roads.RoadAStar.Point;
import com.example.yuanxian.worldplan.roads.RoadJunctionPlanner.Hub;
import com.example.yuanxian.worldplan.roads.RoadPlan.Cell;
import com.example.yuanxian.worldplan.roads.RoadPlan.Fixture;
import com.mojang.serialization.JsonOps;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class RoadHubFinishesTest {
    private final RoadRules rules = RoadRules.load();

    private RoadLayout.Route line(String from, String to, Point... stops) {
        var points = RoadGeometry.densify(List.of(stops));
        var path = new int[2 * points.size()];
        for (int i = 0; i < points.size(); i++) {
            path[i * 2] = points.get(i).x();
            path[i * 2 + 1] = points.get(i).z();
        }
        boolean trunk = rules.ports.containsKey(from);
        return new RoadLayout.Route(from, to, trunk ? rules.width : rules.sectSpurs.width(), trunk ? "" : from, path);
    }

    private RoadLayout layout(List<RoadLayout.Route> routes) {
        var roads = new ArrayList<RoadPlan>();
        for (var route : routes) {
            var geometry = RoadGeometry.build(route.points(), route.width, rules.smoothRadius, 160, 160,
                    (x,z) -> 80, (x,z) -> true, rules.maxEarthwork, rules.maxColumns);
            roads.add(new RoadPlan(route.from, route.to, "a".repeat(64), rules.fingerprint, route.width,
                    Map.of(), List.of(), route.points(), geometry.cells()));
        }
        var result = RoadJunctionPlanner.prepare(roads, List.of(), rules, (x,z) -> 80, (r,x,z) -> true);
        var body = new LinkedHashMap<Long, Cell>();
        for (var route : result.routes()) for (var c : route.cells()) if (c.band() < 2) body.put(c.key(), c);
        var road = RoadNetworkGeometry.index(RoadOfficialStyle.apply(List.copyOf(body.values()), rules, 63,
                (x,z) -> 80, (x,z) -> true));
        var fixed = new LongOpenHashSet();
        RoadHubFinishes.inlay(road, result.hubs(), fixed, rules);
        RoadHubFinishes.furnish(road, result.hubs(), fixed, rules, (x,z) -> 80);
        for (var route : roads) for (var c : route.cells()) {
            var after = road.get(c.key());
            assertFalse(after.obstructed());
            assertTrue(after.band() < 2);
        }
        var grouped = new TreeMap<Long, List<Integer>>();
        for (var c : road.values()) grouped.computeIfAbsent(c.chunk(), k -> new ArrayList<>()).add(RoadLayout.pack(c));
        var slices = grouped.entrySet().stream().map(e -> new RoadLayout.Slice(e.getKey(),
                e.getValue().stream().mapToInt(Integer::intValue).toArray())).toList();
        var layout = new RoadLayout("a".repeat(64), rules.fingerprint, slices, routes, result.hubs());
        var json = RoadLayout.CODEC.encodeStart(JsonOps.INSTANCE, layout).getOrThrow();
        var read = RoadLayout.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        assertEquals(layout.hash(), read.hash());
        for (var c : road.values()) {
            assertEquals(c, read.at(c.x(), c.z()));
            if (c.fixture() == Fixture.SIGNPOST) {
                assertNotNull(read.guide(c.x(), c.z()));
                assertEquals(layout.guide(c.x(), c.z()), read.guide(c.x(), c.z()));
            }
        }
        return read;
    }

    @Test void crossingKeepsTheStreetsOpenAndFramesTheCentralSquare() {
        var l = layout(List.of(
                line("nanjiang", "ximo", new Point(-24,0), new Point(24,0)),
                line("beiyuan", "donghuang", new Point(0,-24), new Point(0,24))));
        assertEquals(1, l.hubs().size());
        var fixtures = l.slices().stream().flatMap(s -> s.cells().stream()).map(Cell::fixture).toList();
        assertEquals(2, Collections.frequency(fixtures, Fixture.SIGNPOST));
        assertEquals(4, Collections.frequency(fixtures, Fixture.TALL_LAMP));
        assertEquals(2, Collections.frequency(fixtures, Fixture.BENCH_X) + Collections.frequency(fixtures, Fixture.BENCH_Z));
        for (int i = -4; i <= 4; i++) {
            assertEquals(1, l.at(i, -4).band());
            assertEquals(1, l.at(4, i).band());
        }
        assertEquals(1, l.at(0, 0).band());
        var post = l.slices().stream().flatMap(s -> s.cells().stream())
                .filter(c -> c.fixture() == Fixture.SIGNPOST).findFirst().orElseThrow();
        var guide = l.guide(post.x(), post.z());
        assertEquals(0x55, guide.mask());
        assertEquals(5, guide.arms(1));
        assertEquals(5, guide.arms(2));
    }

    @Test void diagonalHalfCellCrossingConnectsAllFourWaypoints() {
        var l = layout(List.of(line("nanjiang", "ximo", new Point(-21,-21), new Point(22,22)),
                line("beiyuan", "donghuang", new Point(-21,22), new Point(22,-21))));
        assertEquals(4, l.hubs().getFirst().branches());
        var sign = l.slices().stream().flatMap(s -> s.cells().stream())
                .filter(c -> c.fixture() == Fixture.SIGNPOST).findFirst().orElseThrow();
        var guide = l.guide(sign.x(), sign.z());
        assertEquals(0xaa, guide.mask());
        assertEquals(10, guide.arms(1));
        assertEquals(10, guide.arms(2));
        assertEquals(4, guide.lines().size());
    }

    @Test void aSpurThroughAnotherSpurMeasuresTheRoadAndDoesNotInventACityAtTheJoin() {
        var routes = List.of(
                line("nanjiang", "ximo", new Point(-30,0), new Point(30,0)),
                line("sect_a", "ximo", new Point(0,-40), new Point(0,0)),
                line("sect_b", "ximo", new Point(14,-30), new Point(14,-20), new Point(0,-20)));
        var graph = new RoadDirections(routes, rules);
        var guide = graph.guide(Hub.single(0, -20, 160, 5, 3, 2));
        assertEquals(3, guide.lines().size());
        var targets = new HashMap<Integer, List<RoadDirections.Target>>();
        guide.lines().forEach(l -> targets.put(l.exit().bearing(), l.targets()));
        assertEquals(List.of(new RoadDirections.Target("sect_a", true, 22)), targets.get(0));
        assertEquals(List.of(new RoadDirections.Target("sect_b", true, 26)), targets.get(2));
        assertFalse(targets.get(4).getFirst().sect());
        assertTrue(targets.get(4).getFirst().distance() > 50);
    }

    @Test void furnishingsRespectExistingRailsAndFoundingCorridors() {
        var hub = Hub.single(0, 0, 160, 5, 3, 2);
        var road = RoadNetworkGeometry.index(RoadOfficialStyle.apply(hub.pad(), rules, 63, (x,z) -> 80, (x,z) -> true));
        var fixed = new LongOpenHashSet();
        for (var c : road.values()) if (c.band() == 2) {
            if (c.x() >= 0) fixed.add(c.key());
            else road.put(c.key(), c.withRail(0));
        }
        RoadHubFinishes.furnish(road, List.of(hub), fixed, rules, (x,z) -> 80);
        assertTrue(road.values().stream().allMatch(c -> c.fixture() == Fixture.NONE));
        assertThrows(IllegalArgumentException.class, () -> new Cell(0, 0, 160, false, 0, -1, null, RoadCut.PLAIN, Fixture.SIGNPOST));
        assertThrows(IllegalArgumentException.class, () -> new Cell(0, 0, 160, false, 2, 0, null, RoadCut.PLAIN, Fixture.BOLLARD));
        assertThrows(IllegalArgumentException.class, () -> new Cell(0, 0, 161, false, 2, -1, null, RoadCut.PLAIN, Fixture.LOW_LAMP));
    }

    @Test void aProtectedPaverLeavesThePanelOutInsteadOfBreakingItsFrame() {
        var hub = Hub.single(0, 0, 160, 5, 3, 2);
        var road = RoadNetworkGeometry.index(hub.pad());
        var fixed = new LongOpenHashSet();
        fixed.add(Cell.key(0, -3));
        RoadHubFinishes.inlay(road, List.of(hub), fixed, rules);
        assertTrue(road.values().stream().allMatch(c -> c.band() == 0));

        fixed.clear();
        RoadHubFinishes.inlay(road, List.of(hub), fixed, rules);
        for (var c : road.values())
            assertEquals(Math.max(Math.abs(c.x()), Math.abs(c.z())) == 3 ? 1 : 0, c.band());
    }

    @Test void aWaterCrossingUsesAStraightPostWithoutOpeningTheGuardrail() {
        var hub = Hub.single(0, 0, 129, 5, 3, 2);
        var road = RoadNetworkGeometry.index(RoadOfficialStyle.apply(hub.pad(), rules, 63,
                (x, z) -> 60, (x, z) -> true));
        for (var c : road.values()) if (c.band() == 2)
            road.put(c.key(), c.withRail(Math.abs(c.x()) == 6 ? 5 : 10));
        var before = Map.copyOf(road);
        RoadHubFinishes.furnish(road, List.of(hub), new LongOpenHashSet(), rules, (x, z) -> 64);
        var signs = road.values().stream().filter(c -> c.fixture() == Fixture.SIGNPOST).toList();
        assertEquals(1, signs.size());
        var post = signs.getFirst();
        assertTrue(Cell.straightRail(post.rail()));
        for (var c : road.values()) assertEquals(before.get(c.key()).rail(), c.rail());
        var read = new RoadLayout.Slice(post.chunk(), new int[]{RoadLayout.pack(post)});
        assertEquals(post, read.at(post.x(), post.z()));
    }

    @Test void twoLegsToTheSameGateKeepTheirOwnDirectionsAndDistances() {
        var routes = List.of(
                line("donghuang", "ximo", new Point(0, 28), new Point(0, 0), new Point(0, -20), new Point(0, -40)),
                line("sect_a", "ximo", new Point(-10, -20), new Point(0, -20), new Point(12, -20),
                        new Point(12, 0), new Point(0, 0)));
        var guide = new RoadDirections(routes, rules).guide(Hub.single(0, 0, 160, 5, 3, 2));
        assertEquals(3, guide.lines().size());
        var direct = guide.lines().get(0);
        var detour = guide.lines().get(1);
        assertEquals(0, direct.exit().bearing());
        assertEquals(2, detour.exit().bearing());
        assertEquals("sect_a", direct.targets().getLast().id());
        assertEquals("sect_a", detour.targets().getLast().id());
        assertEquals(24, detour.targets().getLast().distance() - direct.targets().getLast().distance());
    }

    @Test void parallelBranchesUseThePlayersLeftAndRightLookingOutward() {
        var west = new RoadDirections.Exit(-3, -9, 0);
        var east = new RoadDirections.Exit(0, -9, 0);
        var guide = new RoadDirections.Guide(1, List.of(new RoadDirections.Line(west, List.of()),
                new RoadDirections.Line(east, List.of())));
        assertEquals("向北走左路", guide.direction(west));
        assertEquals("向北走右路", guide.direction(east));
    }
}
