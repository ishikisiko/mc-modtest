package com.example.yuanxian.worldplan.roads;

import com.example.yuanxian.worldplan.WorldPlan;
import net.minecraft.core.Direction;
import java.util.*;
import java.util.function.ToIntBiFunction;
import static com.example.yuanxian.worldplan.roads.RoadPlan.Cell;
import static com.example.yuanxian.worldplan.roads.RoadAStar.Point;

/** 新路网先统一枢纽（平地单级削角平场，坡地可拓展多级错台广场），再拟合外围坡道；已有通行面与城门始终锁高。 */
public final class RoadJunctionPlanner {
    /** 单级平坦台地：矩形边界 + 四角统一削角 + 平台标高。 */
    public record Terrace(int minX, int maxX, int minZ, int maxZ, int cornerCut, int feet2) {
        public Terrace {
            if (minX > maxX || minZ > maxZ || cornerCut < 0)
                throw new IllegalArgumentException("枢纽台地尺寸不合法");
        }
        public boolean contains(int x, int z) {
            return x >= minX && x <= maxX && z >= minZ && z <= maxZ
                    && Math.min(x - minX, maxX - x) + Math.min(z - minZ, maxZ - z) >= cornerCut;
        }
        public List<Cell> cells() {
            var result = new ArrayList<Cell>();
            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    if (contains(x, z)) result.add(new Cell(x, z, feet2, false));
                }
            }
            return List.copyOf(result);
        }
        public Terrace withFeet2(int nextFeet2) {
            return nextFeet2 == feet2 ? this : new Terrace(minX, maxX, minZ, maxZ, cornerCut, nextFeet2);
        }
    }

    /** 相邻两级台地之间的垂直连接带；每排横断面锁为同一标高，偶数高差时交由楼梯规划器转为整排青石楼梯。 */
    public record Connector(int minX, int maxX, int minZ, int maxZ, Direction uphill) {
        public Connector {
            if (minX > maxX || minZ > maxZ || uphill == null || !uphill.getAxis().isHorizontal())
                throw new IllegalArgumentException("枢纽错台连接带不合法");
        }
        public int steps() {
            return uphill.getAxis() == Direction.Axis.X ? maxX - minX + 1 : maxZ - minZ + 1;
        }
        public int span() {
            return uphill.getAxis() == Direction.Axis.X ? maxZ - minZ + 1 : maxX - minX + 1;
        }
        /** 第 stepIndex 排（0 靠近低台，steps()-1 靠近高台）的所有格。 */
        public List<Point> row(int stepIndex) {
            var out = new ArrayList<Point>(span());
            if (uphill.getAxis() == Direction.Axis.X) {
                int x = uphill == Direction.EAST ? minX + stepIndex : maxX - stepIndex;
                for (int z = minZ; z <= maxZ; z++) out.add(new Point(x, z));
            } else {
                int z = uphill == Direction.SOUTH ? minZ + stepIndex : maxZ - stepIndex;
                for (int x = minX; x <= maxX; x++) out.add(new Point(x, z));
            }
            return List.copyOf(out);
        }
        public List<Point> points() {
            var out = new ArrayList<Point>(steps() * span());
            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) out.add(new Point(x, z));
            }
            return List.copyOf(out);
        }

        public Point flank(int step, int side) {
            var row = row(step);
            var end = side < 0 ? row.getFirst() : row.getLast();
            return uphill.getAxis() == Direction.Axis.X ? new Point(end.x(), end.z() + side)
                    : new Point(end.x() + side, end.z());
        }
    }

    public record Hub(int x, int z, int feet2, int radius, int branches,
                      List<Terrace> terraces, List<Connector> connectors) {
        public Hub(int x, int z, int feet2, int radius, int branches) {
            this(x, z, feet2, radius, branches,
                    List.of(new Terrace(x - radius, x + radius, z - radius, z + radius,
                            RoadRules.load().junctions.cornerCut(), feet2)),
                    List.of());
        }
        public Hub {
            terraces = List.copyOf(terraces);
            connectors = List.copyOf(connectors);
            if (terraces.isEmpty() || connectors.size() != terraces.size() - 1
                    || terraces.stream().noneMatch(t -> t.contains(x, z) && t.feet2 == feet2))
                throw new IllegalArgumentException("道路枢纽缺少中心台地或连接带");
        }
        public static Hub single(int x, int z, int feet2, int radius, int branches, int cornerCut) {
            return new Hub(x, z, feet2, radius, branches,
                    List.of(new Terrace(x - radius, x + radius, z - radius, z + radius, cornerCut, feet2)),
                    List.of());
        }
        public boolean terraced() { return terraces.size() > 1; }
        public List<Cell> pad() {
            var out = new ArrayList<Cell>();
            for (var t : terraces) out.addAll(t.cells());
            return List.copyOf(out);
        }
        /** 连接带连同两端的踏面每排升半格，楼梯成形前整座枢纽可以一起升降。 */
        List<Cell> profile() {
            var result = new ArrayList<>(pad());
            for (var c : connectors) {
                var start = c.row(0).getFirst();
                int x0 = start.x() - c.uphill.getStepX(), z0 = start.z() - c.uphill.getStepZ();
                int lower = terraces.stream().filter(t -> t.contains(x0, z0)).findFirst()
                        .orElseThrow(() -> new IllegalArgumentException("枢纽石阶缺少低台")).feet2;
                for (int i = 0; i < c.steps(); i++)
                    for (var p : c.row(i)) result.add(new Cell(p.x(), p.z(), lower + i + 1, false));
            }
            return result;
        }
        Hub shift(int delta) {
            if (delta == 0) return this;
            return new Hub(x, z, feet2 + delta, radius, branches,
                    terraces.stream().map(t -> t.withFeet2(t.feet2 + delta)).toList(), connectors);
        }
        public int minX() {
            int v = Integer.MAX_VALUE;
            for (var t : terraces) v = Math.min(v, t.minX());
            for (var c : connectors) v = Math.min(v, c.minX());
            return v;
        }
        public int maxX() {
            int v = Integer.MIN_VALUE;
            for (var t : terraces) v = Math.max(v, t.maxX());
            for (var c : connectors) v = Math.max(v, c.maxX());
            return v;
        }
        public int minZ() {
            int v = Integer.MAX_VALUE;
            for (var t : terraces) v = Math.min(v, t.minZ());
            for (var c : connectors) v = Math.min(v, c.minZ());
            return v;
        }
        public int maxZ() {
            int v = Integer.MIN_VALUE;
            for (var t : terraces) v = Math.max(v, t.maxZ());
            for (var c : connectors) v = Math.max(v, c.maxZ());
            return v;
        }
    }

    public record Result(List<RoadPlan> routes, List<Hub> hubs) {
        public Result {
            routes = List.copyOf(routes);
            hubs = hubs.stream().sorted(Comparator.comparingInt(Hub::x).thenComparingInt(Hub::z)).toList();
        }
    }
    record Seed(int x, int z, int branches, int width, int joiningRoute, List<Point> forks) {
        Seed(int x, int z, int branches, int width, int joiningRoute) {
            this(x, z, branches, width, joiningRoute, List.of(new Point(x, z)));
        }
        boolean touches(Point p) {
            for (var fork : forks)
                if (Math.abs(p.x() - fork.x()) <= 1 && Math.abs(p.z() - fork.z()) <= 1) return true;
            return false;
        }
    }
    private record Diagonal(int slope, int width) {}

    private static final class Vertex {
        final Set<Long> neighbors = new HashSet<>();
        int width;
        int joiningRoute = -1;

        void link(long neighbor, int roadWidth, int route) {
            width = Math.max(width, roadWidth);
            // 后来的支路可能沿原路再走一段。只有新增分岔方向时才更新负责接入的路线。
            if (neighbors.add(neighbor) && neighbors.size() >= 3) joiningRoute = route;
        }
    }
    @FunctionalInterface interface Permission { boolean permits(RoadPlan route, int x, int z); }

    /** 保留纯数据输入，调用方可以将失败路网写为可重放诊断，不必重跑整段寻路。 */
    public static final class Failure extends IllegalStateException {
        private final List<RoadPlan> routes;
        private final int joiningRoute;

        private Failure(List<RoadPlan> routes, String message, IllegalStateException cause, int joiningRoute) {
            super(message, cause);
            this.routes = List.copyOf(routes);
            this.joiningRoute = joiningRoute;
        }
        public List<RoadPlan> routes() { return routes; }
        int joiningRoute() { return joiningRoute; }
    }
    private RoadJunctionPlanner() {}

    public static Result prepare(WorldPlan world, RoadRules rules, List<RoadPlan> routes, List<Cell> previous) {
        return prepare(routes, previous, rules, (x, z) -> Math.max(world.rules().seaLevel + 1, world.surfaceY(x, z)), permission(world, rules));
    }
    static Permission permission(WorldPlan world, RoadRules rules) {
        return (route, x, z) -> WorldRoadPlanner.avoids(route.obstacles(), rules.obstacleMargin, x, z)
                && WorldRoadPlanner.columnAllowed(world, rules, route.from(), route.to(), x, z)
                && Math.max(0, world.rules().seaLevel - world.surfaceY(x, z)) <= rules.bridgeMaxDepth;
    }
    public static Result prepare(List<RoadPlan> routes, List<Cell> previous, RoadRules rules, ToIntBiFunction<Integer, Integer> height) {
        return prepare(routes, previous, rules, height, null);
    }
    static Result prepare(List<RoadPlan> routes, List<Cell> previous, RoadRules rules, ToIntBiFunction<Integer, Integer> height, Permission permission) {
        return prepare(routes, previous, rules, height, permission, false);
    }
    static Result prepare(List<RoadPlan> routes, List<Cell> previous, RoadRules rules,
                          ToIntBiFunction<Integer, Integer> height, Permission permission, boolean optionalPads) {
        var seeds = seeds(routes, rules.junctions.mergeDistance());
        try {
            return prepareChecked(routes, previous, rules, height, permission, seeds, optionalPads);
        } catch (java.util.concurrent.CancellationException cancelled) {
            throw cancelled;
        } catch (RoadJunctionGrades.Conflict conflict) {
            // 冲突列可能在几十格外的引道上。沿约束来源找到实际分岔，优先改动最后接入的路线。
            var junction = conflict.platforms.stream().mapToObj(seeds::get)
                    .max(Comparator.comparingInt(Seed::joiningRoute));
            String location = junction.map(s -> "：" + s.x + "," + s.z).orElse("");
            String message = "道路枢纽无法在原有土方和只读通行面内接坡" + location + "；" + conflict.getMessage();
            throw new Failure(routes, message, conflict, junction.map(Seed::joiningRoute).orElse(-1));
        } catch (IllegalStateException error) {
            throw new Failure(routes, error.getMessage(), error, -1);
        }
    }

    private static Result prepareChecked(List<RoadPlan> routes, List<Cell> previous, RoadRules rules,
            ToIntBiFunction<Integer, Integer> height, Permission permission, List<Seed> seeds, boolean optionalPads) {
        Map<Long, Cell> original = new LinkedHashMap<>(), gates = new LinkedHashMap<>();
        Map<Long, Integer> owners = new HashMap<>();
        for (int i = 0; i < routes.size(); i++) {
            for (var c : routes.get(i).cells()) {
                owners.putIfAbsent(c.key(), i);
                if (c.existing()) gates.putIfAbsent(c.key(), c);
                else if (c.band() < 2) original.putIfAbsent(c.key(), new Cell(c.x(), c.z(), c.feet2(), false));
            }
        }
        var settings = rules.junctions;
        if (optionalPads && seeds.size() > settings.maxNodes()) seeds = seeds.subList(0, settings.maxNodes());
        if (seeds.size() > settings.maxNodes()) throw new IllegalStateException("道路枢纽超过声明预算");
        if (seeds.isEmpty()) return new Result(routes, List.of());
        Map<Long, Cell> fixed = RoadNetworkGeometry.index(previous.stream().filter(c -> c.existing() || c.band() < 2).toList());
        gates.forEach(fixed::putIfAbsent);

        // 已铺路幅只记录实际方块。平台及可拓展错台另向参与交汇的路线申请有限公共用地，沿用原权限规则。
        var reservations = new HashSet<Long>();
        if (permission != null) {
            int reach = RoadTerracedHub.maxReservationReach(rules);
            for (var seed : seeds) {
                var participants = new ArrayList<Integer>();
                for (int i = 0; i < routes.size(); i++) {
                    if (routes.get(i).centerline().stream().anyMatch(seed::touches)) {
                        participants.add(i);
                    }
                }
                for (int dx = -reach; dx <= reach; dx++) {
                    for (int dz = -reach; dz <= reach; dz++) {
                        int x = seed.x + dx, z = seed.z + dz;
                        long key = Cell.key(x, z);
                        if (owners.containsKey(key)) continue;
                        for (int owner : participants) {
                            if (permission.permits(routes.get(owner), x, z)) {
                                owners.put(key, owner);
                                reservations.add(key);
                                break;
                            }
                        }
                    }
                }
            }
        }

        var hubs = new ArrayList<Hub>();
        var candidateLists = new ArrayList<List<Hub>>();
        var cursor = new ArrayList<Integer>();
        for (var seed : seeds) {
            var list = RoadTerracedHub.candidates(seed, seeds, routes, original, owners, fixed, height, rules);
            if (optionalPads && list.isEmpty()) continue;
            if (list.isEmpty()) throw new IllegalStateException("路口预留范围不足以容纳合法枢纽：" + seed.x + "," + seed.z);
            candidateLists.add(list);
            cursor.add(0);
            hubs.add(list.getFirst());
        }

        List<Cell> fitted = null;
        // 每次冲突只降级发生约束冲突的枢纽（逐级收窄、压缩级数，最后退回最小单级平场），所有尝试均有固定上限。
        while (fitted == null) {
            if (Thread.currentThread().isInterrupted()) throw new java.util.concurrent.CancellationException();
            if (hubs.isEmpty()) return new Result(routes, List.of());
            Map<Long, Cell> body = new LinkedHashMap<>(original);
            for (var hub : hubs) for (var cell : hub.profile()) body.put(cell.key(), cell);
            RoadTerracedHub.closeNotches(body, hubs, owners, fixed, height, rules);
            if (body.size() > rules.maxNetworkColumns) throw new IllegalStateException("道路枢纽超过全网通行面预算");
            try {
                var grade = RoadJunctionGrades.fit(List.copyOf(body.values()), previous, gates.values(), hubs, rules, height);
                fitted = grade.cells();
                hubs = new ArrayList<>(grade.hubs());
            } catch (RoadJunctionGrades.Conflict conflict) {
                int target = -1;
                for (int i = 0; i < hubs.size(); i++) {
                    if (conflict.platforms.get(i) && cursor.get(i) + 1 < candidateLists.get(i).size()) {
                        target = i;
                        break;
                    }
                }
                if (target < 0 && optionalPads && !conflict.platforms.isEmpty()) {
                    int excluded = conflict.platforms.nextSetBit(0);
                    hubs.remove(excluded);
                    candidateLists.remove(excluded);
                    cursor.remove(excluded);
                    continue;
                }
                if (target < 0) throw conflict;
                cursor.set(target, cursor.get(target) + 1);
                hubs.set(target, candidateLists.get(target).get(cursor.get(target)));
            }
        }
        var by = RoadNetworkGeometry.index(fitted);
        var updated = new ArrayList<RoadPlan>();
        Map<Integer, List<Cell>> additions = new HashMap<>();
        for (var c : fitted) {
            if (!original.containsKey(c.key())) {
                additions.computeIfAbsent(owners.get(c.key()), k -> new ArrayList<>()).add(c);
            }
        }
        // 外缘仅预留权限；最终合并仍由统一铺装器决定哪些石缘和坡脚需要实际落地。
        int collar = rules.style.curbWidth() + rules.style.gradeWidth() + settings.notchDepth();
        for (var hub : hubs) {
            int minX = hub.minX() - collar, maxX = hub.maxX() + collar;
            int minZ = hub.minZ() - collar, maxZ = hub.maxZ() + collar;
            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    long key = Cell.key(x, z);
                    if (reservations.remove(key) && !by.containsKey(key)) {
                        additions.computeIfAbsent(owners.get(key), k -> new ArrayList<>())
                                .add(new Cell(x, z, height.applyAsInt(x, z) * 2, false, 3));
                    }
                }
            }
        }
        for (int i = 0; i < routes.size(); i++) {
            var route = routes.get(i);
            var cells = new LinkedHashMap<Long, Cell>();
            for (var c : route.cells()) {
                var replacement = by.get(c.key());
                cells.put(c.key(), !c.existing() && replacement != null ? new Cell(c.x(), c.z(), replacement.feet2(), false) : c);
            }
            for (var c : additions.getOrDefault(i, List.of())) cells.put(c.key(), c);
            if (cells.size() > rules.maxColumns) throw new IllegalStateException("道路枢纽超过单路列预算");
            updated.add(new RoadPlan(route.from(), route.to(), route.worldHash(), route.rulesHash(), route.width(),
                    route.gateWidths(), route.obstacles(), route.centerline(), List.copyOf(cells.values())));
        }
        return new Result(updated, hubs);
    }

    static List<Cell> pad(Hub hub, int cornerCut) {
        if (!hub.terraced() && hub.terraces().size() == 1) {
            var t = hub.terraces().getFirst();
            if (t.cornerCut() != cornerCut && t.minX() == hub.x() - hub.radius() && t.maxX() == hub.x() + hub.radius()
                    && t.minZ() == hub.z() - hub.radius() && t.maxZ() == hub.z() + hub.radius()) {
                return new Terrace(t.minX(), t.maxX(), t.minZ(), t.maxZ(), cornerCut, t.feet2()).cells();
            }
        }
        return hub.pad();
    }

    private static List<Seed> seeds(List<RoadPlan> routes, int mergeDistance) {
        Map<Long, Vertex> vertices = new HashMap<>();
        Map<Long, Seed> raw = new HashMap<>();
        Map<Long, Diagonal> diagonals = new HashMap<>();
        for (int routeIndex = 0; routeIndex < routes.size(); routeIndex++) {
            var route = routes.get(routeIndex);
            var line = route.centerline();
            for (int i = 1; i < line.size(); i++) {
                var a = line.get(i - 1);
                var b = line.get(i);
                if (a.equals(b)) continue;
                long ak = Cell.key(a.x(), a.z()), bk = Cell.key(b.x(), b.z());
                vertices.computeIfAbsent(ak, k -> new Vertex()).link(bk, route.width(), routeIndex);
                vertices.computeIfAbsent(bk, k -> new Vertex()).link(ak, route.width(), routeIndex);
                int dx = b.x() - a.x(), dz = b.z() - a.z();
                if (Math.abs(dx) != 1 || Math.abs(dz) != 1) continue;
                long middle = Cell.key(a.x() + b.x(), a.z() + b.z());
                var old = diagonals.putIfAbsent(middle, new Diagonal(dx * dz, route.width()));
                if (old != null && old.slope != dx * dz) {
                    int x = Math.floorDiv(a.x() + b.x(), 2), z = Math.floorDiv(a.z() + b.z(), 2);
                    raw.putIfAbsent(Cell.key(x, z), new Seed(x, z, 4, Math.max(old.width, route.width()), routeIndex));
                }
            }
        }
        vertices.forEach((key, vertex) -> {
            if (vertex.joiningRoute >= 0) raw.put(key, new Seed((int) (key >> 32), key.intValue(),
                    vertex.neighbors.size(), vertex.width, vertex.joiningRoute));
        });
        var sorted = raw.values().stream()
                .sorted(Comparator.comparingInt(Seed::branches).reversed().thenComparingInt(Seed::x).thenComparingInt(Seed::z))
                .toList();
        var groups = new LinkedHashMap<Seed, List<Seed>>();
        for (var seed : sorted) {
            var center = groups.keySet().stream()
                    .filter(s -> Math.max(Math.abs(s.x - seed.x), Math.abs(s.z - seed.z)) <= mergeDistance)
                    .min(Comparator.comparingInt(s -> Math.abs(s.x - seed.x) + Math.abs(s.z - seed.z)))
                    .orElse(seed);
            groups.computeIfAbsent(center, k -> new ArrayList<>()).add(seed);
        }
        var selected = new ArrayList<Seed>();
        groups.forEach((center, group) -> {
            if (group.size() == 1) {
                selected.add(center);
                return;
            }
            var forks = group.stream().map(s -> new Point(s.x, s.z)).toList();
            // 数通出复合节点的边，去掉内部共用的路段。平行的两条同向支路仍分开保留。
            int minX = forks.stream().mapToInt(Point::x).min().orElseThrow() - 1;
            int maxX = forks.stream().mapToInt(Point::x).max().orElseThrow() + 1;
            int minZ = forks.stream().mapToInt(Point::z).min().orElseThrow() - 1;
            int maxZ = forks.stream().mapToInt(Point::z).max().orElseThrow() + 1;
            Set<Long> exits = new HashSet<>();
            for (int x = minX; x <= maxX; x++) for (int z = minZ; z <= maxZ; z++) {
                var vertex = vertices.get(Cell.key(x, z));
                if (vertex == null) continue;
                for (long key : vertex.neighbors) {
                    int nx = (int)(key >> 32), nz = (int)key;
                    if (nx < minX || nx > maxX || nz < minZ || nz > maxZ) exits.add(key);
                }
            }
            selected.add(new Seed(center.x, center.z, Math.max(center.branches, exits.size()),
                    group.stream().mapToInt(Seed::width).max().orElseThrow(),
                    group.stream().mapToInt(Seed::joiningRoute).max().orElseThrow(), forks));
        });
        return selected.stream().sorted(Comparator.comparingInt(Seed::x).thenComparingInt(Seed::z)).toList();
    }
}
