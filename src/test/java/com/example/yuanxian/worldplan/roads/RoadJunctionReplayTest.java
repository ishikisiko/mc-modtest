package com.example.yuanxian.worldplan.roads;

import com.example.yuanxian.worldplan.WorldPlan;
import com.example.yuanxian.worldplan.WorldPlanRules;
import com.google.gson.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import java.nio.file.*;
import java.util.*;
import java.util.zip.GZIPInputStream;
import static org.junit.jupiter.api.Assertions.*;

/** 重放完整寻路后保留下来的真实输入；失败不会以缩路幅或改土方上限放行。 */
class RoadJunctionReplayTest {
    static java.util.stream.Stream<Path> capturedInputs(){return Arrays.stream(System.getProperty("yuanxian.road.junction.replay").split(",")).map(Path::of);}
    @ParameterizedTest @MethodSource("capturedInputs") @EnabledIfSystemProperty(named="yuanxian.road.junction.replay",matches=".+")
    void capturedNetworkStillKeepsEveryHubAndOriginalCarriageColumn(Path captured)throws Exception {
        JsonObject input;
        try(var stream=new GZIPInputStream(Files.newInputStream(captured))){
            input=JsonParser.parseString(new String(stream.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
        }
        // 原始采集发生在路口装饰之前；输入是尚未合并的裸路段。
        for (var route : input.getAsJsonArray("routes"))
            for (var c : route.getAsJsonObject().getAsJsonArray("cells"))
                if (!c.getAsJsonObject().has("fixture")) c.getAsJsonObject().addProperty("fixture", "NONE");
        var routes=List.of(new Gson().fromJson(input.get("routes"),RoadPlan[].class));
        Map<Long,Integer> heights=new HashMap<>();
        for(var value:input.getAsJsonArray("heights")){var p=value.getAsJsonArray();heights.put(RoadPlan.Cell.key(p.get(0).getAsInt(),p.get(1).getAsInt()),p.get(2).getAsInt());}
        var world = new WorldPlan(input.get("seed").getAsLong(), worldRules(input));
        var rules=RoadRules.load();var permission=RoadJunctionPlanner.permission(world,rules);
        int prefix = routes.size();
        try {
            RoadJunctionPlanner.prepare(routes, List.of(), rules, (x,z) -> {
                var h = heights.get(RoadPlan.Cell.key(x,z));
                return h != null ? h : Math.max(world.rules().seaLevel + 1, world.surfaceY(x,z));
            }, permission);
        } catch (RoadJunctionPlanner.Failure failure) {
            prefix = failure.joiningRoute();
            if (prefix < 0 || world.sectSite(routes.get(prefix).from()).isEmpty()) throw failure;
        }
        // 保留冲突支路之前的选线。重走正常入口，让改道、创宗支路和楼梯使用同一套全网校验。
        var selected = new ArrayList<>(routes.subList(0, prefix));
        var locked = new ArrayList<RoadPlan.Cell>();
        selected.forEach(route -> locked.addAll(route.cells()));
        var accesses = world.cities().stream().map(city -> CityRoadAccess.plan(world, rules,
                WorldRoadPlanner.exit(world, rules, city.regionId()))).toList();
        var result = RoadNetworkPlanner.finish(world, rules, selected, locked, List.of(), accesses, p -> {});
        assertEquals(routes.stream().map(RoadPlan::from).toList(), selected.stream().map(RoadPlan::from).toList());
        assertEquals(routes.subList(0, prefix), selected.subList(0, prefix));
        if (prefix < routes.size()) assertNotEquals(routes.get(prefix).centerline(), selected.get(prefix).centerline());
        for(var route:result.routes())for(var c:route.cells())if(!c.existing()&&!heights.containsKey(c.key()))assertTrue(permission.permits(route,c.x(),c.z()),"新平台和外缘必须逐列取得原路线的写入权限");
        Map<Long,RoadPlan.Cell> body=new HashMap<>(),gates=new HashMap<>();
        for(var route:result.routes())for(var c:route.cells())if(c.existing())gates.put(c.key(),c);else if(c.band()<2)body.put(c.key(),c);
        for(var route:routes)for(var c:route.cells())if(c.existing())assertEquals(c,gates.get(c.key()),"原只读门阶的所有列必须保持不变");
        for(var route:selected)for(var c:route.cells())if(!c.existing()&&c.band()<2)assertNotNull(body.get(c.key()),"选定路线的通行面不能丢失");
        for(var hub:result.hubs())for(var c:RoadJunctionPlanner.pad(hub,rules.junctions.cornerCut()))assertEquals(c.feet2(),body.get(c.key()).feet2());
        // 城内原阶梯沿用真实楼梯构件；半砖坡度约束覆盖所有新路列及其只读门阶接缝。
        for(var c:body.values())for(var d:new int[][]{{1,0},{-1,0},{0,1},{0,-1}}){long key=RoadPlan.Cell.key(c.x()+d[0],c.z()+d[1]);var n=body.getOrDefault(key,gates.get(key));if(n!=null)assertTrue(Math.abs(n.feet2()-c.feet2())<=1,c+" -> "+n);}
        var layout=RoadLayout.from(world,rules,result);layout.requireIdentity(world,rules);
        var encoded=RoadLayout.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE,layout).getOrThrow();
        var read=RoadLayout.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE,encoded).getOrThrow();read.requireIdentity(world,rules);assertEquals(layout.hash(),read.hash());assertEquals(result.hubs(),read.hubs());
        var search=com.example.yuanxian.worldplan.mine.StarterMinePlanner.search(world,read,world.rules().starterMine);
        var mine=search.layout().orElseThrow(()->new AssertionError(search.rejections()));mine.requireIdentity(world,read,world.rules().starterMine);
        var report=Map.of("seed",input.get("seed").getAsLong(),"hubs",result.hubs(),"carriage_columns",body.size(),"layout_hash",layout.hash(),"starter_mine",mine.manifest());
        Path out=Path.of("build/reports/road-junction-replay-"+input.get("seed").getAsLong()+".json");Files.createDirectories(out.getParent());Files.writeString(out,new GsonBuilder().setPrettyPrinting().create().toJson(report));
    }

    private static WorldPlanRules worldRules(JsonObject input) throws Exception {
        if (input.has("rules")) return new WorldPlanRules(input.get("rules").getAsString());
        try (var stream = RoadJunctionReplayTest.class.getResourceAsStream(WorldPlanRules.RESOURCE)) {
            assertNotNull(stream);
            return new WorldPlanRules(new String(stream.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
        }
    }
}
