package com.example.yuanxian.forging;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.equipment.traits.InnateGearRules;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/** 伐木已经结束。每棵树单独计时，换手不影响原斧子的铭纹和归库位置。 */
@EventBusSubscriber(modid = YuanxianMod.MOD_ID)
public final class WorkshopLeafDecay {
    private static final int DISTANCE_WAIT = 20;
    private static final Map<ServerLevel, Forest> ACTIVE = new HashMap<>();

    private static final class Forest {
        final List<WorkshopLeafDecay> trees = new ArrayList<>();
        final Map<BlockPos, WorkshopLeafDecay> owners = new HashMap<>();
    }

    private record Leaf(BlockPos pos, Block block) {}

    private final ServerPlayer player;
    private final ItemStack axe;
    private final BlockPos origin;
    private final BlockPos root;
    private final int interval;
    private final int amount;
    private final Set<ChunkPos> chunks = new HashSet<>();
    private final ArrayDeque<Leaf> pending = new ArrayDeque<>();
    private final ArrayDeque<Leaf> protectedLeaves = new ArrayDeque<>();
    private BlockPos sapling;
    private int protection;
    private int rootRadius;
    private long protectUntil;
    private long next;
    private long waitUntil;
    private BlockItem seed;

    static int amount(String kind, int chopped) {
        int base = WorkshopChainConfig.leavesPerStep();
        if (!kind.equals("jindan_jinwu_axe") && !kind.equals("huashen_dari_axe")) return base;
        var budget = InnateGearRules.special(kind, 1);
        int layers = Math.min(budget.layers(), chopped / (int) budget.value());
        return base + layers * (int) InnateGearRules.special(kind, 2).value();
    }

    static void start(ServerPlayer player, ItemStack axe, List<BlockPos> cut, BlockPos root,
                      int interval, List<ItemEntity> drops, BlockItem expectedSeed) {
        var level = player.serverLevel();
        var candidates = WorkshopHarvestSearch.leaves(cut, pos -> level.hasChunkAt(pos)
                && natural(level.getBlockState(pos)));
        var job = new WorkshopLeafDecay(player, axe, cut, root, interval, drops, expectedSeed, candidates);
        if (candidates.isEmpty()) return;
        var forest = ACTIVE.computeIfAbsent(level, ignored -> new Forest());
        for (var pos : candidates) {
            var state = level.getBlockState(pos);
            if (!natural(state) || !WorkshopToolWork.accessible(player, pos)) continue;
            // 树冠交叠时，上一棵已在落的叶子留给它；仍有支撑的叶子交给刚砍完的树。
            if (forest.owners.containsKey(pos) && decaying(state)) continue;
            forest.owners.put(pos, job);
            job.pending.addLast(new Leaf(pos, state.getBlock()));
            job.chunks.add(new ChunkPos(pos));
        }
        if (!job.pending.isEmpty()) forest.trees.add(job);
    }

    private WorkshopLeafDecay(ServerPlayer player, ItemStack axe, List<BlockPos> cut, BlockPos root,
                              int interval, List<ItemEntity> drops, BlockItem expectedSeed, List<BlockPos> candidates) {
        this.player = player;
        this.axe = axe;
        this.origin = cut.getFirst();
        this.root = root;
        this.interval = interval;
        var level = player.serverLevel();
        long now = level.getGameTime();
        next = now + interval;
        waitUntil = now + DISTANCE_WAIT;
        String kind = InnateGearRules.id(axe).getPath();
        amount = amount(kind, cut.size());
        for (var pos : cut) chunks.add(new ChunkPos(pos));
        switch (kind) {
            case "jindan_jinwu_axe" -> prioritize(candidates, InnateGearRules.special(kind, 0).value());
            case "huashen_dari_axe" -> seed = expectedSeed;
            case "yuanying_qingdi_axe" -> {
                seed = expectedSeed;
                rootRadius = (int) InnateGearRules.special(kind, 2).value();
                replant(drops);
                if (level.getBlockState(root).is(BlockTags.SAPLINGS)) prioritize(candidates, rootRadius);
            }
            case "zhuji_baiqing_lingyun_axe" -> {
                var guard = InnateGearRules.special(kind, 1);
                for (var pos : BlockPos.betweenClosed(root.offset(-1, -1, -1), root.offset(1, 1, 1))) {
                    if (level.hasChunkAt(pos) && level.getBlockState(pos).is(BlockTags.SAPLINGS)) {
                        sapling = pos.immutable();
                        protection = (int) guard.value();
                        protectUntil = now + guard.duration();
                        candidates.sort(Comparator.comparingDouble(sapling::distSqr));
                        break;
                    }
                }
            }
        }
    }

    private void prioritize(List<BlockPos> candidates, double radius) {
        candidates.sort(Comparator.comparing(pos -> pos.distSqr(root) > radius * radius));
    }

    private void replant(List<ItemEntity> drops) {
        if (seed == null) return;
        for (var drop : drops) {
            if (drop.isAlive() && drop.getItem().is(seed) && WorkshopToolWork.placeOne(player, root, drop.getItem())) {
                WorkshopToolWork.consumeDrop(drop, 1);
                seed = null;
                if (rootRadius > 0 && !pending.isEmpty()) {
                    var nearby = pending.stream().filter(leaf -> leaf.pos.distSqr(root) <= rootRadius * rootRadius).toList();
                    pending.removeAll(nearby);
                    nearby.forEach(pending::addFirst);
                }
                return;
            }
        }
    }

    private static boolean natural(BlockState state) {
        return state.getBlock() instanceof LeavesBlock && !state.getValue(LeavesBlock.PERSISTENT);
    }

    private static boolean decaying(BlockState state) {
        return state.getValue(LeavesBlock.DISTANCE) == 7;
    }

    public static boolean holdLeaf(ServerLevel level, BlockPos pos) {
        var forest = ACTIVE.get(level);
        return forest != null && forest.owners.containsKey(pos);
    }

    private boolean advance(ServerLevel level, Map<BlockPos, WorkshopLeafDecay> owners) {
        if (!player.isAlive() || player.isRemoved() || player.hasDisconnected() || player.level() != level) return false;
        long now = level.getGameTime();
        if (now < next) return true;
        if (now >= protectUntil && !protectedLeaves.isEmpty()) {
            protectedLeaves.forEach(pending::addFirst);
            protectedLeaves.clear();
        }
        int fallen = 0;
        for (int n = pending.size(); n > 0 && fallen < amount; n--) {
            var leaf = pending.removeFirst();
            var pos = leaf.pos;
            if (!owners.remove(pos, this) || !WorkshopToolWork.accessible(player, pos)) continue;
            var state = level.getBlockState(pos);
            if (!state.is(leaf.block) || !natural(state)) continue;
            if (!decaying(state)) {
                if (now < waitUntil) {
                    owners.put(pos, this);
                    pending.addLast(leaf);
                }
                continue;
            }
            if (protection > 0 && now < protectUntil && pos.distSqr(sapling) <= 4) {
                protection--;
                owners.put(pos, this);
                protectedLeaves.addLast(leaf);
                continue;
            }
            if (NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, pos, state, player)).isCanceled()
                    || level.getBlockState(pos) != state) continue;
            var result = WorkshopToolWork.decayLeaf(level, pos, state);
            if (!result.broken()) continue;
            fallen++;
            replant(result.drops());
            SealToolDrops.routeHarvest(player, axe, origin, result.drops());
        }
        if (fallen > 0) waitUntil = now + DISTANCE_WAIT;
        next = pending.isEmpty() ? protectUntil : now + interval;
        if (!protectedLeaves.isEmpty() && protectUntil < next) next = protectUntil;
        return !pending.isEmpty() || !protectedLeaves.isEmpty();
    }

    private void release(Forest forest) {
        for (var leaf : pending) forest.owners.remove(leaf.pos, this);
        for (var leaf : protectedLeaves) forest.owners.remove(leaf.pos, this);
    }

    @SubscribeEvent
    public static void tick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        var forest = ACTIVE.get(level);
        if (forest == null) return;
        forest.trees.removeIf(tree -> {
            if (tree.advance(level, forest.owners)) return false;
            tree.release(forest);
            return true;
        });
        if (forest.trees.isEmpty()) ACTIVE.remove(level);
    }

    @SubscribeEvent
    public static void unloadChunk(ChunkEvent.Unload event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        var forest = ACTIVE.get(level);
        if (forest == null) return;
        forest.trees.removeIf(tree -> {
            if (!tree.chunks.contains(event.getChunk().getPos())) return false;
            tree.release(forest);
            return true;
        });
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) ACTIVE.remove(level);
    }
}
