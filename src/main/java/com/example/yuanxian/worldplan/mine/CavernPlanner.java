package com.example.yuanxian.worldplan.mine;

import com.example.yuanxian.worldplan.WorldPlan;
import com.example.yuanxian.worldplan.mine.CavernSite.Plot;
import com.example.yuanxian.worldplan.roads.RoadLayout;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Optional;
import java.util.Random;
import java.util.function.BiPredicate;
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
    private record Fit(BlockPos origin, Rotation rotation, int score) {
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

    CavernSite.Selection plan(WorldPlan world, RoadLayout roads, StarterMineGeneration mines) {
        var center = world.capitalOf(def.region).orElseThrow().entrance();
        int x = world.spawn().regionId().equals(def.region) ? world.spawn().x() : center.x();
        int z = world.spawn().regionId().equals(def.region) ? world.spawn().z() : center.z();
        Search result = search(world.seed(), x, z, (wx, wz) -> inside(world, def.region, wx, wz)
                        && !world.intersectsCity(wx, wz, wx, wz) && !world.intersectsSects(wx, wz, wx, wz)
                        && !world.intersectsSettlements(wx, wz, wx, wz),
                box -> available(world, roads, mines, box));
        return CavernSite.Selection.create(world, roads, result.plot, result.attempted, result.surveyed);
    }

    private static boolean inside(WorldPlan world, String region, int x, int z) {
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

    Search search(long seed, int cx, int cz, BiPredicate<Integer,Integer> inside, Predicate<BoundingBox> free) {
        double phase = new Random(seed ^ def.salt).nextDouble() * Math.PI * 2;
        int attempted = 0, surveyed = 0;
        // 黄金角逐圈取点，先检查离城近的位置，不遍历全州。
        while (attempted < def.attempts && surveyed < def.surveys) {
            double angle = phase + attempted * Math.PI * (3 - Math.sqrt(5));
            double radius = def.radius * Math.sqrt((attempted + .5) / def.attempts);
            attempted++;
            int x = cx + (int)Math.round(Math.cos(angle) * radius);
            int z = cz + (int)Math.round(Math.sin(angle) * radius);
            if (!inside.test(x,z)) continue;
            int floor = findFloor(generator.getBaseColumn(x,z,height,state));
            if (floor == Integer.MIN_VALUE) continue;
            int deck = floor - def.bottomExit.getY();
            int open = 0;
            for (var direction : Direction.Plane.HORIZONTAL) {
                int dx = direction.getStepX() * (def.span / 3);
                int dz = direction.getStepZ() * (def.span / 3);
                var column = generator.getBaseColumn(x+dx,z+dz,height,state);
                if (column.getBlock(deck).isAir() && column.getBlock(deck+def.clearHeight-1).isAir()) open++;
            }
            if (open < 3) continue;
            surveyed++;
            var terrain = new CavernTerrain(state, generator.generatorSettings().value(), deck + def.rise + 1);
            var plot = survey(terrain, x, deck, z, free);
            if (plot.isPresent()) return new Search(plot, attempted, surveyed);
        }
        return new Search(Optional.empty(), attempted, surveyed);
    }

    private int findFloor(NoiseColumn column) {
        int required = def.clearHeight - def.bottomExit.getY();
        int run = 0;
        for (int y = def.maxFloor + required - 1; y >= def.minFloor; y--) {
            if (!column.getBlock(y).isAir()) {
                run = 0;
                continue;
            }
            run++;
            if (run < required) continue;
            var support = column.getBlock(y - 1);
            if (support.blocksMotion() && support.getFluidState().isEmpty()) return y;
        }
        return Integer.MIN_VALUE;
    }

    private Optional<Plot> survey(CavernTerrain terrain, int x, int deck, int z, Predicate<BoundingBox> free) {
        var fits = new ArrayList<Fit>();
        for (int dx = -def.adjustment; dx <= def.adjustment; dx += def.step) {
            for (int dz = -def.adjustment; dz <= def.adjustment; dz += def.step) {
                var exit = new BlockPos(x+dx, deck+def.bottomExit.getY(), z+dz);
                if (terrain.at(exit.getX(), exit.getY()-1, exit.getZ()) != SOLID
                        || !open(terrain, exit, def.clearHeight - def.bottomExit.getY())) continue;
                for (var rotation : Rotation.values()) {
                    var origin = exit.subtract(def.bottomExit.rotate(rotation));
                    var fit = new Fit(origin, rotation, 0);
                    if (!open(terrain, fit.at(def.arrival), def.clearHeight)
                            || !open(terrain, origin, def.clearHeight)) continue;
                    int score = score(terrain, fit);
                    if (score >= 0) fits.add(new Fit(origin, rotation, score));
                }
            }
        }
        fits.sort(Comparator.comparingInt(Fit::score).reversed());
        for (var fit : fits.subList(0, Math.min(def.fits, fits.size()))) {
            if (!dry(terrain, fit)) continue;
            var plot = measure(terrain, fit);
            if (plot != null && free.test(plot.volume(def))) return Optional.of(plot);
        }
        return Optional.empty();
    }

    /** 桥下留出落差，优先让两条采掘巷都抵达岩壁。 */
    private int score(CavernTerrain terrain, Fit fit) {
        int open = 0;
        for (int z = def.mainFace.getZ(); z <= 0; z++) {
            var at = fit.at(new BlockPos(0, 0, z));
            if (!open(terrain, at, def.clearHeight)) return -1;
            for (int side : new int[]{-def.bridgeDrop, def.bridgeDrop}) {
                if (open(terrain, fit.at(new BlockPos(side, 0, z)), def.clearHeight)) open++;
            }
        }
        var middle = fit.at(new BlockPos(0, 0, def.bottomExit.getZ()));
        for (int dz = -def.bridgeDrop; dz <= def.bridgeDrop; dz++) {
            var under = middle.offset(new BlockPos(0, -def.bridgeDrop, dz).rotate(fit.rotation));
            if (!open(terrain, under, def.bridgeDrop)) return -1;
        }
        boolean main = material(terrain, fit.at(def.mainFace)) == SOLID;
        boolean side = material(terrain, fit.at(def.sideFace)) == SOLID;
        if (!main && !side) return -1;
        // 先按可采掘面排序（主巷优先），同等条件再选桥两侧更开阔的朝向。
        int weight = 2 * Math.abs(def.mainFace.getZ()) + 3;
        return open + (main ? 2 * weight : 0) + (side ? weight : 0);
    }

    /** 只检查实际设施、通道和支点的施工位置，允许远处有地下湖和熔岩。 */
    private boolean dry(CavernTerrain terrain, Fit fit) {
        for (var anchor : def.anchors) {
            var pos = fit.at(anchor.start());
            int dy = anchor.step(), y = pos.getY();
            while (terrain.at(pos.getX(), y, pos.getZ()) == AIR) {
                y += dy;
                if (y < fit.origin.getY()-def.drop || y > fit.origin.getY()+def.rise) return false;
            }
            if (terrain.at(pos.getX(), y, pos.getZ()) != SOLID) return false;
        }
        var exit = fit.at(def.bottomExit);
        for (var direction : Direction.Plane.HORIZONTAL) {
            var next = exit.relative(direction);
            if (material(terrain, next.below()) == FLUID || material(terrain, next) == FLUID) return false;
        }
        for (var cell : def.cells) {
            var pos = fit.at(cell.pos());
            int x = pos.getX(), y = pos.getY(), z = pos.getZ();
            if (terrain.at(x,y,z) == FLUID || terrain.at(x-1,y,z) == FLUID || terrain.at(x+1,y,z) == FLUID
                    || terrain.at(x,y-1,z) == FLUID || terrain.at(x,y+1,z) == FLUID
                    || terrain.at(x,y,z-1) == FLUID || terrain.at(x,y,z+1) == FLUID) return false;
        }
        return true;
    }

    /** 同一高度连续净空达标的列，按四邻域从桥下向外测量；不把上下洞层相加。 */
    private Plot measure(CavernTerrain terrain, Fit fit) {
        int r = def.hallRadius, size = r * 2 + 1;
        var start = fit.at(def.bottomExit);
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
        return count >= def.requiredArea && Math.min(spanX,spanZ) >= def.span
                ? new Plot(fit.origin, fit.rotation, count, spanX, spanZ) : null;
    }

    private static byte material(CavernTerrain terrain, BlockPos pos) {
        return terrain.at(pos.getX(), pos.getY(), pos.getZ());
    }

    private static boolean open(CavernTerrain terrain, BlockPos pos, int height) {
        for (int dy = 0; dy < height; dy++)
            if (terrain.at(pos.getX(), pos.getY()+dy, pos.getZ()) != AIR) return false;
        return true;
    }
}
