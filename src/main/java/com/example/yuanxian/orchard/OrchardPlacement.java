package com.example.yuanxian.orchard;

import static com.example.yuanxian.orchard.NingyuanLeavesBlock.GUARDED;
import static com.example.yuanxian.orchard.NingyuanRootBlock.TIER;

import com.example.yuanxian.block.SpiritSoilBlock;
import com.example.yuanxian.orchard.NingyuanTreePlan.Cell;
import com.example.yuanxian.orchard.NingyuanTreePlan.Kind;
import com.example.yuanxian.orchard.NingyuanTreePlan.Piece;
import com.example.yuanxian.worldplan.runtime.WorldPlanVegetationPlacement;
import java.util.ArrayDeque;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;

/** Collect the old and new footprints before the first write. A graft keeps every live fruit cycle. */
final class OrchardPlacement {
    private final WorldGenLevel level;
    private final BlockPos origin;
    private final NingyuanTreePlan next;
    private final Map<BlockPos, BlockState> original = new LinkedHashMap<>();
    private final Map<BlockPos, BlockState> changes = new LinkedHashMap<>();
    private final ArrayDeque<BlockState> fruit = new ArrayDeque<>();

    OrchardPlacement(WorldGenLevel level, BlockPos origin, NingyuanTreePlan next) {
        this.level = level;
        this.origin = origin;
        this.next = next;
    }

    boolean plant(boolean wild, RandomSource random) {
        if (prepare(wild, random, true) != null || !commit()) return false;
        if (next.guarded(wild)) {
            level.scheduleTick(origin, OrchardContent.ROOT.get(), OrchardRules.get().guard().checkTicks());
        }
        return true;
    }

    // Keep the lock on the blocks themselves: losing a root or unloading its chunk never grants fruit.
    // Only a confirmed kill or an authorised claim visits the saved footprint.
    static OrchardPlacement prepareUnlock(ServerLevel level, BlockPos origin, BlockState root) {
        var plan = NingyuanRootBlock.plan(root);
        var placement = new OrchardPlacement(level, origin, plan);
        for (var entry : plan.cells().entrySet()) {
            Kind kind = entry.getValue().kind();
            if (kind != Kind.LEAVES && kind != Kind.FRUIT) continue;
            BlockPos pos = placement.at(entry.getKey());
            if (!level.isAreaLoaded(pos, 1)) return null;
            BlockState state = level.getBlockState(pos);
            Block expected = kind == Kind.LEAVES ? OrchardContent.LEAVES.get() : OrchardContent.FRUIT.get();
            if (state.is(expected) && state.getValue(TIER) == plan.tier() && state.getValue(GUARDED)) {
                placement.original.put(pos, state);
                placement.changes.put(pos, state.setValue(GUARDED, false));
            }
        }
        return placement;
    }

    static boolean unlock(ServerLevel level, BlockPos origin, BlockState root, NingyuanRootBlock.Phase phase) {
        var placement = prepareUnlock(level, origin, root);
        if (placement == null) return false;
        // Commit the root last so a failed canopy write leaves the guard and its receipt intact.
        placement.original.put(origin, root);
        placement.changes.put(origin, root.setValue(NingyuanRootBlock.PHASE, phase));
        return placement.commit();
    }

    /** On the first check the player is still beside the trunk. Check entities only at actual growth. */
    static String graft(ServerLevel level, BlockPos origin, BlockState root, boolean grow) {
        var previous = NingyuanRootBlock.plan(root);
        var next = NingyuanTreePlan.get(previous.tier() + 1, previous.form());
        var placement = new OrchardPlacement(level, origin, next);
        String issue = placement.collect(previous);
        if (issue == null) issue = placement.prepare(false, level.random, grow);
        if (issue == null && grow && !placement.commit()) return "树周围发生变化，请稍后再试。";
        return issue;
    }

    private BlockPos at(Cell c) { return origin.offset(c.x(), c.y(), c.z()); }

    private boolean accessible(BlockPos pos) {
        return accessible(level, pos);
    }

    static boolean accessible(WorldGenLevel level, BlockPos pos) {
        return !level.isOutsideBuildHeight(pos) && level.hasChunkAt(pos) && level.ensureCanWrite(pos)
                && !WorldPlanVegetationPlacement.reserved(level, pos)
                && (!(level instanceof ServerLevel server)
                    || server.getWorldBorder().isWithinBounds(pos) && server.isAreaLoaded(pos, 1));
    }

    private String collect(NingyuanTreePlan previous) {
        for (var entry : previous.cells().entrySet()) {
            Cell cell = entry.getKey();
            BlockPos pos = at(cell);
            if (!accessible(pos)) return "请等树冠周围的区块加载完毕。";
            BlockState state = level.getBlockState(pos);
            Kind kind = entry.getValue().kind();
            if (!state.getFluidState().isEmpty()) return blocked(pos);
            if (kind.wood()) {
                if (!cell.equals(NingyuanTreePlan.ROOT) && !state.equals(wood(kind)))
                    return "树干或主枝已受损，无法嫁接。";
            } else if (!state.isAir()) {
                if (kind.leaf()) {
                    Block expected = kind == Kind.LEAVES ? OrchardContent.LEAVES.get() : OrchardContent.crown(previous.tier());
                    if (!state.is(expected) || state.getValue(LeavesBlock.PERSISTENT)) return blocked(pos);
                    if (level.getBlockState(pos.below()).is(OrchardContent.FRUIT.get())
                            && !previous.cells().containsKey(cell.add(0, -1, 0))) return blocked(pos.below());
                } else if (kind == Kind.FRUIT) {
                    if (!state.is(OrchardContent.FRUIT.get())) return blocked(pos);
                    fruit.addLast(state);
                } else if (!state.is(OrchardContent.BLOSSOM.get())) return blocked(pos);
            }
            original.put(pos, state);
            changes.put(pos, Blocks.AIR.defaultBlockState());
        }
        return null;
    }

    private static String blocked(BlockPos pos) {
        return "请清理 " + pos.toShortString() + " 处的障碍。";
    }

    private String prepare(boolean wild, RandomSource random, boolean checkEntities) {
        var soil = level.getBlockState(origin.below());
        if (!soil.is(BlockTags.DIRT) && !soil.is(Blocks.FARMLAND) && !(soil.getBlock() instanceof SpiritSoilBlock))
            return "树根下方需要泥土或灵土。";
        for (var entry : next.cells().entrySet()) {
            Cell cell = entry.getKey();
            BlockPos pos = at(cell);
            if (!accessible(pos)) return "树冠超出可生长范围，请检查高度和周围区块。";
            Piece piece = entry.getValue();
            if (!original.containsKey(pos)) {
                BlockState old = level.getBlockState(pos);
                if (!replaceable(old, wild, cell)) return blocked(pos);
                if (wild && cell.y() == 0 && level.getBlockState(pos.below()).isAir()
                        && level.getBlockState(pos.below(2)).isAir()) return "树根下方悬空。";
                original.put(pos, old);
            }
            BlockState target = state(cell, piece, wild, random);
            if (checkEntities && piece.kind().wood() && level instanceof ServerLevel server
                    && !server.isUnobstructed(target, pos, CollisionContext.empty())) return "请让开树干伸展的位置。";
            changes.put(pos, target);
        }
        return fruit.isEmpty() ? null : "新树无法保留原有挂果枝。";
    }

    private static boolean replaceable(BlockState old, boolean wild, Cell cell) {
        if (old.isAir()) return true;
        if (old.hasBlockEntity() || !old.getFluidState().isEmpty() || old.getBlock() instanceof NingyuanSaplingBlock
                || old.is(OrchardContent.FRUIT.get()) || old.is(OrchardContent.LEAVES.get())) return false;
        if (old.getBlock() instanceof LeavesBlock) {
            if (!wild || old.getValue(LeavesBlock.PERSISTENT)) return false;
            for (int tier = 1; tier <= 3; tier++) if (old.is(OrchardContent.crown(tier))) return false;
        }
        return old.is(BlockTags.REPLACEABLE_BY_TREES) || old.is(BlockTags.SMALL_FLOWERS)
                || wild && cell.y() == 0 && old.is(BlockTags.DIRT);
    }

    private static BlockState wood(Kind kind) {
        var pillar = kind == Kind.LOG ? OrchardContent.LOG.get() : OrchardContent.WOOD.get();
        var axis = switch (kind) {
            case WOOD_X -> Direction.Axis.X;
            case WOOD_Z -> Direction.Axis.Z;
            default -> Direction.Axis.Y;
        };
        return pillar.defaultBlockState().setValue(RotatedPillarBlock.AXIS, axis).setValue(NingyuanLogBlock.GROWN, true);
    }

    private BlockState state(Cell cell, Piece piece, boolean wild, RandomSource random) {
        if (cell.equals(NingyuanTreePlan.ROOT)) return NingyuanRootBlock.create(next, wild);
        return switch (piece.kind()) {
            case LOG, WOOD_X, WOOD_Y, WOOD_Z -> wood(piece.kind());
            case BLOOM -> OrchardContent.crown(next.tier()).defaultBlockState().setValue(LeavesBlock.DISTANCE, piece.distance());
            case LEAVES -> {
                var below = next.cells().get(cell.add(0, -1, 0));
                yield OrchardContent.LEAVES.get().defaultBlockState().setValue(LeavesBlock.DISTANCE, piece.distance())
                        .setValue(TIER, next.tier())
                        .setValue(GUARDED, next.guarded(wild))
                        .setValue(NingyuanLeavesBlock.BEARING, below != null && below.kind() == Kind.FRUIT);
            }
            case FRUIT -> {
                // Transferred branches keep their growth and fertilizer, but belong to the new canopy.
                if (!fruit.isEmpty()) yield fruit.removeFirst().setValue(TIER, next.tier());
                int age = 0;
                if (wild) age = random.nextDouble() < OrchardRules.get().tier(next.tier()).wildMatureChance()
                        ? 2 : random.nextInt(2);
                yield OrchardContent.FRUIT.get().defaultBlockState().setValue(TIER, next.tier())
                        .setValue(GUARDED, next.guarded(wild))
                        .setValue(NingyuanFruitBlock.AGE, age);
            }
            case TASSEL, TIP -> OrchardContent.BLOSSOM.get().defaultBlockState()
                    .setValue(NingyuanBlossomBlock.TIP, piece.kind() == Kind.TIP);
        };
    }

    boolean commit() {
        return commit(level, original, changes);
    }

    static boolean commit(WorldGenLevel level, Map<BlockPos, BlockState> original, Map<BlockPos, BlockState> changes) {
        // Delay neighbour shape updates until all supports exist. Otherwise removing an old leaf
        // would harvest its fruit as a drop just before that cycle is transferred to the new tree.
        int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        var applied = new ArrayDeque<BlockPos>();
        for (var entry : changes.entrySet()) {
            BlockPos pos = entry.getKey();
            BlockState value = entry.getValue();
            if (original.get(pos) == value) continue;
            if (!level.setBlock(pos, value, flags)) {
                while (!applied.isEmpty()) {
                    BlockPos restore = applied.removeLast();
                    level.setBlock(restore, original.get(restore), flags);
                }
                return false;
            }
            applied.addLast(pos);
        }
        if (level instanceof ServerLevel server) {
            for (BlockPos pos : applied) changes.get(pos).updateNeighbourShapes(server, pos, Block.UPDATE_CLIENTS);
        }
        return true;
    }
}
