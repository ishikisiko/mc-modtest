package com.example.yuanxian.worldplan.roads;

import com.example.yuanxian.worldplan.roads.RoadJunctionPlanner.Hub;
import com.example.yuanxian.worldplan.roads.RoadPlan.Cell;
import com.example.yuanxian.worldplan.roads.RoadPlan.Fixture;
import net.minecraft.core.Direction;

import java.util.*;

/** 由已铺设的中线计算路标。宗门支路的末点是接路点，不能把其所属州误认成末点处的城市。 */
final class RoadDirections {
    // 从北顺时针，斜向也有独立木牌。
    static final List<String> HEADINGS = List.of("北", "东北", "东", "东南", "南", "西南", "西", "西北");

    record Exit(int x, int z, int bearing) {}
    record Target(String id, boolean sect, int distance) {}
    record Line(Exit exit, List<Target> targets) {}
    record Guide(int mask, List<Line> lines) {
        /** 每段木柱容纳两对相反方向的木牌，直向和斜向错开高度。 */
        int arms(int part) {
            int shifted = mask >> ((part - 1) * 2);
            return (shifted & 3) | ((shifted >> 2) & 12);
        }
    }

    private record End(String id, boolean sect, int approach) {}
    private record Visit(Vertex vertex, double distance, Exit exit) {}

    private static final class Vertex {
        final int x2, z2;
        final List<Vertex> edges = new ArrayList<>(2);
        End end;
        double distance;

        Vertex(int x2, int z2) {
            this.x2 = x2;
            this.z2 = z2;
        }

        void connect(Vertex other) {
            if (this == other || edges.contains(other)) return;
            edges.add(other);
            other.edges.add(this);
        }
    }

    private final Map<Long, Vertex> vertices = new HashMap<>();

    private Vertex vertex(int x2, int z2) {
        return vertices.computeIfAbsent(Cell.key(x2, z2), k -> new Vertex(x2, z2));
    }

    RoadDirections(List<RoadLayout.Route> routes, RoadRules rules) {
        for (var route : routes) {
            var line = route.points();
            var first = line.getFirst();
            var previous = vertex(first.x() * 2, first.z() * 2);
            boolean sect = !route.sectSite.isEmpty();
            previous.end = sect ? new End(route.from, true, route.width / 2 + 1) : city(route.from, rules);
            for (int i = 1; i < line.size(); i++) {
                var point = line.get(i);
                var next = vertex(point.x() * 2, point.z() * 2);
                // X 岔的两条中线可能在四格之间相交。以半格为键，两个方向共用同一个交点。
                if (next.x2 != previous.x2 && next.z2 != previous.z2) {
                    var crossing = vertex((previous.x2 + next.x2) / 2, (previous.z2 + next.z2) / 2);
                    previous.connect(crossing);
                    previous = crossing;
                }
                previous.connect(next);
                previous = next;
            }
            if (!sect) previous.end = city(route.to, rules);
        }
    }

    private static End city(String id, RoadRules rules) {
        var frame = RoadPortGeometry.frame(rules.ports.get(id), 0, 0, 0, rules.width, rules.gridStep);
        return new End(id, false, rules.width / 2 + frame.insideRows());
    }

    /** 只在构造不可变布局时建图一次。缓存中保留出口及里程，宗门名称在读牌时按当前命簿解析。 */
    static Map<Long, Guide> index(List<RoadLayout.Route> routes, List<Hub> hubs, RoadRules rules,
                                  RoadStairPlanner.Treads road) {
        RoadDirections graph = null;
        var guides = new HashMap<Long, Guide>();
        for (var hub : hubs) {
            var posts = new HashSet<Long>();
            for (var p : hub.pad()) for (var side : Direction.Plane.HORIZONTAL) {
                var c = road.at(p.x() + side.getStepX(), p.z() + side.getStepZ());
                if (c != null && c.fixture() == Fixture.SIGNPOST) posts.add(c.key());
            }
            if (posts.isEmpty()) continue;
            if (graph == null) graph = new RoadDirections(routes, rules);
            var guide = graph.guide(hub);
            for (long post : posts) guides.putIfAbsent(post, guide);
        }
        return Map.copyOf(guides);
    }

    Guide guide(Hub hub) {
        var interior = new HashSet<Long>();
        for (var cell : hub.profile()) interior.add(cell.key());
        Vertex origin = null;
        double best = Double.POSITIVE_INFINITY;
        for (var v : vertices.values()) {
            v.distance = Double.POSITIVE_INFINITY;
            if (v.edges.size() < 3 || !interior.contains(Cell.key(v.x2 >> 1, v.z2 >> 1))) continue;
            double d = Math.hypot(v.x2 - 2 * hub.x(), v.z2 - 2 * hub.z());
            if (d < best || d == best && Cell.key(v.x2, v.z2) < Cell.key(origin.x2, origin.z2)) {
                origin = v;
                best = d;
            }
        }
        if (origin == null) throw new IllegalArgumentException("指路牌找不到交汇中线：" + hub.x() + "," + hub.z());
        var queue = new PriorityQueue<>(Comparator.comparingDouble(Visit::distance)
                .thenComparingInt(v -> v.vertex.x2).thenComparingInt(v -> v.vertex.z2));
        var destinations = new TreeMap<Exit, Map<Boolean, Target>>(Comparator.comparingInt(Exit::bearing)
                .thenComparingInt(Exit::x).thenComparingInt(Exit::z));
        origin.distance = 0;
        queue.add(new Visit(origin, 0, null));
        while (!queue.isEmpty()) {
            var visit = queue.remove();
            var from = visit.vertex;
            if (visit.distance > from.distance) continue;
            var end = from.end;
            if (end != null && visit.exit != null) {
                var target = new Target(end.id, end.sect, (int)Math.round(visit.distance + end.approach));
                destinations.computeIfAbsent(visit.exit, k -> new TreeMap<>()).merge(end.sect, target,
                        (a, b) -> a.distance <= b.distance ? a : b);
            }
            for (var next : from.edges) {
                int dx = next.x2 - from.x2, dz = next.z2 - from.z2;
                double distance = visit.distance + StrictMath.hypot(dx, dz) / 2;
                if (distance >= next.distance) continue;
                var exit = visit.exit;
                // 以走出该台地时的道路朝向指路；后续拐弯不改变牌面的方向。
                if (exit == null && (next.x2 & 1) == 0 && (next.z2 & 1) == 0
                        && (next.end != null || !interior.contains(Cell.key(next.x2 / 2, next.z2 / 2)))) {
                    int bearing = Math.floorMod((int)Math.round(StrictMath.atan2(dx, -dz) * 4 / Math.PI), 8);
                    exit = new Exit(next.x2 / 2, next.z2 / 2, bearing);
                }
                next.distance = distance;
                queue.add(new Visit(next, distance, exit));
            }
        }
        int mask = 0;
        var lines = new ArrayList<Line>();
        for (var entry : destinations.entrySet()) {
            mask |= 1 << entry.getKey().bearing;
            lines.add(new Line(entry.getKey(), List.copyOf(entry.getValue().values())));
        }
        return new Guide(mask, List.copyOf(lines));
    }
}
