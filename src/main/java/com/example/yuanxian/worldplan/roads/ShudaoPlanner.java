package com.example.yuanxian.worldplan.roads;

import com.example.yuanxian.worldplan.WorldPlan;
import com.example.yuanxian.worldplan.roads.RoadNetworkPlanner.Progress;
import com.example.yuanxian.worldplan.roads.RoadPlan.Cell;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.*;
import java.util.concurrent.CancellationException;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** 世界生成入口：先解出完整工程路网，再尝试顺山改线和扩建路口。只为最终布局生成一次施工列。 */
final class ShudaoPlanner {
    private static final Logger LOG = LoggerFactory.getLogger(ShudaoPlanner.class);

    private ShudaoPlanner() {}

    static RoadNetworkPlanner.Result plan(WorldPlan world, RoadRules rules, Consumer<Progress> progress,
                                          boolean optimize, int workers) {
        int required = world.cities().size() - 1 + world.sectSites().size();
        if (required > rules.maxRoutes) throw new IllegalArgumentException("必经道路超过路线预算");
        long start = System.nanoTime();
        progress.accept(new Progress("reserving", "", "", 0, required));
        RoadFoundation foundation;
        try (var survey = new RoadSurvey(world, rules, workers)) {
            var base = survey.reserve();
            boolean datum = false;
            try {
                foundation = RoadFoundation.fit(world, rules, survey, base, false, false);
            } catch (RoadGrade.Conflict conflict) {
                datum = true;
                LOG.info("相邻门槛改用独立阶楼接入公共标高：{}", conflict.getMessage());
                foundation = RoadFoundation.fit(world, rules, survey, base, true, false);
            }
            LOG.info("官道工程通道已接通：开档 {} 段，预留 {} 段，阶楼 {} 座，勘测线程 {}，用时 {} ms",
                    foundation.routes().size(), foundation.founding().size(), foundation.towers().size(),
                    workers, (System.nanoTime() - start) / 1_000_000);
            if (optimize) {
                progress.accept(new Progress("contours", "", "", required, required));
                var improved = survey.followTerrain(base);
                if (!improved.equals(base) || !foundation.towers().isEmpty()) {
                    try {
                        foundation = RoadFoundation.fit(world, rules, survey, improved, datum, true);
                    } catch (RoadGrade.Conflict | RoadFoundation.Unavailable conflict) {
                        LOG.info("保留已验证的工程通道，山腰改线未采用：{}", conflict.getMessage());
                    }
                }
            }
        }
        if (Thread.currentThread().isInterrupted()) throw new CancellationException();
        progress.accept(new Progress("merging", "", "", required, required));
        var result = wonder(world, rules, foundation).orElse(null);
        if (result == null) result = finish(world, rules, foundation);
        LOG.info("山路施工图就绪：{} 列，{} 座阶楼，{} 处升降台，规划用时 {} ms", result.cells().size(),
                result.towers().size(), result.towers().stream().filter(RoadTower::lift).count(),
                (System.nanoTime() - start) / 1_000_000);
        progress.accept(new Progress("complete", "", "", required, required));
        return result;
    }

    /** 加入通天之阶山路后重走一遍完整校验，任何一步不合格都退回没有这条路的路网。 */
    private static Optional<RoadNetworkPlanner.Result> wonder(WorldPlan world, RoadRules rules, RoadFoundation base) {
        try {
            var joined = HeavenStairRoad.join(world, rules, base);
            if (joined.isEmpty()) {
                if (world.heavenStair().isPresent()) LOG.warn("通天之阶没有接上官道，seed={}", world.seed());
                return Optional.empty();
            }
            var result = finish(world, rules, joined.get());
            RoadLayout.from(world, rules, result).requireIdentity(world, rules);
            return Optional.of(result);
        } catch (CancellationException cancelled) {
            throw cancelled;
        } catch (IllegalArgumentException | IllegalStateException failure) {
            LOG.warn("通天之阶山路未通过全网校验，seed={}：{}", world.seed(), failure.getMessage());
            return Optional.empty();
        }
    }

    private static RoadJunctionPlanner.Result plazas(WorldPlan world, RoadRules rules, RoadFoundation plan,
                                                      LongOpenHashSet structures) {
        var original = RoadFoundation.carriage(plan.routes());
        var permission = RoadJunctionPlanner.permission(world, rules);
        try {
            return RoadJunctionPlanner.prepare(plan.routes(), plan.fixed(), rules, (x, z) -> {
                var c = original.get(Cell.key(x, z));
                // 桥面上的路口沿用已解出的桥面范围，不拿谷底当作铺装平台。
                int ground = Math.max(world.rules().seaLevel + 1, world.surfaceY(x, z));
                return c != null && Math.abs(c.feet2() - 2 * ground) > 2 * rules.maxEarthwork
                        ? Math.floorDiv(c.feet2(), 2) : ground;
            }, (route, x, z) -> !structures.contains(Cell.key(x, z)) && permission.permits(route, x, z), true);
        } catch (RoadJunctionPlanner.Failure failure) {
            LOG.info("保留原有齐平岔路，不扩建冲突的路口广场：{}", failure.getMessage());
            return new RoadJunctionPlanner.Result(plan.routes(), List.of());
        }
    }

    private static RoadNetworkPlanner.Result finish(WorldPlan world, RoadRules rules, RoadFoundation plan) {
        var structures = new LongOpenHashSet();
        for (var tower : plan.towers()) tower.columns(c -> structures.add(c.key()));
        for (var group : plan.foundingTowers().values()) for (var tower : group)
            tower.columns(c -> structures.add(c.key()));
        var junctions = plazas(world, rules, plan, structures);
        var owners = new HashMap<Long, RoadPlan>();
        var gates = new LinkedHashMap<Long, Cell>();
        var fixed = new LongOpenHashSet();
        var protectedTreads = new ArrayList<>(plan.fixed());
        for (var c : protectedTreads) fixed.add(c.key());
        for (var route : plan.founding()) for (var c : route.cells()) fixed.add(c.key());
        for (var hub : junctions.hubs()) {
            for (var c : hub.profile()) fixed.add(c.key());
            for (var connector : hub.connectors()) {
                for (int i = 0; i < connector.steps(); i++) for (int side : new int[]{-1, 1}) {
                    var p = connector.flank(i, side);
                    fixed.add(Cell.key(p.x(), p.z()));
                }
            }
        }
        for (var route : junctions.routes()) for (var c : route.cells()) {
            if (c.existing()) gates.putIfAbsent(c.key(), c);
            else if (c.band() < 2) owners.putIfAbsent(c.key(), route);
        }
        var body = RoadFoundation.carriage(junctions.routes());
        var styled = RoadOfficialStyle.shape(List.copyOf(body.values()), rules, world.rules().seaLevel, world::surfaceY,
                (source, x, z) -> {
                    var route = owners.get(source.key());
                    return !structures.contains(Cell.key(x, z))
                            && WorldRoadPlanner.columnAllowed(world, rules, route.from(), route.to(), x, z);
                }, rules.maxNetworkColumns - structures.size() - plan.founding().stream()
                        .mapToInt(p -> p.cells().size()).sum(), true);
        var paving = RoadNetworkGeometry.index(styled);
        for (var route : junctions.routes())
            RoadDiagonals.apply(paving, route.centerline(), route.width(), fixed, rules, world.rules().seaLevel, world::surfaceY);
        var served = new ArrayList<>(paving.values());
        served.addAll(gates.values());
        var guarded = new ArrayList<>(RoadGuardrailPlanner.applyNetwork(served,
                junctions.routes().stream().map(RoadPlan::centerline).toList(), rules.guard, rules.style.curbRise2(),
                world.rules().seaLevel, world::surfaceY));
        for (var tower : plan.towers()) tower.columns(guarded::add);
        guarded.sort(Comparator.comparingLong(Cell::chunk).thenComparingInt(Cell::x).thenComparingInt(Cell::z));
        return RoadNetworkPlanner.finishStyle(world, rules, junctions, guarded, List.of(), protectedTreads,
                plan.founding(), plan.towers(), plan.foundingTowers());
    }
}
