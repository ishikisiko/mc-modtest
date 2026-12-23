package com.example.yuanxian.worldplan;

import com.example.yuanxian.worldplan.FieldBiomeLayout.Column;
import com.example.yuanxian.worldplan.ProvincialBiomeLayout.Site;
import com.example.yuanxian.worldplan.ProvincialBiomeRules.Fluid;
import com.example.yuanxian.worldplan.ProvincialBiomeRules.Form;
import com.example.yuanxian.worldplan.ProvincialBiomeRules.Water;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import static com.example.yuanxian.region.runtime.RegionGeometry.hash;

/** Sparse cuts between two real pools. Only the upper lip needs a fluid tick; the drop contains no stacked sources. */
public final class TerraceSpillways {
    public record Fall(int x, int z, int dx, int dz, int width, int top, int bottom) {}
    @FunctionalInterface interface Ground { Column at(int x, int z); }

    private static final int[] DX = {1, 0, -1, 0}, DZ = {0, 1, 0, -1};
    private final Long2ObjectOpenHashMap<Column> cuts = new Long2ObjectOpenHashMap<>();
    private final LongOpenHashSet lips = new LongOpenHashSet();
    private final List<Fall> falls = new ArrayList<>();
    private final Water rules;
    private final int sea;

    private TerraceSpillways(WorldPlanRules world) {
        rules = world.provincialBiomes.water;
        sea = world.seaLevel;
    }

    static TerraceSpillways plan(Ground ground, List<Site> sites, WorldPlanRules world) {
        var plan = new TerraceSpillways(world);
        for (var site : sites) {
            var terrain = site.profile().terrain();
            if (terrain.form() == Form.TERRACE && terrain.fluid() == Fluid.WATER) plan.survey(ground, site);
        }
        return plan;
    }

    List<Fall> falls() { return List.copyOf(falls); }
    Column column(int x, int z) { return cuts.get(key(x, z)); }
    boolean isLip(int x, int z) { return lips.contains(key(x, z)); }

    private static long key(int x, int z) { return (long)x << 32 | (z & 0xffffffffL); }

    private void survey(Ground ground, Site site) {
        var tiers = new HashMap<Integer, Integer>();
        int radius = site.profile().width() / 2;
        int stride = rules.spillwayReach() / 2;
        int spacing = rules.spillwaySpacing();
        for (int v = -radius; v < radius; v += stride) for (int u = -radius; u < radius; u += stride) {
            long pick = hash(site.salt(), u, v, 286);
            int x = site.x() + u + Math.floorMod(pick, stride);
            int z = site.z() + v + Math.floorMod(pick >>> 16, stride);
            var high = ground.at(x, z);
            if (high.provincial() != site.profile() || !wet(high)
                    || tiers.getOrDefault(high.liquidY(), 0) >= rules.perLevel()) continue;
            if (falls.stream().anyMatch(f -> squared(f.x() - x, f.z() - z) < spacing * spacing)) continue;
            int width = rules.minWidth() + Math.floorMod(pick >>> 32, rules.maxWidth() - rules.minWidth() + 1);
            for (int i = 0; i < 4; i++) {
                int direction = (int)(pick + i) & 3;
                if (connect(ground, x, z, DX[direction], DZ[direction], width, high)) {
                    tiers.merge(high.liquidY(), 1, Integer::sum);
                    break;
                }
            }
        }
    }

    private boolean wet(Column c) { return c.height() < c.liquidY() && c.liquidY() > sea; }
    private static int squared(int x, int z) { return x * x + z * z; }

    private boolean connect(Ground ground, int x, int z, int dx, int dz, int width, Column high) {
        int reach = rules.spillwayReach();
        var low = ground.at(x + dx * reach, z + dz * reach);
        if (low.provincial() != high.provincial() || !wet(low)
                || high.liquidY() - low.liquidY() < rules.levelStep()) return false;
        int top = high.liquidY(), bottom = low.liquidY();
        int first = 0, last = reach;
        var strip = new Column[reach + 1][width + 2];
        for (int d = 0; d <= reach; d++) {
            boolean upper = true, lower = true;
            for (int i = -1; i <= width; i++) {
                int px = x + d * dx - i * dz, pz = z + d * dz + i * dx;
                if (cuts.containsKey(key(px, pz))) return false;
                Column c = ground.at(px, pz);
                if (c.provincial() != high.provincial() || c.height() > top + 2 || c.liquidY() > top) return false;
                strip[d][i + 1] = c;
                if (i < 0 || i >= width) continue;
                upper &= wet(c) && c.liquidY() == top;
                lower &= wet(c) && c.liquidY() == bottom;
            }
            if (d == 0 && !upper) return false;
            if (upper) first = d;
            if (lower) { last = d; break; }
            if (d == reach) return false;
        }
        if (last - first < 2) return false;
        // Put the lip where the existing rock drops most sharply and keep the cut only one block deep.
        int lip = first + 1, steepest = 0;
        for (int d = first + 1; d < last; d++) {
            int drop = surface(strip[d][1]) - surface(strip[d + 1][1]);
            if (drop > steepest) { steepest = drop; lip = d; }
        }
        int lipX = x + lip * dx, lipZ = z + lip * dz;
        int spacing = rules.spillwaySpacing();
        if (falls.stream().anyMatch(f -> squared(f.x() - lipX, f.z() - lipZ) < spacing * spacing)) return false;
        for (int d = first + 1; d < last; d++) {
            int level = d <= lip ? top : bottom;
            for (int i = -1; i <= width; i++) {
                long key = key(x + d * dx - i * dz, z + d * dz + i * dx);
                if (i < 0 || i == width) {
                    int bank = Math.max(level, surface(strip[d][i + 1]));
                    cuts.put(key, new Column(bank, null, high.provincial(), sea));
                } else {
                    cuts.put(key, new Column(level - 1, null, high.provincial(), level));
                    if (d == lip) lips.add(key);
                }
            }
        }
        falls.add(new Fall(lipX, lipZ, dx, dz, width, top, bottom));
        return true;
    }

    private static int surface(Column c) { return Math.max(c.height(), c.liquidY()); }
}
