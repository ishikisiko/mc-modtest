package com.example.yuanxian.worldplan.mine;

import com.example.yuanxian.worldplan.WorldPlan;
import com.example.yuanxian.worldplan.mine.CavernSite.Plot;
import com.example.yuanxian.worldplan.roads.RoadLayout;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * 从地表打到东荒矿场旧巷端头的竖井，坐标沿用矿场局部坐标。
 * top 为井口脚面，third 为第三层到井口的深度，window 为第三层西巷进尺，open 表示尽头接天然洞。
 */
public record CavernShaft(boolean lower, int x, int z, int top, int third, int window, boolean open) {
    static final Codec<CavernShaft> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.BOOL.fieldOf("lower_drift").forGetter(CavernShaft::lower),
            Codec.intRange(-128, 128).fieldOf("x").forGetter(CavernShaft::x),
            Codec.intRange(-128, 128).fieldOf("z").forGetter(CavernShaft::z),
            Codec.intRange(0, 320).fieldOf("top").forGetter(CavernShaft::top),
            Codec.intRange(0, 320).fieldOf("third_depth").forGetter(CavernShaft::third),
            Codec.intRange(0, 96).fieldOf("window").forGetter(CavernShaft::window),
            Codec.BOOL.fieldOf("natural_opening").forGetter(CavernShaft::open)
    ).apply(i, CavernShaft::new));

    /** 旧巷端头的护栏所在格。主巷朝东，下层支巷朝西。 */
    private static BlockPos port(CavernTemplate def, boolean lower) {
        return lower ? def.sideFace.offset(1, -1, 0) : def.mainFace.offset(-1, -1, 0);
    }

    int depth(CavernTemplate def) { return top - port(def, lower).getY(); }
    int link(CavernTemplate def, MineShaftTemplate shafts) {
        return Math.abs(x - port(def, lower).getX()) - shafts.great.reach();
    }

    MineShaftPlacement.Frame frame(Plot plot) {
        var rotation = lower ? plot.rotation().getRotated(Rotation.CLOCKWISE_180) : plot.rotation();
        return new MineShaftPlacement.Frame(plot.at(new BlockPos(x, top, z)), rotation);
    }

    MineShaft build(CavernTemplate def, MineShaftTemplate shafts) {
        var port = port(def, lower);
        int offset = lower ? z - port.getZ() : port.getZ() - z;
        return MineShaft.great(shafts, List.of(Math.round(third / 3f), Math.round(third * 2 / 3f), third, depth(def)),
                new MineShaft.Reach(window, open, link(def, shafts), offset));
    }

    void validate(CavernTemplate def, MineShaftTemplate shafts) {
        var s = shafts.siting;
        var w = shafts.window;
        int depth = depth(def), link = link(def, shafts);
        boolean beyond = lower ? x < port(def, true).getX() : x > port(def, false).getX();
        if (!beyond || link < s.shortest() || link > s.longest() || depth < s.minDepth() || depth > s.maxDepth()
                || Math.abs(z - port(def, lower).getZ()) > s.side() || Math.abs(third - Math.round(depth * .75f)) > s.windowShift()
                || window < w.shortest() || window + 4 > w.lane().length())
            throw new IllegalArgumentException("东荒矿场竖井的位置或井深不合法");
    }

    static BoundingBox world(BoundingBox box, MineShaftPlacement.Frame frame) {
        return BoundingBox.fromCorners(frame.at(new BlockPos(box.minX(), box.minY(), box.minZ())),
                frame.at(new BlockPos(box.maxX(), box.maxY(), box.maxZ())));
    }

    // ---- 井口平地 ----
    /** 井口平地及坡边的外框。 */
    static BoundingBox pad(MineShaftTemplate shafts, MineShaftPlacement.Frame frame) {
        var p = shafts.pad;
        int x = p.halfX() + p.blend(), z = p.halfZ() + p.blend();
        return world(new BoundingBox(-x, -4, -z, x, p.clearance(), z), frame);
    }

    /** 坡边逐格过渡到天然地面。平地以外返回天然高度。 */
    private static int ground(MineShaftTemplate.Pad pad, MineShaftPlacement.Frame frame, int x, int z, int natural) {
        var at = frame.local(x, 0, z);
        int out = Math.max(0, Math.max(Math.abs(at.getX()) - pad.halfX(), Math.abs(at.getZ()) - pad.halfZ()));
        if (out > pad.blend()) return natural;
        return natural + Math.round((frame.origin().getY() - natural) * (1 - out / (pad.blend() + 1f)));
    }

    /** 地表阶段先整平井口，沿用本列原来的表土；装饰后再补上被洞穴雕空的地面。 */
    static void level(WorldPlan world, MineShaftTemplate shafts, MineShaftPlacement.Frame frame, ChunkAccess chunk, boolean cut) {
        var box = pad(shafts, frame);
        var cp = chunk.getPos();
        var at = new BlockPos.MutableBlockPos();
        for (int x = Math.max(box.minX(), cp.getMinBlockX()); x <= Math.min(box.maxX(), cp.getMaxBlockX()); x++) {
            for (int z = Math.max(box.minZ(), cp.getMinBlockZ()); z <= Math.min(box.maxZ(), cp.getMaxBlockZ()); z++) {
                int natural = world.surfaceY(x, z), target = ground(shafts.pad, frame, x, z, natural);
                var top = soil(chunk, at.set(x, natural - 1, z), Blocks.GRASS_BLOCK.defaultBlockState());
                var under = soil(chunk, at.set(x, natural - 2, z), Blocks.DIRT.defaultBlockState());
                int low = Math.min(natural, target) - 4;
                for (int y = low; y < target; y++) {
                    at.set(x, y, z);
                    boolean hollow = !chunk.getBlockState(at).isCollisionShapeFullBlock(chunk, at);
                    if (hollow || cut && natural != target)
                        StarterMinePlacement.write(chunk, at, y == target - 1 ? top : y >= target - 4 ? under : Blocks.STONE.defaultBlockState(), null);
                }
                if (cut) for (int y = target; y < natural; y++)
                    StarterMinePlacement.write(chunk, at.set(x, y, z), Blocks.AIR.defaultBlockState(), null);
            }
        }
    }

    private static BlockState soil(ChunkAccess chunk, BlockPos pos, BlockState fallback) {
        var state = chunk.getBlockState(pos);
        return state.isCollisionShapeFullBlock(chunk, pos) ? state : fallback;
    }

    // ---- 占地 ----
    /** 只查规划数据，不读地形；读档时用同一套条件复核。 */
    static boolean available(WorldPlan world, RoadLayout roads, StarterMineGeneration mines,
                             MineShaftTemplate shafts, MineShaftPlacement.Frame frame) {
        String region = world.rules().starterMine.cavern.region;
        var p = shafts.pad;
        var box = pad(shafts, frame);
        int top = frame.origin().getY();
        if (blocked(world, mines, box)) return false;
        for (int x = box.minX(); x <= box.maxX(); x++) for (int z = box.minZ(); z <= box.maxZ(); z++) {
            int y = world.surfaceY(x, z);
            if (Math.abs(y - top) > p.spread() || y <= world.rules().seaLevel || roads.occupied(x, z)
                    || world.reserved(x, y, z) || !CavernPlanner.inside(world, region, x, z)) return false;
        }
        return true;
    }

    /** 横向矿道留足覆盖，并避开城镇、宗门和其他矿场。 */
    static boolean covered(WorldPlan world, StarterMineGeneration mines, MineShaft shaft, MineShaftPlacement.Frame frame) {
        String region = world.rules().starterMine.cavern.region;
        int cover = shaft.template.siting.cover();
        var parts = shaft.bounds();
        for (var part : parts.subList(2, parts.size())) {
            var box = world(part, frame);
            if (blocked(world, mines, box)) return false;
            for (int x = box.minX(); x <= box.maxX(); x += 4) for (int z = box.minZ(); z <= box.maxZ(); z += 4)
                if (world.surfaceY(x, z) - cover < box.maxY() || !CavernPlanner.inside(world, region, x, z)) return false;
        }
        return true;
    }

    private static boolean blocked(WorldPlan world, StarterMineGeneration mines, BoundingBox box) {
        int x0 = box.minX(), z0 = box.minZ(), x1 = box.maxX(), z1 = box.maxZ();
        return world.intersectsCity(x0, z0, x1, z1) || world.intersectsSects(x0, z0, x1, z1)
                || world.intersectsSettlements(x0, z0, x1, z1)
                || mines.intersects(x0, Integer.MIN_VALUE, z0, x1, Integer.MAX_VALUE, z1);
    }

    // ---- 选址 ----
    /** 在两处旧巷端头外侧找岩层完整、地表平缓的井位，再看第三层能否接到天然洞。 */
    static final class Search {
        private record Spot(CavernShaft shaft, double score) {}

        private final WorldPlan world;
        private final RoadLayout roads;
        private final StarterMineGeneration mines;
        private final Predicate<BoundingBox> canBuild;
        private final CavernTemplate def;
        private final MineShaftTemplate shafts;
        private final NoiseBasedChunkGenerator generator;
        private final RandomState state;

        Search(WorldPlan world, RoadLayout roads, StarterMineGeneration mines, Predicate<BoundingBox> canBuild,
               NoiseBasedChunkGenerator generator, RandomState state) {
            this.world = world;
            this.roads = roads;
            this.mines = mines;
            this.canBuild = canBuild;
            this.generator = generator;
            this.state = state;
            def = world.rules().starterMine.cavern;
            shafts = world.rules().starterMine.shaft.template;
        }

        Optional<CavernShaft> find(Plot plot) {
            var s = shafts.siting;
            var spots = new ArrayList<Spot>();
            Rock rock = null;
            for (boolean lower : new boolean[]{false, true}) {
                var port = port(def, lower);
                int sign = lower ? -1 : 1;
                for (int link = s.shortest(); link <= s.longest(); link += s.laneStep()) {
                    for (int side = -s.side(); side <= s.side(); side += s.sideStep()) {
                        // 侧移过急的联络巷走起来像锯齿。
                        if (Math.abs(side) > (link - 5) * .7) continue;
                        int x = port.getX() + sign * (link + shafts.great.reach()), z = port.getZ() + side;
                        int[] heights = heights(plot, x, z);
                        int top = heights[heights.length / 2] - plot.origin().getY(), depth = top - port.getY();
                        if (depth < s.minDepth() || depth > s.maxDepth()) continue;
                        var shaft = new CavernShaft(lower, x, z, top, Math.round(depth * .75f), shafts.window.closedAt(), false);
                        if (!available(world, roads, mines, shafts, shaft.frame(plot))) continue;
                        if (rock == null) rock = new Rock();
                        double wall = rock.wall(shaft.frame(plot), depth), lane = rock.lane(shaft.frame(plot), depth, link, sign * -side);
                        if (wall < s.rock() || lane < s.rock()) continue;
                        spots.add(new Spot(shaft, wall * 100 + lane * 40 - 2 * (heights[heights.length - 1] - heights[0])
                                - .3 * link - .3 * Math.abs(side)));
                    }
                }
            }
            spots.sort((a, b) -> Double.compare(b.score(), a.score()));
            for (var spot : spots.subList(0, Math.min(6, spots.size()))) {
                var shaft = rock.window(spot.shaft(), plot);
                var frame = shaft.frame(plot);
                var built = shaft.build(def, shafts);
                if (covered(world, mines, built, frame) && canBuild.test(pad(shafts, frame))
                        && built.bounds().stream().allMatch(b -> canBuild.test(world(b, frame)))) return Optional.of(shaft);
            }
            return Optional.empty();
        }

        private int[] heights(Plot plot, int x, int z) {
            var pad = shafts.pad;
            int[] result = new int[25];
            for (int i = 0; i < 25; i++) {
                var at = plot.at(new BlockPos(x + (i % 5 - 2) * pad.halfX() / 2, 0, z + (i / 5 - 2) * pad.halfZ() / 2));
                result[i] = world.surfaceY(at.getX(), at.getZ());
            }
            Arrays.sort(result);
            return result;
        }

        /** 规划地表以下的实际岩层：天然地面与规划地面之间会被填实。 */
        private final class Rock {
            private final CavernTerrain terrain = new CavernTerrain(state, generator.generatorSettings().value(), 256);

            private boolean filled(int x, int y, int z) {
                int seal = world.rules().surfaceSeal;
                if (y >= world.surfaceY(x, z) - seal) return true;
                int floor = 256;
                while (floor > y && terrain.at(x, floor, z) != CavernTerrain.SOLID) floor--;
                return y > floor - seal;
            }

            private byte at(BlockPos pos) {
                byte found = terrain.at(pos.getX(), pos.getY(), pos.getZ());
                return found != CavernTerrain.SOLID && filled(pos.getX(), pos.getY(), pos.getZ()) ? CavernTerrain.SOLID : found;
            }

            private double wall(MineShaftPlacement.Frame frame, int depth) {
                int solid = 0, all = 0, r = shafts.great.half() + 4;
                for (int y = -6; y > -depth; y -= 5) for (int a = -r; a <= r; a += r)
                    for (int b = -r; b <= r; b += r) {
                        if (a == 0 && b == 0) continue;
                        all++;
                        if (at(frame.at(new BlockPos(a, y, b))) == CavernTerrain.SOLID) solid++;
                    }
                return (double) solid / all;
            }

            private double lane(MineShaftPlacement.Frame frame, int depth, int length, int offset) {
                int solid = 0, all = 0;
                for (int i = 0; i < length; i += 3) for (int y = -1; y <= 4; y++) {
                    all++;
                    if (at(frame.at(new BlockPos(-shafts.great.reach() - i, y - depth, MineShaft.drift(i, length, offset))))
                            == CavernTerrain.SOLID) solid++;
                }
                return (double) solid / all;
            }

            private CavernShaft window(CavernShaft shaft, Plot plot) {
                var spec = shafts.window;
                var frame = shaft.frame(plot);
                for (int n = 0; n <= 2 * shafts.siting.windowShift(); n++) {
                    int third = shaft.third() + (n % 2 == 0 ? n / 2 : -(n + 1) / 2);
                    for (int i = spec.shortest(); i + 4 <= spec.lane().length(); i++) {
                        if (cave(frame, i, third, spec.lane().shift().get(i - 1)))
                            return new CavernShaft(shaft.lower, shaft.x, shaft.z, shaft.top, third, i, true);
                    }
                }
                return shaft;
            }

            /** 平台所在处和台外两格都要通透，脚下至少有三格落差。 */
            private boolean cave(MineShaftPlacement.Frame frame, int i, int third, int shift) {
                for (int a = 0; a < 6; a++) for (int y = a < 2 ? 0 : -3; y < 4; y++) for (int z = -1; z <= 1; z++)
                    if (at(frame.at(new BlockPos(-shafts.great.reach() - i - a, y - third, shift + z))) != CavernTerrain.AIR) return false;
                return true;
            }
        }
    }
}
