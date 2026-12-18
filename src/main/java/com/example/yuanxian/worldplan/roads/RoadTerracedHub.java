package com.example.yuanxian.worldplan.roads;

import com.example.yuanxian.worldplan.roads.RoadAStar.Point;
import com.example.yuanxian.worldplan.roads.RoadJunctionPlanner.Connector;
import com.example.yuanxian.worldplan.roads.RoadJunctionPlanner.Hub;
import com.example.yuanxian.worldplan.roads.RoadJunctionPlanner.Seed;
import com.example.yuanxian.worldplan.roads.RoadJunctionPlanner.Terrace;
import com.example.yuanxian.worldplan.roads.RoadPlan.Cell;
import net.minecraft.core.Direction;

import java.util.*;
import java.util.function.ToIntBiFunction;

/** 在分岔处保留完整平场，沿有高差的出口接出独立梯段。坐标和踏面高度均以原路网为准。 */
final class RoadTerracedHub {
    private static final int[][] CARDINAL = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    private final Seed seed;
    private final List<Seed> neighbors;
    private final Map<Long, Cell> original;
    private final Map<Long, Integer> owners;
    private final Map<Long, Cell> fixed;
    private final ToIntBiFunction<Integer, Integer> height;
    private final RoadRules rules;
    private final int radius;
    private final int reach;
    private final Map<Long, Integer> ground = new HashMap<>();

    private RoadTerracedHub(Seed seed, List<Seed> seeds, Map<Long, Cell> original,
                            Map<Long, Integer> owners, Map<Long, Cell> fixed,
                            ToIntBiFunction<Integer, Integer> height, RoadRules rules) {
        this.seed = seed;
        this.original = original;
        this.owners = owners;
        this.fixed = fixed;
        this.height = height;
        this.rules = rules;
        radius = seed.branches() >= 4 ? rules.junctions.crossRadius() : rules.junctions.teeRadius();
        reach = maxReservationReach(rules) - rules.style.curbWidth() - rules.style.gradeWidth()
                - rules.junctions.notchDepth();
        neighbors = seeds.stream().filter(s -> s != seed && Math.abs(s.x() - seed.x()) <= 2 * reach
                && Math.abs(s.z() - seed.z()) <= 2 * reach).toList();
    }

    static int maxReservationReach(RoadRules rules) {
        var j = rules.junctions;
        return j.mergeDistance() + j.crossRadius() + j.centerSearchRadius() + j.notchDepth()
                + rules.style.curbWidth() + rules.style.gradeWidth();
    }

    static List<Hub> candidates(Seed seed, List<Seed> seeds, List<RoadPlan> routes,
                                Map<Long, Cell> original, Map<Long, Integer> owners, Map<Long, Cell> fixed,
                                ToIntBiFunction<Integer, Integer> height, RoadRules rules) {
        return new RoadTerracedHub(seed, seeds, original, owners, fixed, height, rules).candidates(routes);
    }

    private List<Hub> candidates(List<RoadPlan> routes) {
        var settings = rules.junctions;
        var offsets = new ArrayList<Point>();
        for (int x = -settings.centerSearchRadius(); x <= settings.centerSearchRadius(); x++)
            for (int z = -settings.centerSearchRadius(); z <= settings.centerSearchRadius(); z++)
                offsets.add(new Point(x, z));
        offsets.sort(Comparator.comparingInt(p -> Math.abs(p.x()) + Math.abs(p.z())));

        var candidates = new LinkedHashSet<Hub>();
        var arms = approaches(routes);
        boolean compound = seed.forks().size() > 1;
        if (!arms.isEmpty() || compound) {
            for (int r = radius; r >= settings.minimumRadius(); r--) {
                // 每一级占用的长度由实际高差、连续楼梯上限和落脚平台进深决定。
                // 受限地块还可先升降一格，再让原引道承担剩余高差。
                for (boolean compact : new boolean[]{false, true}) {
                    if (compact && arms.values().stream().allMatch(rise -> Math.abs(rise) <= 1)) continue;
                    for (var offset : offsets) {
                        var hub = build(r, offset, arms, compact);
                        if (hub != null && allowed(hub)) {
                            candidates.add(hub);
                            break;
                        }
                    }
                }
            }
        }
        for (int r = radius; r >= settings.minimumRadius(); r--) {
            for (var offset : offsets) {
                int x = seed.x() + offset.x(), z = seed.z() + offset.z();
                var hub = Hub.single(x, z, level(x, z), r, seed.branches(), settings.cornerCut());
                if (covers(hub.terraces().getFirst(), seed.x(), seed.z()) && allowed(hub)) {
                    int[] levels = hub.pad().stream().map(c -> original.get(c.key())).filter(Objects::nonNull)
                            .mapToInt(Cell::feet2).sorted().toArray();
                    if (levels.length > 0) candidates.add(hub.shift(levels[levels.length / 2] - hub.feet2()));
                    break;
                }
            }
        }
        return List.copyOf(candidates);
    }

    private int level(int x, int z) {
        var cell = original.get(Cell.key(x, z));
        return cell == null ? height.applyAsInt(x, z) * 2 : cell.feet2();
    }

    /** 只量实际进入路口的中线。缓坡在场内仅差半格时保留一块平场。 */
    private EnumMap<Direction, Integer> approaches(List<RoadPlan> routes) {
        var arms = new EnumMap<Direction, Integer>(Direction.class);
        int nearLow = Integer.MAX_VALUE, nearHigh = Integer.MIN_VALUE;
        for (var route : routes) {
            var line = route.centerline();
            for (int i = 0; i < line.size(); i++) {
                if (!seed.touches(line.get(i))) continue;
                int pivot = i;
                int distanceToFork = distanceToFork(line.get(i));
                while (i + 1 < line.size() && seed.touches(line.get(i + 1))) {
                    int d = distanceToFork(line.get(++i));
                    if (d < distanceToFork) {
                        distanceToFork = d;
                        pivot = i;
                    }
                }
                var center = line.get(pivot);
                for (int step : new int[]{-1, 1}) {
                    Point probe = center;
                    for (int j = pivot + step; j >= 0 && j < line.size(); j += step) {
                        probe = line.get(j);
                        int distance = Math.max(Math.abs(probe.x() - center.x()), Math.abs(probe.z() - center.z()));
                        if (distance <= radius) {
                            int feet = level(probe.x(), probe.z());
                            nearLow = Math.min(nearLow, feet);
                            nearHigh = Math.max(nearHigh, feet);
                        }
                        if (distance >= radius + rules.junctions.probeExtension()) break;
                    }
                    int dx = probe.x() - center.x(), dz = probe.z() - center.z();
                    if (Math.max(Math.abs(dx), Math.abs(dz)) < radius) continue;
                    Direction out = Math.abs(dx) >= Math.abs(dz)
                            ? (dx > 0 ? Direction.EAST : Direction.WEST)
                            : (dz > 0 ? Direction.SOUTH : Direction.NORTH);
                    int rise = (level(probe.x(), probe.z()) - level(center.x(), center.z())) / 2;
                    if (rise != 0) arms.merge(out, rise, (a, b) -> Math.abs(a) >= Math.abs(b) ? a : b);
                }
            }
        }
        if (nearHigh <= nearLow + 1) arms.clear();
        return arms;
    }

    private int distanceToFork(Point p) {
        int best = Integer.MAX_VALUE;
        for (var fork : seed.forks())
            best = Math.min(best, Math.abs(fork.x() - p.x()) + Math.abs(fork.z() - p.z()));
        return best;
    }

    private Hub build(int r, Point offset, EnumMap<Direction, Integer> arms, boolean compact) {
        int minX = seed.forks().stream().mapToInt(Point::x).min().orElseThrow();
        int maxX = seed.forks().stream().mapToInt(Point::x).max().orElseThrow();
        int minZ = seed.forks().stream().mapToInt(Point::z).min().orElseThrow();
        int maxZ = seed.forks().stream().mapToInt(Point::z).max().orElseThrow();
        boolean compound = seed.forks().size() > 1;
        boolean eastWest = compound ? maxX - minX >= maxZ - minZ
                : arms.containsKey(Direction.EAST) || arms.containsKey(Direction.WEST);
        boolean northSouth = compound ? !eastWest : arms.containsKey(Direction.NORTH) || arms.containsKey(Direction.SOUTH);
        int half = Math.max(seed.width(), rules.junctions.landingDepth()) / 2;
        int rx = northSouth ? r : half, rz = eastWest ? r : half;
        var core = new Terrace(minX - rx + offset.x(), maxX + rx + offset.x(),
                minZ - rz + offset.z(), maxZ + rz + offset.z(), 0, level(seed.x(), seed.z()) & ~1);
        var terraces = new ArrayList<Terrace>();
        var links = new ArrayList<Connector>();
        if (compound) splitCore(core, eastWest, terraces, links);
        else terraces.add(core);
        for (Point fork : seed.forks())
            if (terraces.stream().noneMatch(t -> covers(t, fork.x(), fork.z()))) return null;

        for (var arm : arms.entrySet()) {
            var dir = arm.getKey();
            if (dir.getAxis() == Direction.Axis.X ? !eastWest : !northSouth) continue;
            var start = edge(core, dir, 0);
            var base = terraces.stream().filter(t -> t.contains(start.x(), start.z())).findFirst().orElseThrow();
            int rise = arm.getValue();
            extend(core, dir, base.feet2(), compact ? Integer.signum(rise) : rise, terraces, links);
        }
        terraces.sort(Comparator.comparingInt(Terrace::feet2));
        int feet = terraces.stream().filter(t -> t.contains(seed.x(), seed.z())).findFirst().orElseThrow().feet2();
        return new Hub(seed.x(), seed.z(), feet, r, seed.branches(), terraces, links);
    }

    /** 两个接点之间有足够空位才放整排石阶。紧邻的支路共用同一个落脚平台。 */
    private void splitCore(Terrace core, boolean alongX, List<Terrace> terraces, List<Connector> links) {
        var dir = alongX ? Direction.EAST : Direction.SOUTH;
        var forks = seed.forks().stream().sorted(Comparator.comparingInt(alongX ? Point::x : Point::z)).toList();
        int first = alongX ? core.minX() : core.minZ();
        int last = alongX ? core.maxX() : core.maxZ();
        int feet = level(forks.getFirst().x(), forks.getFirst().z()) & ~1;
        for (int i = 1; i < forks.size(); i++) {
            var prev = forks.get(i - 1);
            var next = forks.get(i);
            int a = alongX ? prev.x() : prev.z(), b = alongX ? next.x() : next.z();
            int delta = (level(next.x(), next.z()) & ~1) - feet;
            int gap = b - a - seed.width();
            int rise = Math.min(Math.min(Math.abs(delta) / 2, rules.stairFlightLimit), (gap + 1) / 2);
            if (rise <= 0) continue;
            int steps = rise * 2 - 1;
            int cut = a + (b - a - steps + 1) / 2;
            terraces.add(slice(core, alongX, first, cut - 1, feet));
            first = cut + steps;
            var strip = slice(core, alongX, cut, first - 1, 0);
            links.add(connector(strip, delta > 0 ? dir : dir.getOpposite()));
            feet += Integer.signum(delta) * rise * 2;
        }
        terraces.add(slice(core, alongX, first, last, feet));
    }

    private static Terrace slice(Terrace core, boolean alongX, int from, int to, int feet) {
        return alongX ? new Terrace(from, to, core.minZ(), core.maxZ(), 0, feet)
                : new Terrace(core.minX(), core.maxX(), from, to, 0, feet);
    }

    private static Point edge(Terrace t, Direction out, int distance) {
        return switch (out) {
            case EAST -> new Point(t.maxX() + distance, t.minZ());
            case WEST -> new Point(t.minX() - distance, t.minZ());
            case NORTH -> new Point(t.minX(), t.minZ() - distance);
            case SOUTH -> new Point(t.minX(), t.maxZ() + distance);
            default -> throw new IllegalArgumentException("石阶朝向必须水平");
        };
    }

    private static Terrace section(Terrace core, Direction out, int from, int to, int feet) {
        Point a = edge(core, out, from), b = edge(core, out, to);
        boolean alongX = out.getAxis() == Direction.Axis.X;
        int u = alongX ? a.x() : a.z(), v = alongX ? b.x() : b.z();
        return slice(core, alongX, Math.min(u, v), Math.max(u, v), feet);
    }

    private void extend(Terrace core, Direction dir, int feet, int rise, List<Terrace> terraces, List<Connector> links) {
        int remaining = Math.abs(rise), sign = Integer.signum(rise);
        int cursor = 1;
        while (remaining > 0) {
            int flight = Math.min(remaining, rules.stairFlightLimit);
            int steps = 2 * flight - 1;
            var strip = section(core, dir, cursor, cursor + steps - 1, 0);
            links.add(connector(strip, sign > 0 ? dir : dir.getOpposite()));
            cursor += steps;
            feet += sign * 2 * flight;
            int end = cursor + rules.junctions.landingDepth() - 1;
            terraces.add(section(core, dir, cursor, end, feet));
            cursor = end + 1;
            remaining -= flight;
        }
    }

    /** 无原路穿过时，把连接带两侧各留一格给抱鼓石墙。所有原有路幅都保留为踏面。 */
    private Connector connector(Terrace strip, Direction uphill) {
        var full = new Connector(strip.minX(), strip.maxX(), strip.minZ(), strip.maxZ(), uphill);
        if (full.span() - 2 < seed.width()) return full;
        for (int i = 0; i < full.steps(); i++) {
            var row = full.row(i);
            for (var p : List.of(row.getFirst(), row.getLast())) {
                long key = Cell.key(p.x(), p.z());
                if (original.containsKey(key) || fixed.containsKey(key) || !owners.containsKey(key)) return full;
            }
        }
        int dx = Math.abs(uphill.getStepZ()), dz = Math.abs(uphill.getStepX());
        return new Connector(strip.minX() + dx, strip.maxX() - dx, strip.minZ() + dz, strip.maxZ() - dz, uphill);
    }

    private boolean covers(Terrace t, int x, int z) {
        int half = seed.width() / 2;
        for (int dx = -half; dx <= half; dx++) for (int dz = -half; dz <= half; dz++) {
            if (original.containsKey(Cell.key(x + dx, z + dz)) && !t.contains(x + dx, z + dz)) return false;
        }
        return true;
    }

    private boolean allowed(Hub hub) {
        int low = Integer.MIN_VALUE, high = Integer.MAX_VALUE;
        for (var c : hub.profile()) {
            if (!owners.containsKey(c.key()) || !inDistrict(c)) return false;
            int earth = ground.computeIfAbsent(c.key(), k -> height.applyAsInt(c.x(), c.z()) * 2);
            int delta = earth - c.feet2();
            low = Math.max(low, delta - 2 * rules.maxEarthwork);
            high = Math.min(high, delta + 2 * rules.maxEarthwork);
            var lock = fixed.get(c.key());
            if (lock != null) {
                if (lock.existing()) return false;
                low = Math.max(low, lock.feet2() - c.feet2());
                high = Math.min(high, lock.feet2() - c.feet2());
            }
            if (low > high) return false;
        }
        return !hub.terraced() || (low & 1) == 0 || low < high;
    }

    /** 相邻节点先平分可用区，不能由排在前面的长阶占掉下一个岔口。 */
    private boolean inDistrict(Cell c) {
        int distance = Math.max(Math.abs(c.x() - seed.x()), Math.abs(c.z() - seed.z()));
        if (distance > reach) return false;
        for (var other : neighbors) {
            int d = Math.max(Math.abs(c.x() - other.x()), Math.abs(c.z() - other.z()));
            if (d < distance || d == distance && (other.x() < seed.x()
                    || other.x() == seed.x() && other.z() < seed.z())) return false;
        }
        return true;
    }

    /** 只闭合平台边缘的窄缝，保留石阶两侧专用的挡墙位置。 */
    static void closeNotches(Map<Long, Cell> body, List<Hub> hubs, Map<Long, Integer> owners,
                             Map<Long, Cell> fixed, ToIntBiFunction<Integer, Integer> height, RoadRules rules) {
        var flat = new HashSet<Long>();
        var flanks = new HashSet<Long>();
        var zone = new TreeSet<Long>();
        int depth = rules.junctions.notchDepth();
        for (var hub : hubs) {
            for (var cell : hub.pad()) flat.add(cell.key());
            for (var conn : hub.connectors()) for (int step = 0; step < conn.steps(); step++) {
                for (int side : new int[]{-1, 1}) {
                    var p = conn.flank(step, side);
                    flanks.add(Cell.key(p.x(), p.z()));
                }
            }
            for (int x = hub.minX() - depth; x <= hub.maxX() + depth; x++)
                for (int z = hub.minZ() - depth; z <= hub.maxZ() + depth; z++) zone.add(Cell.key(x, z));
        }
        zone.removeIf(k -> body.containsKey(k) || !owners.containsKey(k) || fixed.containsKey(k) || flanks.contains(k));
        for (int pass = 0; pass < depth; pass++) {
            var additions = new ArrayList<Cell>();
            for (long key : zone) {
                int x = (int)(key >> 32), z = (int)key;
                int mask = 0, low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
                Cell landing = null;
                for (int i = 0; i < CARDINAL.length; i++) {
                    var d = CARDINAL[i];
                    var n = body.get(Cell.key(x + d[0], z + d[1]));
                    if (n == null) continue;
                    if (flat.contains(n.key())) landing = n;
                    low = Math.min(low, n.feet2());
                    high = Math.max(high, n.feet2());
                    mask |= 1 << i;
                }
                if (Integer.bitCount(mask) < 2) continue;
                boolean opposite = (mask & 3) == 3 || (mask & 12) == 12;
                // 平整的直角转角留给石缘与指路牌，只有夹在两段路之间或标高不齐的缺口才并入路面。
                if (!opposite && low == high) continue;
                int earth = height.applyAsInt(x, z) * 2;
                int min = earth - rules.maxEarthwork * 2;
                int max = earth + rules.maxEarthwork * 2;
                // 两侧仍是各自路线的预选高度。将缝隙放入同一张约束图，交由整体接坡求解。
                int feet = landing != null ? landing.feet2() : Math.floorDiv(low + high, 2);
                additions.add(new Cell(x, z, Math.clamp(feet, min, max), false));
            }
            if (additions.isEmpty()) break;
            for (var c : additions) {
                body.put(c.key(), c);
                zone.remove(c.key());
            }
        }
    }

    /** 只处理四周都更低或都更高的孤立格。依次写回，避免一对相邻的峰谷交换位置。 */
    static List<Cell> smoothIsolatedExtrema(List<Cell> cells, Set<Long> lockedKeys, Map<Long, int[]> bounds) {
        var by = RoadNetworkGeometry.index(cells);
        for (var c : cells) {
            if (c.existing() || c.band() >= 2 || lockedKeys.contains(c.key())) continue;
            int neighbors = 0, min = Integer.MAX_VALUE, max = Integer.MIN_VALUE;
            for (var d : CARDINAL) {
                var n = by.get(Cell.key(c.x() + d[0], c.z() + d[1]));
                if (n == null) continue;
                neighbors++;
                min = Math.min(min, n.feet2());
                max = Math.max(max, n.feet2());
            }
            if (neighbors < 3 || min != max || Math.abs(min - c.feet2()) != 1) continue;
            int[] range = bounds.get(c.key());
            if (range != null && (min < range[0] || min > range[1])) continue;
            by.put(c.key(), new Cell(c.x(), c.z(), min, false, c.band()));
        }
        return List.copyOf(by.values());
    }
}
