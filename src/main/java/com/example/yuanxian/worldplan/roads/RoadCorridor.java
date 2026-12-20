package com.example.yuanxian.worldplan.roads;

import com.example.yuanxian.worldplan.WorldPlan;
import com.example.yuanxian.worldplan.roads.RoadAStar.Point;
import com.example.yuanxian.worldplan.roads.RoadPlan.Cell;
import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.*;
import java.util.concurrent.CancellationException;

/**
 * 先在已留出转向间隙的地块间接通两端。只问该列可否施工，不采地高、不消耗贴地寻路预算。
 * 关隘是显式端点。地形勘测只能在两个接头之间换线，原线始终可用。
 */
final class RoadCorridor {
    private record Visit(Point position, Visit parent, double distance, double score) {}
    private static final Comparator<Visit> ORDER = Comparator.comparingDouble(Visit::score)
            .thenComparingInt(v -> v.position.x()).thenComparingInt(v -> v.position.z());
    private final WorldPlan world;
    private final RoadRules rules;
    private final String from, to;
    private final int clearance;
    private final Long2ByteOpenHashMap permissions = new Long2ByteOpenHashMap();

    RoadCorridor(WorldPlan world, RoadRules rules, String from, String to, int width) {
        this.world = world;
        this.rules = rules;
        this.from = from;
        this.to = to;
        clearance = width / 2 + rules.style.curbWidth();
    }

    private boolean inRegion(int x, int z) {
        var region = world.coreRegionAt(x, z).orElse(null);
        return region != null && (region.id().equals(from) || region.id().equals(to))
                && WorldRoadPlanner.legalBorderCrossing(world, rules, from, to, x, z);
    }

    // 公共段在全部保护框之外，城门和山门内部的接坡单独核对。整幅带石缘通过后才接受。
    boolean fits(Point p) {
        if (world.graph().geometry().reserved(p.x(), p.z(), clearance)) return false;
        for (int x = p.x() - clearance; x <= p.x() + clearance; x++) {
            for (int z = p.z() - clearance; z <= p.z() + clearance; z++) {
                long key = Cell.key(x, z);
                byte permission = permissions.get(key);
                if (permission == 0) {
                    permission = (byte) (inRegion(x, z) ? 1 : -1);
                    permissions.put(key, permission);
                }
                if (permission < 0) return false;
            }
        }
        return true;
    }

    List<Point> reserve(Point start, Point end) {
        if (!fits(start) || !fits(end))
            throw new IllegalStateException("预留接头被占用：" + from + "—" + to + " " + start + " → " + end);
        var straight = RoadGeometry.densify(List.of(start, end));
        if (straight.stream().allMatch(this::fits)) return straight;
        // 粗网格先绕保护框，边界附近才需要细分。格点受实际州域限制，每个格点只关闭一次。
        for (int step = rules.gridStep * 2; step > 0; step /= 2) {
            var path = detour(start, end, step);
            if (!path.isEmpty()) return path;
        }
        throw new IllegalStateException("地块预留没有留出连续路幅：" + from + "—" + to + " " + start + " → " + end);
    }

    private List<Point> detour(Point start, Point end, int step) {
        var queue = new PriorityQueue<>(ORDER);
        var best = new Long2ObjectOpenHashMap<Visit>();
        var first = new Visit(start, null, 0, 0);
        best.put(Cell.key(start.x(), start.z()), first);
        queue.add(first);
        while (!queue.isEmpty()) {
            if (Thread.currentThread().isInterrupted()) throw new CancellationException();
            var visit = queue.remove();
            var p = visit.position;
            if (best.get(Cell.key(p.x(), p.z())) != visit) continue;
            if (Math.max(Math.abs(p.x() - end.x()), Math.abs(p.z() - end.z())) <= step
                    && clear(p, end)) {
                var path = new ArrayList<Point>();
                path.add(end);
                for (var v = visit; v != null; v = v.parent) path.add(v.position);
                Collections.reverse(path);
                return RoadGeometry.densify(path);
            }
            for (int dx = -step; dx <= step; dx += step) for (int dz = -step; dz <= step; dz += step) {
                if (dx == 0 && dz == 0) continue;
                var next = new Point(p.x() + dx, p.z() + dz);
                long key = Cell.key(next.x(), next.z());
                double distance = visit.distance + StrictMath.hypot(dx, dz);
                var old = best.get(key);
                if (old != null && old.distance <= distance) continue;
                if (!clear(p, next)) continue;
                double estimate = StrictMath.hypot(next.x() - end.x(), next.z() - end.z());
                var entry = new Visit(next, visit, distance, distance + estimate * rules.cost.heuristicMultiplier());
                best.put(key, entry);
                queue.add(entry);
            }
        }
        return List.of();
    }

    private boolean clear(Point a, Point b) {
        if (!fits(b)) return false;
        int n = Math.max(Math.abs(b.x() - a.x()), Math.abs(b.z() - a.z()));
        for (int i = 1; i < n; i++) {
            double t = i / (double)n;
            var p = new Point((int)Math.round(a.x() + t * (b.x() - a.x())), (int)Math.round(a.z() + t * (b.z() - a.z())));
            if (!fits(p)) return false;
        }
        return true;
    }

    /** 两侧山肩都勘测。累计爬降、水深、急坡和步行长度共同决定是否值得绕行。 */
    List<Point> contour(List<Point> reserved, Set<Point> fixed) {
        var result = new ArrayList<Point>();
        result.add(reserved.getFirst());
        int begin = 0;
        for (int i = 1; i < reserved.size(); i++) {
            if (i - begin < rules.engineering.contourLength() && i < reserved.size() - 1 && !fixed.contains(reserved.get(i))) continue;
            var original = reserved.subList(begin, i + 1);
            var chosen = improve(original);
            result.addAll(chosen.subList(1, chosen.size()));
            begin = i;
        }
        // 两段换线不能相互折回。保留整条原通道和全部已接入的岔口。
        return new HashSet<>(result).size() == result.size() ? result : reserved;
    }

    private List<Point> improve(List<Point> original) {
        if (Thread.currentThread().isInterrupted()) throw new CancellationException();
        if (original.size() <= rules.engineering.surveyStep() * 2) return original;
        var first = original.getFirst();
        var last = original.getLast();
        double dx = last.x() - first.x(), dz = last.z() - first.z();
        double length = StrictMath.hypot(dx, dz);
        if (length < rules.engineering.surveyStep()) return original;
        var best = original;
        double bestCost = cost(original);
        for (int offset : rules.engineering.contourOffsets()) for (int side : new int[]{1, -1}) {
            // 两个折点把一段路平移到山肩。低处的桥头和较高的山脊有同样的入选机会。
            int sx = (int)Math.round(-dz / length * offset * side);
            int sz = (int)Math.round(dx / length * offset * side);
            var a = new Point(first.x() + (int)Math.round(dx / 3) + sx, first.z() + (int)Math.round(dz / 3) + sz);
            var b = new Point(last.x() - (int)Math.round(dx / 3) + sx, last.z() - (int)Math.round(dz / 3) + sz);
            var candidate = RoadGeometry.densify(List.of(first, a, b, last));
            double cost = cost(candidate);
            if (cost < bestCost && candidate.stream().allMatch(this::fits)) {
                best = candidate;
                bestCost = cost;
            }
        }
        return best;
    }

    private double cost(List<Point> line) {
        var cost = rules.cost;
        int sea = world.rules().seaLevel;
        var previous = line.getFirst();
        int y = Math.max(sea + 1, world.surfaceY(previous.x(), previous.z()));
        double total = 0;
        for (int at = 0; at < line.size() - 1;) {
            at = Math.min(line.size() - 1, at + rules.engineering.surveyStep());
            var next = line.get(at);
            double distance = StrictMath.hypot(next.x() - previous.x(), next.z() - previous.z());
            int ground = world.surfaceY(next.x(), next.z());
            int target = Math.max(sea + 1, ground);
            int rise = Math.abs(target - y);
            total += cost.orthogonal() * distance + cost.elevation() * (rise + Math.max(0, 2 * rise - distance))
                    + cost.water() * Math.min(rules.bridgeCostDepth, Math.max(0, sea - ground));
            previous = next;
            y = target;
        }
        return total;
    }
}
