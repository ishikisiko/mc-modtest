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
        var a=result.hubs().get(0);var b=result.hubs().get(1);int gap=Math.abs(a.x()-b.x())-a.radius()-b.radius();
        assertTrue(Math.abs(a.feet2()-b.feet2())<=gap,"平台之间必须留出满足原半格坡度的引道");
    }
}
