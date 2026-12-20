package com.example.yuanxian.worldplan.roads;

import com.example.yuanxian.worldplan.roads.RoadPlan.Cell;
import it.unimi.dsi.fastutil.ints.IntArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.*;
import java.util.concurrent.CancellationException;

/**
 * 在实际全宽通行面上求解半格坡度。先将地形分别从高处和低处向外包络，取两者中值，
 * 再夹入门槛和已建道路的可达区间。上下包络、均值、取整、夹取都保持相邻差不超过半格。
 * 断崖只决定后续使用桥或洞廊；只有真实接头之间的距离可能限制上下界。
 */
final class RoadGrade {
    static final class Conflict extends IllegalStateException {
        Conflict(Cell c) { super("两个固定接头之间需要换层：" + c.x() + "," + c.z()); }
    }

    private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    private final Cell[] body;
    private final int[] neighbors;
    private final int[] lower, upper;

    RoadGrade(Collection<Cell> footprint, Map<Long, Cell> fixed) {
        body = footprint.toArray(Cell[]::new);
        var indices = new Long2IntOpenHashMap(body.length);
        indices.defaultReturnValue(-1);
        for (int i = 0; i < body.length; i++) indices.put(body[i].key(), i);
        neighbors = new int[body.length * SIDES.length];
        lower = new int[body.length];
        upper = new int[body.length];
        Arrays.fill(lower, Short.MIN_VALUE);
        Arrays.fill(upper, Short.MAX_VALUE);
        for (int i = 0; i < body.length; i++) {
            var c = body[i];
            var anchor = fixed.get(c.key());
            if (anchor != null) lower[i] = upper[i] = anchor.feet2();
            for (int d = 0; d < SIDES.length; d++) {
                long key = Cell.key(c.x() + SIDES[d][0], c.z() + SIDES[d][1]);
                int neighbor = indices.get(key);
                neighbors[4 * i + d] = neighbor;
                if (neighbor >= 0) continue;
                var old = fixed.get(key);
                if (old != null) {
                    lower[i] = Math.max(lower[i], old.feet2() - 1);
                    upper[i] = Math.min(upper[i], old.feet2() + 1);
                }
            }
        }
    }

    Map<Long, Cell> solve() {
        envelope(lower, true);
        envelope(upper, false);
        int[] ridge = new int[body.length];
        for (int i = 0; i < body.length; i++) {
            if (lower[i] > upper[i]) throw new Conflict(body[i]);
            ridge[i] = body[i].feet2();
        }
        int[] valley = ridge.clone();
        envelope(ridge, true);
        envelope(valley, false);
        var profile = LinkedHashMap.<Long, Cell>newLinkedHashMap(body.length);
        for (int i = 0; i < body.length; i++) {
            var c = body[i];
            int y = Math.clamp(Math.floorDiv(ridge[i] + valley[i] + 1, 2), lower[i], upper[i]);
            profile.put(c.key(), new Cell(c.x(), c.z(), y, false));
        }
        return profile;
    }

    private void envelope(int[] height, boolean high) {
        var queue = new IntArrayFIFOQueue();
        boolean[] waiting = new boolean[height.length];
        for (int i = 0; i < height.length; i++) {
            if (height[i] == Short.MIN_VALUE || height[i] == Short.MAX_VALUE) continue;
            queue.enqueue(i);
            waiting[i] = true;
        }
        while (!queue.isEmpty()) {
            if (Thread.currentThread().isInterrupted()) throw new CancellationException();
            int i = queue.dequeueInt();
            waiting[i] = false;
            int next = height[i] + (high ? -1 : 1);
            for (int d = 0; d < 4; d++) {
                int n = neighbors[4 * i + d];
                if (n < 0 || (high ? height[n] >= next : height[n] <= next)) continue;
                height[n] = next;
                if (!waiting[n]) {
                    queue.enqueue(n);
                    waiting[n] = true;
                }
            }
        }
    }
}
