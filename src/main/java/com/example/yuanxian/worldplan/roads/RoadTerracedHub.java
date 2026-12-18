package com.example.yuanxian.worldplan.roads;

import com.example.yuanxian.worldplan.roads.RoadAStar.Point;
import com.example.yuanxian.worldplan.roads.RoadJunctionPlanner.Connector;
import com.example.yuanxian.worldplan.roads.RoadJunctionPlanner.Hub;
import com.example.yuanxian.worldplan.roads.RoadJunctionPlanner.Terrace;
import com.example.yuanxian.worldplan.roads.RoadPlan.Cell;
import net.minecraft.core.Direction;

import java.util.*;
import java.util.function.ToIntBiFunction;

/**
 * 负责生成任意级数的可拓展错台枢纽、收口路口夹缝凹槽，以及清理拟合后的孤立单格凹凸。
 */
final class RoadTerracedHub {
    private static final int[][] CARDINAL = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    private static final int MAX_TIERS = 8;

    private record BranchProbe(int x, int z, int u, int v, int width, int feet2) {}

    private RoadTerracedHub() {}

    static int maxReservationReach(RoadRules rules) {
        var j = rules.junctions;
        int extended = Math.max(j.crossRadius() * 3, j.mergeDistance() + j.crossRadius());
        return extended + j.centerSearchRadius() + rules.style.curbWidth() + rules.style.gradeWidth();
    }

    /**
     * 按优先级为同一分岔点生成有界候选枢纽列表：
     * 平坦地形优先单级削角平场；坡地优先按实际高差与来路分布生成多级错台广场，
     * 场地受限时逐步收窄或减少级数，最后退回到最小单级平场。
     */
    static List<Hub> candidates(int sx, int sz, int branches, int seedWidth, int initialRadius,
                                List<RoadPlan> routes, Map<Long, Cell> original, Map<Long, Integer> owners,
                                Map<Long, Cell> fixed, ToIntBiFunction<Integer, Integer> height,
                                RoadRules rules, List<Hub> occupied) {
        Set<Long> used = new HashSet<>();
        for (var h : occupied) {
            for (var c : h.pad()) used.add(c.key());
            for (var conn : h.connectors()) for (var p : conn.points()) used.add(Cell.key(p.x(), p.z()));
        }
        var settings = rules.junctions;
        var offsets = searchOffsets(settings.centerSearchRadius());
        var core = coreCells(sx, sz, seedWidth, original);

        var probes = probeBranches(sx, sz, initialRadius, routes, original, height);
        var slope = detectSlope(sx, sz, initialRadius, probes, original);

        var result = new ArrayList<Hub>();
        var seenSignatures = new HashSet<String>();

        if (slope != null && slope.span >= 2) {
            // 按半宽、级数上限与偏移位置生成多级错台候选。
            var tierPlans = buildTierPlans(slope, probes, rules.stairFlightLimit);
            for (int halfV = initialRadius; halfV >= settings.minimumRadius(); halfV--) {
                for (var plan : tierPlans) {
                    for (var offset : offsets) {
                        var hub = tryBuildTerraced(sx + offset.x(), sz + offset.z(), branches, halfV,
                                slope.uphill, plan, probes, core, original, owners, fixed, height, rules, used);
                        if (hub != null && seenSignatures.add(signature(hub))) {
                            result.add(hub);
                            break; // 同一 (halfV, plan) 取最近偏移即可，避免候选数量膨胀
                        }
                    }
                }
            }
        }

        // 单级削角平场作为平地首选及受限地形的兜底候选。
        for (int radius = initialRadius; radius >= settings.minimumRadius(); radius--) {
            for (var offset : offsets) {
                var hub = tryBuildSingle(sx + offset.x(), sz + offset.z(), branches, radius,
                        settings.cornerCut(), core, original, owners, fixed, height, rules, used);
                if (hub != null && seenSignatures.add(signature(hub))) {
                    result.add(hub);
                    break;
                }
            }
        }

        return List.copyOf(result);
    }

    private record Slope(Direction uphill, int lowH, int highH, int span) {}

    private static List<Point> searchOffsets(int search) {
        var offsets = new ArrayList<Point>();
        for (int dx = -search; dx <= search; dx++) {
            for (int dz = -search; dz <= search; dz++) offsets.add(new Point(dx, dz));
        }
        offsets.sort(Comparator.comparingInt((Point p) -> Math.abs(p.x()) + Math.abs(p.z()))
                .thenComparingInt(Point::x).thenComparingInt(Point::z));
        return offsets;
    }

    private static List<Cell> coreCells(int sx, int sz, int seedWidth, Map<Long, Cell> original) {
        var core = new ArrayList<Cell>();
        for (int dx = -seedWidth / 2; dx <= seedWidth / 2; dx++) {
            for (int dz = -seedWidth / 2; dz <= seedWidth / 2; dz++) {
                var c = original.get(Cell.key(sx + dx, sz + dz));
                if (c != null) core.add(c);
            }
        }
        return core;
    }

    private static List<BranchProbe> probeBranches(int sx, int sz, int initialRadius, List<RoadPlan> routes,
                                                   Map<Long, Cell> original, ToIntBiFunction<Integer, Integer> height) {
        int probeDist = initialRadius + 3;
        var probes = new ArrayList<BranchProbe>();
        var seenBuckets = new HashSet<Long>();
        for (var route : routes) {
            var line = route.centerline();
            for (int i = 0; i < line.size(); i++) {
                var p = line.get(i);
                if (Math.max(Math.abs(p.x() - sx), Math.abs(p.z() - sz)) > 1) continue;
                for (int dir : new int[]{-1, 1}) {
                    int idx = i + dir;
                    Point sample = null;
                    while (idx >= 0 && idx < line.size()) {
                        var q = line.get(idx);
                        int dist = Math.max(Math.abs(q.x() - sx), Math.abs(q.z() - sz));
                        if (dist >= 3) sample = q;
                        if (dist >= probeDist) break;
                        idx += dir;
                    }
                    if (sample == null) continue;
                    int dx = sample.x() - sx, dz = sample.z() - sz;
                    long bucket = Cell.key(Integer.signum(dx) * 4 + (dx / 3), Integer.signum(dz) * 4 + (dz / 3));
                    if (!seenBuckets.add(bucket)) continue;
                    var cell = original.get(Cell.key(sample.x(), sample.z()));
                    int feet = cell != null ? cell.feet2() : height.applyAsInt(sample.x(), sample.z()) * 2;
                    probes.add(new BranchProbe(sample.x(), sample.z(), dx, dz, route.width(), feet));
                }
                break;
            }
        }
        return probes;
    }

    private static Slope detectSlope(int sx, int sz, int initialRadius, List<BranchProbe> probes,
                                     Map<Long, Cell> original) {
        int sampleReach = initialRadius + 4;
        var samples = new ArrayList<Cell>();
        for (int dx = -sampleReach; dx <= sampleReach; dx++) {
            for (int dz = -sampleReach; dz <= sampleReach; dz++) {
                var c = original.get(Cell.key(sx + dx, sz + dz));
                if (c != null) samples.add(c);
            }
        }
        if (samples.isEmpty()) return null;

        double sumX = 0, sumZ = 0, sumH = 0;
        for (var c : samples) {
            sumX += c.x() - sx;
            sumZ += c.z() - sz;
            sumH += c.feet2();
        }
        double n = samples.size();
        double meanX = sumX / n, meanZ = sumZ / n, meanH = sumH / n;
        double gx = 0, gz = 0;
        for (var c : samples) {
            double dh = c.feet2() - meanH;
            gx += (c.x() - sx - meanX) * dh;
            gz += (c.z() - sz - meanZ) * dh;
        }
        if (Math.abs(gx) < 1e-6 && Math.abs(gz) < 1e-6) return null;

        Direction uphill = Math.abs(gx) >= Math.abs(gz)
                ? (gx >= 0 ? Direction.EAST : Direction.WEST)
                : (gz >= 0 ? Direction.SOUTH : Direction.NORTH);
        int ux = uphill.getStepX(), uz = uphill.getStepZ();

        var lowList = new ArrayList<Integer>();
        var highList = new ArrayList<Integer>();
        for (var c : samples) {
            int u = (c.x() - sx) * ux + (c.z() - sz) * uz;
            if (u <= -2) lowList.add(c.feet2());
            else if (u >= 2) highList.add(c.feet2());
        }
        for (var b : probes) {
            int u = (b.x - sx) * ux + (b.z - sz) * uz;
            if (u <= -2) lowList.add(b.feet2);
            else if (u >= 2) highList.add(b.feet2);
        }
        if (lowList.isEmpty() || highList.isEmpty()) return null;
        lowList.sort(Integer::compareTo);
        highList.sort(Integer::compareTo);
        int lowH = lowList.get(lowList.size() / 4);
        int highH = highList.get((highList.size() * 3) / 4);
        for (var b : probes) {
            int u = (b.x - sx) * ux + (b.z - sz) * uz;
            if (u <= -2) lowH = Math.min(lowH, b.feet2);
            if (u >= 2) highH = Math.max(highH, b.feet2);
        }
        int span = highH - lowH;
        return span >= 2 ? new Slope(uphill, lowH, highH, span) : null;
    }

    /**
     * 为给定坡差生成从精细多级到紧凑两级的台地高程序列列表。
     * 所有目标台地优先取偶数半格高程，以便相邻台地之间由 RoadStairPlanner 铺设整排青石楼梯。
     */
    private static List<int[]> buildTierPlans(Slope slope, List<BranchProbe> probes, int stairFlightLimit) {
        int baseLow = nearestEven(slope.lowH);
        int baseHigh = nearestEven(slope.highH);
        if (baseHigh <= baseLow) {
            if (slope.highH - baseLow >= baseHigh - slope.lowH) baseHigh = baseLow + 2;
            else baseLow = baseHigh - 2;
        }
        int totalRise = baseHigh - baseLow;
        int maxFlightRise = Math.max(2, Math.min(4, stairFlightLimit * 2));

        var plans = new ArrayList<int[]>();
        var seen = new HashSet<String>();

        // 方案 1：含支路中间台地的完整多级错台（步进 2 或 4，适应任意高度差）
        var levels = new TreeSet<Integer>();
        levels.add(baseLow);
        levels.add(baseHigh);
        for (var b : probes) {
            int snapped = nearestEven(b.feet2);
            if (snapped > baseLow && snapped < baseHigh) levels.add(snapped);
        }
        fillLargeGaps(levels, maxFlightRise);
        trimToMaxTiers(levels, MAX_TIERS);
        addPlan(plans, seen, levels);

        // 方案 2：按每级最大步进（2格高差 = 2级楼梯）压缩的紧凑多级错台
        if (totalRise > 2) {
            var compact = new TreeSet<Integer>();
            compact.add(baseLow);
            compact.add(baseHigh);
            fillLargeGaps(compact, Math.max(2, stairFlightLimit * 2));
            trimToMaxTiers(compact, MAX_TIERS);
            addPlan(plans, seen, compact);
        }

        // 方案 3：最简两级错台（低台 + 1步直梯 + 高台），用于空间紧张的山口
        if (totalRise > 2) {
            int midLow = nearestEven((slope.lowH + slope.highH) / 2 - 1);
            var twoTier = new TreeSet<Integer>();
            twoTier.add(midLow);
            twoTier.add(midLow + 2);
            addPlan(plans, seen, twoTier);
        }

        return plans;
    }

    private static void fillLargeGaps(TreeSet<Integer> levels, int maxStepRise) {
        boolean changed = true;
        while (changed && levels.size() < MAX_TIERS) {
            changed = false;
            var list = new ArrayList<>(levels);
            for (int i = 0; i + 1 < list.size(); i++) {
                int a = list.get(i), b = list.get(i + 1);
                if (b - a > maxStepRise) {
                    int mid = nearestEven((a + b) / 2);
                    if (mid <= a) mid = a + 2;
                    if (mid >= b) mid = b - 2;
                    if (mid > a && mid < b && levels.add(mid)) {
                        changed = true;
                        break;
                    }
                }
            }
        }
    }

    private static void trimToMaxTiers(TreeSet<Integer> levels, int maxTiers) {
        while (levels.size() > maxTiers) {
            var list = new ArrayList<>(levels);
            int dropIdx = 1, smallestGap = Integer.MAX_VALUE;
            for (int i = 1; i < list.size() - 1; i++) {
                int gap = list.get(i + 1) - list.get(i - 1);
                if (gap < smallestGap) {
                    smallestGap = gap;
                    dropIdx = i;
                }
            }
            levels.remove(list.get(dropIdx));
        }
    }

    private static void addPlan(List<int[]> plans, Set<String> seen, TreeSet<Integer> levels) {
        if (levels.size() < 2) return;
        int[] arr = levels.stream().mapToInt(Integer::intValue).toArray();
        if (seen.add(Arrays.toString(arr))) plans.add(arr);
    }

    private static int nearestEven(int value) {
        return (int) Math.round(value / 2.0) * 2;
    }

    private static Hub tryBuildTerraced(int cx, int cz, int branches, int halfV, Direction uphill,
                                        int[] tierHeights, List<BranchProbe> probes, List<Cell> core,
                                        Map<Long, Cell> original, Map<Long, Integer> owners, Map<Long, Cell> fixed,
                                        ToIntBiFunction<Integer, Integer> height, RoadRules rules, Set<Long> used) {
        int tiers = tierHeights.length;
        int ux = uphill.getStepX(), uz = uphill.getStepZ();
        int vx = -uz, vz = ux; // 垂直于坡向的横轴单位向量

        // 计算每级台地的沿坡进深（端台与接支路台地宽敞些，中间过渡台保持紧凑整洁）
        int[] depths = new int[tiers];
        int mainDepth = Math.max(rules.width, Math.min(rules.width, halfV + 1));
        int restDepth = Math.max(3, Math.min(4, halfV));
        for (int t = 0; t < tiers; t++) {
            boolean endTier = (t == 0 || t == tiers - 1);
            int depth = endTier ? mainDepth : restDepth;
            for (var b : probes) {
                int bestTier = closestTier(tierHeights, b.feet2);
                if (bestTier == t) depth = Math.max(depth, b.width);
            }
            depths[t] = depth;
        }
        int[] connLens = new int[tiers - 1];
        for (int t = 0; t < tiers - 1; t++) {
            int rise = tierHeights[t + 1] - tierHeights[t];
            connLens[t] = Math.max(0, rise - 1);
        }

        // 将最贴近路口中心标高的那一级台地对齐到 (cx, cz)，确保分岔主核落在平坦台地上。
        Cell centerCell = original.get(Cell.key(cx, cz));
        int centerH = centerCell != null ? centerCell.feet2() : height.applyAsInt(cx, cz) * 2;
        int anchorTier = closestTier(tierHeights, centerH);
        int offsetBeforeAnchor = 0;
        for (int t = 0; t < anchorTier; t++) offsetBeforeAnchor += depths[t] + connLens[t];
        int uCursor = -(offsetBeforeAnchor + depths[anchorTier] / 2);

        var terraces = new ArrayList<Terrace>(tiers);
        var connectors = new ArrayList<Connector>(tiers - 1);
        var allHubKeys = new HashSet<Long>();

        for (int t = 0; t < tiers; t++) {
            int u0 = uCursor;
            int u1 = uCursor + depths[t] - 1;
            var terrace = box(cx, cz, ux, uz, vx, vz, u0, u1, -halfV, halfV, 0, tierHeights[t]);
            terraces.add(terrace);
            uCursor = u1 + 1;

            if (t + 1 < tiers && connLens[t] > 0) {
                int cu0 = uCursor;
                int cu1 = uCursor + connLens[t] - 1;
                var conn = connectorBox(cx, cz, ux, uz, vx, vz, cu0, cu1, -halfV, halfV, uphill);
                connectors.add(conn);
                uCursor = cu1 + 1;
            }
        }

        // 检查每一级台地与连接带是否完整合法（权限、不重叠、无只读门、满足土方和锁高约束）
        var resolvedTerraces = new ArrayList<Terrace>(tiers);
        for (var terrace : terraces) {
            int low = Integer.MIN_VALUE, high = Integer.MAX_VALUE;
            var levels = new ArrayList<Integer>();
            for (var c : terrace.cells()) {
                long key = c.key();
                if (!owners.containsKey(key) || used.contains(key) || isGate(key, fixed)) return null;
                int ground = height.applyAsInt(c.x(), c.z()) * 2;
                low = Math.max(low, ground - rules.maxEarthwork * 2);
                high = Math.min(high, ground + rules.maxEarthwork * 2);
                var lock = fixed.get(key);
                if (lock != null) {
                    low = Math.max(low, lock.feet2());
                    high = Math.min(high, lock.feet2());
                }
                var existing = original.get(key);
                if (existing != null) levels.add(existing.feet2());
                allHubKeys.add(key);
            }
            if (low > high) return null;
            int preferred = Math.clamp(terrace.feet2(), low, high);
            preferred = preferEven(preferred, low, high);
            resolvedTerraces.add(terrace.withFeet2(preferred));
        }

        // 确保多级错台确实保持单调爬升且相邻两级可在连接带长度内接坡。
        for (int t = 0; t + 1 < resolvedTerraces.size(); t++) {
            int diff = resolvedTerraces.get(t + 1).feet2() - resolvedTerraces.get(t).feet2();
            int maxAllowed = connLens[t] + 1;
            if (diff < 1 || diff > maxAllowed) return null;
        }

        for (int cIdx = 0; cIdx < connectors.size(); cIdx++) {
            var conn = connectors.get(cIdx);
            for (int r = 0; r < conn.steps(); r++) {
                int rowLow = Integer.MIN_VALUE, rowHigh = Integer.MAX_VALUE;
                for (var p : conn.row(r)) {
                    long key = Cell.key(p.x(), p.z());
                    if (!owners.containsKey(key) || used.contains(key) || isGate(key, fixed)) return null;
                    int ground = height.applyAsInt(p.x(), p.z()) * 2;
                    rowLow = Math.max(rowLow, ground - rules.maxEarthwork * 2);
                    rowHigh = Math.min(rowHigh, ground + rules.maxEarthwork * 2);
                    var lock = fixed.get(key);
                    if (lock != null) {
                        rowLow = Math.max(rowLow, lock.feet2());
                        rowHigh = Math.min(rowHigh, lock.feet2());
                    }
                    allHubKeys.add(key);
                }
                if (rowLow > rowHigh) return null;
            }
        }

        // 原分岔核心格必须完全落在枢纽内部。
        for (var c : core) {
            if (!allHubKeys.contains(c.key())) return null;
        }

        var anchor = resolvedTerraces.get(anchorTier);
        int hubX = (anchor.minX() + anchor.maxX()) / 2;
        int hubZ = (anchor.minZ() + anchor.maxZ()) / 2;
        return new Hub(hubX, hubZ, anchor.feet2(), halfV, branches, resolvedTerraces, connectors);
    }

    private static Hub tryBuildSingle(int cx, int cz, int branches, int radius, int cornerCut, List<Cell> core,
                                      Map<Long, Cell> original, Map<Long, Integer> owners, Map<Long, Cell> fixed,
                                      ToIntBiFunction<Integer, Integer> height, RoadRules rules, Set<Long> used) {
        var terrace = new Terrace(cx - radius, cx + radius, cz - radius, cz + radius, cornerCut, 0);
        for (var c : core) {
            if (!terrace.contains(c.x(), c.z())) return null;
        }
        int low = Integer.MIN_VALUE, high = Integer.MAX_VALUE;
        var levels = new ArrayList<Integer>();
        for (var c : terrace.cells()) {
            long key = c.key();
            if (!owners.containsKey(key) || used.contains(key) || isGate(key, fixed)) return null;
            int ground = height.applyAsInt(c.x(), c.z()) * 2;
            low = Math.max(low, ground - rules.maxEarthwork * 2);
            high = Math.min(high, ground + rules.maxEarthwork * 2);
            var lock = fixed.get(key);
            if (lock != null) {
                low = Math.max(low, lock.feet2());
                high = Math.min(high, lock.feet2());
            }
            var existing = original.get(key);
            if (existing != null) levels.add(existing.feet2());
        }
        if (low > high || levels.isEmpty()) return null;
        levels.sort(Integer::compareTo);
        int feet = Math.clamp(levels.get(levels.size() / 2), low, high);
        return Hub.single(cx, cz, feet, radius, branches, cornerCut);
    }

    private static Terrace box(int cx, int cz, int ux, int uz, int vx, int vz,
                               int u0, int u1, int v0, int v1, int cornerCut, int feet2) {
        int x0 = cx + ux * u0 + vx * v0, z0 = cz + uz * u0 + vz * v0;
        int x1 = cx + ux * u1 + vx * v1, z1 = cz + uz * u1 + vz * v1;
        return new Terrace(Math.min(x0, x1), Math.max(x0, x1), Math.min(z0, z1), Math.max(z0, z1), cornerCut, feet2);
    }

    private static Connector connectorBox(int cx, int cz, int ux, int uz, int vx, int vz,
                                          int u0, int u1, int v0, int v1, Direction uphill) {
        int x0 = cx + ux * u0 + vx * v0, z0 = cz + uz * u0 + vz * v0;
        int x1 = cx + ux * u1 + vx * v1, z1 = cz + uz * u1 + vz * v1;
        return new Connector(Math.min(x0, x1), Math.max(x0, x1), Math.min(z0, z1), Math.max(z0, z1), uphill);
    }

    private static int closestTier(int[] tierHeights, int target) {
        int best = 0, bestDist = Integer.MAX_VALUE;
        for (int i = 0; i < tierHeights.length; i++) {
            int d = Math.abs(tierHeights[i] - target);
            if (d < bestDist) {
                bestDist = d;
                best = i;
            }
        }
        return best;
    }

    static int preferEven(int value, int low, int high) {
        if ((value & 1) == 0) return value;
        if (value - 1 >= low) return value - 1;
        if (value + 1 <= high) return value + 1;
        return value;
    }

    private static boolean isGate(long key, Map<Long, Cell> fixed) {
        var old = fixed.get(key);
        return old != null && old.existing();
    }

    private static String signature(Hub hub) {
        var sb = new StringBuilder();
        sb.append(hub.radius()).append(':');
        for (var t : hub.terraces()) {
            sb.append(t.minX()).append(',').append(t.maxX()).append(',')
                    .append(t.minZ()).append(',').append(t.maxZ()).append(',')
                    .append(t.cornerCut()).append('@').append(t.feet2()).append(';');
        }
        return sb.toString();
    }

    /**
     * 收口路口周边 1–2 格的夹缝凹槽与对向细缝，避免两段不同高程的路面隔着 1 格非通行面产生整格断崖，
     * 也避免石缘与深灰街石被切入路口内部。不触及正常 45° 斜直段的外缘锯齿。
     */
    static void closeNotches(Map<Long, Cell> body, List<Hub> hubs, Map<Long, Integer> owners,
                             Map<Long, Cell> fixed, ToIntBiFunction<Integer, Integer> height, RoadRules rules) {
        if (hubs.isEmpty()) return;
        Set<Long> terraceKeys = new HashSet<>();
        Set<Long> connectorKeys = new HashSet<>();
        for (var hub : hubs) {
            for (var c : hub.pad()) terraceKeys.add(c.key());
            for (var conn : hub.connectors()) for (var p : conn.points()) connectorKeys.add(Cell.key(p.x(), p.z()));
        }

        // 只在每个枢纽外扩 3 格的过渡区内做凹槽补齐。
        var zone = new ArrayList<Point>();
        var seenZone = new HashSet<Long>();
        for (var hub : hubs) {
            int minX = hub.minX() - 3, maxX = hub.maxX() + 3;
            int minZ = hub.minZ() - 3, maxZ = hub.maxZ() + 3;
            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    long k = Cell.key(x, z);
                    if (seenZone.add(k)) zone.add(new Point(x, z));
                }
            }
        }
        zone.sort(Comparator.comparingInt(Point::x).thenComparingInt(Point::z));

        int limit = rules.maxEarthwork * 2;
        for (int pass = 0; pass < 2; pass++) {
            var additions = new ArrayList<Cell>();
            for (var p : zone) {
                long key = Cell.key(p.x(), p.z());
                if (body.containsKey(key) || !owners.containsKey(key) || fixed.containsKey(key)) continue;
                Cell north = body.get(Cell.key(p.x(), p.z() - 1));
                Cell south = body.get(Cell.key(p.x(), p.z() + 1));
                Cell east = body.get(Cell.key(p.x() + 1, p.z()));
                Cell west = body.get(Cell.key(p.x() - 1, p.z()));
                int count = (north != null ? 1 : 0) + (south != null ? 1 : 0)
                        + (east != null ? 1 : 0) + (west != null ? 1 : 0);
                if (count < 2) continue;

                boolean opposite = (north != null && south != null) || (east != null && west != null);
                boolean fill = opposite || count >= 3;
                if (!fill) {
                    // 2 个正交邻格：不在多级连接带侧面补角以免阻碍整排楼梯成形；
                    // 仅在至少一侧靠平坦台地、或两侧高程不同、或属于不同路线时倒角补齐。
                    Cell a = north != null ? north : south;
                    Cell b = east != null ? east : west;
                    if (connectorKeys.contains(a.key()) || connectorKeys.contains(b.key())) continue;
                    boolean touchesTerrace = terraceKeys.contains(a.key()) || terraceKeys.contains(b.key());
                    boolean differentHeight = a.feet2() != b.feet2();
                    boolean differentOwner = !Objects.equals(owners.get(a.key()), owners.get(b.key()));
                    fill = touchesTerrace || differentHeight || differentOwner;
                }
                if (!fill) continue;

                int minN = Integer.MAX_VALUE, maxN = Integer.MIN_VALUE;
                for (var n : new Cell[]{north, south, east, west}) {
                    if (n == null) continue;
                    minN = Math.min(minN, n.feet2());
                    maxN = Math.max(maxN, n.feet2());
                }
                int ground2 = height.applyAsInt(p.x(), p.z()) * 2;
                int low = Math.max(ground2 - limit, maxN - 1);
                int high = Math.min(ground2 + limit, minN + 1);
                // 仅在土方允许且不引入不可解约束时补齐（若两侧差 > 2 则交由后续标高拟合一起拉顺）
                int preferred = Math.clamp((minN + maxN) / 2, ground2 - limit, ground2 + limit);
                if (maxN - minN <= 2 && low <= high) {
                    preferred = Math.clamp(preferred, low, high);
                } else if (preferred < ground2 - limit || preferred > ground2 + limit) {
                    continue;
                }
                additions.add(new Cell(p.x(), p.z(), preferred, false));
            }
            if (additions.isEmpty()) break;
            for (var c : additions) body.put(c.key(), c);
        }
    }

    /**
     * 清理非锁定、非枢纽路面上孤立的 1×1 单格凸起或凹坑（例如 45° 方形印章端角残留的单块半砖）。
     * 每次调整严格留在已求得的合法高程区间内，并保持四邻高差不超过半格。
     */
    static List<Cell> smoothIsolatedExtrema(List<Cell> cells, Set<Long> lockedKeys,
                                            Map<Long, int[]> bounds) {
        var by = new LinkedHashMap<Long, Cell>();
        for (var c : cells) by.put(c.key(), c);
        boolean changed = true;
        for (int iter = 0; iter < 8 && changed; iter++) {
            changed = false;
            var updates = new ArrayList<Cell>();
            for (var c : by.values()) {
                if (c.existing() || c.band() >= 2 || lockedKeys.contains(c.key())) continue;
                int[] range = bounds.get(c.key());
                int low = range != null ? range[0] : Integer.MIN_VALUE;
                int high = range != null ? range[1] : Integer.MAX_VALUE;
                int neighbors = 0;
                int minN = Integer.MAX_VALUE, maxN = Integer.MIN_VALUE;
                for (var d : CARDINAL) {
                    var n = by.get(Cell.key(c.x() + d[0], c.z() + d[1]));
                    if (n == null) continue;
                    neighbors++;
                    minN = Math.min(minN, n.feet2());
                    maxN = Math.max(maxN, n.feet2());
                }
                if (neighbors < 3) continue;
                if (c.feet2() > maxN && c.feet2() - 1 >= low) {
                    // 四邻全部严格更低，降半格仍保证与任意邻格高差 <= 1
                    if (c.feet2() - 1 - minN <= 1) {
                        updates.add(new Cell(c.x(), c.z(), c.feet2() - 1, false, c.band()));
                    }
                } else if (c.feet2() < minN && c.feet2() + 1 <= high) {
                    if (maxN - (c.feet2() + 1) <= 1) {
                        updates.add(new Cell(c.x(), c.z(), c.feet2() + 1, false, c.band()));
                    }
                }
            }
            if (!updates.isEmpty()) {
                for (var u : updates) by.put(u.key(), u);
                changed = true;
            }
        }
        return List.copyOf(by.values());
    }
}
