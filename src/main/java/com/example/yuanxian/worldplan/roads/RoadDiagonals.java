package com.example.yuanxian.worldplan.roads;

import com.example.yuanxian.worldplan.roads.RoadAStar.Point;
import com.example.yuanxian.worldplan.roads.RoadCut.Corner;
import com.example.yuanxian.worldplan.roads.RoadPlan.Cell;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntBiFunction;

/** 只处理连续 45° 直段。局部坐标 s=x±z 沿路向，u=x∓z 沿横断面，两个坐标同奇偶。 */
final class RoadDiagonals {
    private RoadDiagonals() {}

    // 统一从西朝东量，反向规划同一条路时半格踏步也落在同一条对角线上。
    private record Run(Point start, int dz, int length, int first, int step) {
        long key(int s, int u) {
            return Cell.key(start.x() + (s + u) / 2, start.z() + dz * ((s - u) / 2));
        }

        int station(int s) { return first + step * ((s + 1) / 2); }
    }

    private static List<Run> runs(List<Point> line, int width) {
        List<Run> runs = new ArrayList<>();
        int i = 0;
        while (i + 1 < line.size()) {
            Point a = line.get(i), b = line.get(i + 1);
            int dx = b.x() - a.x(), dz = b.z() - a.z();
            if (Math.abs(dx) != 1 || Math.abs(dz) != 1) {
                i++;
                continue;
            }
            int end = i + 1;
            while (end + 1 < line.size()) {
                Point next = line.get(end + 1);
                if (next.x() != line.get(end).x() + dx || next.z() != line.get(end).z() + dz) break;
                end++;
            }
            if (end - i > width) {
                int first = dx > 0 ? i : end;
                runs.add(new Run(line.get(first), dx * dz, end - i, first, dx));
            }
            i = end;
        }
        return runs;
    }

    /** 方形印章只决定路权。按投影重取路面高度，再交由全路幅拟合检查土方和衔接。 */
    static void project(Map<Long, Cell> body, List<Point> line, int width, int[] profile) {
        for (var run : runs(line, width)) {
            for (int s = width; s <= run.length * 2 - width; s++) {
                // 格心恰在换阶线上时，只记两个三角的上沿。全路幅拟合后再还原相邻行的共边高度。
                int top = Math.max(profile[run.station(s)], profile[run.station(s + 1)]);
                int reach = width - 1 - (s & 1);
                if (body.containsKey(run.key(s, reach + 2)) || body.containsKey(run.key(s, -reach - 2))) continue;
                for (int u = -reach; u <= reach; u += 2) {
                    long key = run.key(s, u);
                    Cell cell = body.get(key);
                    if (cell != null && cell.feet2() != top)
                        body.put(key, new Cell(cell.x(), cell.z(), top, false));
                }
            }
        }
    }

    /** 路口和门前接坡已经锁定。只在完整、等高的投影行上切面，不添加任何新列。 */
    static void apply(Map<Long, Cell> road, List<Point> line, int width, LongSet fixed,
                      RoadRules rules, int sea, ToIntBiFunction<Integer, Integer> ground) {
        // u 的一个单位垂直于道路时只有 1/√2 格。三格支路需要借用已获准的内圈石缘，
        // 否则 u=±2 留给玩家的宽度只有 2.83 格。只在路网合并后处理这些列。
        int stamp = width - 1;
        int edge = Math.max(stamp, (int)Math.ceil(width / Math.sqrt(2)));
        int stone = edge - rules.diagonal.edgeWidthU();
        int curb = edge + 2 * rules.style.curbWidth();
        // 急转弯的两道外缘相交于 s=curb。交点归整块弯道，不能交给后一段再切一次。
        int margin = Math.max(width, curb);
        var row = new ArrayList<Cell>(curb + 1);
        for (var run : runs(line, width)) {
            boolean[] clear = new boolean[run.length * 2 + 1];
            for (int s = margin; s <= run.length * 2 - margin; s++)
                clear[s] = open(road, run, s, stamp, edge, curb, fixed);
            rows: for (int s = margin + 1; s < run.length * 2 - margin; s++) {
                if (!clear[s - 1] || !clear[s] || !clear[s + 1]) continue;
                // 相邻行都记上沿，所以共边取两者较低的一边。陡坡可能每行都换阶，包括奇数行。
                int top = road.get(run.key(s, s & 1)).feet2();
                int neighbor = (s + 1) & 1;
                int before = Math.min(top, road.get(run.key(s - 1, neighbor)).feet2());
                int after = Math.min(top, road.get(run.key(s + 1, neighbor)).feet2());
                if (Math.abs(before - after) > 1 || Math.max(before, after) != top) continue;
                Corner high = null;
                if (before != after) {
                    int sign = Integer.signum(after - before);
                    high = Corner.at(sign, sign * run.dz);
                }
                row.clear();
                for (int u = -curb + ((curb + s) & 1); u <= curb; u += 2) {
                    long key = run.key(s, u);
                    Cell old = road.get(key);
                    if (old == null) continue;
                    int groundY = ground.applyAsInt(old.x(), old.z());
                    int distance = Math.abs(u);
                    int band = distance <= stone ? 0 : distance <= edge ? 1 : 2;
                    int feet = band == 2 ? top + rules.style.curbRise2() : top;
                    boolean boundary = distance == stone || distance == edge || distance == curb && groundY > sea;
                    int side = Integer.signum(u);
                    Corner outer = boundary ? Corner.at(side, -side * run.dz) : null;
                    // 缓坡第一片取最近整格；坡向也在换阶时取两级之间的整格，避免再跳一级。
                    boolean bankUp = outer != null && band == 2 && high == null && (feet & 1) != 0 && groundY * 2 > feet;
                    var cut = RoadCut.of(outer, high, bankUp);
                    Cell next = new Cell(old.x(), old.z(), feet, false, band, -1, null, cut);
                    int earth = Math.max(sea + 1, groundY) * 2;
                    // 地形太陡、任一侧无法容纳斜拼时，整排保留整块铺装和原有的石缘。
                    if (next.bottom2() < earth - 2 * rules.maxEarthwork || next.top2() > earth + 2 * rules.maxEarthwork)
                        continue rows;
                    row.add(next);
                }
                for (var cell : row) road.put(cell.key(), cell);
                grade(road, run, s, curb, before + rules.style.curbRise2(), fixed, rules, ground);
            }
        }
    }

    private static boolean open(Map<Long, Cell> road, Run run, int s, int stamp, int edge, int curb, LongSet fixed) {
        var center = road.get(run.key(s, s & 1));
        if (center == null) return false;
        for (int u = -curb + ((curb + s) & 1); u <= curb; u += 2) {
            long key = run.key(s, u);
            if (fixed.contains(key)) return false;
            var cell = road.get(key);
            if (cell != null && cell.cut().split()) return false;
            if (Math.abs(u) <= stamp) {
                if (cell == null || cell.existing() || cell.stairFacing() != null || cell.band() >= 2
                        || cell.feet2() != center.feet2()) return false;
            } else {
                if (cell == null && edge > stamp) return false;
                int expectedBand = Math.abs(u) > stamp + 2 ? 3 : 2;
                if (cell != null && cell.band() != expectedBand) return false;
            }
        }
        return true;
    }

    private static void grade(Map<Long, Cell> road, Run run, int s, int curb, int curb2, LongSet fixed,
                              RoadRules rules, ToIntBiFunction<Integer, Integer> ground) {
        int width = rules.style.gradeWidth();
        int first = curb + 2 - ((curb + s) & 1);
        for (int sign : new int[]{-1, 1}) {
            // 若两条官道共用缓坡，保留并集整地器选择的地表，不从另一条路脚下删列。
            boolean shared = false;
            for (int u = first; u <= curb + 4 * width; u += 2) {
                Cell other = road.get(run.key(s, sign * u));
                if (other != null && other.band() != 3) {
                    shared = true;
                    break;
                }
            }
            if (shared) continue;
            for (int u = first; u <= curb + 2 * width; u += 2) {
                long key = run.key(s, sign * u);
                Cell old = road.get(key);
                if (old == null || fixed.contains(key)) continue;
                if (u > curb + width) {
                    road.remove(key);
                } else {
                    int ground2 = ground.applyAsInt(old.x(), old.z()) * 2;
                    int height = RoadOfficialStyle.grade(curb2, ground2, u - curb, width);
                    if (Math.abs(height - ground2) <= 2 * rules.maxEarthwork)
                        road.put(key, new Cell(old.x(), old.z(), height, false, 3));
                }
            }
        }
    }
}
