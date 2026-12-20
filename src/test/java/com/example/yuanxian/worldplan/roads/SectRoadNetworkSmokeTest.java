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
        assertNetwork(-6637940744197843212L, smallRules(), false);
    }
    @Test void lingyueStillWalksBothWaysWithoutGroundSearchOrLifts() throws Exception {
        assertNetwork(829159295593375435L, smallRules(), true);
    }
    private WorldPlanRules smallRules() throws Exception {
        String preset = "/data/yuanxian/worldgen/world_preset/cultivation_small.json";
        try (var stream = getClass().getResourceAsStream(preset)) {
            assertNotNull(stream, preset);
            var data = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            var generator = data.getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld")
                    .getAsJsonObject("generator");
            return new WorldPlanRules(FrozenRulesEncoding.decode(generator.get("rules").getAsString()));
        }
    }
    private void assertNetwork(long seed)throws Exception{
        try (var stream = getClass().getResourceAsStream(WorldPlanRules.RESOURCE)) {
            assertNotNull(stream);
            assertNetwork(seed, new WorldPlanRules(new String(stream.readAllBytes(), StandardCharsets.UTF_8)), false);
        }
    }
    private void assertNetwork(long seed, WorldPlanRules worldRules, boolean engineeringOnly) throws Exception {
        System.out.println("ROAD_NETWORK_BEGIN seed=" + seed + " rules=" + worldRules.fingerprint());
        var world = new WorldPlan(seed, worldRules);
        var rules = RoadRules.load();
        RoadNetworkPlanner.Result network;
        try {
            network = engineeringOnly ? ShudaoPlanner.plan(world, rules, p -> {}, false, 1)
                    : RoadNetworkPlanner.plan(world,rules,List.of(),List.of());
        }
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
        assertEquals(layout.towers(), restored.towers());
        if (engineeringOnly) {
            var gate = WorldRoadPlanner.exit(world, rules, "lingyue");
            assertEquals(170, gate.feet2());
            assertEquals(new RoadAStar.Point(172,4064), gate.frame().edge());
            assertTrue(restored.towers().stream().anyMatch(RoadTower::lift));
            for (var tower : restored.towers()) {
                assertEquals(tower.levels() + 1, restored.treadsAt(tower.x(), tower.z()).size());
                assertTrue(restored.walkingDistance(tower.entry(), tower.exit()) > 3 * tower.width() + 3);
                assertTrue(restored.reserved(world, rules, tower.x(), tower.highY() + 3, tower.z()));
                assertTrue(restored.reserved(world, rules, tower.x(), tower.lowY() - 1, tower.z()));
            }
            assertEquals(7, restored.routes().stream().filter(r -> r.sectSite.isEmpty()).count());
            assertEquals(20, world.builtSectSites().size());
            assertEquals(3, restored.provisions().size());
            for (var branch : restored.provisions()) {
                var start = branch.route().points().getFirst();
                assertNull(restored.at(start.x(),start.z()));
                assertTrue(restored.pendingAt(start.x(),start.z()));
            }
            for (var border : world.borders()) if (border.gate()) {
                var route = restored.routes().stream().filter(r -> Set.of(r.from,r.to)
                        .equals(Set.of(border.a(),border.b()))).findFirst().orElseThrow();
                var pass = world.geometry().unwarp(border.crossing().x(), border.crossing().z());
                assertTrue(route.points().contains(new RoadAStar.Point((int)Math.round(pass[0]),(int)Math.round(pass[1]))));
            }
        }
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
        // 只遍历四邻真实踏面。不添加楼层瞬移边，也不把升降台当作落脚点。
        var first = network.cells().stream().filter(c -> !c.existing() && c.band() < 2).findFirst().orElseThrow();
        long expected = network.cells().stream().filter(c -> !c.existing() && c.band() < 2).count();
        for (var c : network.cells()) if (restored.towerAt(c.x(),c.z()) != null)
            expected += restored.treadsAt(c.x(),c.z()).size();
        var reached = new HashSet<RoadPlan.Cell>();
        var queue = new ArrayDeque<RoadPlan.Cell>();
        reached.add(first);
        queue.add(first);
        while(!queue.isEmpty()){
            var c=queue.remove();
            for(var side:Direction.Plane.HORIZONTAL){
                for (var n : restored.treadsAt(c.x()+side.getStepX(),c.z()+side.getStepZ()))
                    if (RoadStairPlanner.walkable(c,n,side) && reached.add(n)) queue.add(n);
            }
        }
        assertEquals(expected,reached.size(),"每一层踏面都必须可以步行到达");
        for(var c:network.cells())if(!c.existing())for(var s:world.sectSites())
            assertFalse(c.x()>=s.x()&&c.x()<s.x()+s.width()&&c.z()>=s.z()&&c.z()<s.z()+s.depth());
        System.out.println("ROAD_NETWORK_REPRO seed="+seed+" routes="+network.routes().size()+" sites="+world.sectSites().size()
                +" columns="+network.cells().size()+" connected_carriage="+reached.size()+" layout_hash="+layout.hash());
    }
}
