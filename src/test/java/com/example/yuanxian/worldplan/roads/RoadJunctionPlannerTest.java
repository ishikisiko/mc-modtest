package com.example.yuanxian.worldplan.roads;

import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static com.example.yuanxian.worldplan.roads.RoadPlan.Cell;
import static com.example.yuanxian.worldplan.roads.RoadAStar.Point;

class RoadJunctionPlannerTest {
    private final RoadRules rules=RoadRules.load();
    private RoadPlan road(String from,String to,Point start,Point end,boolean slope) {
        return road(from,to,start,end,slope,5);
    }
    private RoadPlan road(String from,String to,Point start,Point end,boolean slope,int width) {
        var line=RoadGeometry.densify(List.of(start,end));Map<Long,Cell> body=new LinkedHashMap<>();
        for(var p:line)for(int dx=-width/2;dx<=width/2;dx++)for(int dz=-width/2;dz<=width/2;dz++) {
            int x=p.x()+dx,z=p.z()+dz;body.putIfAbsent(Cell.key(x,z),new Cell(x,z,161+(slope?Math.floorDiv(x,8):0),false));
        }
        var styled=RoadOfficialStyle.apply(List.copyOf(body.values()),rules,63,(x,z)->80,(x,z)->true);
        return new RoadPlan(from,to,"a".repeat(64),rules.fingerprint,width,Map.of(),List.of(),line,styled);
    }
    private List<RoadPlan> tee(boolean slope) {
        return List.of(road("a","b",new Point(-30,0),new Point(30,0),slope),road("b","c",new Point(0,0),new Point(0,30),slope));
    }
    @Test void teeHasOneFlatChamferedPlatformAndContinuousApproachSlopes() {
        var original=tee(true);var result=RoadJunctionPlanner.prepare(original,List.of(),rules,(x,z)->80);
        assertEquals(1,result.hubs().size());var hub=result.hubs().getFirst();assertEquals(5,hub.radius());assertEquals(3,hub.branches());
        Map<Long,Cell> body=new HashMap<>();for(var road:result.routes())for(var c:road.cells())if(c.band()<2)body.put(c.key(),c);
        for(var c:RoadJunctionPlanner.pad(hub,rules.junctions.cornerCut()))assertEquals(hub.feet2(),body.get(c.key()).feet2());
        assertFalse(RoadJunctionPlanner.pad(hub,2).stream().anyMatch(c->c.x()==5&&c.z()==5));
        for(var c:body.values())for(var d:new int[][]{{1,0},{0,1}}){var n=body.get(Cell.key(c.x()+d[0],c.z()+d[1]));if(n!=null)assertTrue(Math.abs(c.feet2()-n.feet2())<=1);}
        assertEquals(160,original.getFirst().cells().stream().filter(c->c.x()==-1&&c.z()==0).findFirst().orElseThrow().feet2());
    }
    @Test void aCrossingGetsTheLargerPlatform() {
        var roads=List.of(road("a","b",new Point(-30,0),new Point(30,0),false),road("c","d",new Point(0,-30),new Point(0,30),false));
        var result=RoadJunctionPlanner.prepare(roads,List.of(),rules,(x,z)->80);
        assertEquals(1,result.hubs().size());assertEquals(4,result.hubs().getFirst().branches());assertEquals(6,result.hubs().getFirst().radius());
    }
    private RoadPlan graded(String from, String to, Point a, Point b, int width,
                            java.util.function.IntBinaryOperator level) {
        var flat = road(from, to, a, b, false, width);
        var cells = flat.cells().stream().map(c -> new Cell(c.x(), c.z(),
                level.applyAsInt(c.x(), c.z()), false, c.band())).toList();
        return new RoadPlan(from, to, flat.worldHash(), flat.rulesHash(), width, Map.of(), List.of(),
                flat.centerline(), cells);
    }

    @Test void independentEastAndNorthFlightsShareOneWalkableLanding() {
        java.util.function.IntBinaryOperator level = (x, z) -> 160 + Math.max(0, Math.min(2, x - 3))
                + Math.max(0, Math.min(4, -z - 3));
        var routes = List.of(
                graded("a", "b", new Point(-24, 0), new Point(24, 0), 5, level),
                graded("s", "b", new Point(0, -24), new Point(0, 0), 3, level));
        var result = RoadJunctionPlanner.prepare(routes, List.of(), rules, (x, z) -> 80, (r, x, z) -> true);
        var hub = result.hubs().getFirst();
        assertEquals(3, hub.terraces().size());
        var directions = hub.connectors().stream().map(RoadJunctionPlanner.Connector::uphill).toList();
        assertTrue(directions.containsAll(List.of(net.minecraft.core.Direction.EAST, net.minecraft.core.Direction.NORTH)));
        assertEquals(List.of(160, 162, 164), hub.terraces().stream().map(RoadJunctionPlanner.Terrace::feet2).toList());
        var by = new LinkedHashMap<Long, Cell>();
        for (var route : result.routes()) for (var c : route.cells()) if (c.band() < 2) by.put(c.key(), c);
        for (var c : hub.profile()) assertEquals(c.feet2(), by.get(c.key()).feet2());
        var stairs = RoadNetworkGeometry.index(RoadStairPlanner.plan(List.copyOf(by.values()), routes,
                result.hubs(), hub.pad(), rules.stairFlightLimit, rules.maxEarthwork, (x, z) -> 80));
        for (var link : hub.connectors()) {
            assertTrue(link.span() >= rules.width);
            for (var p : link.row(0)) assertEquals(link.uphill(), stairs.get(Cell.key(p.x(), p.z())).stairFacing());
        }
    }

    @Test void diagonalExitSharesTheLevelOfBothLowerLandingsWithoutRaisingLooseSlabs() {
        var hub = new RoadJunctionPlanner.Hub(0, 0, 160, 3, 4, List.of(
                new RoadJunctionPlanner.Terrace(-2, 2, -2, 2, 0, 160),
                new RoadJunctionPlanner.Terrace(4, 8, -2, 2, 0, 158),
                new RoadJunctionPlanner.Terrace(-2, 2, 4, 8, 0, 158)), List.of(
                new RoadJunctionPlanner.Connector(3, 3, -2, 2, net.minecraft.core.Direction.WEST),
                new RoadJunctionPlanner.Connector(-2, 2, 3, 3, net.minecraft.core.Direction.NORTH)));
        var body = new ArrayList<>(hub.profile());
        for (int x = 3; x <= 8; x++) for (int z = 3; z <= 8; z++)
            body.add(new Cell(x, z, 158 + Math.min(2, Math.min(x - 2, z - 2)), false));
        var anchor = new Cell(8, 8, 159, false);
        var solved = RoadJunctionGrades.fit(body, List.of(anchor), List.of(), List.of(hub), rules, (x, z) -> 80);
        var cells = RoadNetworkGeometry.index(solved.cells());
        for (int x = 4; x < 8; x++) for (int z = 4; z < 8; z++)
            assertEquals(158, cells.get(Cell.key(x, z)).feet2());
        assertEquals(anchor, cells.get(anchor.key()));
        assertEquals(159, cells.get(Cell.key(3, 3)).feet2());
    }

    @Test void compoundForkKeepsEverySideRoadOnASeparateFlatLanding() {
        java.util.function.IntBinaryOperator level = (x, z) -> 160 + Math.floorDiv(x, 4);
        var routes = List.of(
                graded("a", "b", new Point(-28, 0), new Point(36, 0), 5, level),
                graded("s", "b", new Point(0, 24), new Point(0, 0), 3, level),
                graded("t", "b", new Point(10, -24), new Point(10, 0), 3, level),
                graded("u", "b", new Point(10, 24), new Point(10, 0), 3, level));
        var result = RoadJunctionPlanner.prepare(routes, List.of(), rules, (x,z) -> 80, (r,x,z) -> true);
        assertEquals(1, result.hubs().size());
        var hub = result.hubs().getFirst();
        assertEquals(5, hub.branches());
        var first = hub.terraces().stream().filter(t -> t.contains(0, 0)).findFirst().orElseThrow();
        var second = hub.terraces().stream().filter(t -> t.contains(10, 0)).findFirst().orElseThrow();
        assertTrue(second.feet2() > first.feet2());
        for (int i = -1; i <= 1; i++) {
            assertTrue(first.contains(i, 0));
            assertTrue(second.contains(10 + i, 0));
        }
    }
    @Test void aSingleBendDoesNotBecomeAnIntersection() {
        var roads=List.of(road("a","b",new Point(-30,0),new Point(0,0),false),road("b","c",new Point(0,0),new Point(0,30),false));
        var result=RoadJunctionPlanner.prepare(roads,List.of(),rules,(x,z)->80);assertEquals(List.of(),result.hubs());assertEquals(roads,result.routes());
    }
    @Test void oldCarriagewaysAndReadOnlyGatesAreKeptAtTheirOriginalHeight() {
        var old=new Cell(0,0,161,false);var result=RoadJunctionPlanner.prepare(tee(false),List.of(old),rules,(x,z)->80);
        for(var road:result.routes())for(var c:road.cells())if(c.key()==old.key())assertEquals(161,c.feet2());
        var gate=new Cell(0,0,161,true);
        assertThrows(IllegalStateException.class,()->RoadJunctionPlanner.prepare(tee(false),List.of(gate),rules,(x,z)->80));
    }
    @Test void protectedColumnsAreKeptWhileThePlatformMovesWithinItsOriginalReservation() {
        var roads=new ArrayList<RoadPlan>();
        for(var road:tee(false))roads.add(new RoadPlan(road.from(),road.to(),road.worldHash(),road.rulesHash(),road.width(),road.gateWidths(),road.obstacles(),road.centerline(),road.cells().stream().filter(c->c.x()!=0||c.z()!=-3).toList()));
        var result=RoadJunctionPlanner.prepare(roads,List.of(),rules,(x,z)->80);assertEquals(1,result.hubs().size());
        var hub=result.hubs().getFirst();var pad=RoadJunctionPlanner.pad(hub,rules.junctions.cornerCut());
        assertTrue(pad.stream().noneMatch(c->c.x()==0&&c.z()==-3),"保护列不能因修建平台而获得写入权限");
        var keys=new HashSet<Long>();pad.forEach(c->keys.add(c.key()));
        for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++)assertTrue(keys.contains(Cell.key(x,z)),"原有五格路幅必须完整进入平台");
    }
    @Test void oldSlopedRoadsAreNeverFlattenedByAJoiningNewRoad() {
        var roads=tee(true);var old=roads.getFirst().cells().stream().filter(c->c.band()<2).toList();
        var failure = assertThrows(RoadJunctionPlanner.Failure.class,
                () -> RoadJunctionPlanner.prepare(roads,old,rules,(x,z)->80));
        assertEquals(-1, failure.joiningRoute(), "已有路面锁高导致平台无法选址，不能按引道冲突改选接点");
        assertEquals(160,old.stream().filter(c->c.x()==-1&&c.z()==0).findFirst().orElseThrow().feet2());
    }

    @Test void steepApproachIdentifiesTheBranchThatAddedTheForkNotLaterSharedTraffic() {
        var routes = new ArrayList<>(tee(false));
        routes.add(road("c", "d", new Point(15, 0), new Point(-15, 0), false));
        // 两端相隔 16 格，爬升 12 个半格。直路可通，插入最小的 7 格平坦路口后坡长不足。
        var locked = List.of(new Cell(-8, 0, 154, false), new Cell(8, 0, 166, false));
        var failure = assertThrows(RoadJunctionPlanner.Failure.class,
                () -> RoadJunctionPlanner.prepare(routes, locked, rules, (x, z) -> 80));
        assertEquals(1, failure.joiningRoute());
        assertEquals(routes, failure.routes());
        assertTrue(failure.getMessage().contains("0,0"));
    }

    @Test void aDiagonalCrossingBetweenCellCentersRemembersItsFirstCrossingRoute() {
        var routes = List.of(
                road("a", "b", new Point(-14, -14), new Point(15, 15), false),
                road("c", "d", new Point(-14, 15), new Point(15, -14), false),
                road("e", "f", new Point(15, -14), new Point(-14, 15), false));
        var locked = List.of(new Cell(-6, -6, 151, false), new Cell(6, 6, 169, false));
        var failure = assertThrows(RoadJunctionPlanner.Failure.class,
                () -> RoadJunctionPlanner.prepare(routes, locked, rules, (x, z) -> 80));
        assertEquals(1, failure.joiningRoute());
    }

    @Test void changingTheUpstreamRoadClearsObsoleteRejectionsButDoesNotResetTheBudget() {
        var search = new SectRoadPlanner.Search(rules);
        var end = new Point(12, -34);
        for (int i = 0; i < rules.gradeReplans; i++) {
            assertTrue(search.rejectJunction(end, "坡长不足"));
            assertFalse(search.rejectJunction(end, "同一接点"));
            search.prefixChanged();
        }
        assertFalse(search.rejectJunction(end, "坡长不足"));
    }
    @Test void narrowSectForkUsesItsActualWidthAndKeepsBothCompleteRoads() {
        var routes=new ArrayList<RoadPlan>();
        for(var road:List.of(road("a","b",new Point(0,-30),new Point(0,30),false,3),road("c","d",new Point(20,-20),new Point(0,0),false,3)))
            routes.add(new RoadPlan(road.from(),road.to(),road.worldHash(),road.rulesHash(),3,Map.of(),List.of(),road.centerline(),road.cells().stream().filter(c->c.x()>=-2).toList()));
        var result=RoadJunctionPlanner.prepare(routes,List.of(),rules,(x,z)->80);assertEquals(1,result.hubs().size());
        var keys=new HashSet<Long>();for(var r:result.routes())for(var c:r.cells())if(c.band()<2)keys.add(c.key());
        for(var route:routes)for(var c:route.cells())if(c.band()<2)assertTrue(keys.contains(c.key()));
        for(var c:RoadJunctionPlanner.pad(result.hubs().getFirst(),rules.junctions.cornerCut()))assertTrue(c.x()>=-2);
    }
    @Test void aFlatNarrowTeeRequestsPublicLandForThePlatformAndItsStoneEdging() {
        var routes=new ArrayList<RoadPlan>();
        for(var road:List.of(road("a","b",new Point(-30,0),new Point(30,0),false,3),road("c","d",new Point(0,0),new Point(0,30),false,3)))
            routes.add(new RoadPlan(road.from(),road.to(),road.worldHash(),road.rulesHash(),3,Map.of(),List.of(),road.centerline(),road.cells().stream().filter(c->c.band()<2||Math.abs(c.x())<=2&&Math.abs(c.z())<=2).toList()));
        Set<Long> original=new HashSet<>();for(var r:routes)for(var c:r.cells())original.add(c.key());
        var result=RoadJunctionPlanner.prepare(routes,List.of(),rules,(x,z)->80,(route,x,z)->x>=-3&&!(x==4&&z==4));
        assertEquals(1,result.hubs().size());boolean expanded=false,edgeReservation=false;
        for(var r:result.routes())for(var c:r.cells())if(!original.contains(c.key())){
            assertTrue(c.x()>=-3&&!(c.x()==4&&c.z()==4));if(c.band()<2)expanded=true;else edgeReservation=true;
        }
        assertTrue(expanded,"平台需要使用经过权限检查的公共用地");assertTrue(edgeReservation,"新平台外缘必须保留统一铺装的合法范围");
        for(var r:routes)for(var c:r.cells())if(c.band()<2)assertTrue(result.routes().stream().flatMap(p->p.cells().stream()).anyMatch(n->n.key()==c.key()&&n.band()<2));
    }
    @Test void nearbyPlatformsSolveTheirLevelsTogetherBeforePinningEitherHeight() {
        var lines=List.of(List.of(new Point(-30,0),new Point(30,0)),List.of(new Point(0,0),new Point(0,30)),List.of(new Point(13,0),new Point(13,-30)));
        var roads=new ArrayList<RoadPlan>();int i=0;
        for(var stops:lines){
            var line=RoadGeometry.densify(stops);Map<Long,Cell> cells=new LinkedHashMap<>();
            for(var p:line)for(int dx=-2;dx<=2;dx++)for(int dz=-2;dz<=2;dz++){int x=p.x()+dx,z=p.z()+dz;var c=new Cell(x,z,160+x,false);cells.put(c.key(),c);}
            var styled=RoadOfficialStyle.apply(List.copyOf(cells.values()),rules,63,(x,z)->80+Math.floorDiv(x,2),(x,z)->true);
            roads.add(new RoadPlan("a"+i,"b"+i,"a".repeat(64),rules.fingerprint,5,Map.of(),List.of(),line,styled));i++;
        }
        var result=RoadJunctionPlanner.prepare(roads,List.of(),rules,(x,z)->80+Math.floorDiv(x,2));
        assertEquals(2,result.hubs().size());
        Map<Long,Cell> body=new HashMap<>();for(var r:result.routes())for(var c:r.cells())if(c.band()<2)body.put(c.key(),c);
        for(var hub:result.hubs())for(var c:RoadJunctionPlanner.pad(hub,rules.junctions.cornerCut()))assertEquals(c.feet2(),body.get(c.key()).feet2());
        for(var c:body.values())for(var d:new int[][]{{1,0},{0,1}}){var n=body.get(Cell.key(c.x()+d[0],c.z()+d[1]));if(n!=null)assertTrue(Math.abs(c.feet2()-n.feet2())<=1,"平台之间必须留出满足原半格坡度的引道");}
        var a=result.hubs().get(0);var b=result.hubs().get(1);
        assertTrue(a.maxX()<b.minX(),"相邻枢纽不得重叠");
    }

    @Test void slopedJunctionBuildsMultiTierTerracedHubWithStraightStairsAndNoIsolatedBumps() {
        // 模拟坡地三岔口：主干沿 +X 每 2 格升 1 半格，宗门 3 格支路从南侧汇入。
        var mainLine = RoadGeometry.densify(List.of(new Point(-30, 0), new Point(30, 0)));
        var spurLine = RoadGeometry.densify(List.of(new Point(0, 0), new Point(0, 30)));
        var mainCells = new LinkedHashMap<Long, Cell>();
        for (var p : mainLine) for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
            int x = p.x() + dx, z = p.z() + dz;
            mainCells.putIfAbsent(Cell.key(x, z), new Cell(x, z, 160 + Math.floorDiv(x, 2), false));
        }
        var spurCells = new LinkedHashMap<Long, Cell>();
        for (var p : spurLine) for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            int x = p.x() + dx, z = p.z() + dz;
            spurCells.putIfAbsent(Cell.key(x, z), new Cell(x, z, 160 + Math.floorDiv(x, 2), false));
        }
        java.util.function.ToIntBiFunction<Integer, Integer> terrain = (x, z) -> 80 + Math.floorDiv(x, 4);
        var routes = List.of(
                new RoadPlan("a", "b", "a".repeat(64), rules.fingerprint, 5, Map.of(), List.of(), mainLine,
                        RoadOfficialStyle.apply(List.copyOf(mainCells.values()), rules, 63, terrain, (x, z) -> true)),
                new RoadPlan("s", "b", "a".repeat(64), rules.fingerprint, 3, Map.of(), List.of(), spurLine,
                        RoadOfficialStyle.apply(List.copyOf(spurCells.values()), rules, 63, terrain, (x, z) -> true))
        );
        var prepared = RoadJunctionPlanner.prepare(routes, List.of(), rules, terrain, (r, x, z) -> true);
        assertEquals(1, prepared.hubs().size());
        var hub = prepared.hubs().getFirst();
        assertTrue(hub.terraced(), "坡地路口应生成多级错台广场");
        assertTrue(hub.terraces().size() >= 2);
        assertFalse(hub.connectors().isEmpty());

        // 合并样式后，由 RoadStairPlanner 将错台连接带转为整排正式青石楼梯。
        Map<Long, Cell> body = new LinkedHashMap<>();
        for (var r : prepared.routes()) for (var c : r.cells()) if (c.band() < 2) body.putIfAbsent(c.key(), c);
        var styled = RoadOfficialStyle.apply(List.copyOf(body.values()), rules, 63, terrain, (x, z) -> true);
        var withStairs = RoadStairPlanner.plan(styled, prepared.routes(), prepared.hubs(),
                RoadJunctionPlanner.pad(hub, rules.junctions.cornerCut()), rules.stairFlightLimit, rules.maxEarthwork, terrain);
        var by = RoadNetworkGeometry.index(withStairs);
        int hubStairs = 0;
        for (var conn : hub.connectors()) {
            for (var p : conn.points()) {
                var cell = by.get(Cell.key(p.x(), p.z()));
                assertNotNull(cell);
                if (cell.stairFacing() != null) {
                    assertEquals(conn.uphill(), cell.stairFacing());
                    assertTrue(RoadStairPlanner.attached(cell, (x, z) -> by.get(Cell.key(x, z))));
                    hubStairs++;
                }
            }
        }
        assertTrue(hubStairs >= hub.connectors().getFirst().span(), "错台连接带应生成整排正式青石楼梯");
    }

    @Test void steepHillsideExtendsToThreeOrMoreTerraces() {
        var mainLine = RoadGeometry.densify(List.of(new Point(-40, 0), new Point(40, 0)));
        var spurLine = RoadGeometry.densify(List.of(new Point(0, 0), new Point(0, 30)));
        var mainCells = new LinkedHashMap<Long, Cell>();
        for (var p : mainLine) for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
            int x = p.x() + dx, z = p.z() + dz;
            mainCells.putIfAbsent(Cell.key(x, z), new Cell(x, z, 160 + x, false));
        }
        var spurCells = new LinkedHashMap<Long, Cell>();
        for (var p : spurLine) for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            int x = p.x() + dx, z = p.z() + dz;
            spurCells.putIfAbsent(Cell.key(x, z), new Cell(x, z, 160 + x, false));
        }
        java.util.function.ToIntBiFunction<Integer, Integer> terrain = (x, z) -> 80 + Math.floorDiv(x, 2);
        var routes = List.of(
                new RoadPlan("a", "b", "a".repeat(64), rules.fingerprint, 5, Map.of(), List.of(), mainLine,
                        RoadOfficialStyle.apply(List.copyOf(mainCells.values()), rules, 63, terrain, (x, z) -> true)),
                new RoadPlan("s", "b", "a".repeat(64), rules.fingerprint, 3, Map.of(), List.of(), spurLine,
                        RoadOfficialStyle.apply(List.copyOf(spurCells.values()), rules, 63, terrain, (x, z) -> true))
        );
        var prepared = RoadJunctionPlanner.prepare(routes, List.of(), rules, terrain, (r, x, z) -> true);
        var hub = prepared.hubs().getFirst();
        assertTrue(hub.terraces().size() >= 3, "陡坡路口应自动拓展为三级及以上错台广场，实际=" + hub.terraces().size());
        for (int i = 0; i + 1 < hub.terraces().size(); i++) {
            assertTrue(hub.terraces().get(i + 1).feet2() > hub.terraces().get(i).feet2(), "错台必须逐级单调抬升");
        }
    }

    @Test void diagonalBranchesAtSlopedHubLeaveNoConcaveCliffsOrIsolatedBumps() {
        // 复现斜向主干 + 斜向宗门支路在坡地交汇的场景
        var mainLine = RoadGeometry.densify(List.of(new Point(0, 25), new Point(0, 0), new Point(25, -25)));
        var spurLine = RoadGeometry.densify(List.of(new Point(0, 0), new Point(-25, -25)));
        java.util.function.ToIntBiFunction<Integer, Integer> terrain = (x, z) -> 80 + Math.max(0, (x - z) / 6);
        var gMain = RoadGeometry.build(mainLine, 5, 4, terrain.applyAsInt(0, 25) * 2, terrain.applyAsInt(25, -25) * 2,
                terrain, (x, z) -> true, rules.maxEarthwork, rules.maxColumns, List.of(), 1);
        var gSpur = RoadGeometry.build(spurLine, 3, 4, terrain.applyAsInt(0, 0) * 2 + 1, terrain.applyAsInt(-25, -25) * 2,
                terrain, (x, z) -> true, rules.maxEarthwork, rules.maxColumns, List.of(), 1);
        var routes = List.of(
                new RoadPlan("a", "b", "a".repeat(64), rules.fingerprint, 5, Map.of(), List.of(), gMain.centerline(),
                        RoadOfficialStyle.apply(gMain.cells(), rules, 63, terrain, (x, z) -> true)),
                new RoadPlan("s", "b", "a".repeat(64), rules.fingerprint, 3, Map.of(), List.of(), gSpur.centerline(),
                        RoadOfficialStyle.apply(gSpur.cells(), rules, 63, terrain, (x, z) -> true))
        );
        var prepared = RoadJunctionPlanner.prepare(routes, List.of(), rules, terrain, (r, x, z) -> true);
        Map<Long, Cell> body = new LinkedHashMap<>();
        for (var r : prepared.routes()) for (var c : r.cells()) if (c.band() < 2) body.putIfAbsent(c.key(), c);
        // 任意通行面不得出现四邻全低或四邻全高的孤立单格凸起/凹坑
        for (var c : body.values()) {
            int count = 0, minN = Integer.MAX_VALUE, maxN = Integer.MIN_VALUE;
            for (var d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                var n = body.get(Cell.key(c.x() + d[0], c.z() + d[1]));
                if (n != null) { count++; minN = Math.min(minN, n.feet2()); maxN = Math.max(maxN, n.feet2()); }
            }
            if (count == 4) {
                assertFalse(c.feet2() > maxN, "出现孤立凸起单格：" + c);
                assertFalse(c.feet2() < minN, "出现孤立凹坑单格：" + c);
            }
        }
        // 石缘补平后，任意 FLUSH 石缘与其相邻通行面之间不得出现 >= 2 半格（整格）落差
        var styled = RoadOfficialStyle.apply(List.copyOf(body.values()), rules, 63, terrain, (x, z) -> true);
        var by = RoadNetworkGeometry.index(styled);
        for (var c : styled) {
            if (c.band() == 2 && c.cut() == RoadCut.FLUSH) {
                for (var d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                    var n = by.get(Cell.key(c.x() + d[0], c.z() + d[1]));
                    if (n != null && n.band() < 2) {
                        assertTrue(Math.abs(n.feet2() - c.feet2()) <= 1, "平铺石缘旁露出整格落差：" + c + " vs " + n);
                    }
                }
            }
        }
    }
}
