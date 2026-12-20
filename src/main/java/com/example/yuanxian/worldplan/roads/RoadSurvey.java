package com.example.yuanxian.worldplan.roads;

import com.example.yuanxian.region.runtime.SectSite;
import com.example.yuanxian.worldplan.WorldPlan;
import com.example.yuanxian.worldplan.roads.RoadAStar.Point;
import com.example.yuanxian.worldplan.roads.WorldRoadPlanner.Exit;
import com.example.yuanxian.worldplan.roads.RoadPlan.Cell;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.minecraft.core.Direction;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Function;

/** 施工前的水平路权。地形优化只读种子和冻结规划，按州序收集结果，与工作线程完成顺序无关。 */
final class RoadSurvey implements AutoCloseable {
    record Link(Exit departure, Exit arrival, String region, int width, List<Point> path, boolean reserved,
                List<RoadTower> towers) {
        Link(Exit departure, Exit arrival, String region, int width, List<Point> path, boolean reserved) {
            this(departure, arrival, region, width, path, reserved, List.of());
        }
        Link { path = List.copyOf(path); towers = List.copyOf(towers); }
        String from() { return departure.region(); }
        String to() { return arrival == null ? region : arrival.region(); }
        Link withPath(List<Point> replacement) {
            return new Link(departure, arrival, region, width, replacement, reserved);
        }
    }

    private final WorldPlan world;
    private final RoadRules rules;
    private final ExecutorService workers;
    private final Map<String, Exit> exits = new LinkedHashMap<>();
    private final Set<Point> fixed = new HashSet<>();

    RoadSurvey(WorldPlan world, RoadRules rules, int parallelism) {
        this.world = world;
        this.rules = rules;
        for (var city : world.cities()) exits.put(city.regionId(), WorldRoadPlanner.exit(world, rules, city.regionId()));
        for (var site : world.sectSites()) exits.put(site.id(), SectRoadPlanner.exit(world, rules, site));
        workers = Executors.newFixedThreadPool(parallelism,
                Thread.ofPlatform().daemon().name("Yuanxian-RoadSurvey-", 1).factory());
    }

    static Point hub(Exit exit) { return exit.frame().outside(exit.frame().escapeDistance()); }

    List<Link> reserve() {
        var borders = RoadNetworkPlanner.progressionBorders(world);
        var trunks = map(borders, this::crossing);
        for (var border : borders) if (border.gate()) fixed.add(pass(border));
        // 每个山门先有一个独立的主干接头。创宗位不依赖另一条尚未施工的支路。
        var spurs = map(world.sectSites(), site -> spur(site, trunks));
        for (var branch : spurs) fixed.add(branch.path.getLast());
        var network = new ArrayList<>(trunks);
        network.addAll(spurs);
        return List.copyOf(network);
    }

    List<Link> followTerrain(List<Link> base) {
        var selected = map(base, link -> {
            var corridor = new RoadCorridor(world, rules, link.region, link.to(), link.width);
            return link.withPath(corridor.contour(link.path, fixed));
        });
        // 门外专用带之外，主路和支路也可就地换层。已经有别的路通过的断面不占用。
        var owners = new Long2IntOpenHashMap();
        for (int i = 0; i < selected.size(); i++) {
            var link = selected.get(i);
            int r = link.width / 2 + rules.style.curbWidth();
            for (var p : link.path) for (int x = p.x() - r; x <= p.x() + r; x++)
                for (int z = p.z() - r; z <= p.z() + r; z++) {
                    long key = Cell.key(x,z);
                    int old = owners.putIfAbsent(key, i + 1);
                    if (old != 0 && old != i + 1) owners.put(key, -1);
                }
        }
        var refined = new ArrayList<Link>();
        for (int i = 0; i < selected.size(); i++) refined.add(cliffs(selected.get(i), i + 1, owners));
        return List.copyOf(refined);
    }

    private Link cliffs(Link link, int owner, Long2IntOpenHashMap owners) {
        var points = link.path;
        int width = link.width;
        int span = 3 * width + 3;
        int run = rules.engineering.flightRun();
        var path = new ArrayList<Point>();
        var towers = new ArrayList<RoadTower>();
        for (int i = 0; i < points.size(); i++) {
            var a = points.get(i);
            path.add(a);
            if (i < width || i + span + width >= points.size()) continue;
            var b = points.get(i + span);
            int dx = b.x() - a.x(), dz = b.z() - a.z();
            if (Math.abs(dx) + Math.abs(dz) != span || dx != 0 && dz != 0) continue;
            int base = Math.max(world.rules().seaLevel + 1, world.surfaceY(a.x(), a.z()));
            int change = Math.max(world.rules().seaLevel + 1, world.surfaceY(b.x(), b.z())) - base;
            if (2 * Math.abs(change) <= span + 2 * rules.maxEarthwork) continue;
            var along = Direction.fromDelta(Integer.signum(dx), 0, Integer.signum(dz));
            int offset = 2 + width / 2;
            int rise = Math.min(rules.engineering.towerRise(), Math.abs(change) / run * run);
            if (rise == 0) continue;
            var tower = new RoadTower(a.x() + along.getStepX() * offset, a.z() + along.getStepZ() * offset,
                    along, width, run, base, base + Integer.signum(change) * rise, rise >= rules.engineering.liftMinRise());
            if (!free(tower, link, i, i + span, owner, owners)) continue;
            tower.columns(c -> owners.put(c.key(), -1));
            towers.add(tower);
            i += span - 1;
        }
        return towers.isEmpty() ? link : new Link(link.departure, link.arrival, link.region, width, path, link.reserved, towers);
    }

    private boolean free(RoadTower t, Link link, int first, int last, int owner, Long2IntOpenHashMap owners) {
        for (int i = first; i <= last; i++) {
            var p = link.path.get(i);
            if (fixed.contains(p) || t.v(p.x(), p.z()) != 0) return false;
        }
        int r = link.width / 2;
        for (int i = 0; i < link.path.size(); i++) {
            if (i >= first && i <= last) continue;
            var p = link.path.get(i);
            int u = t.u(p.x(), p.z()), v = t.v(p.x(), p.z());
            if (u >= -1 - r && u <= t.right() + r && v >= t.front() - 5 - r && v <= t.back() + r) return false;
        }
        for (int u = -1; u <= t.right(); u++) for (int v = t.front() - 5; v <= t.back(); v++) {
            var p = t.at(u, v);
            int existing = owners.get(Cell.key(p.x(), p.z()));
            if (existing != 0 && existing != owner || world.graph().geometry().reserved(p.x(), p.z(), 0)
                    || !WorldRoadPlanner.columnAllowed(world, rules, link.from(), link.to(), p.x(), p.z())) return false;
        }
        return true;
    }

    private Point pass(WorldPlan.Border border) {
        var midpoint = border.crossing();
        var point = world.geometry().unwarp(midpoint.x(), midpoint.z());
        return new Point((int)Math.round(point[0]), (int)Math.round(point[1]));
    }

    private Link crossing(WorldPlan.Border border) {
        var a = exits.get(border.a());
        var b = exits.get(border.b());
        var corridor = new RoadCorridor(world, rules, border.a(), border.b(), rules.width);
        if (!border.gate()) return new Link(a, b, border.a(), rules.width,
                corridor.reserve(hub(a), hub(b)), false);
        var pass = pass(border);
        var path = new ArrayList<>(corridor.reserve(hub(a), pass));
        path.removeLast();
        path.addAll(corridor.reserve(pass, hub(b)));
        return new Link(a, b, border.a(), rules.width, path, false);
    }

    private Link spur(SectSite site, List<Link> trunks) {
        var gate = exits.get(site.id());
        var start = hub(gate);
        var corridor = new RoadCorridor(world, rules, site.regionId(), site.regionId(), rules.sectSpurs.width());
        Point nearest = null;
        long best = Long.MAX_VALUE;
        for (var trunk : trunks) {
            if (!trunk.from().equals(site.regionId()) && !trunk.to().equals(site.regionId())) continue;
            for (var p : trunk.path) {
                long dx = p.x() - start.x(), dz = p.z() - start.z();
                long distance = dx * dx + dz * dz;
                if (distance < best && corridor.fits(p)) {
                    nearest = p;
                    best = distance;
                }
            }
        }
        if (nearest == null) throw new IllegalStateException("主干没有同州接头：" + site.id());
        return new Link(gate, null, site.regionId(), rules.sectSpurs.width(),
                corridor.reserve(start, nearest), site.foundingOnly());
    }

    <T, R> List<R> map(List<T> inputs, Function<T, R> task) {
        var pending = new ArrayList<Future<R>>();
        for (var input : inputs) pending.add(workers.submit(() -> task.apply(input)));
        try {
            var results = new ArrayList<R>();
            for (var job : pending) results.add(job.get());
            return List.copyOf(results);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new CancellationException("道路勘测已取消");
        } catch (ExecutionException e) {
            if (e.getCause() instanceof RuntimeException failure) throw failure;
            if (e.getCause() instanceof Error error) throw error;
            throw new IllegalStateException(e.getCause());
        }
    }

    @Override public void close() { workers.shutdownNow(); }
}
