package com.example.yuanxian.worldplan.roads;

import org.junit.jupiter.api.Test;
import java.util.*;
import java.util.function.ToIntBiFunction;
import static org.junit.jupiter.api.Assertions.*;
import static com.example.yuanxian.worldplan.roads.RoadPlan.Cell;

class RoadGuardrailTest {
    private final RoadRules rules=RoadRules.load();
    private List<RoadAStar.Point> line(){var out=new ArrayList<RoadAStar.Point>();for(int z=0;z<=80;z++)out.add(new RoadAStar.Point(0,z));return out;}
    private List<Cell> carriage(int y){var out=new ArrayList<Cell>();for(int z=0;z<=80;z++)for(int x=-2;x<=2;x++)out.add(new Cell(x,z,y*2+1,false));return out;}
    private List<Cell> apply(List<Cell> body,int sea,ToIntBiFunction<Integer,Integer> ground){return RoadGuardrailPlanner.apply(RoadOfficialStyle.apply(body,rules,sea,ground,(x,z)->true),line(),rules.guard,rules.style.curbRise2(),sea,ground);}
    @Test void flatRoadRemainsOpenAndCentralFiveColumnsAreUnchanged() {
        var body=carriage(80);var result=apply(body,63,(x,z)->80);
        assertTrue(result.stream().noneMatch(c->c.rail()>=0));
        for(var c:body){var n=result.stream().filter(k->k.key()==c.key()).findFirst().orElseThrow();assertEquals(c.feet2(),n.feet2());assertEquals(-1,n.rail());assertTrue(n.band()<2);}
    }
    @Test void cliffRailStaysOnDangerousOuterCurbAndLeavesGateEndsOpen() {
        var result=apply(carriage(80),63,(x,z)->x>=5?75:80);
        var rail=result.stream().filter(c->c.rail()>=0).toList();assertFalse(rail.isEmpty());
        assertTrue(rail.stream().allMatch(c->c.band()==2&&c.x()==3&&c.z()>=rules.guard.endGap&&c.z()<=80-rules.guard.endGap));
        assertTrue(result.stream().filter(c->Math.abs(c.x())<=2).allMatch(c->c.rail()==-1));
    }
    @Test void ShallowWaterIsGuardedEvenWhenDropIsBelowCliffThreshold() {
        var result=apply(carriage(63),63,(x,z)->x>=5?62:63);
        assertTrue(result.stream().anyMatch(c->c.rail()>=0));
        assertTrue(result.stream().filter(c->c.rail()>=0).allMatch(c->c.x()==3));
    }
    @Test void shortHazardGetsConnectedApproachesButDoesNotEncloseWholeRoad() {
        var result=apply(carriage(80),63,(x,z)->x>=5&&z>=30&&z<=34?75:80);
        var rails=result.stream().filter(c->c.rail()>=0).toList();
        assertEquals(5+2*rules.guard.runPadding,rails.size());
        assertTrue(rails.stream().allMatch(c->c.x()==3&&c.z()>=30-rules.guard.runPadding&&c.z()<=34+rules.guard.runPadding));
    }
    @Test void fullBlockStepHasVerticalCouplerAndRoundTripUsesBothMasks() {
        var body=carriage(80).stream().map(c->new Cell(c.x(),c.z(),c.feet2()+(c.z()>=40?2:0),false)).toList();
        var result=apply(body,63,(x,z)->x>=5?75:80);
        assertTrue(result.stream().anyMatch(c->c.rail()>15));
        for(var c:result)if(c.rail()>=0)assertEquals(0,(c.rail()>>>4)&~c.rail());
    }
    @Test void curvedHazardRetainsCardinalConnectionsAtStaircaseCorners() {
        var path=new ArrayList<RoadAStar.Point>();var body=new HashMap<Long,Cell>();
        for(int z=0;z<=80;z++){
            int x=z/3;path.add(new RoadAStar.Point(x,z));
            for(int dx=-2;dx<=2;dx++)for(int dz=-2;dz<=2;dz++){var c=new Cell(x+dx,z+dz,161,false);body.put(c.key(),c);}
        }
        var styled=RoadOfficialStyle.apply(List.copyOf(body.values()),rules,63,(x,z)->75,(x,z)->true);
        var result=RoadGuardrailPlanner.apply(styled,path,rules.guard,rules.style.curbRise2(),63,(x,z)->75);
        var rails=result.stream().filter(c->c.rail()>=0).toList();assertTrue(rails.size()>40);
        assertTrue(rails.stream().allMatch(c->c.band()==2&&(c.rail()&15)!=0));
        var by=new HashMap<Long,Cell>();result.forEach(c->by.put(c.key(),c));
        for(var c:body.values()){assertEquals(-1,by.get(c.key()).rail());assertEquals(c.feet2(),by.get(c.key()).feet2());}
    }
    @Test void halfSlabGeometryRestsOnSupportAndNeverIntrudesIntoAdjacentColumn() {
        for(int mask=0;mask<256;mask++)for(boolean collision:new boolean[]{false,true}) {
            var full=rules.guard.boxes(mask,false,collision);var half=rules.guard.boxes(mask,true,collision);
            assertEquals(full.size(),half.size());
            for(int i=0;i<full.size();i++) {
                var a=full.get(i);var b=half.get(i);assertEquals(a[1]-8,b[1]);assertEquals(a[4]-8,b[4]);
                assertTrue(b[0]>=0&&b[2]>=0&&b[3]<=16&&b[5]<=16);
            }
            assertEquals(-8,half.stream().mapToDouble(b->b[1]).min().orElseThrow());
        }
    }
    @Test void malformedPlanCannotPutGuardrailsInCarriageOrCity() {
        assertThrows(IllegalArgumentException.class,()->new Cell(0,0,160,false,0,0));
        assertThrows(IllegalArgumentException.class,()->new Cell(0,0,160,true,2,0));
        assertThrows(IllegalArgumentException.class,()->new Cell(0,0,160,false,2,16));
    }

    @Test void cliffRailKeepsTheAngledSupportAndUsesTheActualTreadForFlushCorners() {
        var path = new ArrayList<RoadAStar.Point>();
        for (int i = -24; i <= 24; i++) path.add(new RoadAStar.Point(i, i));
        var g = RoadGeometry.build(path, 5, 3, 160, 160, (x,z) -> 80, (x,z) -> true, 8, 10000, List.of(), 1);
        ToIntBiFunction<Integer,Integer> cliff = (x,z) -> x-z >= 8 ? 74 : 80;
        var cells = RoadNetworkGeometry.index(RoadOfficialStyle.apply(g.cells(),rules,63,cliff,(x,z) -> true));
        RoadDiagonals.apply(cells, path, 5, new it.unimi.dsi.fastutil.longs.LongOpenHashSet(), rules, 63, cliff);
        var finished = RoadNetworkGeometry.index(RoadGuardrailPlanner.apply(
                List.copyOf(cells.values()), path, rules.guard, rules.style.curbRise2(), 63, cliff));
        var outer = finished.get(Cell.key(3, -3));
        assertEquals(RoadCut.EDGE_NE, outer.cut());
        assertTrue(outer.rail() > 0);
        assertEquals(-1, finished.get(Cell.key(2, -2)).rail());
        var flush = new Cell(3,40,160,false,2,-1,null,RoadCut.FLUSH);
        var threshold = RoadGuardrailPlanner.apply(List.of(flush),line(),rules.guard,1,63,(x,z) -> 78);
        assertEquals(0, threshold.getFirst().rail());
        assertEquals(RoadCut.FLUSH, threshold.getFirst().cut());
    }

    @Test void chamferedJunctionCornerNeverFormsTwoByTwoGuardrailClumps() {
        var lineA = RoadGeometry.densify(List.of(new RoadAStar.Point(0, -30), new RoadAStar.Point(0, 30)));
        var lineB = RoadGeometry.densify(List.of(new RoadAStar.Point(0, 0), new RoadAStar.Point(-25, -25)));
        Map<Long, Cell> body = new LinkedHashMap<>();
        for (var p : lineA) for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++)
            body.putIfAbsent(Cell.key(p.x() + dx, p.z() + dz), new Cell(p.x() + dx, p.z() + dz, 161, false));
        for (var p : lineB) for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++)
            body.putIfAbsent(Cell.key(p.x() + dx, p.z() + dz), new Cell(p.x() + dx, p.z() + dz, 161, false));
        for (var c : RoadJunctionPlanner.pad(new RoadJunctionPlanner.Hub(0, 0, 161, 5, 3), 2)) body.put(c.key(), c);
        ToIntBiFunction<Integer, Integer> cliff = (x, z) -> x <= -4 ? 74 : 80;
        var styled = RoadOfficialStyle.apply(List.copyOf(body.values()), rules, 63, cliff, (x, z) -> true);
        var guarded = RoadGuardrailPlanner.applyNetwork(styled, List.of(lineA, lineB), rules.guard, rules.style.curbRise2(), 63, cliff);
        Set<Long> railed = new HashSet<>();
        for (var c : guarded) if (c.rail() >= 0) railed.add(c.key());
        assertFalse(railed.isEmpty());
        for (var c : guarded) {
            if (c.rail() < 0) continue;
            boolean clump = railed.contains(Cell.key(c.x() + 1, c.z()))
                    && railed.contains(Cell.key(c.x(), c.z() + 1))
                    && railed.contains(Cell.key(c.x() + 1, c.z() + 1));
            assertFalse(clump, "护栏在转角形成 2×2 实心团块：" + c.x() + "," + c.z());
        }
    }

    @Test void aDetachedChamferInTheOuterSlopeDoesNotGrowAnIsolatedRail() {
        var corner = new Cell(4, 40, 160, false, 2, -1, null, RoadCut.FLUSH);
        var cells = List.of(corner, new Cell(3, 40, 160, false, 3), new Cell(5, 40, 156, false, 3),
                new Cell(4, 39, 160, false, 3), new Cell(4, 41, 156, false, 3));
        var result = RoadGuardrailPlanner.apply(cells, line(), rules.guard, rules.style.curbRise2(), 63, (x,z) -> 75);
        assertEquals(-1, result.getFirst().rail());
    }
}
