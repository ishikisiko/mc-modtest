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

        /** 从广场朝出口看，平行的两条路用左右区分，避免把坐标当成玩家的主要辨向手段。 */
        String direction(Exit exit) {
            String heading = HEADINGS.get(exit.bearing);
            var parallel = lines.stream().map(Line::exit).filter(e -> e.bearing == exit.bearing).toList();
            if (parallel.size() == 1) return heading;
            if (parallel.size() == 2) {
                var other = parallel.getFirst().equals(exit) ? parallel.getLast() : parallel.getFirst();
                double angle = exit.bearing * Math.PI / 4;
                long right = Math.round((exit.x - other.x) * Math.cos(angle) + (exit.z - other.z) * Math.sin(angle));
                if (right != 0) return "向" + heading + (right > 0 ? "走右路" : "走左路");
            }
            return heading + "（" + exit.x + "，" + exit.z + "）";
        }
    }

    private record End(String id, boolean sect, int approach) {}
    private record Visit(Vertex vertex, double distance) {}
    private static final Comparator<Visit> SHORTEST = Comparator.comparingDouble(Visit::distance)
            .thenComparingInt(v -> v.vertex.x2).thenComparingInt(v -> v.vertex.z2);

    private static final class Vertex {
        final int x2, z2;
        final List<Vertex> edges = new ArrayList<>(2);
        End end;
        double distance;
        int search;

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
    private final Map<Vertex, Map<Vertex, Integer>> transfers = new HashMap<>();
    private int search;

    private Vertex vertex(int x2, int z2) {
        return vertices.computeIfAbsent(Cell.key(x2, z2), k -> new Vertex(x2, z2));
    }

    RoadDirections(List<RoadLayout.Route> routes, RoadRules rules) {
        this(routes, rules, List.of());
    }

    RoadDirections(List<RoadLayout.Route> routes, RoadRules rules, List<RoadTower> towers) {
        for (var tower : towers) {
            var a = vertex(2 * tower.entry().x(), 2 * tower.entry().z());
            var b = vertex(2 * tower.exit().x(), 2 * tower.exit().z());
            transfers.computeIfAbsent(a, v -> new HashMap<>()).put(b, tower.walkingLength());
            transfers.computeIfAbsent(b, v -> new HashMap<>()).put(a, tower.walkingLength());
        }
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
                                  RoadStairPlanner.Treads road, List<RoadTower> towers) {
        RoadDirections graph = null;
        var guides = new HashMap<Long, Guide>();
        for (var hub : hubs) {
            var posts = new HashSet<Long>();
            for (var p : hub.pad()) for (var side : Direction.Plane.HORIZONTAL) {
                var c = road.at(p.x() + side.getStepX(), p.z() + side.getStepZ());
                if (c != null && c.fixture() == Fixture.SIGNPOST) posts.add(c.key());
            }
            if (posts.isEmpty()) continue;
            if (graph == null) graph = new RoadDirections(routes, rules, towers);
            var guide = graph.guide(hub);
            for (long post : posts) guides.putIfAbsent(post, guide);
        }
        return Map.copyOf(guides);
    }

    Guide guide(Hub hub) {
        var interior = new HashSet<Long>();
        for (var cell : hub.profile()) interior.add(cell.key());
        var origin = vertices.values().stream().filter(v -> v.edges.size() >= 3
                        && interior.contains(Cell.key(v.x2 >> 1, v.z2 >> 1)))
                .min(Comparator.comparingDouble((Vertex v) -> Math.hypot(v.x2 - 2 * hub.x(), v.z2 - 2 * hub.z()))
                        .thenComparingInt(v -> v.x2).thenComparingInt(v -> v.z2))
                .orElseThrow(() -> new IllegalArgumentException("指路牌找不到交汇中线：" + hub.x() + "," + hub.z()));

        // 先沿中心线找齐各个出口。两条支路可能绕过不同山坡再汇合，需要分别记录里程。
        var queue = begin(new Visit(origin, 0));
        var mouths = new ArrayList<Visit>();
        while (!queue.isEmpty()) {
            var visit = queue.remove();
            var v = visit.vertex;
            if (visit.distance > v.distance) continue;
            if (v != origin && (v.end != null || isOutside(v, interior))) {
                mouths.add(visit);
                continue;
            }
            for (var next : v.edges) relax(queue, visit, next);
        }
        int mask = 0;
        var lines = new ArrayList<Line>();
        for (var mouth : mouths) {
            var targets = nearest(mouth, interior);
            if (targets.isEmpty()) continue;
            var v = mouth.vertex;
            // 木牌朝向玩家在广场上看到的出口，避免用出界处恰好拐弯的单步来定向。
            int bearing = Math.floorMod((int)Math.round(StrictMath.atan2(v.x2 - origin.x2, origin.z2 - v.z2)
                    * 4 / Math.PI), 8);
            var exit = new Exit(v.x2 / 2, v.z2 / 2, bearing);
            mask |= 1 << bearing;
            lines.add(new Line(exit, targets));
        }
        lines.sort(Comparator.comparingInt((Line l) -> l.exit.bearing)
                .thenComparingInt(l -> l.exit.x).thenComparingInt(l -> l.exit.z));
        return new Guide(mask, List.copyOf(lines));
    }

    private static boolean isOutside(Vertex v, Set<Long> interior) {
        // 斜向边的半格交点只用于转向，等走到下一整格才判定是否离开广场。
        return (v.x2 & 1) == 0 && !interior.contains(Cell.key(v.x2 / 2, v.z2 / 2));
    }

    private List<Target> nearest(Visit mouth, Set<Long> interior) {
        var queue = begin(mouth);
        var found = new TreeMap<Boolean, Target>();
        while (!queue.isEmpty()) {
            var visit = queue.remove();
            var v = visit.vertex;
            if (visit.distance > v.distance) continue;
            var end = v.end;
            if (end != null) {
                var target = new Target(end.id, end.sect, (int)Math.round(visit.distance + end.approach));
                found.merge(end.sect, target, (a, b) -> a.distance <= b.distance ? a : b);
                continue;
            }
            if (found.size() == 2 && visit.distance > Math.max(found.get(false).distance, found.get(true).distance))
                break;
            for (var next : v.edges) {
                if ((next.x2 & 1) != 0 || isOutside(next, interior)) relax(queue, visit, next);
            }
        }
        return List.copyOf(found.values());
    }

    private PriorityQueue<Visit> begin(Visit start) {
        var queue = new PriorityQueue<>(SHORTEST);
        start.vertex.search = ++search;
        start.vertex.distance = start.distance;
        queue.add(start);
        return queue;
    }

    private void relax(PriorityQueue<Visit> queue, Visit visit, Vertex next) {
        var from = visit.vertex;
        var flight = transfers.getOrDefault(from, Map.of()).get(next);
        double distance = visit.distance + (flight == null
                ? StrictMath.hypot(next.x2 - from.x2, next.z2 - from.z2) / 2 : flight);
        if (next.search == search && distance >= next.distance) return;
        next.search = search;
        next.distance = distance;
        queue.add(new Visit(next, distance));
    }
}
