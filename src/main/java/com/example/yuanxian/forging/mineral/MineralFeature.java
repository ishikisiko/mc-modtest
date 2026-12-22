package com.example.yuanxian.forging.mineral;

import com.example.yuanxian.forging.ForgingMinerals;
import com.example.yuanxian.worldplan.runtime.WorldPlanGuard;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration;

/** Deposits run after the vanilla ore pass. Searches and writes stay in the decorating chunk. */
public final class MineralFeature extends Feature<OreConfiguration> {
    public enum Type {
        SILVER_VEIN, MAGNETITE_VEIN, COLD_IRON_VEIN, TIDE_CRYSTAL_BED, THUNDER_SAND_BAND, PETRIFIED_TREE, GENGJIN_VEIN;

        public String id() { return name().toLowerCase(Locale.ROOT); }
    }

    private static final Direction[] FACES = Direction.values();
    private final Type type;

    public MineralFeature(Type type) {
        super(OreConfiguration.CODEC);
        this.type = type;
    }

    @Override
    public boolean place(FeaturePlaceContext<OreConfiguration> context) {
        if (context.config().targetStates.isEmpty() || context.config().size == 0) return false;
        var origin = context.origin();
        var deposit = new Deposit(context.level(), new ChunkPos(origin), context.config(), context.random());
        return switch (type) {
            case SILVER_VEIN -> deposit.companion(origin, true);
            case MAGNETITE_VEIN -> deposit.companion(origin, false);
            case COLD_IRON_VEIN -> deposit.cold(origin);
            case TIDE_CRYSTAL_BED -> deposit.tide(origin);
            case THUNDER_SAND_BAND -> deposit.band(origin);
            case PETRIFIED_TREE -> deposit.tree(origin);
            case GENGJIN_VEIN -> deposit.gengjin(origin);
        };
    }

    /** Only face-connected positions may extend a vein. The predicate also protects reserved spaces. */
    static List<BlockPos> connected(BlockPos origin, int size, RandomSource random, Predicate<BlockPos> accepts) {
        var result = new ArrayList<BlockPos>();
        if (!accepts.test(origin)) return result;
        result.add(origin.immutable());
        for (int i = 0; i < result.size() && result.size() < size; i++) {
            int first = random.nextInt(FACES.length);
            for (int step = 0; step < FACES.length && result.size() < size; step++) {
                var next = result.get(i).relative(FACES[(first + step) % FACES.length]);
                if (!result.contains(next) && accepts.test(next)) result.add(next);
            }
        }
        return result;
    }

    static boolean rigFitsChunk(BlockPos pos) {
        int x = pos.getX() & 15;
        int z = pos.getZ() & 15;
        return x >= 2 && x <= 13 && z >= 2 && z <= 13;
    }

    private record Deposit(WorldGenLevel level, ChunkPos chunk, OreConfiguration config, RandomSource random) {
        boolean local(BlockPos pos) {
            return (pos.getX() >> 4) == chunk.x && (pos.getZ() >> 4) == chunk.z && !level.isOutsideBuildHeight(pos);
        }

        boolean replaceable(BlockPos pos) {
            if (!local(pos)) return false;
            var state = level.getBlockState(pos);
            for (var target : config.targetStates) {
                if (target.target.test(state, random)) return WorldPlanGuard.allowsOre(pos);
            }
            return false;
        }

        BlockState ore() { return config.targetStates.getFirst().state; }

        int vein(BlockPos start) {
            var cells = connected(start, config.size, random, this::replaceable);
            int placed = 0;
            for (var pos : cells) if (level.setBlock(pos, ore(), 2)) placed++;
            return placed;
        }

        boolean companion(BlockPos origin, boolean silver) {
            int range = MineralRules.get().host_radius();
            for (var pos : BlockPos.withinManhattan(origin, range, range, range)) {
                if (!local(pos)) continue;
                var state = level.getBlockState(pos);
                boolean host = silver ? state.is(Blocks.COPPER_ORE) || state.is(Blocks.DEEPSLATE_COPPER_ORE)
                        : state.is(Blocks.IRON_ORE) || state.is(Blocks.DEEPSLATE_IRON_ORE);
                if (!host) continue;
                for (var face : FACES) {
                    if (vein(pos.relative(face)) > 0) return true;
                }
            }
            return silver && vein(origin) > 0;
        }

        boolean gengjin(BlockPos origin) {
            int range = MineralRules.get().mother_search();
            for (var pos : BlockPos.withinManhattan(origin, range, range, range)) {
                if (!rigFitsChunk(pos) || !replaceable(pos)) continue;
                var vein = connected(pos, config.size, random, this::replaceable);
                if (vein.size() != config.size) continue;
                if (!level.setBlock(vein.getFirst(), ForgingMinerals.GENGJIN_MOTHER.get().defaultBlockState(), 2))
                    return false;
                for (int i = 1; i < vein.size(); i++) level.setBlock(vein.get(i), ore(), 2);
                return true;
            }
            return false;
        }

        boolean cold(BlockPos origin) {
            if (vein(origin) == 0) return false;
            // Extend the frost through stone toward an exposed cave face when one is in reach.
            var best = List.<BlockPos>of();
            int length = MineralRules.get().frost_length();
            for (var face : FACES) {
                var line = new ArrayList<BlockPos>();
                for (int i = 1; i <= length + 1; i++) {
                    var pos = origin.relative(face, i);
                    if (!local(pos)) break;
                    if (level.getBlockState(pos).isAir() && !line.isEmpty()) {
                        frost(line);
                        return true;
                    }
                    if (level.getBlockState(pos).is(ore().getBlock())) continue;
                    if (line.size() == length || !replaceable(pos)) break;
                    line.add(pos);
                }
                if (line.size() > best.size()) best = line;
            }
            frost(best);
            return true;
        }

        void frost(List<BlockPos> line) {
            for (var pos : line) level.setBlock(pos, ForgingMinerals.FROST_TRACE.get().defaultBlockState(), 2);
        }

        boolean tide(BlockPos origin) {
            int depth = MineralRules.get().seabed_depth();
            for (int i = 2; i <= depth; i++) {
                var floor = origin.below(i);
                if (!local(floor)) break;
                if (!replaceable(floor) || !TideBedBlock.submerged(level, floor)) continue;
                var beds = connected(floor, config.size, random, pos -> replaceable(pos)
                        && WorldPlanGuard.allowsOre(pos.above()) && TideBedBlock.submerged(level, pos));
                int count = 0;
                for (var bed : beds) {
                    var original = level.getBlockState(bed);
                    if (!level.setBlock(bed, ForgingMinerals.TIDE_BED.get().defaultBlockState(), 2)) continue;
                    if (level.setBlock(bed.above(), TideBedBlock.cluster(), 2)) count++;
                    else level.setBlock(bed, original, 2);
                }
                return count > 0;
            }
            return false;
        }

        boolean band(BlockPos origin) {
            var axis = Direction.Plane.HORIZONTAL.getRandomDirection(random);
            int placed = 0;
            for (int i = 0; i < config.size; i++) {
                int distance = (i + 1) / 2;
                var pos = origin.relative(axis, i % 2 == 0 ? distance : -distance);
                if (distance > 1) pos = pos.relative(axis.getClockWise(), distance / 3);
                if (replaceable(pos) && level.setBlock(pos, ore(), 2)) placed++;
            }
            return placed > 0;
        }

        boolean tree(BlockPos origin) {
            var axis = Direction.Plane.HORIZONTAL.getRandomDirection(random);
            var side = axis.getClockWise();
            int half = Math.min(6, config.size / 2);
            int margin = Math.max(4, half);
            var center = new BlockPos(
                    Mth.clamp(origin.getX(), chunk.getMinBlockX() + margin, chunk.getMaxBlockX() - margin),
                    origin.getY(),
                    Mth.clamp(origin.getZ(), chunk.getMinBlockZ() + margin, chunk.getMaxBlockZ() - margin));
            for (int i = -half; i <= half; i++) if (!replaceable(center.relative(axis, i))) return false;
            var rules = MineralRules.get();
            for (int i = -half; i <= half; i++) {
                var pos = center.relative(axis, i);
                boolean heart = i == 0 || Math.abs(i) <= 2 && random.nextInt(rules.heart_chance()) == 0;
                var core = heart ? ForgingMinerals.AMBER_HEART.get().defaultBlockState() : ore();
                level.setBlock(pos, core, 2);
                for (var face : FACES) {
                    if (face.getAxis() != axis.getAxis()) wood(pos.relative(face), axis);
                }
            }
            for (int sign : new int[]{-1, 1}) {
                var fork = center.relative(axis, sign * 2);
                for (int i = 2; i <= 4; i++) {
                    var pos = fork.relative(side, sign * i);
                    if (!wood(pos, side)) break;
                    if (i == 3) wood(pos.above(), Direction.UP);
                }
            }
            return true;
        }

        boolean wood(BlockPos pos, Direction axis) {
            if (!replaceable(pos)) return false;
            var state = random.nextInt(MineralRules.get().amber_chance()) == 0 ? ore()
                    : ForgingMinerals.PETRIFIED_LOG.get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, axis.getAxis());
            return level.setBlock(pos, state, 2);
        }
    }
}
