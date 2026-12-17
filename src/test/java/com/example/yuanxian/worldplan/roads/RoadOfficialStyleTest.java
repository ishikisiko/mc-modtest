package com.example.yuanxian.worldplan.roads;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import org.junit.jupiter.api.Test;
import java.util.*;
import java.util.function.ToIntBiFunction;
import static org.junit.jupiter.api.Assertions.*;
import static com.example.yuanxian.worldplan.roads.RoadPlan.Cell;

class RoadOfficialStyleTest {
    @Test void onlyASingleFacingEdgeGetsRaisedAtSquareJoins() {
        var body = List.of(new Cell(0,0,161,false), new Cell(1,0,161,false), new Cell(0,1,161,false));
        var by = RoadNetworkGeometry.index(RoadOfficialStyle.apply(body,RoadRules.load(),63,(x,z)->80,(x,z)->true));
        assertEquals(161, by.get(Cell.key(1,1)).feet2());
        assertEquals(RoadCut.FLUSH, by.get(Cell.key(1,1)).cut());
        assertEquals(161, by.get(Cell.key(-1,-1)).feet2());
        assertEquals(162, by.get(Cell.key(2,0)).feet2());
    }
    private List<Cell> carriage(){List<Cell> cells=new ArrayList<>();for(int z=0;z<36;z++)for(int x=-2;x<=2;x++)cells.add(new Cell(x,z,161,false));return cells;}
    @Test void fullFiveWideCarriageIsNeverReplacedByRaisedCurbs() {
        var original=carriage();var styled=RoadOfficialStyle.apply(original,RoadRules.load(),63,(x,z)->80,(x,z)->true);
        var by=new HashMap<Long,Cell>();styled.forEach(c->assertNull(by.put(c.key(),c)));
        for(Cell c:original){var after=by.get(c.key());assertNotNull(after);assertEquals(c.feet2(),after.feet2());assertTrue(after.band()<2);}
        assertEquals(0,by.get(Cell.key(0,18)).band());assertEquals(1,by.get(Cell.key(2,18)).band());
        assertEquals(2,by.get(Cell.key(3,18)).band());assertEquals(162,by.get(Cell.key(3,18)).feet2());
        assertEquals(3,by.get(Cell.key(7,18)).band());assertEquals(160,by.get(Cell.key(7,18)).feet2());
        assertTrue(styled.stream().filter(c->c.band()==3).allMatch(c->c.feet2()%2==0));
    }
    @Test void protectedSideColumnsTrimOnlyAdornments() {
        var styled=RoadOfficialStyle.apply(carriage(),RoadRules.load(),63,(x,z)->80,(x,z)->x<3&&z>=0);
        assertEquals(180,styled.stream().filter(c->c.band()<2).count());
        assertTrue(styled.stream().noneMatch(c->c.x()>=3||c.z()<0));
    }
    @Test void isolatedOverBudgetShouldersBecomeBoundedLandInsteadOfPillarsOrHoles() {
        var rules = RoadRules.load();
        var slopes = RoadOfficialStyle.apply(carriage(), rules, 63,
                (x,z) -> x < 3 ? 80 : z == 12 ? 70 : z == 13 ? 94 : 80,
                (x,z) -> x != 5 || z != 13);
        var by = RoadNetworkGeometry.index(slopes);
        for (int x : List.of(3,4)) {
            var cut = by.get(Cell.key(x,13));
            assertEquals(3, cut.band());
            assertEquals(2 * (94 - rules.maxEarthwork), cut.feet2());
            assertEquals(RoadCut.PLAIN, cut.cut());
        }
        var fill = by.get(Cell.key(3,12));
        assertEquals(3, fill.band());
        assertEquals(2 * (70 + rules.maxEarthwork), fill.feet2());
        assertFalse(by.containsKey(Cell.key(5,13)));
        assertEquals(161, by.get(Cell.key(2,13)).feet2());
    }
    @Test void overBudgetBankOnlyReplacesTheOuterHalfOfADiagonalShoulder() {
        var rules = RoadRules.load();
        var line = List.of(new RoadAStar.Point(-16,-16), new RoadAStar.Point(16,16));
        var route = RoadGeometry.build(line, rules.width, 3, 160, 160, (x,z) -> 80, (x,z) -> true, 8, 10000);
        ToIntBiFunction<Integer,Integer> ground = (x,z) ->
                x == 3 && (z == -2 || z == -3) ? 80 - rules.maxEarthwork - 1 : 80;
        var road = RoadNetworkGeometry.index(RoadOfficialStyle.apply(route.cells(), rules, 63, ground, (x,z) -> true));
        var before = Map.copyOf(road);
        RoadDiagonals.apply(road, route.centerline(), rules.width, new LongOpenHashSet(), rules, 63, ground);
        // u=6 的崖边可保留缓坡；紧邻一排的 u=5 是整条石缘，无法抬高时整排退回普通铺装。
        for (int z : List.of(-3, -2)) {
            var bank = road.get(Cell.key(3,z));
            assertEquals(3, bank.band());
            assertEquals(158, bank.feet2());
        }
        assertTrue(road.get(Cell.key(2,-2)).cut().split());
        for (int u = -5; u <= 5; u += 2) {
            long key = Cell.key((1 + u) / 2, (1 - u) / 2);
            assertEquals(before.get(key), road.get(key));
        }
    }
    @Test void curbAndGradingRangeRemainBounded() {
        var rules=RoadRules.load();var styled=RoadOfficialStyle.apply(carriage(),rules,63,(x,z)->80,(x,z)->true);
        int r=rules.style.curbWidth()+rules.style.gradeWidth();
        assertTrue(styled.stream().allMatch(c->c.x()>=-2-r&&c.x()<=2+r&&c.z()>=-r&&c.z()<36+r));
    }
    @Test void raisedPavingStillJoinsBothUnchangedEnds() {
        var g=RoadGeometry.build(List.of(new RoadAStar.Point(0,0),new RoadAStar.Point(0,36)),5,3,160,160,(x,z)->80,(x,z)->true,8,10000,List.of(),1);
        var cells=new HashMap<Long,Cell>();g.cells().forEach(c->cells.put(c.key(),c));
        assertEquals(160,cells.get(Cell.key(0,0)).feet2());assertEquals(160,cells.get(Cell.key(0,36)).feet2());
        assertEquals(161,cells.get(Cell.key(0,18)).feet2());
    }
    @Test void shallowWaterRetainsCurbSupportWithoutGradingTheWaterBody() {
        var rules=RoadRules.load();var styled=RoadOfficialStyle.apply(carriage(),rules,80,(x,z)->x>=3?79:80,(x,z)->true);
        assertTrue(styled.stream().anyMatch(c->c.x()==3&&c.z()==18&&c.band()==2));
        assertTrue(styled.stream().noneMatch(c->c.x()>3&&c.band()==3));
        var deep=RoadOfficialStyle.apply(carriage(),rules,80,(x,z)->x>=3?80-rules.maxWaterDepth-1:80,(x,z)->true);
        assertTrue(deep.stream().anyMatch(c->c.x()==3&&c.z()==18&&c.band()==2&&c.feet2()>=162));
        var beyond=RoadOfficialStyle.apply(carriage(),rules,80,(x,z)->x>=3?80-rules.bridgeMaxDepth-1:80,(x,z)->true);
        assertTrue(beyond.stream().noneMatch(c->c.x()==3&&c.z()==18));
    }
}
