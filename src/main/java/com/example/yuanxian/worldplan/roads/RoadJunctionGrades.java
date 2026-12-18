package com.example.yuanxian.worldplan.roads;

import java.util.*;
import java.util.function.ToIntBiFunction;
import static com.example.yuanxian.worldplan.roads.RoadPlan.Cell;

/** 台地内各列与错台连接带的每一横排分别作为同一标高变量，与外围引道共同传播上下限。 */
final class RoadJunctionGrades {
    record Result(List<Cell> cells, List<RoadJunctionPlanner.Hub> hubs) {}
    static final class Conflict extends IllegalStateException {
        final BitSet platforms;
        Conflict(Node node) {
            super("枢纽平台标高无解：" + (int) (node.key >> 32) + "," + (int) node.key + "；下限=" + node.low + "，上限=" + node.high);
            platforms = (BitSet) node.lowVia.clone();
            platforms.or(node.highVia);
        }
    }
    private static final int[][] CARDINAL = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    private static final class Node {
        final long key;
        final int platform, preferred;
        final Set<Node> edges = new HashSet<>();
        int low = Integer.MIN_VALUE, high = Integer.MAX_VALUE;
        BitSet lowVia = new BitSet(), highVia = new BitSet();
        Node(long key, int platform, int preferred) {
            this.key = key;
            this.platform = platform;
            this.preferred = preferred;
            if (platform >= 0) {
                lowVia.set(platform);
                highVia.set(platform);
            }
        }
    }
    private record Mark(Node node, int value) {}
    private RoadJunctionGrades() {}

    static Result fit(List<Cell> body, List<Cell> previous, Collection<Cell> gates,
                      List<RoadJunctionPlanner.Hub> hubs, RoadRules rules,
                      ToIntBiFunction<Integer, Integer> height) {
        Map<Long, Node> at = new HashMap<>();
        var hubTerraceNodes = new ArrayList<List<Node>>(hubs.size());
        var hubConnectorNodes = new ArrayList<List<List<Node>>>(hubs.size());
        var nodes = new LinkedHashSet<Node>();

        for (int i = 0; i < hubs.size(); i++) {
            var h = hubs.get(i);
            var tNodes = new ArrayList<Node>(h.terraces().size());
            for (var terrace : h.terraces()) {
                var cells = terrace.cells();
                var anchor = cells.getFirst();
                var node = new Node(anchor.key(), i, terrace.feet2());
                tNodes.add(node);
                nodes.add(node);
                for (var c : cells) {
                    if (at.putIfAbsent(c.key(), node) != null) throw new IllegalStateException("枢纽平台重叠");
                }
            }
            hubTerraceNodes.add(tNodes);

            var cNodes = new ArrayList<List<Node>>(h.connectors().size());
            for (var conn : h.connectors()) {
                var rowList = new ArrayList<Node>(conn.steps());
                for (int r = 0; r < conn.steps(); r++) {
                    var rowPoints = conn.row(r);
                    var first = rowPoints.getFirst();
                    var node = new Node(Cell.key(first.x(), first.z()), i, h.feet2());
                    rowList.add(node);
                    nodes.add(node);
                    for (var p : rowPoints) {
                        if (at.putIfAbsent(Cell.key(p.x(), p.z()), node) != null) throw new IllegalStateException("枢纽连接带重叠");
                    }
                }
                cNodes.add(rowList);
            }
            hubConnectorNodes.add(cNodes);
        }

        Map<Long, Cell> fixed = new HashMap<>();
        for (var c : previous) if (c.existing() || c.band() < 2) fixed.put(c.key(), c);
        for (var c : gates) fixed.put(c.key(), c);

        for (var c : body) {
            Node node = at.computeIfAbsent(c.key(), k -> new Node(k, -1, c.feet2()));
            nodes.add(node);
            int ground = height.applyAsInt(c.x(), c.z()) * 2;
            node.low = Math.max(node.low, ground - rules.maxEarthwork * 2);
            node.high = Math.min(node.high, ground + rules.maxEarthwork * 2);
            var exact = fixed.get(c.key());
            if (exact != null) {
                node.low = Math.max(node.low, exact.feet2());
                node.high = Math.min(node.high, exact.feet2());
            }
            for (var d : CARDINAL) {
                var old = fixed.get(Cell.key(c.x() + d[0], c.z() + d[1]));
                if (old != null) {
                    node.low = Math.max(node.low, old.feet2() - 1);
                    node.high = Math.min(node.high, old.feet2() + 1);
                }
            }
        }
        for (var c : body) {
            var a = at.get(c.key());
            for (var d : CARDINAL) {
                var b = at.get(Cell.key(c.x() + d[0], c.z() + d[1]));
                if (b != null && a != b) a.edges.add(b);
            }
        }

        propagate(nodes, true);
        propagate(nodes, false);
        for (var node : nodes) if (node.low > node.high) throw new Conflict(node);

        // 在已求得的共同可行区间内依次锁定各枢纽的台地与连接带高程；后续枢纽继续接受前面枢纽的约束。
        var resolved = new ArrayList<RoadJunctionPlanner.Hub>(hubs.size());
        for (int i = 0; i < hubs.size(); i++) {
            var h = hubs.get(i);
            var tNodes = hubTerraceNodes.get(i);
            var resolvedTerraces = new ArrayList<RoadJunctionPlanner.Terrace>(h.terraces().size());
            int prevFeet = Integer.MIN_VALUE;
            for (int t = 0; t < h.terraces().size(); t++) {
                var terrace = h.terraces().get(t);
                var node = tNodes.get(t);
                if (node.low > node.high) throw new Conflict(node);
                int low = node.low, high = node.high;
                if (h.terraced() && t > 0 && prevFeet <= high) low = Math.max(low, prevFeet);
                int value = Math.clamp(node.preferred, low, high);
                if (h.terraced()) value = RoadTerracedHub.preferEven(value, low, high);
                pin(node, i, value);
                prevFeet = value;
                resolvedTerraces.add(terrace.withFeet2(value));
            }

            var cNodes = hubConnectorNodes.get(i);
            for (int cIdx = 0; cIdx < h.connectors().size(); cIdx++) {
                var conn = h.connectors().get(cIdx);
                var rowNodes = cNodes.get(cIdx);
                var uphill = conn.uphill();
                var lowerPoint = conn.row(0).getFirst();
                var upperPoint = conn.row(conn.steps() - 1).getFirst();
                var lowAdj = at.get(Cell.key(lowerPoint.x() - uphill.getStepX(), lowerPoint.z() - uphill.getStepZ()));
                var highAdj = at.get(Cell.key(upperPoint.x() + uphill.getStepX(), upperPoint.z() + uphill.getStepZ()));
                int lowerH = lowAdj != null ? lowAdj.low : resolvedTerraces.getFirst().feet2();
                int upperH = highAdj != null ? highAdj.high : resolvedTerraces.getLast().feet2();
                for (int r = 0; r < rowNodes.size(); r++) {
                    var rowNode = rowNodes.get(r);
                    if (rowNode.low > rowNode.high) throw new Conflict(rowNode);
                    int interp = lowerH + (int) Math.round((upperH - lowerH) * (double) (r + 1) / (rowNodes.size() + 1));
                    int value = Math.clamp(interp, rowNode.low, rowNode.high);
                    pin(rowNode, i, value);
                }
            }

            int centerFeet = resolvedTerraces.getFirst().feet2();
            for (var t : resolvedTerraces) {
                if (t.contains(h.x(), h.z())) {
                    centerFeet = t.feet2();
                    break;
                }
            }
            resolved.add(new RoadJunctionPlanner.Hub(h.x(), h.z(), centerFeet, h.radius(), h.branches(),
                    resolvedTerraces, h.connectors()));
        }

        var result = new ArrayList<Cell>(body.size());
        var lockedKeys = new HashSet<Long>(fixed.keySet());
        var bounds = new HashMap<Long, int[]>(body.size());
        for (var c : body) {
            var node = at.get(c.key());
            if (node.low > node.high) throw new Conflict(node);
            if (node.platform >= 0) lockedKeys.add(c.key());
            bounds.put(c.key(), new int[]{node.low, node.high});
            int value = Math.clamp(c.feet2(), node.low, node.high);
            result.add(new Cell(c.x(), c.z(), value, false));
        }

        var smoothed = RoadTerracedHub.smoothIsolatedExtrema(result, lockedKeys, bounds);
        Map<Long, Cell> indexed = RoadNetworkGeometry.index(smoothed);
        for (var c : smoothed) {
            for (var d : CARDINAL) {
                var n = indexed.get(Cell.key(c.x() + d[0], c.z() + d[1]));
                if (n != null && Math.abs(n.feet2() - c.feet2()) > 1) {
                    throw new IllegalStateException("枢纽引道存在未处理的半格高差");
                }
            }
        }
        return new Result(List.copyOf(smoothed), List.copyOf(resolved));
    }

    private static void pin(Node node, int platform, int value) {
        node.low = node.high = value;
        node.lowVia = new BitSet();
        node.highVia = new BitSet();
        node.lowVia.set(platform);
        node.highVia.set(platform);
        propagate(List.of(node), true);
        propagate(List.of(node), false);
    }

    private static void propagate(Collection<Node> seeds, boolean lower) {
        Comparator<Mark> order = Comparator.comparingInt(Mark::value);
        if (lower) order = order.reversed();
        order = order.thenComparingLong(m -> m.node.key);
        var queue = new PriorityQueue<Mark>(order);
        for (var node : seeds) queue.add(new Mark(node, lower ? node.low : node.high));
        while (!queue.isEmpty()) {
            var mark = queue.remove();
            var node = mark.node;
            if (mark.value != (lower ? node.low : node.high)) continue;
            if (node.low > node.high) throw new Conflict(node);
            for (var next : node.edges) {
                int value = lower ? mark.value - 1 : mark.value + 1;
                if (lower && value > next.low) {
                    next.low = value;
                    next.lowVia = (BitSet) node.lowVia.clone();
                    if (next.platform >= 0) next.lowVia.set(next.platform);
                    queue.add(new Mark(next, value));
                }
                if (!lower && value < next.high) {
                    next.high = value;
                    next.highVia = (BitSet) node.highVia.clone();
                    if (next.platform >= 0) next.highVia.set(next.platform);
                    queue.add(new Mark(next, value));
                }
            }
        }
    }
}
