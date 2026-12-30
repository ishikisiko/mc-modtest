package com.example.yuanxian.orchard;

import com.example.yuanxian.orchard.NingyuanTreePlan.Cell;
import com.example.yuanxian.orchard.NingyuanTreePlan.Kind;
import com.example.yuanxian.orchard.NingyuanTreePlan.Piece;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class NingyuanTreePlanTest {
    private static final int[][] SIDES = {{1,0,0},{-1,0,0},{0,1,0},{0,-1,0},{0,0,1},{0,0,-1}};

    @Test void onlyWildHigherTiersStartGuarded() {
        for (int tier = 1; tier <= 3; tier++) {
            for (int form = 0; form < NingyuanTreePlan.FORMS; form++) {
                var plan = NingyuanTreePlan.get(tier, form);
                assertEquals(tier > 1, plan.guarded(true));
                assertFalse(plan.guarded(false));
            }
        }
    }

    @Test void allOrientationsKeepConnectedTrunksAndSupportedFruit() {
        for (int tier = 1; tier <= 3; tier++) {
            var shapes = new HashSet<Map<Cell,Piece>>();
            for (int form = 0; form < NingyuanTreePlan.FORMS; form++) {
                var tree = NingyuanTreePlan.get(tier, form).cells();
                assertTrue(shapes.add(tree));
                assertThrows(UnsupportedOperationException.class, tree::clear);
                assertTrue(tree.get(NingyuanTreePlan.ROOT).kind().wood());
                Set<Cell> logs = new HashSet<>();
                tree.forEach((c, p) -> { if (p.kind().wood()) logs.add(c); });
                var queue = new ArrayDeque<Cell>();
                queue.add(NingyuanTreePlan.ROOT);
                while (!queue.isEmpty()) {
                    Cell current = queue.removeFirst();
                    if (!logs.remove(current)) continue;
                    for (int[] d : SIDES) queue.add(current.add(d[0],d[1],d[2]));
                }
                assertTrue(logs.isEmpty(), "Disconnected trunk " + logs);
                for (var entry : tree.entrySet()) {
                    Cell c = entry.getKey();
                    Piece p = entry.getValue();
                    assertTrue(Math.abs(c.x()) < 16 && Math.abs(c.z()) < 16 && c.y() >= 0);
                    if (p.kind().leaf()) {
                        assertTrue(p.distance() >= 1 && p.distance() <= 6);
                        assertTrue(Arrays.stream(SIDES).map(d -> tree.get(c.add(d[0],d[1],d[2])))
                                .anyMatch(n -> n != null && (n.kind().wood() || n.kind().leaf()) && n.distance() == p.distance()-1));
                    }
                    if (p.kind() == Kind.FRUIT) assertEquals(Kind.LEAVES, tree.get(c.add(0,1,0)).kind());
                    if (p.kind() == Kind.TASSEL || p.kind() == Kind.TIP) {
                        assertEquals(3, tier);
                        var support = tree.get(c.add(0,1,0)).kind();
                        assertTrue(support.leaf() || support == Kind.TASSEL);
                    }
                }
            }
        }
    }

    @Test void approvedSizesAndFruitCapacitiesSupportMovingEveryFruitOnGraft() {
        int[] heights = {9, 13, 17}, widths = {9, 16, 26}, fruits = {11, 19, 24};
        for (int tier = 1; tier <= 3; tier++) {
            var tree = NingyuanTreePlan.get(tier, 0).cells();
            var x = tree.keySet().stream().mapToInt(Cell::x).summaryStatistics();
            assertEquals(widths[tier - 1], x.getMax() - x.getMin() + 1);
            assertEquals(heights[tier - 1], tree.keySet().stream().mapToInt(Cell::y).max().orElseThrow() + 1);
            assertEquals(fruits[tier - 1], tree.values().stream().filter(p -> p.kind() == Kind.FRUIT).count());
        }
    }
}
