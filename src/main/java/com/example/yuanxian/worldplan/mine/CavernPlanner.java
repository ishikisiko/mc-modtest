package com.example.yuanxian.worldplan.mine;

import com.example.yuanxian.worldplan.WorldPlan;
import com.example.yuanxian.worldplan.mine.CavernSite.Plot;
import com.example.yuanxian.worldplan.mine.CavernSite.Tier;
import com.example.yuanxian.worldplan.mine.CavernTemplate.Descent;
import com.example.yuanxian.worldplan.roads.RoadLayout;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Optional;
import java.util.Random;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import static com.example.yuanxian.worldplan.mine.CavernTerrain.*;

/** 在东荒搜索一座已有的深层洞厅。不影响城郊矿场和普通矿口的选址。 */
final class CavernPlanner {
    record Search(Optional<Plot> plot, int attempted, int surveyed) {}
    private enum Ground { DRY, WET, UNSUPPORTED }
    private record Fit(BlockPos origin, Rotation rotation, Descent descent, int score) {
        BlockPos at(BlockPos pos) { return origin.offset(pos.rotate(rotation)); }
    }

    private final CavernTemplate def;
    private final NoiseBasedChunkGenerator generator;
    private final RandomState state;
    private final LevelHeightAccessor height;

    CavernPlanner(CavernTemplate def, NoiseBasedChunkGenerator generator, RandomState state) {
        this.def = def;
        this.generator = generator;
        this.state = state;
        height = LevelHeightAccessor.create(generator.getMinY(), generator.getGenDepth());
    }

    CavernSite.Selection plan(WorldPlan world, RoadLayout roads, StarterMineGeneration mines,
                              Predicate<BoundingBox> canBuild) {
        var center = world.capitalOf(def.region).orElseThrow().entrance();
        int x = world.spawn().regionId().equals(def.region) ? world.spawn().x() : center.x();
        int z = world.spawn().regionId().equals(def.region) ? world.spawn().z() : center.z();
        Search result = search(world.seed(), x, z, (wx, wz) -> inside(world, def.region, wx, wz)
                        && !world.intersectsCity(wx, wz, wx, wz) && !world.intersectsSects(wx, wz, wx, wz)
                        && !world.intersectsSettlements(wx, wz, wx, wz),
                box -> available(world, roads, mines, box) && canBuild.test(box),
                new CavernShaft.Search(world, roads, mines, canBuild, generator, state)::find);
        // 栏杆要看外侧的岩壁，施工时读不到相邻区块，因此定址后一次算好写进存档。
        var plot = result.plot.map(p -> p.with(CavernRails.fit(def, p, new CavernTerrain(state,
                generator.generatorSettings().value(), p.origin().getY() + def.rise + 1))));
        return CavernSite.Selection.create(world, roads, plot, result.attempted, result.surveyed);
    }

    static boolean inside(WorldPlan world, String region, int x, int z) {
        return world.coreRegionAt(x, z).filter(r -> r.id().equals(region)).isPresent();
    }

    static boolean available(WorldPlan world, RoadLayout roads, StarterMineGeneration mines, BoundingBox box) {
        var def = world.rules().starterMine.cavern;
        int x0 = box.minX(), z0 = box.minZ(), x1 = box.maxX(), z1 = box.maxZ();
        if (world.intersectsCity(x0,z0,x1,z1) || world.intersectsSects(x0,z0,x1,z1)
                || world.intersectsSettlements(x0,z0,x1,z1)
                || mines.intersects(x0, Integer.MIN_VALUE, z0, x1, Integer.MAX_VALUE, z1)) return false;
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                if (!inside(world, def.region, x, z) || roads.occupied(x,z)
                        || world.surfaceY(x,z) - def.cover < box.maxY()) return false;
            }
        }
        return true;
    }

    Search search(long seed, int cx, int cz, BiPredicate<Integer,Integer> inside, Predicate<BoundingBox> free,
                  Function<Plot, Optional<CavernShaft>> shafts) {
        double phase = new Random(seed ^ def.salt).nextDouble() * Math.PI * 2;
        int attempted = 0, surveyed = 0;
        Plot best = null;
        // 沿黄金角向外扩圈。州界外及已被城镇占用的点不消耗地形列或详细勘测的预算。
        for (int n = 0; n < def.probes && attempted < def.attempts && surveyed < def.surveys; n++) {
            double angle = phase + n * Math.PI * (3 - Math.sqrt(5));
            double radius = def.radius * Math.sqrt((n + .5) / def.attempts);
            int x = cx + (int)Math.round(Math.cos(angle) * radius);
            int z = cz + (int)Math.round(Math.sin(angle) * radius);
            if (!inside.test(x,z)) continue;
            attempted++;
            int floor = findFloor(x, z);
            if (floor == Integer.MIN_VALUE) continue;
            surveyed++;
            int highestDeck = Math.min(def.maxFloor, floor + def.step) - def.bottomExit.getY();
            var terrain = new CavernTerrain(state, generator.generatorSettings().value(), highestDeck + def.rise + 1);
            best = survey(terrain, x, floor, z, free, shafts, best);
            if (complete(best)) break;
        }
        return new Search(Optional.ofNullable(best), attempted, surveyed);
    }

    private int findFloor(int x, int z) {
        var column = generator.getBaseColumn(x, z, height, state);
        NoiseColumn[] sides = new NoiseColumn[4];
        for (int floor = def.maxFloor; floor >= def.minFloor; floor--) {
            var support = column.getBlock(floor - 1);
            if (!support.blocksMotion() || !support.getFluidState().isEmpty()
                    || column.getBlock(floor).blocksMotion() || column.getBlock(floor + 1).blocksMotion()) continue;
            for (var descent : def.descents) {
                int deck = floor - descent.exit().getY();
                if (bridgeOpen(column, deck) && wideEnough(sides, x, deck, z)) return floor;
            }
        }
        return Integer.MIN_VALUE;
    }

    private boolean bridgeOpen(NoiseColumn column, int deck) {
        for (int y = deck - def.bridgeDrop; y < deck + def.clearHeight; y++)
            if (column.getBlock(y).blocksMotion()) return false;
        return true;
    }

    private boolean wideEnough(NoiseColumn[] sides, int x, int deck, int z) {
        int open = 0, index = 0;
        for (var dir : Direction.Plane.HORIZONTAL) {
            if (sides[index] == null) {
                int offset = def.span / 3;
                sides[index] = generator.getBaseColumn(x + dir.getStepX() * offset,
                        z + dir.getStepZ() * offset, height, state);
            }
            var side = sides[index++];
            if (side.getBlock(deck).isAir() && side.getBlock(deck + def.clearHeight - 1).isAir()) open++;
        }
        return open >= 3;
    }

    /** 小洞厅及需封水的落点先记作候补，后面的干燥大洞仍有优先权。 */
    private Plot survey(CavernTerrain terrain, int x, int floor, int z,
                        Predicate<BoundingBox> free, Function<Plot, Optional<CavernShaft>> shafts, Plot best) {
        var fits = new ArrayList<Fit>();
        int low = Math.max(def.minFloor, floor - def.step), high = Math.min(def.maxFloor, floor + def.step);
        for (int dx = -def.adjustment; dx <= def.adjustment; dx += def.step) {
            for (int dz = -def.adjustment; dz <= def.adjustment; dz += def.step) {
                // 邻列按本列的真实岩面定标高，允许台阶和斜坡。
                for (int y = low; y <= high; y++) {
                    var exit = new BlockPos(x + dx, y, z + dz);
                    if (material(terrain, exit.below()) == SOLID && clear(terrain, exit, 2))
                        fitStairs(terrain, exit, fits);
                }
            }
        }
        fits.sort(Comparator.comparingInt(Fit::score).reversed().thenComparingInt(f -> f.descent.lift()));
        for (var fit : fits.subList(0, Math.min(def.fits, fits.size()))) {
            var ground = inspect(terrain, fit);
            if (ground == Ground.UNSUPPORTED || (ground == Ground.WET && best != null)) continue;
            var plot = measure(terrain, fit, ground == Ground.WET);
            // 换址要么洞厅更好，要么同等洞厅而前一处打不了竖井。
            if (plot == null || !preferred(plot, best, def) && (best.shaft().isPresent() || plot.tier(def) != best.tier(def))
                    || !free.test(plot.volume(def))) continue;
            plot = plot.with(shafts.apply(plot));
            if (preferred(plot, best, def) || plot.shaft().isPresent()) best = plot;
            if (complete(best)) break;
        }
        return best;
    }

    private boolean complete(Plot plot) {
        return plot != null && plot.tier(def) == Tier.STANDARD && plot.shaft().isPresent();
    }

    static boolean preferred(Plot candidate, Plot current, CavernTemplate def) {
        return current == null || candidate.tier(def).compareTo(current.tier(def)) < 0;
    }

    private void fitStairs(CavernTerrain terrain, BlockPos exit, ArrayList<Fit> fits) {
        for (var descent : def.descents) {
            var deck = exit.above(-descent.exit().getY());
            if (!open(terrain, deck, def.clearHeight)
                    || !clear(terrain, deck.below(def.bridgeDrop), def.bridgeDrop)) continue;
            for (var rotation : Rotation.values()) {
                var origin = exit.subtract(descent.exit().rotate(rotation));
                var fit = new Fit(origin, rotation, descent, 0);
                if (!clear(terrain, fit.at(def.arrival), def.clearHeight)) continue;
                int score = score(terrain, fit);
                if (score >= 0) fits.add(new Fit(origin, rotation, descent, score));
            }
        }
    }

    /** 桥下留出落差，优先让两条采掘巷都抵达岩壁。 */
    private int score(CavernTerrain terrain, Fit fit) {
        int open = 0;
        for (int z = def.mainFace.getZ(); z <= 0; z++) {
            var at = fit.at(new BlockPos(0, 0, z));
            if (!clear(terrain, at, def.clearHeight)) return -1;
            for (int side : new int[]{-def.bridgeDrop, def.bridgeDrop}) {
                if (open(terrain, fit.at(new BlockPos(side, 0, z)), def.clearHeight)) open++;
            }
        }
        var middle = fit.at(new BlockPos(0, 0, def.bottomExit.getZ()));
        for (int dz = -def.bridgeDrop; dz <= def.bridgeDrop; dz++) {
            var under = middle.offset(new BlockPos(0, -def.bridgeDrop, dz).rotate(fit.rotation));
            if (!clear(terrain, under, def.bridgeDrop)) return -1;
        }
        boolean main = material(terrain, fit.at(def.mainFace)) == SOLID;
        boolean side = material(terrain, fit.at(def.sideFace)) == SOLID;
        if (!main && !side) return -1;
        // 先按可采掘面排序（主巷优先），同等条件再选桥两侧更开阔的朝向。
        int weight = 2 * Math.abs(def.mainFace.getZ()) + 3;
        return open + (main ? 2 * weight : 0) + (side ? weight : 0);
    }

    /** 只检查实际设施、通道和支点的施工位置，允许远处有地下湖和熔岩。 */
    private Ground inspect(CavernTerrain terrain, Fit fit) {
        boolean wet = false;
        int bottom = Math.max(fit.origin.getY() - def.drop, height.getMinBuildHeight() + 5);
        int top = fit.origin.getY() + def.rise;
        for (var anchor : fit.descent.anchors()) {
            var pos = fit.at(anchor.start());
            int dy = anchor.step(), y = pos.getY();
            while (true) {
                if (y < bottom || y > top) return Ground.UNSUPPORTED;
                byte rock = terrain.at(pos.getX(), y, pos.getZ());
                if (rock == SOLID) break;
                if (rock == FLUID) wet = true;
                y += dy;
            }
        }
        if (wet) return Ground.WET;
        var exit = fit.at(fit.descent.exit());
        for (var direction : Direction.Plane.HORIZONTAL) {
            var next = exit.relative(direction);
            if (material(terrain, next.below()) == FLUID || material(terrain, next) == FLUID) return Ground.WET;
        }
        for (var cell : fit.descent.cells()) {
            var pos = fit.at(cell.pos());
            int x = pos.getX(), y = pos.getY(), z = pos.getZ();
            if (terrain.at(x,y,z) == FLUID || terrain.at(x-1,y,z) == FLUID || terrain.at(x+1,y,z) == FLUID
                    || terrain.at(x,y-1,z) == FLUID || terrain.at(x,y+1,z) == FLUID
                    || terrain.at(x,y,z-1) == FLUID || terrain.at(x,y,z+1) == FLUID) return Ground.WET;
        }
        return Ground.DRY;
    }

    /** 同一高度连续净空达标的列，按四邻域从桥下向外测量；不把上下洞层相加。 */
    private Plot measure(CavernTerrain terrain, Fit fit, boolean sealFluids) {
        int r = def.hallRadius, size = r * 2 + 1;
        var start = fit.at(fit.descent.exit());
        var seen = new boolean[size * size];
        var queue = new int[seen.length];
        int count = 0, tail = 1, minX = r, maxX = r, minZ = r, maxZ = r;
        queue[0] = r * size + r;
        seen[queue[0]] = true;
        for (int head = 0; head < tail; head++) {
            int index = queue[head], x = index % size, z = index / size;
            var pos = new BlockPos(start.getX()+x-r, fit.origin.getY(), start.getZ()+z-r);
            if (!open(terrain, pos, def.clearHeight)) continue;
            count++;
            minX = Math.min(x, minX); maxX = Math.max(x, maxX);
            minZ = Math.min(z, minZ); maxZ = Math.max(z, maxZ);
            for (var dir : Direction.Plane.HORIZONTAL) {
                int nx=x+dir.getStepX(), nz=z+dir.getStepZ();
                if (nx < 0 || nx >= size || nz < 0 || nz >= size) continue;
                int next = nz * size + nx;
                if (!seen[next]) {
                    seen[next] = true;
                    queue[tail++] = next;
                }
            }
        }
        int spanX=maxX-minX+1, spanZ=maxZ-minZ+1;
        return count >= def.fallbackArea && Math.min(spanX,spanZ) >= def.span
                ? new Plot(fit.origin, fit.rotation, count, spanX, spanZ, fit.descent.lift(), sealFluids) : null;
    }

    private static byte material(CavernTerrain terrain, BlockPos pos) {
        return terrain.at(pos.getX(), pos.getY(), pos.getZ());
    }

    /** 设施可以做局部隔水；天然洞厅的面积只计真实空气。 */
    private static boolean clear(CavernTerrain terrain, BlockPos pos, int height) {
        for (int dy = 0; dy < height; dy++)
            if (terrain.at(pos.getX(), pos.getY()+dy, pos.getZ()) == SOLID) return false;
        return true;
    }

    private static boolean open(CavernTerrain terrain, BlockPos pos, int height) {
        for (int dy = 0; dy < height; dy++)
            if (terrain.at(pos.getX(), pos.getY()+dy, pos.getZ()) != AIR) return false;
        return true;
    }
}
