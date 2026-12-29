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
    /** 连续可切的横排不足此数时整段留用方块铺法，免得锯齿路面里夹几块斜砖。 */
    private static final int MIN_ROWS = 6;

    private RoadDiagonals() {}

    // 统一从西朝东量，反向规划同一条路时半格踏步也落在同一条对角线上。
    private record Run(Point start, int dz, int length, int first, int step, boolean sharpLow, boolean sharpHigh) {
        long key(int s, int u) {
            return Cell.key(start.x() + (s + u) / 2, start.z() + dz * ((s - u) / 2));
        }

        int station(int s) { return first + step * ((s + 1) / 2); }

        int centerHeight(Map<Long, Cell> body, int s) {
            return body.get(key(s, s & 1)).feet2();
        }
    }

    private static int edgeU(int width) {
        return Math.max(width - 1, (int)Math.ceil(width / Math.sqrt(2)));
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
            boolean sharpAtI = i > 0
                    && Math.abs(line.get(i).x() - line.get(i - 1).x()) == 1
                    && Math.abs(line.get(i).z() - line.get(i - 1).z()) == 1;
            boolean sharpAtEnd = end + 1 < line.size()
                    && Math.abs(line.get(end + 1).x() - line.get(end).x()) == 1
                    && Math.abs(line.get(end + 1).z() - line.get(end).z()) == 1;
            int minLength = (sharpAtI || sharpAtEnd) ? width + 1 : Math.max(3, width - 1);
            if (end - i >= minLength) {
                int first = dx > 0 ? i : end;
                boolean sharpLow = dx > 0 ? sharpAtI : sharpAtEnd;
                boolean sharpHigh = dx > 0 ? sharpAtEnd : sharpAtI;
                runs.add(new Run(line.get(first), dx * dz, end - i, first, dx, sharpLow, sharpHigh));
            }
            i = end;
        }
        return runs;
    }

    /** 方形印章只决定路权。按投影重取路面高度，再交由全路幅拟合检查土方和衔接。 */
    static void project(Map<Long, Cell> body, List<Point> line, int width, int[] profile) {
        for (var run : runs(line, width)) {
            int lowS = run.sharpLow ? width : Math.max(2, width - 2);
            int highS = run.length * 2 - (run.sharpHigh ? width : Math.max(2, width - 2));
            for (int s = lowS; s <= highS; s++) {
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

    /**
     * 完整路幅拟合只约束格心。深挖地段的低半边、填方外沿的高半边还需要半格余量。
     * 在划分路带前给整排找同一个标高；两端接不回原路时保留原坡，不引发选线重算。
     */
    static void fitSlopes(Map<Long, Cell> body, List<Point> line, Map<Long, Cell> fixed, RoadRules rules,
                          ToIntBiFunction<Integer, Integer> height) {
        fitSlopes(body, line, rules.width, fixed, rules, height);
    }

    static void fitSlopes(Map<Long, Cell> body, List<Point> line, int width, Map<Long, Cell> fixed, RoadRules rules,
                          ToIntBiFunction<Integer, Integer> height) {
        int stamp = width - 1;
        int edge = edgeU(width);
        // 转弯和岔口的多余列由下面的占位检查挡住，直段首尾可以一直找平到削角的起点。
        int margin = Math.max(2, width - 2);
        int curb = edge + 2 * rules.style.curbWidth();
        int rise = rules.style.curbRise2();
        int limit = 2 * rules.maxEarthwork;
        for (var run : runs(line, width)) {
            int end = 2 * run.length - margin;
            if (end < margin + 2) continue;
            int[] low = new int[end + 1], high = new int[end + 1];
            int first = margin;
            for (int s = margin; s <= end; s++) {
                int center = run.centerHeight(body, s);
                // 踏面相对原标高可以让出一级踏步和一道石缘。较低的三角还要再低半格。
                int lowestTop = center - 1 - rise;
                low[s] = lowestTop - 1;
                high[s] = center + 1 + rise;
                for (int u = -curb + ((curb + s) & 1); u <= curb; u += 2) {
                    long key = run.key(s, u);
                    int distance = Math.abs(u);
                    if (fixed.containsKey(key) || body.containsKey(key) != (distance <= stamp)) {
                        high[s] = low[s] - 1;
                        break;
                    }
                    int earth = 2 * height.applyAsInt((int)(key >> 32), (int)key);
                    // 最外侧与自然地表共格。崖边本就没有承托的外半格，不挤占内侧整条路的净空。
                    if (distance == curb && earth + limit < lowestTop + rise) continue;
                    low[s] = Math.max(low[s], earth - limit);
                    high[s] = Math.min(high[s], earth + limit - (distance >= edge ? rise : 0));
                }
                if (low[s] > high[s]) {
                    fitRows(body, fixed, run, stamp, first, s - 1, low, high);
                    first = s + 1;
                }
            }
            fitRows(body, fixed, run, stamp, first, end, low, high);
        }
    }

    /** 一处接不上时只让出那一排，两侧各自继续找平。 */
    private static void fitRows(Map<Long, Cell> body, Map<Long, Cell> fixed, Run run, int stamp,
                                int first, int last, int[] low, int[] high) {
        while (last - first >= 2) {
            int stuck = fitRun(body, fixed, run, stamp, first, last, low.clone(), high.clone());
            if (stuck < 0) return;
            if (stuck <= first) first++;
            else if (stuck >= last) last--;
            else {
                fitRows(body, fixed, run, stamp, first, stuck - 1, low, high);
                first = stuck;
            }
        }
    }

    /** 整段找平，成功返回 -1，否则返回接不上的那一排，不改路面。 */
    private static int fitRun(Map<Long, Cell> body, Map<Long, Cell> fixed, Run run, int stamp,
                              int first, int last, int[] low, int[] high) {
        // 踏面在两排之间共享。直接拟合每排的最高点会偶尔抬出一排孤峰，两边都接不到它。
        low[first - 1] = low[first];
        high[first - 1] = high[first];
        for (int s = first; s < last; s++) {
            low[s] = Math.max(low[s], low[s + 1]);
            high[s] = Math.min(high[s], high[s + 1]);
        }
        // 朝向原路的半边接外排，另一半可以从接缝下降半格，但端排的最高点仍须可达。
        for (int s : new int[]{first, last}) {
            int next = s == first ? first - 1 : last + 1;
            int outer = s == first ? first - 1 : last;
            int inner = s == first ? first : last - 1;
            for (int u = -stamp - 1 + (s & 1); u <= stamp + 1; u += 2) {
                long key = run.key(next, u);
                Cell other = body.getOrDefault(key, fixed.get(key));
                if (other == null) continue;
                low[outer] = Math.max(low[outer], other.feet2() - 1);
                high[outer] = Math.min(high[outer], other.feet2() + 1);
                high[inner] = Math.min(high[inner], other.feet2() + 1);
            }
        }
        for (int s = first - 1; s <= last; s++) {
            if (s >= first) {
                low[s] = Math.max(low[s], low[s - 1] - 1);
                high[s] = Math.min(high[s], high[s - 1] + 1);
            }
            if (low[s] > high[s]) return s;
        }
        int next = Math.clamp(Math.min(run.centerHeight(body, last), run.centerHeight(body, last + 1)),
                low[last], high[last]);
        for (int s = last - 1; s >= first - 1; s--) {
            low[s] = Math.max(low[s], next - 1);
            high[s] = Math.min(high[s], next + 1);
            int preferred = Math.min(run.centerHeight(body, s), run.centerHeight(body, s + 1));
            int seam = Math.clamp(preferred, low[s], high[s]);
            int y = Math.max(seam, next);
            next = seam;
            for (int u = -stamp + ((s + 1) & 1); u <= stamp; u += 2) {
                long key = run.key(s + 1, u);
                Cell old = body.get(key);
                if (old.feet2() != y) body.put(key, new Cell(old.x(), old.z(), y, false));
            }
        }
        return -1;
    }

    /** 路口和门前接坡已经锁定。只在完整、等高的投影行上切面，不添加任何新列。 */
    static void apply(Map<Long, Cell> road, List<Point> line, int width, LongSet fixed,
                      RoadRules rules, int sea, ToIntBiFunction<Integer, Integer> ground) {
        // u 的一个单位垂直于道路时只有 1/√2 格。三格支路需要借用已获准的内圈石缘，
        // 否则 u=±2 留给玩家的宽度只有 2.83 格。只在路网合并后处理这些列。
        int stamp = width - 1;
        int edge = edgeU(width);
        int stone = edge - rules.diagonal.edgeWidthU();
        int curb = edge + 2 * rules.style.curbWidth();
        // 90° 急转弯的两道外缘相交于 s=curb，需保留交点归整块弯道；
        // 135° 缓弯和枢纽端头则可贴近过渡，避免短斜坡整段退化成粗锯齿。
        int sharpMargin = Math.max(width, curb);
        int gentleMargin = Math.max(2, width - 2);
        for (var run : runs(line, width)) {
            int lowMargin = run.sharpLow ? sharpMargin : gentleMargin;
            int highMargin = run.sharpHigh ? sharpMargin : gentleMargin;
            if (lowMargin + highMargin + 2 > run.length * 2) continue;
            boolean[] clear = new boolean[run.length * 2 + 1];
            for (int s = lowMargin; s <= run.length * 2 - highMargin; s++)
                clear[s] = open(road, run, s, stamp, edge, curb, fixed);
            var rows = new ArrayList<Row>();
            int cuttable = 0;
            scan: for (int s = lowMargin + 1; s < run.length * 2 - highMargin; s++) {
                cuttable++;
                if (!clear[s - 1] || !clear[s] || !clear[s + 1]) continue;
                // 相邻行都记上沿，所以共边取两者较低的一边。陡坡可能每行都换阶，包括奇数行。
                int top = run.centerHeight(road, s);
                int before = Math.min(top, run.centerHeight(road, s - 1));
                int after = Math.min(top, run.centerHeight(road, s + 1));
                if (Math.abs(before - after) > 1 || Math.max(before, after) != top) continue;
                Corner high = null;
                if (before != after) {
                    int sign = Integer.signum(after - before);
                    high = Corner.at(sign, sign * run.dz);
                }
                var row = new ArrayList<Cell>(curb + 1);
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
                    if (next.bottom2() < earth - 2 * rules.maxEarthwork || next.top2() > earth + 2 * rules.maxEarthwork) {
                        // 崖外的地表过渡可以沿用原石缘。内侧石缘、砖带和路面必须整排一起完成。
                        if (distance == curb) continue;
                        continue scan;
                    }
                    row.add(next);
                }
                rows.add(new Row(s, before, row));
            }
            int needed = Math.min(MIN_ROWS, cuttable);
            for (int first = 0; first < rows.size(); ) {
                int next = first + 1;
                while (next < rows.size() && rows.get(next).s == rows.get(next - 1).s + 1) next++;
                if (next - first >= needed) for (var row : rows.subList(first, next)) {
                    for (var cell : row.cells) road.put(cell.key(), cell);
                    grade(road, run, row.s, curb, row.before + rules.style.curbRise2(), fixed, rules, ground);
                }
                first = next;
            }
        }
    }

    private record Row(int s, int before, List<Cell> cells) {}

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
                // 陡崖处已退为缓坡的地表不侵入通行面；三格支路借用的那圈石缘仍须完整。
                if (cell != null && cell.band() == 3 && edge == stamp) continue;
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
