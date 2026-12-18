package com.example.yuanxian.worldplan.roads;

import com.example.yuanxian.worldplan.*;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** 只计算固定种子的静态网络，不启动游戏、不读写区块。 */
class SectRoadNetworkSmokeTest {
    @Test void allReservedGatesReachTheTrunkWithoutEditingSectInteriors()throws Exception{
        assertNetwork(20261103);
    }
    @Test void theReproducedGateFailureSeedAlsoBuildsTheCompletePhysicalNetwork()throws Exception{
        assertNetwork(20261104);
    }
    /** Recorded random seed for the failure class; the owner's unlogged random seed is unknown. */
    @Test void recorded64BitRandomSeedAlsoBuildsTheCompletePhysicalNetwork()throws Exception{
        assertNetwork(-5832969072964837750L);
    }
    @Test void aSteepUnbuiltCityApproachStillBuildsTheCompletePhysicalNetwork()throws Exception{
        assertNetwork(-410118991099857154L);
    }
    @Test void smallWorldMoyuPassKeepsTheWholeRoadNetworkConnected() throws Exception {
        String preset = "/data/yuanxian/worldgen/world_preset/cultivation_small.json";
        try (var stream = getClass().getResourceAsStream(preset)) {
            assertNotNull(stream, preset);
            var data = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            var generator = data.getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld")
                    .getAsJsonObject("generator");
            var rules = new WorldPlanRules(FrozenRulesEncoding.decode(generator.get("rules").getAsString()));
            assertNetwork(-6637940744197843212L, rules);
        }
    }
    private void assertNetwork(long seed)throws Exception{
        try (var stream = getClass().getResourceAsStream(WorldPlanRules.RESOURCE)) {
            assertNotNull(stream);
            assertNetwork(seed, new WorldPlanRules(new String(stream.readAllBytes(), StandardCharsets.UTF_8)));
        }
    }
    private void assertNetwork(long seed, WorldPlanRules worldRules) throws Exception {
        System.out.println("ROAD_NETWORK_BEGIN seed=" + seed + " rules=" + worldRules.fingerprint());
        var world = new WorldPlan(seed, worldRules);
        var rules = RoadRules.load();
        RoadNetworkPlanner.Result network;
        try{network=RoadNetworkPlanner.plan(world,rules,List.of(),List.of());}
        catch(IllegalStateException failure){
            failure.printStackTrace();
            if(failure instanceof RoadJunctionPlanner.Failure diagnostic){
                var heights=new LinkedHashMap<Long,int[]>();
                for(var route:diagnostic.routes())for(var c:route.cells())heights.computeIfAbsent(c.key(),k->new int[]{c.x(),c.z(),Math.max(world.rules().seaLevel+1,world.surfaceY(c.x(),c.z()))});
                var path=java.nio.file.Path.of("build/reports/road-junction-input-"+seed+".json.gz");java.nio.file.Files.createDirectories(path.getParent());
                try(var writer=new java.io.OutputStreamWriter(new java.util.zip.GZIPOutputStream(java.nio.file.Files.newOutputStream(path)),java.nio.charset.StandardCharsets.UTF_8)){
                    new com.google.gson.Gson().toJson(Map.of("seed", seed, "rules", worldRules.json(),
                            "routes", diagnostic.routes(), "heights", heights.values()), writer);
                }
                System.err.println("ROAD_JUNCTION_FAILURE_INPUT "+path+" "+failure.getMessage());
            }
            throw failure;
        }
        var layout=RoadLayout.from(world,rules,network);layout.requireIdentity(world,rules);
        var encoded=RoadLayout.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE,layout).getOrThrow();
        var restored=RoadLayout.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE,encoded).getOrThrow();
        restored.requireIdentity(world,rules);assertEquals(layout.hash(),restored.hash());
        try(var cached=new RoadGeneration(Optional.of(restored))){cached.bind(world);assertEquals("cached",cached.progress().phase());assertSame(restored,cached.await());}
        assertEquals(world.cities().size()-1+world.builtSectSites().size(),network.routes().size());
        var reserved=world.sectSites().stream().filter(s->s.foundingOnly()).map(s->s.id()).toList();
        assertEquals(reserved.size(),network.foundingRoutes().size());
        assertEquals(Set.copyOf(reserved),network.foundingRoutes().stream().map(RoadPlan::from).collect(java.util.stream.Collectors.toSet()));
        assertTrue(network.routes().stream().noneMatch(route->reserved.contains(route.from())));
        for(var route:network.routes())if(world.sectSite(route.from()).isPresent()){
            var site=world.sectSite(route.from()).orElseThrow();assertEquals(site.regionId(),route.to());
            assertEquals(rules.sectSpurs.width(),route.width());
            var port=SectRoadPlanner.exit(world,rules,site);
            for(var c:port.existing()){
                var neighbor=layout.at(c.x()+port.frame().dx(),c.z()+port.frame().dz());
                assertNotNull(neighbor);assertTrue(neighbor.band()<2);assertTrue(Math.abs(neighbor.feet2()-c.feet2())<=1);
            }
            for(var c:route.cells())if(!c.existing())assertTrue(SectRoadPlanner.columnAllowed(world,rules,site,c.x(),c.z()));
        }
        var body=new HashMap<Long,RoadPlan.Cell>();for(var c:network.cells())if(!c.existing()&&c.band()<2)body.put(c.key(),c);
        var reached=new HashSet<Long>();var queue=new ArrayDeque<RoadPlan.Cell>();var first=body.values().iterator().next();reached.add(first.key());queue.add(first);
        while(!queue.isEmpty()){
            var c=queue.remove();
            for(var side:Direction.Plane.HORIZONTAL){
                var n=body.get(RoadPlan.Cell.key(c.x()+side.getStepX(),c.z()+side.getStepZ()));
                if(n!=null && RoadStairPlanner.walkable(c,n,side) && reached.add(n.key()))queue.add(n);
            }
        }
        assertEquals(body.size(),reached.size(),"完整道路通行面必须物理连通，不能只靠路线标签宣称接通");
        for(var c:network.cells())if(!c.existing())for(var s:world.sectSites())
            assertFalse(c.x()>=s.x()&&c.x()<s.x()+s.width()&&c.z()>=s.z()&&c.z()<s.z()+s.depth());
        System.out.println("ROAD_NETWORK_REPRO seed="+seed+" routes="+network.routes().size()+" sites="+world.sectSites().size()
                +" columns="+network.cells().size()+" connected_carriage="+reached.size()+" layout_hash="+layout.hash());
    }
}
