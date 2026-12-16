package com.example.yuanxian.worldplan.roads;
import com.example.yuanxian.worldplan.*;
import com.google.gson.GsonBuilder;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import net.minecraft.core.Direction;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class RoadNetworkTest {
    @Test void fourDirectionsLeaveCityFromTheCorrectEdge(){
        for(var facing:RoadPortGeometry.Facing.values()){
            var p=new RoadRules.Port("a","capital_a",10,20,80,64,80,3,facing,List.of(new RoadRules.LocalFloor(10,20,160)));
            var f=RoadPortGeometry.frame(p,100,200,24,5,8);assertTrue(f.permits(f.edgeX(),f.edgeZ(),2));assertFalse(f.permits(f.edgeX()-f.dx(),f.edgeZ()-f.dz(),2));
            assertEquals(facing.dx,f.dx());assertEquals(facing.dz,f.dz());assertEquals(f.edgeX()+f.dx()*5,f.outside(5).x());
        }
    }
    @Test void junctionLocksExistingCarriagewayAndReportsImpossibleFit(){
        var old=List.of(new RoadPlan.Cell(0,0,160,false));var cells=List.of(new RoadPlan.Cell(0,0,162,false),new RoadPlan.Cell(1,0,163,false));
        var fitted=RoadNetworkGeometry.fit(cells,old,List.of(),(x,z)->80,8);assertEquals(160,fitted.get(0).feet2());assertEquals(161,fitted.get(1).feet2());
        assertThrows(IllegalStateException.class,()->RoadNetworkGeometry.fit(cells,List.of(new RoadPlan.Cell(0,0,200,false)),List.of(),(x,z)->80,8));
    }
    @Test @Timeout(600) @Execution(ExecutionMode.CONCURRENT)
    void allEightCapitalsAreConnectedThroughFormalPortsAndMoyuPasses()throws Exception{assertNetwork(20261101L);}
    @Test @Timeout(600) @Execution(ExecutionMode.CONCURRENT)
    void ownerFailedSeedConnectsAllEightWithoutChangingWorldPlan()throws Exception{assertNetwork(-6259944962606258298L);}
    private void assertNetwork(long seed)throws Exception{
        WorldPlan world;try(var in=getClass().getResourceAsStream(WorldPlanRules.RESOURCE)){assertNotNull(in);world=new WorldPlan(seed,new WorldPlanRules(new String(in.readAllBytes(),StandardCharsets.UTF_8)));}
        var before=world.manifest().toString();
        var rules=RoadRules.load();assertEquals(world.cities().size(),rules.ports.size());
        var gates=world.borders().stream().filter(WorldPlan.Border::gate).toList();
        assertEquals(Set.of(Set.of("nanjiang","moyu"),Set.of("moyu","zhongzhou")),
                gates.stream().map(g->Set.of(g.a(),g.b())).collect(java.util.stream.Collectors.toSet()));
        for(var gate:gates){
            var crossing=world.geometry().unwarp(gate.crossing().x(),gate.crossing().z());
            assertTrue(WorldRoadPlanner.legalBorderCrossing(world,rules,gate.a(),gate.b(),(int)Math.round(crossing[0]),(int)Math.round(crossing[1])));
            var outside=world.geometry().unwarp(gate.p().x()*.8+gate.q().x()*.2,gate.p().z()*.8+gate.q().z()*.2);
            assertFalse(WorldRoadPlanner.legalBorderCrossing(world,rules,gate.a(),gate.b(),(int)Math.round(outside[0]),(int)Math.round(outside[1])));
        }
        var result=RoadNetworkPlanner.plan(world,rules,List.of(),List.of());
        assertEquals(before,world.manifest().toString());
        var trunk=result.routes().stream().filter(route->rules.ports.containsKey(route.from())&&rules.ports.containsKey(route.to())).toList();
        assertEquals(world.cities().size()-1,trunk.size());
        var layout=RoadLayout.from(world,rules,result);layout.requireIdentity(world,rules);
        var encoded=RoadLayout.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE,layout).getOrThrow();
        var restored=RoadLayout.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE,encoded).getOrThrow();restored.requireIdentity(world,rules);assertEquals(layout.hash(),restored.hash());
        try(var cached=new RoadGeneration(Optional.of(restored))){cached.bind(world);assertEquals("cached",cached.progress().phase());assertSame(restored,cached.await());}
        Set<String> reached=new HashSet<>(Set.of("zhongzhou"));
        for(int i=0;i<world.cities().size();i++)for(var r:trunk){
            if(reached.contains(r.from()))reached.add(r.to());
            if(reached.contains(r.to()))reached.add(r.from());
        }
        assertEquals(rules.ports.keySet(),reached);
        var merged=RoadNetworkGeometry.index(result.cells());
        for(var route:result.routes())for(var c:route.cells()){
            if(c.band()>=2)continue;
            var after=merged.get(c.key());
            assertNotNull(after);
            assertEquals(c.existing(),after.existing());
            assertTrue(after.band()<2);
            if(c.existing())assertEquals(c.feet2(),after.feet2());
            // 连续半砖坡可改成楼梯和平台，检查调整后的踏面能否通行。
            if(after.feet2()!=c.feet2()){
                int rise=after.feet2()-c.feet2();
                assertTrue(rise>0 && rise<=rules.stairFlightLimit,after::toString);
                for(var side:Direction.Plane.HORIZONTAL){
                    var neighbor=merged.get(RoadPlan.Cell.key(c.x()+side.getStepX(),c.z()+side.getStepZ()));
                    if(neighbor!=null && neighbor.band()<2)
                        assertTrue(RoadStairPlanner.walkable(after,neighbor,side),after::toString);
                }
            }
        }
        var out=new LinkedHashMap<String,Object>();out.put("seed",world.seed());out.put("world_hash",world.fingerprint());out.put("rules_hash",rules.fingerprint);out.put("cities",world.cities().stream().map(c->Map.of("region",c.regionId(),"x",c.x(),"z",c.z(),"width",c.bundle().width,"depth",c.bundle().depth)).toList());
        out.put("routes",result.routes().stream().map(r->Map.of("from",r.from(),"to",r.to(),"centerline",r.centerline(),"columns",r.cells().size())).toList());out.put("columns",result.cells().size());out.put("chunks",RoadPlan.chunks(result.cells()).size());
        var path=Path.of("build/reports/full-network-"+seed+".json");Files.createDirectories(path.getParent());Files.writeString(path,new GsonBuilder().setPrettyPrinting().create().toJson(out));
    }
}
