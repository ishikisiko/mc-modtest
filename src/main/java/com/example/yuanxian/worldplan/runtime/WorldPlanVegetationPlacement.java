package com.example.yuanxian.worldplan.runtime;

import com.example.yuanxian.regiongen.BayTerracesGuard;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.TagKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;

/** 在碰到施工保留区时撤销整株原版树或巨菇。 */
public final class WorldPlanVegetationPlacement {
    private static final TagKey<Structure> VEGETATION_CLEARANCE = TagKey.create(Registries.STRUCTURE,
            ResourceLocation.fromNamespaceAndPath("yuanxian", "vegetation_clearance"));
    private static final ThreadLocal<DecorationScope> DECORATING = new ThreadLocal<>();
    private static final ThreadLocal<Scope> ACTIVE = new ThreadLocal<>();

    private WorldPlanVegetationPlacement() {}

    public static DecorationScope decorating(WorldGenLevel world, ChunkAccess center, StructureManager structures) {
        var clearance = world instanceof WorldGenRegion region && structures.shouldGenerateStructures()
                ? nativeClearance(region, center.getPos()) : List.<BoundingBox>of();
        var scope = new DecorationScope(world, clearance, DECORATING.get());
        DECORATING.set(scope);
        return scope;
    }

    private static List<BoundingBox> nativeClearance(WorldGenRegion region, ChunkPos center) {
        var registry = region.registryAccess().registryOrThrow(Registries.STRUCTURE);
        var tagged = registry.getTag(VEGETATION_CLEARANCE).orElse(null);
        if (tagged == null || tagged.size() == 0) return List.of();
        var boxes = new HashSet<BoundingBox>();
        // FEATURES 可写本区块及一圈邻区，邻区的结构引用和起点已在生成缓存中。
        // 这里读取实际部件范围，保留 jigsaw 尚未施工的清空格，不占用外围的天然地面。
        for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
            var chunk = region.getChunk(center.x + dx, center.z + dz, ChunkStatus.STRUCTURE_REFERENCES, false);
            for (var entry : chunk.getAllReferences().entrySet()) {
                if (!tagged.contains(registry.wrapAsHolder(entry.getKey()))) continue;
                for (long reference : entry.getValue()) {
                    var pos = new ChunkPos(reference);
                    if (!region.hasChunk(pos.x, pos.z)) continue;
                    var startChunk = region.getChunk(pos.x, pos.z, ChunkStatus.STRUCTURE_STARTS, false);
                    var start = startChunk.getStartForStructure(entry.getKey());
                    if (start != null && start.isValid()) {
                        for (var piece : start.getPieces()) boxes.add(piece.getBoundingBox());
                    }
                }
            }
        }
        return List.copyOf(boxes);
    }

    /** Whole-tree features with their own preflight use the same native structure footprints. */
    public static boolean reserved(WorldGenLevel world, BlockPos pos) {
        var decoration = DECORATING.get();
        if (decoration == null || decoration.world != world) return false;
        for (var box : decoration.clearance) if (box.isInside(pos)) return true;
        return false;
    }

    /** 与群系装饰共用原版整株 Feature。树干和树冠由树种决定，生长失败时归还原土。 */
    public static boolean plant(WorldGenLevel level, ChunkAccess chunk, ChunkGenerator generator,
                                BlockPos root, ResourceLocation feature) {
        if (!chunk.getPos().equals(new ChunkPos(root)) || !level.ensureCanWrite(root) || reserved(level, root))
            return false;
        var soilPos = root.below();
        var soil = chunk.getBlockState(soilPos);
        if (!soil.blocksMotion() || !soil.getFluidState().isEmpty() || soil.hasBlockEntity()
                || soil.is(BlockTags.LOGS) || soil.is(BlockTags.LEAVES) || !chunk.getBlockState(root).canBeReplaced())
            return false;
        var configured = level.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE).get(feature);
        if (configured == null || configured.feature() != Feature.TREE)
            throw new IllegalArgumentException("场地树种无效：" + feature);
        boolean patch = !soil.is(BlockTags.DIRT);
        if (patch) chunk.setBlockState(soilPos, Blocks.GRASS_BLOCK.defaultBlockState(), false);
        boolean grown = false;
        try {
            grown = configured.place(level, generator, RandomSource.create(level.getSeed() ^ root.asLong()), root);
            return grown;
        } finally {
            if (patch && !grown) chunk.setBlockState(soilPos, soil, false);
        }
    }

    public static boolean grow(WorldGenRegion world, BooleanSupplier placeCore) {
        var decoration = DECORATING.get();
        var clearance = decoration != null && decoration.world == world ? decoration.clearance : List.<BoundingBox>of();
        if (!(world.getLevel().getChunkSource().getGenerator() instanceof PlannedChunkGenerator)
                && !BayTerracesGuard.hasReservations(world) && clearance.isEmpty()) {
            return placeCore.getAsBoolean();
        }
        var previous = ACTIVE.get();
        if (previous != null && previous.world() == world) return placeCore.getAsBoolean();
        var writes = new Batch();
        ACTIVE.set(new Scope(world, writes));
        try {
            if (!placeCore.getAsBoolean()) return false;
        } finally {
            if (previous == null) ACTIVE.remove();
            else ACTIVE.set(previous);
        }
        return writes.replay(world::ensureCanWrite, clearance,
                write -> world.setBlock(write.pos(), write.state(), write.flags(), write.recursion()));
    }

    public static boolean stage(WorldGenRegion world, BlockPos pos, BlockState state, int flags, int recursion) {
        var scope = ACTIVE.get();
        if (scope == null || scope.world() != world) return false;
        // 原版竹竿在碰到障碍后仍会尝试把顶叶写到停止的那一格。
        if (state.is(Blocks.BAMBOO) && scope.writes().stateAt(pos) == null && !world.getBlockState(pos).isAir())
            scope.writes().obstruct();
        scope.writes().add(pos, state, flags, recursion);
        return true;
    }

    public static BlockState stagedState(WorldGenRegion world, BlockPos pos) {
        var scope = ACTIVE.get();
        return scope == null || scope.world() != world ? null : scope.writes().stateAt(pos);
    }

    /** 原版巨菇遇到实心方块会直接跳过该格，暂存器需要记录这次缺口。 */
    public static void obstructed(WorldGenRegion world) {
        var scope = ACTIVE.get();
        if (scope != null && scope.world() == world) scope.writes().obstruct();
    }

    public static final class DecorationScope implements AutoCloseable {
        private final WorldGenLevel world;
        private final List<BoundingBox> clearance;
        private final DecorationScope previous;

        private DecorationScope(WorldGenLevel world, List<BoundingBox> clearance, DecorationScope previous) {
            this.world = world;
            this.clearance = clearance;
            this.previous = previous;
        }

        @Override public void close() {
            if (previous == null) DECORATING.remove();
            else DECORATING.set(previous);
        }
    }

    private record Scope(WorldGenRegion world, Batch writes) {}
    record Write(BlockPos pos, BlockState state, int flags, int recursion) {}

    static final class Batch {
        private final List<Write> writes = new ArrayList<>();
        private final Map<BlockPos, BlockState> states = new HashMap<>();
        private boolean obstructed;

        void add(BlockPos pos, BlockState state, int flags, int recursion) {
            BlockPos at = pos.immutable();
            writes.add(new Write(at, state, flags, recursion));
            states.put(at, state);
        }

        BlockState stateAt(BlockPos pos) { return states.get(pos); }

        void obstruct() { obstructed = true; }

        boolean replay(Predicate<BlockPos> allowed, List<BoundingBox> clearance, Consumer<Write> write) {
            if (obstructed) return false;
            for (var pos : states.keySet()) {
                if (!allowed.test(pos)) return false;
                for (var box : clearance) if (box.isInside(pos)) return false;
            }
            writes.forEach(write);
            return true;
        }
    }
}
