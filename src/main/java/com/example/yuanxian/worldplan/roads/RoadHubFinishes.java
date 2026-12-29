package com.example.yuanxian.worldplan.roads;

import com.example.yuanxian.worldplan.roads.RoadJunctionPlanner.Hub;
import com.example.yuanxian.worldplan.roads.RoadJunctionPlanner.Terrace;
import com.example.yuanxian.worldplan.roads.RoadPlan.Cell;
import com.example.yuanxian.worldplan.roads.RoadPlan.Fixture;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.Direction;

import java.util.*;
import java.util.function.ToIntBiFunction;

/** 铺纹与原路面齐平，设施只用批准的石缘。施工、存档与检查都读最终的道路列。 */
final class RoadHubFinishes {
    private record Site(int x, int z, int feet2, Direction side) {
        long key() { return Cell.key(x, z); }
        int distance(int px, int pz) { return Math.max(Math.abs(x - px), Math.abs(z - pz)); }
    }

    private static final int MIN_WALL_STEPS = 3;

    private final Map<Long, Cell> road;
    private final LongSet fixed;
    private final RoadRules rules;
    private final ToIntBiFunction<Integer, Integer> ground;
    private final List<Site> furniture = new ArrayList<>();

    private RoadHubFinishes(Map<Long, Cell> road, LongSet fixed, RoadRules rules, ToIntBiFunction<Integer, Integer> ground) {
        this.road = road;
        this.fixed = fixed;
        this.rules = rules;
        this.ground = ground;
    }

    static void furnish(Map<Long, Cell> road, List<Hub> hubs, LongSet fixed, RoadRules rules,
                        ToIntBiFunction<Integer, Integer> ground) {
        var planner = new RoadHubFinishes(road, fixed, rules, ground);
        for (var hub : hubs) planner.finish(hub);
    }

    private void finish(Hub hub) {
        boolean large = hub.branches() >= 4 || hub.terraces().size() >= 3;
        var sites = new LinkedHashMap<Long, Site>();
        var posts = new LinkedHashMap<Long, Site>();
        for (var t : hub.terraces()) {
            for (var c : t.cells()) for (var side : Direction.Plane.HORIZONTAL) {
                int x = c.x() + side.getStepX(), z = c.z() + side.getStepZ();
                if (t.contains(x, z)) continue;
                var site = site(x, z, c.feet2(), side);
                if (site != null) sites.putIfAbsent(site.key(), site);
                var post = road.get(Cell.key(x, z));
                if (post != null && Cell.straightRail(post.rail()) && post.cut() == RoadCut.PLAIN
                        && post.fixture() == Fixture.NONE && (post.feet2() & 1) == 0 && !fixed.contains(post.key()))
                    posts.putIfAbsent(post.key(), new Site(x, z, post.feet2(), side));
            }
        }
        var lamps = new ArrayList<Site>();
        for (var link : hub.connectors()) {
            // 一两级的矮阶不立边墙；够高的两侧都放得下才立，不留单边或孤零零的石墩。
            if (link.steps() < MIN_WALL_STEPS) continue;
            var walls = new ArrayList<List<Site>>();
            for (int side : new int[]{-1, 1}) {
                var wall = new ArrayList<Site>();
                for (int step = 0; step < link.steps(); step++) {
                    var p = link.flank(step, side);
                    var row = link.row(step);
                    var tread = side < 0 ? row.getFirst() : row.getLast();
                    var c = road.get(Cell.key(tread.x(), tread.z()));
                    var pos = site(p.x(), p.z(), c.feet2(), link.uphill());
                    if (pos != null) wall.add(pos);
                }
                // 有岔路、斜切石缘或危险段护栏时放不下整段。
                if (wall.size() == link.steps()) walls.add(wall);
            }
            if (walls.size() < 2) continue;
            for (var wall : walls) {
                for (int i = 0; i < wall.size(); i++) {
                    var pos = wall.get(i);
                    boolean end = i == 0 || i == wall.size() - 1;
                    boolean alongX = link.uphill().getAxis() == Direction.Axis.X;
                    place(pos, end ? Fixture.BOLLARD : alongX ? Fixture.WALL_X : Fixture.WALL_Z);
                    sites.remove(pos.key());
                }
                lamps.add(wall.getFirst());
            }
        }
        // 牌子靠近分岔点。复合路口的另一块位于远侧，便于反向进入的行人阅读。
        var sign = nearest(sites.values(), hub.x(), hub.z());
        // 水上或临崖路口可能整圈都需要护栏。保留原柱、连杆和碰撞，木牌装在柱帽上方。
        if (sign == null) sign = nearest(posts.values(), hub.x(), hub.z());
        if (sign == null) return;
        place(sign, Fixture.SIGNPOST);
        if (large) {
            var other = farthest(sites.values());
            if (other != null && other.distance(sign.x, sign.z) >= hub.radius() * 2) place(other, Fixture.SIGNPOST);
        }
        var lamp = large ? Fixture.TALL_LAMP : Fixture.LOW_LAMP;
        int count = 0;
        for (var flank : lamps) {
            var site = nearest(sites.values(), flank.x, flank.z);
            if (site != null && site.distance(flank.x, flank.z) <= rules.junctions.furnitureSpacing()) {
                place(site, lamp);
                count++;
            }
        }
        int target = hub.branches() >= 4 ? 4 : 2;
        for (int i = count; i < target; i++) {
            var site = farthest(sites.values());
            if (site == null) break;
            place(site, lamp);
        }
        if (large) bench(sites);
        if (hub.connectors().isEmpty()) {
            var cap = farthest(sites.values());
            if (cap != null) place(cap, Fixture.BOLLARD);
        }
    }

    private Site site(int x, int z, int tread, Direction side) {
        var c = road.get(Cell.key(x, z));
        if (c == null || c.band() != 2 || c.obstructed() || c.cut().split() || fixed.contains(c.key())) return null;
        int base = (tread + 1) & ~1;
        if (Math.abs(base - ground.applyAsInt(x, z) * 2) > rules.maxEarthwork * 2) return null;
        return new Site(x, z, base, side);
    }

    private void place(Site site, Fixture fixture) {
        var base = road.get(site.key());
        road.put(site.key(), new Cell(site.x, site.z, site.feet2, false, 2, base.rail(), null, RoadCut.PLAIN, fixture));
        if (fixture != Fixture.BOLLARD && fixture != Fixture.WALL_X && fixture != Fixture.WALL_Z) furniture.add(site);
    }

    private int spacing(Site site) {
        int min = Integer.MAX_VALUE;
        for (var p : furniture) min = Math.min(min, site.distance(p.x, p.z));
        return min;
    }

    private Site nearest(Collection<Site> sites, int x, int z) {
        return sites.stream().filter(p -> spacing(p) >= rules.junctions.furnitureSpacing())
                .min(Comparator.comparingInt((Site p) -> Math.abs(p.x - x) + Math.abs(p.z - z))
                        .thenComparingLong(Site::key)).orElse(null);
    }

    private Site farthest(Collection<Site> sites) {
        return sites.stream().filter(p -> spacing(p) >= rules.junctions.furnitureSpacing())
                .max(Comparator.comparingInt(this::spacing).thenComparingLong(Site::key)).orElse(null);
    }

    private void bench(Map<Long, Site> sites) {
        for (var first : sites.values()) {
            boolean alongX = first.side.getAxis() == Direction.Axis.Z;
            var second = sites.get(Cell.key(first.x + (alongX ? 1 : 0), first.z + (alongX ? 0 : 1)));
            if (second == null || first.feet2 != second.feet2 || first.side != second.side
                    || Math.min(spacing(first), spacing(second)) < rules.junctions.furnitureSpacing() - 1) continue;
            var kind = alongX ? Fixture.BENCH_X : Fixture.BENCH_Z;
            place(first, kind);
            place(second, kind);
            return;
        }
    }

    static void inlay(Map<Long, Cell> road, List<Hub> hubs, LongSet fixed, RoadRules rules) {
        for (var hub : hubs) for (var t : hub.terraces()) {
            boolean center = hub.branches() >= 4 && t.contains(hub.x(), hub.z());
            pavePanel(road, t, center, fixed, rules.style.curbWidth() + 1);
        }
    }

    /** 框纹与路沿之间留一整圈石板。进深不足的台地只镶一条横石，遇到只读列则整组让开。 */
    private static void pavePanel(Map<Long, Cell> road, Terrace t, boolean center, LongSet fixed, int inset) {
        int x0 = t.minX() + inset, x1 = t.maxX() - inset;
        int z0 = t.minZ() + inset, z1 = t.maxZ() - inset;
        int span = Math.min(x1 - x0, z1 - z0);
        if (span < 0 || Math.max(x1 - x0, z1 - z0) < 2) return;
        int cx = (t.minX() + t.maxX()) >> 1, cz = (t.minZ() + t.maxZ()) >> 1;
        var panel = new ArrayList<Cell>();
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                boolean ring = x == x0 || x == x1 || z == z0 || z == z1;
                boolean emblem = center && span >= 4 && Math.abs(x - cx) + Math.abs(z - cz) <= (span >= 6 ? 1 : 0);
                if (!ring && !emblem) continue;
                var c = road.get(Cell.key(x, z));
                if (c == null || c.band() >= 2 || fixed.contains(c.key()) || c.cut() != RoadCut.PLAIN
                        || c.stairFacing() != null || c.existing() || !t.contains(x, z)) return;
                panel.add(c);
            }
        }
        for (var c : panel) road.put(c.key(), new Cell(c.x(), c.z(), c.feet2(), false, 1));
    }
}
