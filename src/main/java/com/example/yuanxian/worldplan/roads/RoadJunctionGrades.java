package com.example.yuanxian.worldplan.roads;

import com.example.yuanxian.worldplan.roads.RoadJunctionPlanner.Hub;
import com.example.yuanxian.worldplan.roads.RoadPlan.Cell;

import java.util.*;
import java.util.function.ToIntBiFunction;

/** 每个枢纽只解一个整体平移量，台地之间已经设计好的高差和两条垂直梯段不会被单独压平。 */
final class RoadJunctionGrades {
    record Result(List<Cell> cells, List<Hub> hubs) {}

    static final class Conflict extends IllegalStateException {
        final BitSet platforms;

        Conflict(Node node) {
            super("枢纽平台标高无解：" + (int)(node.key >> 32) + "," + (int)node.key
                    + "；下限=" + node.low + "，上限=" + node.high);
            platforms = (BitSet) node.lowVia.clone();
            platforms.or(node.highVia);
        }
    }

    private static final int[][] CARDINAL = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    private static final BitSet EMPTY = new BitSet();

    /** 同一台地组的各列共享中心标高。普通路列只包含自身，偏移为零。 */
    private record Column(long key, Node node, int offset, Column next) {
        // 台地都是整格。连接带的奇数排改成楼梯时，上半边将再高半格。
        int stairRise() { return node.platform < 0 ? 0 : offset & 1; }
    }
    private static final class Node {
        final long key;
        final int platform;
        int low = Integer.MIN_VALUE, high = Integer.MAX_VALUE;
        BitSet lowVia = EMPTY, highVia = EMPTY;
        Column head;
        boolean queued;

        Node(long key, int platform) {
            this.key = key;
            this.platform = platform;
            if (platform >= 0) lowVia = highVia = via(EMPTY);
        }

        private BitSet via(BitSet source) {
            if (platform < 0 || source.get(platform)) return source;
            var copy = (BitSet) source.clone();
            copy.set(platform);
            return copy;
        }

        void constrain(int minimum, int maximum) {
            low = Math.max(low, minimum);
            high = Math.min(high, maximum);
        }
    }

    private final Map<Long, Column> at;
    private final ArrayDeque<Node> queue = new ArrayDeque<>();

    private RoadJunctionGrades(int size) {
        at = HashMap.newHashMap(size);
    }

    private void add(Node node, long key, int offset) {
        node.head = new Column(key, node, offset, node.head);
        if (at.putIfAbsent(key, node.head) != null) throw new IllegalStateException("枢纽台地或连接带重叠");
    }

    static Result fit(List<Cell> body, List<Cell> previous, Collection<Cell> gates, List<Hub> hubs,
                      RoadRules rules, ToIntBiFunction<Integer, Integer> height) {
        var graph = new RoadJunctionGrades(body.size());
        var centers = new ArrayList<Node>();
        for (int i = 0; i < hubs.size(); i++) {
            var hub = hubs.get(i);
            var node = new Node(Cell.key(hub.x(), hub.z()), i);
            for (var c : hub.profile()) graph.add(node, c.key(), c.feet2() - hub.feet2());
            centers.add(node);
        }
        var fixed = new HashMap<Long, Cell>();
        for (var c : previous) if (c.existing() || c.band() < 2) fixed.put(c.key(), c);
        for (var c : gates) fixed.put(c.key(), c);
        for (var c : body) {
            var col = graph.at.get(c.key());
            if (col == null) {
                var node = new Node(c.key(), -1);
                graph.add(node, c.key(), 0);
                col = node.head;
            }
            int ground = height.applyAsInt(c.x(), c.z()) * 2 - col.offset;
            col.node.constrain(ground - rules.maxEarthwork * 2, ground + rules.maxEarthwork * 2);
            var exact = fixed.get(c.key());
            if (exact != null) col.node.constrain(exact.feet2() - col.offset, exact.feet2() - col.offset);
            for (var d : CARDINAL) {
                var old = fixed.get(Cell.key(c.x() + d[0], c.z() + d[1]));
                if (old != null) col.node.constrain(old.feet2() - col.offset - 1, old.feet2() - col.offset + 1);
            }
            graph.enqueue(col.node);
        }

        graph.propagate();
        var resolved = new ArrayList<Hub>(hubs.size());
        for (int i = 0; i < hubs.size(); i++) {
            var hub = hubs.get(i);
            var node = centers.get(i);
            int value = Math.clamp(hub.feet2(), node.low, node.high);
            if (hub.terraced() && (value & 1) != 0) {
                if (node.low == node.high) throw new Conflict(node);
                value += value > node.low ? -1 : 1;
            }
            node.low = node.high = value;
            graph.enqueue(node);
            graph.propagate();
            resolved.add(hub.shift(value - hub.feet2()));
        }

        graph.alignEntrances(resolved, rules.style.curbWidth());
        var locks = new HashSet<>(fixed.keySet());
        var bounds = new HashMap<Long, int[]>();
        for (var c : body) {
            var col = graph.at.get(c.key());
            int low = col.node.low + col.offset, high = col.node.high + col.offset;
            if (col.node.platform >= 0) {
                locks.add(c.key());
                continue;
            }
            // 单格凹凸只移动半格，远离边界的路列无需另存一份上下限。
            int value = Math.clamp(c.feet2(), low, high);
            if (value == low || value == high) bounds.put(c.key(), new int[]{low, high});
            if (value < high) {
                col.node.high = value;
                graph.enqueue(col.node);
            }
        }
        // 新闭合的夹缝可能缩短两条引道之间的距离。从合法区间内的首选值再传播一次上限，
        // 只降低超过半格的相邻踏面，不移动已锁定的台地、门阶和旧路。
        graph.propagate();
        var result = new ArrayList<Cell>(body.size());
        for (var c : body) {
            var col = graph.at.get(c.key());
            int value = col.node.high + col.offset;
            if (col.node.platform < 0 && col.node.low == col.node.high && !bounds.containsKey(c.key()))
                bounds.put(c.key(), new int[]{value, value + 1});
            result.add(new Cell(c.x(), c.z(), value, false));
        }
        var smoothed = RoadTerracedHub.smoothIsolatedExtrema(result, locks, bounds);
        var indexed = RoadNetworkGeometry.index(smoothed);
        for (var c : smoothed) for (var d : CARDINAL) {
            var n = indexed.get(Cell.key(c.x() + d[0], c.z() + d[1]));
            if (n != null && Math.abs(n.feet2() - c.feet2()) > 1)
                throw new IllegalStateException("枢纽引道存在未处理的半格高差：" + c + "，" + n);
        }
        return new Result(smoothed, List.copyOf(resolved));
    }

    /**
     * 斜路会从两块相邻台地之间穿出。将各排踏面的标高沿横向延伸到这段路幅；
     * 同向升降在转角共用较远一级，避免叠加两次坡差。外口留一排平石再接引道。
     * 只改已有通行列的首选标高，沿用整张路网反推的可行区间。
     */
    private void alignEntrances(List<Hub> hubs, int depth) {
        var apron = new ArrayList<Node>();
        for (var hub : hubs) {
            int x0 = hub.minX(), x1 = hub.maxX(), z0 = hub.minZ(), z1 = hub.maxZ();
            var center = at.get(Cell.key(hub.x(), hub.z())).node;
            for (int x = x0 - depth; x <= x1 + depth; x++) {
                var alongX = at.get(Cell.key(Math.clamp(x, x0, x1), hub.z()));
                if (alongX == null || alongX.node != center) continue;
                for (int z = z0 - depth; z <= z1 + depth; z++) {
                    var column = at.get(Cell.key(x, z));
                    if (column == null || column.node.platform >= 0) continue;
                    var alongZ = at.get(Cell.key(hub.x(), Math.clamp(z, z0, z1)));
                    if (alongZ == null || alongZ.node != alongX.node) continue;
                    int a = alongX.offset, b = alongZ.offset;
                    int offset = Math.clamp(a + b, Math.min(a, b), Math.max(a, b));
                    var node = column.node;
                    node.high = Math.clamp(hub.feet2() + offset, node.low, node.high);
                    enqueue(node);
                    apron.add(node);
                }
            }
        }
        // 一起收紧上限后再锁高。被门前地坪或挖填上限约束的路口会自动缩短平段。
        propagate();
        for (var node : apron) {
            node.low = node.high;
            enqueue(node);
        }
        propagate();
    }

    private void enqueue(Node n) {
        if (n.low > n.high) throw new Conflict(n);
        if (!n.queued) {
            queue.addLast(n);
            n.queued = true;
        }
    }

    private void propagate() {
        while (!queue.isEmpty()) {
            var node = queue.removeFirst();
            node.queued = false;
            for (var c = node.head; c != null; c = c.next) {
                for (var d : CARDINAL) {
                    var other = at.get(Cell.key((int)(c.key >> 32) + d[0], (int)c.key + d[1]));
                    if (other == null) continue;
                    var next = other.node;
                    int delta = c.offset - other.offset;
                    if (node == next) {
                        if (Math.abs(delta) > 1) throw new Conflict(node);
                        continue;
                    }
                    // 石阶与侧路共边时，高、低两半都要接得上。平场和普通引道沿用原半格限制。
                    int minimum = node.low + delta - 1 + c.stairRise();
                    int maximum = node.high + delta + 1 - other.stairRise();
                    if (minimum > next.low) {
                        next.low = minimum;
                        next.lowVia = next.via(node.lowVia);
                        enqueue(next);
                    }
                    if (maximum < next.high) {
                        next.high = maximum;
                        next.highVia = next.via(node.highVia);
                        enqueue(next);
                    }
                }
            }
        }
    }
}
