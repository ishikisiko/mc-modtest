package com.example.yuanxian.worldplan.roads;

import java.util.*;
import java.util.function.*;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import static com.example.yuanxian.worldplan.roads.RoadPlan.Cell;
import static com.example.yuanxian.worldplan.roads.RoadAStar.Point;

/** 仅选择现有石缘上的危险路段，保持外轮廓单链护栏；中央通行面与城门端部始终不放护栏。 */
public final class RoadGuardrailPlanner {
    private static final int[][] DIRECTIONS = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
    private record Offset(int dx, int dz, int distance) {}
    private static final List<Offset> NEAREST = offsets();

    private static List<Offset> offsets() {
        var offsets = new ArrayList<Offset>();
        for (int dx = -8; dx <= 8; dx++) for (int dz = -8; dz <= 8; dz++)
            offsets.add(new Offset(dx, dz, dx * dx + dz * dz));
        offsets.sort(Comparator.comparingInt(Offset::distance));
        return List.copyOf(offsets);
    }
    /** 相邻两段危险石缘隔得不远时连成一段。 */
    private static final int JOIN_GAP = 8;
    /** 成段护栏的最短长度。不足此数时，落差够大或临水的补足，其余不铺。 */
    private static final int MIN_RUN = 8;
    /** 四格落差，低于此数的零星坎边不值得单独立栏。 */
    private static final int SEVERE_DROP2 = 8;
    private RoadGuardrailPlanner() {}

    public static List<Cell> apply(List<Cell> cells, List<Point> line, RoadGuardrailRules rules,
                                   int curbRise2, int seaLevel, ToIntBiFunction<Integer, Integer> ground) {
        return applyNetwork(cells, List.of(line), rules, curbRise2, seaLevel, ground);
    }

    public static List<Cell> applyNetwork(List<Cell> cells, List<List<Point>> lines, RoadGuardrailRules rules,
                                          int curbRise2, int seaLevel, ToIntBiFunction<Integer, Integer> ground) {
        var all = new Long2ObjectOpenHashMap<Cell>(cells.size());
        cells.forEach(c -> all.put(c.key(), c));
        var indices = new Long2IntOpenHashMap();
        indices.defaultReturnValue(-1);
        for (var line : lines) {
            for (int i = 0; i < line.size(); i++) {
                long key = Cell.key(line.get(i).x(), line.get(i).z());
                int nearest = Math.min(i, line.size() - 1 - i);
                int old = indices.get(key);
                if (old < 0 || nearest < old) indices.put(key, nearest);
            }
        }
        Map<Long, Cell> eligible = new HashMap<>();
        Set<Long> selected = new HashSet<>();
        Set<Long> severe = new HashSet<>();
        for (Cell c : cells) {
            if (c.existing() || c.band() != 2) continue;
            // 削角末端有时只在对角碰到道路，四面都已是整地坡脚。这一格不能单独长出栏柱。
            if (c.cut() == RoadCut.FLUSH && surroundedByGrade(c, all)) continue;
            int nearest = -1, best = Integer.MAX_VALUE;
            Point point = null;
            for (var offset : NEAREST) {
                if (offset.distance > best) break;
                int x = c.x() + offset.dx, z = c.z() + offset.dz;
                int index = indices.get(Cell.key(x, z));
                if (index >= 0 && (nearest < 0 || index < nearest)) {
                    nearest = index;
                    best = offset.distance;
                    point = new Point(x, z);
                }
            }
            if (nearest < rules.endGap) continue;
            boolean exterior = false;
            for (int[] d : DIRECTIONS) {
                Cell n = all.get(Cell.key(c.x() + d[0], c.z() + d[1]));
                if (n == null || n.band() == 3) {
                    exterior = true;
                    break;
                }
            }
            if (!exterior) continue;
            eligible.put(c.key(), c);
            int dx = c.x() - point.x(), dz = c.z() - point.z();
            int sx = Math.abs(dx) >= Math.abs(dz) ? Integer.signum(dx) : 0;
            int sz = sx == 0 ? Integer.signum(dz) : 0;
            int y = ground.applyAsInt(c.x() + sx * rules.probeDistance, c.z() + sz * rules.probeDistance);
            int carriage2 = c.cut() == RoadCut.FLUSH ? c.feet2() : c.feet2() - curbRise2;
            if (y < seaLevel || carriage2 - y * 2 >= rules.minDrop2) selected.add(c.key());
            if (y < seaLevel || carriage2 - y * 2 >= SEVERE_DROP2) severe.add(c.key());
        }

        spread(selected, eligible, rules.runPadding);
        joinRuns(selected, eligible);
        keepLongRuns(selected, severe, eligible);

        // 每一对对角相邻的护栏只补一个拐角格（两侧遍历去重），防止在转角同时补出 2×2 栏杆团块。
        Set<Long> corners = new HashSet<>();
        var ordered = selected.stream().sorted().toList();
        for (long key : ordered) {
            Cell c = all.get(key);
            for (int dx : new int[]{-1, 1}) {
                for (int dz : new int[]{-1, 1}) {
                    long diag = Cell.key(c.x() + dx, c.z() + dz);
                    if (!selected.contains(diag) || diag <= key) continue;
                    long ka = Cell.key(c.x() + dx, c.z()), kb = Cell.key(c.x(), c.z() + dz);
                    if (selected.contains(ka) || selected.contains(kb)
                            || corners.contains(ka) || corners.contains(kb)) continue;
                    Cell a = all.get(ka), b = all.get(kb);
                    Cell dCell = all.get(diag);
                    boolean aOk = a != null && a.band() == 2
                            && Math.abs(a.top2() - c.top2()) <= rules.maxJoinStep2
                            && Math.abs(a.top2() - dCell.top2()) <= rules.maxJoinStep2;
                    boolean bOk = b != null && b.band() == 2
                            && Math.abs(b.top2() - c.top2()) <= rules.maxJoinStep2
                            && Math.abs(b.top2() - dCell.top2()) <= rules.maxJoinStep2;
                    Cell corner = null;
                    if (aOk && bOk) {
                        boolean aExt = eligible.containsKey(ka), bExt = eligible.containsKey(kb);
                        if (aExt != bExt) corner = aExt ? a : b;
                        else corner = ka < kb ? a : b;
                    } else if (aOk) {
                        corner = a;
                    } else if (bOk) {
                        corner = b;
                    }
                    if (corner != null) corners.add(corner.key());
                }
            }
        }
        selected.addAll(corners);
        pruneTwoByTwoClumps(selected, eligible, all);

        List<Cell> result = new ArrayList<>();
        for (Cell c : cells) {
            int mask = -1;
            if (selected.contains(c.key())) {
                mask = 0;
                for (int i = 0; i < 4; i++) {
                    int[] d = DIRECTIONS[i];
                    Cell n = all.get(Cell.key(c.x() + d[0], c.z() + d[1]));
                    if (n != null && selected.contains(n.key()) && Math.abs(n.top2() - c.top2()) <= rules.maxJoinStep2) {
                        mask |= 1 << i;
                        if (n.top2() - c.top2() > 1) mask |= 16 << i;
                    }
                }
            }
            result.add(c.withRail(mask));
        }
        return List.copyOf(result);
    }

    /** 优先沿四邻外缘；仅在 45° 斜切石缘没有四邻过渡格时才走对角，避免把转角扩成厚块。 */
    private static List<Long> along(long key, Map<Long, Cell> eligible) {
        var c = eligible.get(key);
        var next = new ArrayList<Long>(4);
        for (int[] d : DIRECTIONS) {
            long n = Cell.key(c.x() + d[0], c.z() + d[1]);
            if (eligible.containsKey(n)) next.add(n);
        }
        for (int dx : new int[]{-1, 1}) for (int dz : new int[]{-1, 1}) {
            long n = Cell.key(c.x() + dx, c.z() + dz);
            if (eligible.containsKey(n) && !eligible.containsKey(Cell.key(c.x() + dx, c.z()))
                    && !eligible.containsKey(Cell.key(c.x(), c.z() + dz))) next.add(n);
        }
        return next;
    }

    /** 沿石缘向外延伸若干格，返回新添的格子。 */
    private static Set<Long> spread(Set<Long> selected, Map<Long, Cell> eligible, int steps) {
        var added = new HashSet<Long>();
        Collection<Long> edge = selected;
        for (int step = 0; step < steps && !edge.isEmpty(); step++) {
            var next = new HashSet<Long>();
            for (long key : edge) for (long n : along(key, eligible)) if (!selected.contains(n)) next.add(n);
            added.addAll(next);
            selected.addAll(next);
            edge = next;
        }
        return added;
    }

    /** 从两端各伸出半个间隔再收回来，只有伸手能碰上的两段会留下中间的部分。 */
    private static void joinRuns(Set<Long> selected, Map<Long, Cell> eligible) {
        var bridge = spread(selected, eligible, JOIN_GAP / 2);
        var open = new HashSet<Long>();
        for (long key : bridge) for (long n : along(key, eligible)) if (!selected.contains(n)) open.add(n);
        for (int step = 0; step < JOIN_GAP / 2 && !open.isEmpty(); step++) {
            var next = new HashSet<Long>();
            for (long key : open) for (long n : along(key, eligible)) if (bridge.remove(n)) next.add(n);
            selected.removeAll(next);
            open = next;
        }
    }

    private static void keepLongRuns(Set<Long> selected, Set<Long> severe, Map<Long, Cell> eligible) {
        var seen = new HashSet<Long>();
        for (long start : selected.stream().sorted().toList()) {
            if (!seen.add(start)) continue;
            var run = new HashSet<Long>();
            var queue = new ArrayDeque<Long>(List.of(start));
            while (!queue.isEmpty()) {
                long key = queue.poll();
                run.add(key);
                for (long n : along(key, eligible)) if (selected.contains(n) && seen.add(n)) queue.add(n);
            }
            if (run.size() >= MIN_RUN) continue;
            if (run.stream().noneMatch(severe::contains)) {
                selected.removeAll(run);
                continue;
            }
            while (run.size() < MIN_RUN && !spread(run, eligible, 1).isEmpty()) {}
            selected.addAll(run);
            seen.addAll(run);
        }
    }

    private static boolean surroundedByGrade(Cell cell, Map<Long, Cell> all) {
        for (var d : DIRECTIONS) {
            var neighbor = all.get(Cell.key(cell.x() + d[0], cell.z() + d[1]));
            if (neighbor == null || neighbor.band() != 3) return false;
        }
        return true;
    }

    /** 拆除任何 2×2 实心护栏团块中偏内侧的那一格，保持四邻连通且整段维持单列线条。 */
    private static void pruneTwoByTwoClumps(Set<Long> selected, Map<Long, Cell> eligible, Map<Long, Cell> all) {
        // 去掉柱子不会形成新的实心方阵，全路网只需按固定顺序扫描一次。
        for (long key : selected.stream().sorted().toList()) {
            if (!selected.contains(key)) continue;
            Cell origin = all.get(key);
            int x = origin.x(), z = origin.z();
            long[] quad = {key, Cell.key(x + 1, z), Cell.key(x, z + 1), Cell.key(x + 1, z + 1)};
            if (!selected.contains(quad[1]) || !selected.contains(quad[2]) || !selected.contains(quad[3])) continue;
            long drop = key;
            int worstScore = Integer.MIN_VALUE;
            for (long q : quad) {
                int score = clumpDropScore(all.get(q), eligible, all);
                if (score > worstScore || (score == worstScore && q > drop)) {
                    worstScore = score;
                    drop = q;
                }
            }
            selected.remove(drop);
        }
    }

    private static int clumpDropScore(Cell c, Map<Long, Cell> eligible, Map<Long, Cell> all) {
        int score = 0;
        if (!eligible.containsKey(c.key())) score += 100;
        if (c.cut() == RoadCut.FLUSH) score += 20;
        int carriageTouch = 0;
        for (int[] d : DIRECTIONS) {
            Cell n = all.get(Cell.key(c.x() + d[0], c.z() + d[1]));
            if (n != null && n.band() < 2) carriageTouch++;
        }
        score += carriageTouch * 4;
        return score;
    }
}
