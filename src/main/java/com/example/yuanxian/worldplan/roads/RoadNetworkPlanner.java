package com.example.yuanxian.worldplan.roads;

import com.example.yuanxian.worldplan.WorldPlan;
import java.util.*;
import java.util.function.Consumer;

/** 以合法州界为候选边，逐条落地并锁定交汇标高，直至全部省城处于同一连通分量。 */
public final class RoadNetworkPlanner {
    static final class UnconnectedCities extends IllegalStateException {
        private UnconnectedCities(List<String> failures){super("八城未全通；"+String.join("；",failures));}
    }
    public record Result(List<RoadPlan> routes,List<RoadPlan.Cell> cells,List<RoadJunctionPlanner.Hub> hubs,
                         List<RoadPlan> foundingRoutes, List<RoadTower> towers, Map<String, List<RoadTower>> foundingTowers) {
        public Result(List<RoadPlan> routes, List<RoadPlan.Cell> cells, List<RoadJunctionPlanner.Hub> hubs,
                      List<RoadPlan> foundingRoutes) {
            this(routes, cells, hubs, foundingRoutes, List.of(), Map.of());
        }
        public Result(List<RoadPlan> routes,List<RoadPlan.Cell> cells){this(routes,cells,List.of());}
        public Result(List<RoadPlan> routes,List<RoadPlan.Cell> cells,List<RoadJunctionPlanner.Hub> hubs){
            this(routes,cells,hubs,List.of());
        }
        public Result {
            routes=List.copyOf(routes);cells=List.copyOf(cells);hubs=List.copyOf(hubs);foundingRoutes=List.copyOf(foundingRoutes);
            towers = List.copyOf(towers);
            foundingTowers = Map.copyOf(foundingTowers);
        }
    }
    public record Progress(String phase,String from,String to,int plannedRoutes,int requiredRoutes) {}
    private RoadNetworkPlanner() {}
    public static Result plan(WorldPlan world,RoadRules rules,List<RoadPlan> completed,List<RoadPlan.Cell> previous) {
        return plan(world,rules,completed,previous,p->{});
    }
    public static Result plan(WorldPlan world,RoadRules rules,List<RoadPlan> completed,List<RoadPlan.Cell> previous,Consumer<Progress> progress) {
        var regions=world.cities().stream().map(c->c.regionId()).sorted().toList();
        if(regions.size()!=world.regions().size()||!rules.ports.keySet().containsAll(regions))throw new IllegalStateException("全网缺少正式省城出口");
        if (completed.isEmpty() && previous.isEmpty()) {
            int workers = Math.clamp(Runtime.getRuntime().availableProcessors() - 1, 1, 4);
            return ShudaoPlanner.plan(world, rules, progress, !rules.engineering.contourOffsets().isEmpty(), workers);
        }
        Map<String,String> groups=new HashMap<>();regions.forEach(r->groups.put(r,r));
        List<RoadPlan> routes=new ArrayList<>(completed);List<RoadPlan.Cell> locked=new ArrayList<>(previous);
        for(var p:completed)if(rules.ports.containsKey(p.from())&&rules.ports.containsKey(p.to()))join(groups,p.from(),p.to());
        var candidates=progressionBorders(world);
        Map<String,CityRoadAccess> accesses=new LinkedHashMap<>();
        for(var region:regions) {
            progress.accept(new Progress("city_access",region,"",routes.size(),regions.size()-1));
            var access=CityRoadAccess.plan(world,rules,WorldRoadPlanner.exit(world,rules,region));
            accesses.put(region,access);
            org.slf4j.LoggerFactory.getLogger(RoadNetworkPlanner.class).info("公共接坡就绪：{}，外端 {}，展开 {}，改道 {}",region,access.hub(),access.expansions(),access.replans());
        }
        List<String> failures=new ArrayList<>();
        for(var edge:candidates) {
            if(Thread.currentThread().isInterrupted())throw new java.util.concurrent.CancellationException();
            if(root(groups,edge.a()).equals(root(groups,edge.b())))continue;
            progress.accept(new Progress("searching",edge.a(),edge.b(),routes.size(),regions.size()-1));
            org.slf4j.LoggerFactory.getLogger(RoadNetworkPlanner.class).info("规划官道路段：{}—{}",edge.a(),edge.b());
            try {
                var a=WorldRoadPlanner.exit(world,rules,edge.a());
                var b=WorldRoadPlanner.exit(world,rules,edge.b());
                var road=WorldRoadPlanner.plan(world,rules,a,b,List.of(),locked,accesses.get(edge.a()),accesses.get(edge.b()));
                routes.add(road);locked.addAll(road.cells());join(groups,edge.a(),edge.b());
                progress.accept(new Progress("searching",edge.a(),edge.b(),routes.size(),regions.size()-1));
                org.slf4j.LoggerFactory.getLogger(RoadNetworkPlanner.class).info("官道路段就绪：{}—{}，{} 列",edge.a(),edge.b(),road.cells().size());
                if(routes.size()>rules.maxRoutes)throw new IllegalStateException("全网路线数超出预算");
            } catch(java.util.concurrent.CancellationException e){throw e;}
            catch(IllegalArgumentException|IllegalStateException e){failures.add(edge.a()+"—"+edge.b()+"："+e.getMessage());org.slf4j.LoggerFactory.getLogger(RoadNetworkPlanner.class).warn("官道候选边失败：{}—{}：{}",edge.a(),edge.b(),e.getMessage());}
            if(regions.stream().map(r->root(groups,r)).distinct().count()==1)break;
        }
        if(regions.stream().map(r->root(groups,r)).distinct().count()!=1){progress.accept(new Progress("failed","","",routes.size(),regions.size()-1));throw new UnconnectedCities(failures);}
        return finish(world, rules, routes, locked, previous, accesses.values(), progress);
    }

    /** 从已经选好的主干和支路前缀继续规划，后加入的支路才允许改选接点。 */
    static Result finish(WorldPlan world, RoadRules rules, List<RoadPlan> routes, List<RoadPlan.Cell> locked,
            List<RoadPlan.Cell> previous, Collection<CityRoadAccess> accesses, Consumer<Progress> progress) {
        int required = world.cities().size() - 1 + world.sectSites().size();
        if(required>rules.maxRoutes)throw new IllegalStateException("宗门支路和官道总数超过声明预算");
        var junctions = joinSpurs(world, rules, routes, locked, previous, progress, required);
        var protectedTreads = new ArrayList<RoadPlan.Cell>(previous);
        for (var access : accesses) protectedTreads.addAll(access.cells());
        var diagonalProtected = new ArrayList<RoadPlan.Cell>(protectedTreads);
        for (var hub : junctions.hubs()) {
            diagonalProtected.addAll(hub.profile());
            for (var conn : hub.connectors()) {
                for (int step = 0; step < conn.steps(); step++) for (int side : new int[]{-1, 1}) {
                    var p = conn.flank(step, side);
                    diagonalProtected.add(new RoadPlan.Cell(p.x(), p.z(), hub.feet2(), false));
                }
            }
        }
        var built=RoadNetworkGeometry.merge(world,rules,junctions.routes(),previous,diagonalProtected);
        List<RoadPlan> founding=new ArrayList<>();
        for(var site:world.sectSites())if(site.foundingOnly()){
            progress.accept(new Progress("founding_spurs",site.id(),site.regionId(),routes.size()+founding.size(),required));
            // 每个候选都独立接入已校验的开档路网。
            founding.add(SectRoadPlanner.plan(world,rules,site,junctions.routes(),built));
        }
        var result = finishStyle(world,rules,junctions,built,previous,protectedTreads,founding,List.of(),Map.of());
        progress.accept(new Progress("complete","","",routes.size()+founding.size(),required));return result;
    }

    static Result finishStyle(WorldPlan world, RoadRules rules, RoadJunctionPlanner.Result junctions,
            List<RoadPlan.Cell> built, List<RoadPlan.Cell> previous, List<RoadPlan.Cell> protectedTreads,
            List<RoadPlan> founding, List<RoadTower> towers, Map<String, List<RoadTower>> foundingTowers) {
        var road = RoadNetworkGeometry.index(built);
        var fixed = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
        for (var cell : previous) fixed.add(cell.key());
        // 公共接坡和预留支路可以穿过齐平的框纹。只读地坪、旧路不变，楼梯和设施仍须避开整条接坡。
        RoadHubFinishes.inlay(road, junctions.hubs(), fixed, rules);
        for (var route : founding) protectedTreads.addAll(route.cells());
        for (var cell : protectedTreads) fixed.add(cell.key());
        java.util.function.ToIntBiFunction<Integer, Integer> ground =
                (x, z) -> Math.max(world.rules().seaLevel + 1, world.surfaceY(x, z));
        RoadStairPlanner.plan(road, junctions.routes(), junctions.hubs(), protectedTreads,
                rules.stairFlightLimit, rules.maxEarthwork, ground);
        RoadHubFinishes.furnish(road, junctions.hubs(), fixed, rules, ground);
        var result=new Result(junctions.routes(),List.copyOf(road.values()),junctions.hubs(),founding,towers,foundingTowers);
        org.slf4j.LoggerFactory.getLogger(RoadNetworkPlanner.class).info("道路枢纽就绪：{} 处，半径 {}—{} 格",junctions.hubs().size(),rules.junctions.minimumRadius(),rules.junctions.crossRadius());
        return result;
    }

    private static RoadJunctionPlanner.Result joinSpurs(WorldPlan world, RoadRules rules, List<RoadPlan> routes,
            List<RoadPlan.Cell> locked, List<RoadPlan.Cell> previous, Consumer<Progress> progress, int required) {
        int firstSpur = routes.size();
        Map<String, SectRoadPlanner.Search> searches = new HashMap<>();
        var log = org.slf4j.LoggerFactory.getLogger(RoadNetworkPlanner.class);
        while (true) {
            for (var site : world.builtSectSites()) {
                if (routes.stream().anyMatch(r -> r.from().equals(site.id()))) continue;
                progress.accept(new Progress("sect_spurs", site.id(), site.regionId(), routes.size(), required));
                var search = searches.computeIfAbsent(site.id(), key -> new SectRoadPlanner.Search(rules));
                var spur = SectRoadPlanner.plan(world, rules, site, routes, locked, search);
                routes.add(spur);
                locked.addAll(spur.cells());
                log.info("宗门支路就绪：{}，{} 列", site.id(), spur.cells().size());
            }
            progress.accept(new Progress("merging", "", "", routes.size(), required));
            try {
                return RoadJunctionPlanner.prepare(world, rules, routes, previous);
            } catch (RoadJunctionPlanner.Failure failure) {
                int index = failure.joiningRoute();
                if (index < firstSpur) throw failure;
                var spur = routes.get(index);
                var end = spur.centerline().getLast();
                if (!searches.get(spur.from()).rejectJunction(end, failure.getMessage())) throw failure;
                log.info("宗门支路 {} 改选接点，排除 {}。{}", spur.from(), end, failure.getMessage());

                // 后续支路可能接在这条路上，或按它的路面锁高。一起撤回，保留此前的全部路线和只读地坪。
                while (routes.size() > index) {
                    var removed = routes.removeLast();
                    if (routes.size() > index) searches.get(removed.from()).prefixChanged();
                    locked.subList(locked.size() - removed.cells().size(), locked.size()).clear();
                }
            }
        }
    }
    static List<WorldPlan.Border> progressionBorders(WorldPlan world) {
        var order=world.rules().progressionOrder;
        List<WorldPlan.Border> result=new ArrayList<>();
        for(int i=1;i<order.size();i++) {
            var pair=Set.of(order.get(i-1),order.get(i));
            result.add(world.borders().stream().filter(b->b.passable()&&Set.of(b.a(),b.b()).equals(pair))
                    .findFirst().orElseThrow(()->new IllegalStateException("连续州缺少通行边界："+pair)));
        }
        return List.copyOf(result);
    }
    private static String root(Map<String,String> groups,String r){String p=groups.get(r);if(p==null)throw new IllegalArgumentException("未知省城："+r);while(!p.equals(groups.get(p)))p=groups.get(p);return p;}
    private static void join(Map<String,String> groups,String a,String b){groups.put(root(groups,a),root(groups,b));}
}
