package com.example.yuanxian.worldplan.roads;

import org.junit.jupiter.api.Test;
import java.util.*;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.function.ToIntBiFunction;
import net.minecraft.core.Direction;
import static org.junit.jupiter.api.Assertions.*;

class RoadGeometryTest {
    private static Map<Long, RoadPlan.Cell> diagonal(int dz, boolean reverse, ToIntBiFunction<Integer,Integer> terrain,
                                                     LongOpenHashSet fixed) {
        var rules = RoadRules.load();
        int start = reverse ? 48 : -48, end = -start;
        var path = List.of(new RoadAStar.Point(start, start * dz), new RoadAStar.Point(end, end * dz));
        var g = RoadGeometry.build(path, rules.width, 3, terrain.applyAsInt(start, start * dz) * 2,
                terrain.applyAsInt(end, end * dz) * 2, terrain, (x,z) -> true, 8, 10000, List.of(), 1);
        var cells = RoadNetworkGeometry.index(RoadOfficialStyle.apply(g.cells(), rules, 63, terrain, (x,z) -> true));
        RoadDiagonals.apply(cells, g.centerline(), rules.width, fixed, rules, 63, terrain);
        return cells;
    }

    @Test void exactDiagonalBandsAndWidthsInBothDirections() {
        for (int dz : new int[]{1, -1}) {
            var road = diagonal(dz, false, (x,z) -> 80, new LongOpenHashSet());
            for (int x = -16; x <= 16; x++) for (int u = -14; u <= 14; u++) {
                var c = road.get(RoadPlan.Cell.key(x, (x - u) * dz));
                if (Math.abs(u) > 10) {
                    assertNull(c);
                    continue;
                }
                assertNotNull(c);
                assertEquals(Set.of(3, 4, 6).contains(Math.abs(u)), c.cut().split());
                for (var side : Direction.Plane.HORIZONTAL) {
                    int m2 = Math.abs(2 * u + side.getStepX() - dz * side.getStepZ());
                    int band = m2 < 6 ? 0 : m2 < 8 ? 1 : m2 < 12 ? 2 : 3;
                    assertEquals(band, c.cut().band(c.band(), side), c::toString);
                    if (band < 3) assertEquals(band == 2 ? 162 : 161, c.edge2(side));
                }
            }
        }
    }

    @Test void projectedSlopeHasLevelSectionsAndContinuousTriangleEdgesEvenWhenReversed() {
        for (int dz : new int[]{1, -1}) for (int slope : new int[]{1, -1}) {
            ToIntBiFunction<Integer,Integer> grade = (x,z) -> 80 + slope * Math.floorDiv(x + dz*z, 16);
            var road = diagonal(dz, false, grade, new LongOpenHashSet());
            var reversed = diagonal(dz, true, grade, new LongOpenHashSet());
            var across = new HashMap<Integer,Integer>();
            int crossings = 0;
            for (int x = -18; x <= 18; x++) for (int u = -5; u <= 5; u++) {
                int z = (x - u) * dz;
                long key = RoadPlan.Cell.key(x,z);
                var c = road.get(key);
                assertEquals(c, reversed.get(key));
                if (c.top2() - c.bottom2() == 2) crossings++;
                for (var side : Direction.Plane.HORIZONTAL) {
                    int ds = side.getStepX() + dz * side.getStepZ();
                    int s = 2 * (x + dz*z) + ds;
                    int band = c.cut().band(c.band(), side);
                    int tread = c.edge2(side) - (band == 2 ? 1 : 0);
                    assertEquals(tread, across.computeIfAbsent(s, ignored -> tread), c::toString);
                    var n = road.get(RoadPlan.Cell.key(x + side.getStepX(), z + side.getStepZ()));
                    assertEquals(c.edge2(side), n.edge2(side.getOpposite()), c::toString);
                    if (c.band() < 2 && n.band() < 2) assertTrue(RoadStairPlanner.walkable(c, n, side));
                }
            }
            assertTrue(crossings > 0, "换阶线必须穿过石缘");
        }
    }

    @Test void junctionAndCityApproachStayWholeAcrossTheProtectedRow() {
        var fixed = new LongOpenHashSet();
        fixed.add(RoadPlan.Cell.key(0, 0));
        var road = diagonal(1, false, (x,z) -> 80, fixed);
        for (int u = -3; u <= 3; u++) {
            assertFalse(road.get(RoadPlan.Cell.key(u, -u)).cut().split());
        }
        assertTrue(road.get(RoadPlan.Cell.key(14, 10)).cut().split());
    }

    @Test void rightAngleDoesNotCutTheSameOuterCurbFromBothRuns() {
        var rules = RoadRules.load();
        var line = List.of(new RoadAStar.Point(-16,-16),new RoadAStar.Point(0,0),new RoadAStar.Point(16,-16));
        var g = RoadGeometry.build(line,rules.width,3,160,160,(x,z)->80,(x,z)->true,8,10000);
        var road = RoadNetworkGeometry.index(RoadOfficialStyle.apply(g.cells(),rules,63,(x,z)->80,(x,z)->true));
        var key = RoadPlan.Cell.key(0,-6);
        var corner = road.get(key);
        assertEquals(2,corner.band());
        RoadDiagonals.apply(road,g.centerline(),rules.width,new LongOpenHashSet(),rules,63,(x,z)->80);
        assertEquals(corner,road.get(key));
        assertTrue(road.get(RoadPlan.Cell.key(-6,-10)).cut().split());
        assertTrue(road.get(RoadPlan.Cell.key(6,-10)).cut().split());
    }

    @Test void steepFittedRowsCanRiseAtEveryHalfStation() {
        var rules = RoadRules.load();
        var line = List.of(new RoadAStar.Point(-16,-16),new RoadAStar.Point(16,16));
        var g = RoadGeometry.build(line,rules.width,3,160,160,(x,z)->80,(x,z)->true,8,10000);
        var fitted = g.cells().stream().map(c -> new RoadPlan.Cell(c.x(), c.z(),
                160 + Math.clamp(c.x()+c.z(), -4, 4), false)).toList();
        var road = RoadNetworkGeometry.index(RoadOfficialStyle.apply(fitted,rules,63,(x,z)->80,(x,z)->true));
        RoadDiagonals.apply(road,g.centerline(),rules.width,new LongOpenHashSet(),rules,63,(x,z)->80);
        for (int s=-3; s<=3; s++) for (int u=-4+(s&1); u<=4; u+=2) {
            var c = road.get(RoadPlan.Cell.key((s+u)/2,(s-u)/2));
            assertTrue(c.cut().split());
            for (var side : Direction.Plane.HORIZONTAL) {
                int step = side.getStepX()+side.getStepZ() < 0 ? -1 : 0;
                int curb = c.cut().band(c.band(),side)==2 ? 1 : 0;
                assertEquals(160+s+step+curb,c.edge2(side),c::toString);
            }
        }
    }

    @Test void anOverBudgetCurbKeepsTheWholeCrossSectionIntact() {
        var rules = RoadRules.load();
        var line = List.of(new RoadAStar.Point(-16,-16),new RoadAStar.Point(16,16));
        var g = RoadGeometry.build(line,rules.width,3,160,160,(x,z)->80,(x,z)->true,8,10000);
        ToIntBiFunction<Integer,Integer> ground = (x,z) -> x==3 && z==-2 ? 80-rules.maxEarthwork : 80;
        var road = RoadNetworkGeometry.index(RoadOfficialStyle.apply(g.cells(),rules,63,ground,(x,z)->true));
        var original = Map.copyOf(road);
        RoadDiagonals.apply(road,g.centerline(),rules.width,new LongOpenHashSet(),rules,63,ground);
        for (int u=-5; u<=5; u+=2) {
            long key = RoadPlan.Cell.key((1+u)/2,(1-u)/2);
            assertNotNull(original.get(key));
            assertEquals(original.get(key),road.get(key));
        }
        assertTrue(road.get(RoadPlan.Cell.key(-4,-7)).cut().split());
    }

    @Test void aClippedBankDoesNotBreakThePavedEdge() {
        var rules = RoadRules.load();
        var line = List.of(new RoadAStar.Point(-16,-16), new RoadAStar.Point(16,16));
        var g = RoadGeometry.build(line, rules.width, 3, 160, 160, (x,z)->80, (x,z)->true, 8, 10000);
        ToIntBiFunction<Integer,Integer> ground = (x,z) -> x==3 && z==-3 ? 80-rules.maxEarthwork : 80;
        var road = RoadNetworkGeometry.index(RoadOfficialStyle.apply(g.cells(), rules, 63, ground, (x,z)->true));
        var bank = road.get(RoadPlan.Cell.key(3,-3));
        assertNotNull(bank);
        RoadDiagonals.apply(road,g.centerline(),rules.width,new LongOpenHashSet(),rules,63,ground);
        assertEquals(bank, road.get(bank.key()));
        for (int x : new int[]{-2, 2}) {
            var c = road.get(RoadPlan.Cell.key(x, -x));
            assertTrue(c.cut().split());
            assertEquals(160, c.bottom2());
            assertEquals(161, c.top2());
        }
    }

    @Test void deepCutAndHighFillLeaveRoomForBothHalvesOfTheSlope() {
        var rules = RoadRules.load();
        var line = List.of(new RoadAStar.Point(-16,-16), new RoadAStar.Point(16,16));
        var g = RoadGeometry.build(line, rules.width, 3, 160, 160, (x,z)->80, (x,z)->true, 8, 10000);
        var cells = g.cells().stream().map(c -> new RoadPlan.Cell(c.x(), c.z(),
                160 + Math.clamp(c.x()+c.z(), -6, 6), false)).toList();
        for (boolean cutting : new boolean[]{true, false}) {
            ToIntBiFunction<Integer,Integer> ground = (x,z) -> {
                if (Math.abs(x + z) > 6) return 80;
                int floor = Math.floorDiv(160 + x + z, 2);
                if (cutting) return floor + rules.maxEarthwork;
                return Math.abs(x - z) == 6 ? floor - rules.maxEarthwork : floor;
            };
            var body = RoadNetworkGeometry.index(cells);
            RoadDiagonals.fitSlopes(body, g.centerline(), Map.of(), rules, ground);
            var road = RoadNetworkGeometry.index(RoadOfficialStyle.apply(
                    List.copyOf(body.values()), rules, 63, ground, (x,z)->true));
            RoadDiagonals.apply(road, g.centerline(), rules.width, new LongOpenHashSet(), rules, 63, ground);
            for (int s = -5; s <= 5; s++) {
                int edge = 4 - (s & 1);
                for (int u = -edge; u <= edge; u += 2) {
                    var c = road.get(RoadPlan.Cell.key((s+u)/2, (s-u)/2));
                    if (Math.abs(u) == edge) assertTrue(c.cut().split(), c::toString);
                    int earth = 2 * ground.applyAsInt(c.x(), c.z());
                    assertTrue(c.bottom2() >= earth - 2 * rules.maxEarthwork, c::toString);
                    assertTrue(c.top2() <= earth + 2 * rules.maxEarthwork, c::toString);
                    for (var side : Direction.Plane.HORIZONTAL) {
                        var next = road.get(RoadPlan.Cell.key(c.x()+side.getStepX(), c.z()+side.getStepZ()));
                        assertEquals(c.edge2(side), next.edge2(side.getOpposite()), c::toString);
                    }
                }
            }
            var locked = RoadNetworkGeometry.index(cells);
            long key = RoadPlan.Cell.key(0, 0);
            var old = locked.get(key);
            RoadDiagonals.fitSlopes(locked, g.centerline(), Map.of(key, old), rules, ground);
            assertEquals(old, locked.get(key));
        }
    }

    @Test void narrowSpurUsesPermittedShouldersWithoutNarrowingTheWalkableSurface() {
        var rules = RoadRules.load();
        int width = rules.sectSpurs.width();
        var g = RoadGeometry.build(List.of(new RoadAStar.Point(-24,-24),new RoadAStar.Point(24,24)),
                width, 3, 160, 160, (x,z) -> 80, (x,z) -> true, 8, 10000);
        var cells = RoadNetworkGeometry.index(RoadOfficialStyle.apply(g.cells(),rules,63,(x,z) -> 80,(x,z) -> true));
        var permitted = Set.copyOf(cells.keySet());
        RoadDiagonals.apply(cells, g.centerline(), width, new LongOpenHashSet(), rules, 63, (x,z) -> 80);
        assertTrue(permitted.containsAll(cells.keySet()));
        var edge = cells.get(RoadPlan.Cell.key(2, -1));
        assertEquals(1, edge.cut().band(edge.band(), Direction.WEST));
        assertEquals(2, edge.cut().band(edge.band(), Direction.EAST));
        assertEquals(160, edge.edge2(Direction.WEST));
        assertEquals(161, edge.edge2(Direction.EAST));
        assertTrue(2 * Math.abs(edge.x()-edge.z()) / Math.sqrt(2) >= width);
    }

    @Test void fullWidthIsPresentThroughDiagonalAndTurn() {
        var geometry=RoadGeometry.build(List.of(new RoadAStar.Point(-30,-30),new RoadAStar.Point(0,0),new RoadAStar.Point(0,30)),5,6,160,160,(x,z)->80,(x,z)->true,8,10000);
        Set<Long> cells=new HashSet<>();geometry.cells().forEach(c->cells.add(c.key()));
        for(var p:geometry.centerline())for(int dx=-2;dx<=2;dx++)for(int dz=-2;dz<=2;dz++)
            assertTrue(cells.contains(RoadPlan.Cell.key(p.x()+dx,p.z()+dz)),"lost width column");
    }
    @Test void rampsAreContinuousAcrossAllCardinalEdges() {
        var geometry=RoadGeometry.build(List.of(new RoadAStar.Point(0,0),new RoadAStar.Point(60,0)),5,6,140,180,(x,z)->70+Math.max(0,Math.min(60,x))/3,(x,z)->true,8,10000);
        Map<Long,RoadPlan.Cell> cells=new HashMap<>();geometry.cells().forEach(c->cells.put(c.key(),c));
        for(var c:geometry.cells())for(int[] off:new int[][]{{1,0},{0,1}}){var n=cells.get(RoadPlan.Cell.key(c.x()+off[0],c.z()+off[1]));if(n!=null)assertTrue(Math.abs(c.feet2()-n.feet2())<=1);}
    }
    @Test void protectedFullWidthColumnFailsEvenWhenCenterlineIsClear() {
        assertThrows(IllegalStateException.class,()->RoadGeometry.build(List.of(new RoadAStar.Point(0,0),new RoadAStar.Point(20,0)),5,0,160,160,(x,z)->80,(x,z)->!(x==10&&z==2),8,10000));
    }
    @Test void excessiveEarthworkFailsRatherThanFlatteningTerrain() {
        assertThrows(IllegalStateException.class,()->RoadGeometry.build(List.of(new RoadAStar.Point(0,0),new RoadAStar.Point(80,0)),5,6,160,160,(x,z)->x==40?100:80,(x,z)->true,2,10000));
    }
    @Test void columnBudgetCannotTruncateTheRoad() {
        assertThrows(IllegalStateException.class,()->RoadGeometry.build(List.of(new RoadAStar.Point(0,0),new RoadAStar.Point(80,0)),5,0,160,160,(x,z)->80,(x,z)->true,8,10));
    }
    @Test void steppedGateJoinsEveryLaneWithoutChangingExistingStairs() {
        var anchors=List.of(new RoadPlan.Cell(-2,-1,164,true),new RoadPlan.Cell(-1,-1,162,true),
            new RoadPlan.Cell(0,-1,160,true),new RoadPlan.Cell(1,-1,162,true),new RoadPlan.Cell(2,-1,164,true));
        var g=RoadGeometry.build(List.of(new RoadAStar.Point(0,2),new RoadAStar.Point(0,42)),5,6,160,160,
            (x,z)->80,(x,z)->z>=0,8,10000,anchors);
        Map<Long,RoadPlan.Cell> cells=new HashMap<>();g.cells().forEach(c->cells.put(c.key(),c));
        for(var a:anchors)assertTrue(Math.abs(cells.get(RoadPlan.Cell.key(a.x(),0)).feet2()-a.feet2())<=1);
        for(var c:g.cells())for(int[] off:new int[][]{{1,0},{0,1}}){var n=cells.get(RoadPlan.Cell.key(c.x()+off[0],c.z()+off[1]));if(n!=null)assertTrue(Math.abs(c.feet2()-n.feet2())<=1);}
        assertEquals(164,anchors.getFirst().feet2());
    }
    @Test void switchbackUsesConnectedRoadDistanceRatherThanShortcutAcrossEmptySpace(){
        var g=RoadGeometry.build(List.of(new RoadAStar.Point(0,0),new RoadAStar.Point(0,40),new RoadAStar.Point(12,40),new RoadAStar.Point(12,0)),3,0,160,200,(x,z)->x<6?80:100,(x,z)->true,24,10000);
        var by=RoadNetworkGeometry.index(g.cells());assertEquals(160,by.get(RoadPlan.Cell.key(0,0)).feet2());assertEquals(200,by.get(RoadPlan.Cell.key(12,0)).feet2());
    }
    @Test void incompatibleGateHeightIntervalsFail() {
        var anchors=List.of(new RoadPlan.Cell(0,-1,160,true),new RoadPlan.Cell(1,-1,170,true));
        assertThrows(IllegalStateException.class,()->RoadGeometry.build(List.of(new RoadAStar.Point(0,2),new RoadAStar.Point(0,42)),5,6,160,160,
            (x,z)->80,(x,z)->z>=0,8,10000,anchors));
    }
    @Test void ascendingDiagonalEndCapLeavesNoIsolatedSingleBlockBump() {
        // 复现 5×5 方形印章在 45° 上坡起止端可能残留的孤立单格凸起（s=4, u=0）
        var line = List.of(new RoadAStar.Point(-10, 0), new RoadAStar.Point(0, 0), new RoadAStar.Point(20, -20));
        java.util.function.ToIntBiFunction<Integer, Integer> hill = (x, z) -> x - z >= 8 ? 80 + Math.min(6, (x - z - 6) / 3) : 80;
        var g = RoadGeometry.build(line, 5, 2, 160, hill.applyAsInt(20, -20) * 2, hill, (x, z) -> true, 8, 10000, List.of(), 1);
        var by = RoadNetworkGeometry.index(g.cells());
        for (var c : g.cells()) {
            int count = 0, minN = Integer.MAX_VALUE, maxN = Integer.MIN_VALUE;
            for (var d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                var n = by.get(RoadPlan.Cell.key(c.x() + d[0], c.z() + d[1]));
                if (n != null) { count++; minN = Math.min(minN, n.feet2()); maxN = Math.max(maxN, n.feet2()); }
            }
            if (count == 4) {
                assertFalse(c.feet2() > maxN, "45° 坡端残留孤立凸起半砖：" + c);
                assertFalse(c.feet2() < minN, "45° 坡端残留孤立凹坑半砖：" + c);
            }
        }
    }
}
