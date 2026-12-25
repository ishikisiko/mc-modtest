package com.example.yuanxian.worldplan.roads;

import com.example.yuanxian.worldplan.WorldPlan;
import com.example.yuanxian.worldplan.roads.RoadAStar.Point;
import com.example.yuanxian.worldplan.roads.RoadPlan.Cell;
import com.example.yuanxian.worldplan.wonder.HeavenStair;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.*;
import java.util.concurrent.CancellationException;

/** 登阶镇的镇口接到最近的官道。路网定好后再接，接不上就保留原路网，不影响建世界。 */
final class HeavenStairRoad {
    /** 镇口正前方留给山路转弯的范围。 */
    private static final int MOUTH = 14;

    private HeavenStairRoad() {}

    static WorldRoadPlanner.Exit exit(WorldPlan world, RoadRules rules) {
        var stair = world.heavenStair().orElseThrow(() -> new IllegalStateException("当前世界没有通天之阶"));
        var gate = stair.gate();
        int dx = stair.outwardX(), dz = stair.outwardZ();
        var frame = new RoadPortGeometry.Frame(gate.x(), gate.z(), gate.x() + dx, gate.z() + dz, dx, dz, 1,
                world.rules().heavenStair.clearance() + rules.gridStep * 2);
        var row = new ArrayList<Cell>();
        for (int i = -rules.width / 2; i <= rules.width / 2; i++)
            row.add(new Cell(gate.x() + frame.tx() * i, gate.z() + frame.tz() * i, gate.y() * 2, true));
        return new WorldRoadPlanner.Exit(HeavenStair.ID, frame, gate.y() * 2, row);
    }

    static boolean columnAllowed(WorldPlan world, RoadRules rules, int x, int z) {
        var stair = world.heavenStair().orElse(null);
        if (stair == null || stair.inside(x, z) || world.intersectsTowns(x, z, x, z) || world.intersectsSects(x, z, x, z)
                || !world.coreRegionAt(x, z).map(WorldPlan.Region::id).orElse("").equals(world.rules().heavenStair.region()))
            return false;
        for (var city : world.cities()) if (city.contains(x, z, city.margin())) return false;
        int pad = world.rules().spawnPadRadius;
        if (Math.abs((long)x - world.spawn().x()) <= pad && Math.abs((long)z - world.spawn().z()) <= pad) return false;
        for (var r : world.graph().geometry().reservations()) {
            if (x < r.minX() || x > r.maxX() || z < r.minZ() || z > r.maxZ()) continue;
            if (!r.id().equals(HeavenStair.ID)) return false;
            var gate = stair.gate();
            int along = (x - gate.x()) * stair.outwardX() + (z - gate.z()) * stair.outwardZ();
            int across = (x - gate.x()) * stair.outwardZ() - (z - gate.z()) * stair.outwardX();
            if (along < 1 || Math.abs(across) > MOUTH) return false;
        }
        return true;
    }

    static Optional<RoadFoundation> join(WorldPlan world, RoadRules rules, RoadFoundation base) {
        if (world.heavenStair().isEmpty() || base.routes().size() + base.founding().size() >= rules.maxRoutes)
            return Optional.empty();
        var log = org.slf4j.LoggerFactory.getLogger(HeavenStairRoad.class);
        var exit = exit(world, rules);
        var start = exit.frame().outside(rules.width / 2);
        var body = RoadFoundation.carriage(base.routes());
        var blocked = new LongOpenHashSet();
        for (var tower : base.towers()) tower.columns(c -> blocked.add(c.key()));
        for (var group : base.foundingTowers().values()) for (var tower : group) tower.columns(c -> blocked.add(c.key()));
        for (var road : base.founding()) for (var c : road.cells()) if (!body.containsKey(c.key())) blocked.add(c.key());
        var fixed = new Long2ObjectOpenHashMap<Cell>(body);
        for (var c : exit.existing()) fixed.put(c.key(), c);
        int spacing = rules.sectSpurs.targetSpacing();
        var candidates = new ArrayList<Point>();
        for (var route : base.routes()) for (int i = 0; i < route.centerline().size(); i += spacing / 4) {
            var p = route.centerline().get(i);
            if (body.containsKey(Cell.key(p.x(), p.z())) && !blocked.contains(Cell.key(p.x(), p.z()))
                    && columnAllowed(world, rules, p.x(), p.z())) candidates.add(p);
        }
        candidates.sort(Comparator.comparingDouble((Point p) -> StrictMath.hypot(p.x() - start.x(), p.z() - start.z()))
                .thenComparingInt(Point::x).thenComparingInt(Point::z));
        var budget = new RoadReplanner.Budget(rules.sectSpurs.maxExpansions(), rules.gradeReplans);
        var tried = new ArrayList<Point>();
        for (var end : candidates) {
            if (tried.size() == rules.sectSpurs.candidates() || budget.remainingExpansions() == 0) break;
            if (tried.stream().anyMatch(q -> StrictMath.hypot(end.x() - q.x(), end.z() - q.z()) < spacing)) continue;
            tried.add(end);
            try {
                var road = connect(world, rules, exit, start, end, fixed, blocked, List.copyOf(body.values()), budget);
                log.info("通天之阶山路就绪：接点 {}，长 {} 格", end, Math.round(road.horizontalLength()));
                var routes = new ArrayList<>(base.routes());
                routes.add(road);
                return Optional.of(new RoadFoundation(List.copyOf(routes), base.founding(), base.fixed(), base.towers(),
                        base.foundingTowers()));
            } catch (CancellationException cancelled) {
                throw cancelled;
            } catch (IllegalArgumentException | IllegalStateException failure) {
                log.info("通天之阶山路换接点，{} 不可用：{}", end, failure.getMessage());
            }
        }
        return Optional.empty();
    }

    private static RoadPlan connect(WorldPlan world, RoadRules rules, WorldRoadPlanner.Exit exit, Point start, Point end,
                                    Map<Long, Cell> fixed, LongOpenHashSet blocked, List<Cell> locked,
                                    RoadReplanner.Budget budget) {
        int margin = rules.sectSpurs.searchMargin();
        int feet = fixed.get(Cell.key(end.x(), end.z())).feet2();
        var field = new RoadTerrainField(world, rules, rules.width, fixed,
                Map.of(Cell.key(start.x(), start.z()), exit.feet2(), Cell.key(end.x(), end.z()), feet)) {
            @Override protected boolean permitsColumn(int x, int z, int ground) {
                return !blocked.contains(Cell.key(x, z)) && columnAllowed(world, rules, x, z);
            }
            @Override protected boolean inSearchArea(int x, int z) {
                return x >= Math.min(start.x(), end.x()) - margin && x <= Math.max(start.x(), end.x()) + margin
                        && z >= Math.min(start.z(), end.z()) - margin && z <= Math.max(start.z(), end.z()) + margin;
            }
        };
        var joins = new ArrayList<>(exit.existing());
        joins.add(new Cell(end.x(), end.z(), feet, false));
        return RoadReplanner.findVia(HeavenStair.NAME, List.of(start, end), field, rules.gridStep, budget, rules.cost, raw -> {
            var geometry = RoadGeometry.build(raw, rules.width, rules.smoothRadius, exit.feet2(), feet, field::height,
                    field::column, rules.maxEarthwork, rules.maxColumns, joins, rules.style.carriageLift2());
            var cells = new ArrayList<>(RoadNetworkGeometry.fit(geometry.cells(), locked, joins, field::height, rules.maxEarthwork));
            cells.addAll(exit.existing());
            String region = world.rules().heavenStair.region();
            return new RoadPlan(HeavenStair.ID, region, world.fingerprint(), rules.fingerprint, rules.width,
                    Map.of(HeavenStair.ID, rules.width, region, rules.width), List.of(), geometry.centerline(), cells);
        });
    }
}
