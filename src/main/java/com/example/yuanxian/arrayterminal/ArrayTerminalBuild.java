package com.example.yuanxian.arrayterminal;

import com.example.yuanxian.arrayterminal.ArrayBlueprint.Cell;
import com.example.yuanxian.arrayterminal.ArrayBlueprint.Mark;
import com.example.yuanxian.arrayterminal.ArrayTerminalMenu.Status;
import com.example.yuanxian.estate.EstateRuntime;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

final class ArrayTerminalBuild {
    private static final int UPDATE = Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS;

    record Plan(int built, Status status, List<Mark> marks, List<Cell> additions, Map<Item, Integer> cost,
                Map<Item, Integer> backpack, Map<BlockPos, BlockState> replaced) { }

    private record Debit(int slot, ItemStack before, int count) { }

    private ArrayTerminalBuild() { }

    static Plan inspect(ServerPlayer player, ArrayBlueprint site, int tier, List<Cell> cells, ItemStack terminal) {
        var level = player.serverLevel();
        int built = site.formed(level);
        var backpack = count(player.getInventory());
        if (reaches(site, built, tier)) {
            return new Plan(built, Status.COMPLETE, Collections.nCopies(cells.size(), Mark.INSTALLED),
                    List.of(), Map.of(), backpack, Map.of());
        }

        var targetCells = new HashMap<BlockPos, Cell>();
        for (var cell : cells) targetCells.put(cell.pos(), cell);
        var replaced = new LinkedHashMap<BlockPos, BlockState>();
        if (built > 0 && tier > built) for (var cell : site.cells(built)) {
            if (cell.air() || !level.hasChunkAt(cell.pos()) || cell.pos().equals(site.root())) continue;
            var current = level.getBlockState(cell.pos());
            var target = targetCells.get(cell.pos());
            if (cell.matches(current) && (target == null || !target.matches(current)))
                replaced.put(cell.pos(), current);
        }
        var extra = new ArrayList<Cell>();
        for (var pos : replaced.keySet()) if (!targetCells.containsKey(pos))
            extra.add(new Cell(pos, Blocks.AIR.defaultBlockState(), false));
        return inspectCells(player, site.root(), cells, terminal, built, backpack, Set.of(), false, replaced, extra,
                proposed -> reaches(site, site.projected(level, proposed), tier));
    }

    private static boolean reaches(ArrayBlueprint site, int built, int target) {
        return site.family() == ArrayBlueprint.Family.ALCHEMY ? built == target : built >= target;
    }

    static Plan inspectCells(ServerPlayer player, BlockPos root, List<Cell> cells, ItemStack terminal,
                             Set<BlockPos> shared) {
        return inspectCells(player, root, cells, terminal, 0, count(player.getInventory()), shared, true, Map.of(), List.of(),
                proposed -> true);
    }

    private static Plan inspectCells(ServerPlayer player, BlockPos root, List<Cell> cells, ItemStack terminal,
                                     int built, Map<Item, Integer> backpack, Set<BlockPos> shared,
                                     boolean protectInstalled, Map<BlockPos, BlockState> replaced, List<Cell> extra,
                                     Predicate<Map<BlockPos, BlockState>> projected) {
        var level = player.serverLevel();
        var marks = new ArrayList<Mark>(cells.size());
        var additions = new ArrayList<Cell>();
        var cost = new LinkedHashMap<Item, Integer>();
        var proposed = new HashMap<BlockPos, BlockState>();
        Status obstruction = null;
        for (var cell : cells) {
            var pos = cell.pos();
            var problem = shared.contains(pos) ? Status.SHARED : problem(player, level, cell, terminal, replaced.containsKey(pos));
            if (problem == null && protectInstalled && !pos.equals(root) && cell.matches(level.getBlockState(pos))
                    && (!level.mayInteract(player, pos) || !player.mayUseItemAt(pos, Direction.UP, terminal)))
                problem = Status.FORBIDDEN;
            if (problem == null && cell.matches(level.getBlockState(pos))) {
                marks.add(Mark.INSTALLED);
                continue;
            }
            if (problem == null) {
                if (!cell.air() && !pos.equals(root)) cost.merge(cell.item(), 1, Integer::sum);
                marks.add(Mark.OPEN);
                additions.add(cell);
                proposed.put(pos, cell.state());
            } else {
                marks.add(problem == Status.UNLOADED ? Mark.UNAVAILABLE : Mark.BLOCKED);
                if (obstruction == null) obstruction = problem;
            }
        }
        for (var cell : extra) {
            var problem = problem(player, level, cell, terminal, true);
            if (problem != null && obstruction == null) obstruction = problem;
            additions.add(cell);
            proposed.put(cell.pos(), cell.state());
        }
        Status status = obstruction;
        if (status == null) {
            if (!projected.test(proposed)) status = Status.SHARED;
            else if (!player.isCreative() && cost.entrySet().stream().anyMatch(e -> backpack.getOrDefault(e.getKey(), 0) < e.getValue()))
                status = Status.SHORT;
            else status = Status.READY;
        }
        return new Plan(built, status, List.copyOf(marks), List.copyOf(additions), Map.copyOf(cost), backpack, Map.copyOf(replaced));
    }

    private static Status problem(ServerPlayer player, ServerLevel level, Cell cell, ItemStack terminal, boolean replacing) {
        var pos = cell.pos();
        if (!level.isInWorldBounds(pos) || !level.getWorldBorder().isWithinBounds(pos)) return Status.FORBIDDEN;
        if (!level.hasChunkAt(pos)) return Status.UNLOADED;
        var existing = level.getBlockState(pos);
        if (cell.matches(existing)) return null;
        if (!replacing && (cell.air() || !existing.isAir())) return Status.BLOCKED;
        if (!level.mayInteract(player, pos) || !player.mayUseItemAt(pos, Direction.UP, terminal))
            return Status.FORBIDDEN;
        if (!cell.air() && !level.isUnobstructed(cell.state(), pos, CollisionContext.empty())) return Status.OCCUPIED;
        return null;
    }

    private static Map<Item, Integer> count(Inventory inventory) {
        var counts = new HashMap<Item, Integer>();
        for (var stack : inventory.items) {
            if (!stack.isEmpty() && plain(stack)) counts.merge(stack.getItem(), stack.getCount(), Integer::sum);
        }
        return counts;
    }

    private static boolean plain(ItemStack stack) {
        return ItemStack.isSameItemSameComponents(stack, stack.getItem().getDefaultInstance());
    }

    private static List<Debit> payment(Inventory inventory, Map<Item, Integer> costs) {
        var remaining = new HashMap<>(costs);
        var debits = new ArrayList<Debit>();
        for (int slot = 0; slot < inventory.items.size(); slot++) {
            var stack = inventory.getItem(slot);
            int needed = remaining.getOrDefault(stack.getItem(), 0);
            if (needed == 0 || stack.isEmpty() || !plain(stack)) continue;
            int used = Math.min(needed, stack.getCount());
            remaining.put(stack.getItem(), needed - used);
            debits.add(new Debit(slot, stack.copy(), used));
        }
        return remaining.values().stream().allMatch(count -> count == 0) ? List.copyOf(debits) : List.of();
    }

    static Status build(ServerPlayer player, ArrayBlueprint site, int tier, List<Cell> cells, Plan plan,
                        BooleanSupplier stillValid) {
        if (plan.additions().isEmpty()) return Status.REJECTED;
        var level = player.serverLevel();
        var neighbors = new HashMap<BlockPos, Integer>();
        for (int i = 0; i < cells.size(); i++) {
            var cell = cells.get(i);
            if (!cell.air() && !cell.pos().equals(site.root()) && plan.marks().get(i) == Mark.INSTALLED
                    && site.usedByAnotherArray(level, cell, neighbors)) return Status.SHARED;
        }
        if (!plan.replaced().isEmpty()) for (var cell : site.cells(plan.built())) {
            if (plan.replaced().containsKey(cell.pos()) && site.usedByAnotherArray(level, cell, neighbors))
                return Status.SHARED;
        }
        return place(player, plan, plan.additions(), stillValid, () -> reaches(site, site.formed(level), tier), () -> { });
    }

    static Status dismantle(ServerPlayer player, ArrayBlueprint site, ItemStack terminal, BooleanSupplier stillValid) {
        var level = player.serverLevel();
        int tier = site.formed(level);
        if (tier == 0) return Status.REJECTED;
        var removed = new ArrayList<Cell>();
        var replaced = new LinkedHashMap<BlockPos, BlockState>();
        var neighbors = new HashMap<BlockPos, Integer>();
        for (var cell : site.cells(tier)) {
            if (cell.air()) continue;
            var pos = cell.pos();
            if (!level.hasChunkAt(pos)) return Status.UNLOADED;
            var actual = level.getBlockState(pos);
            if (!cell.matches(actual)) return Status.BLOCKED;
            if (!level.mayInteract(player, pos) || !player.mayUseItemAt(pos, Direction.UP, terminal))
                return Status.FORBIDDEN;
            if (!pos.equals(site.root()) && site.usedByAnotherArray(level, cell, neighbors)) return Status.SHARED;
            replaced.put(pos, actual);
            removed.add(new Cell(pos, Blocks.AIR.defaultBlockState(), false));
        }
        // Keep the controller and its inventory alive until all other edits have been staged.
        removed.sort(java.util.Comparator.comparing(cell -> cell.pos().equals(site.root())));
        var plan = new Plan(tier, Status.READY, List.of(), List.copyOf(removed), Map.of(),
                count(player.getInventory()), Map.copyOf(replaced));
        return place(player, plan, removed, stillValid, () -> level.getBlockState(site.root()).isAir(), () -> { });
    }

    static Status place(ServerPlayer player, Plan plan, List<Cell> protectedCells,
                        BooleanSupplier stillValid, BooleanSupplier formed, Runnable finish) {
        var level = player.serverLevel();
        if (plan.status() != Status.READY || level.isDebug() || level.captureBlockSnapshots || level.restoringBlockSnapshots)
            return Status.REJECTED;

        var inventory = player.getInventory();
        boolean free = player.isCreative();
        var debits = free ? List.<Debit>of() : payment(inventory, plan.cost());
        if (!free && debits.isEmpty() && !plan.cost().isEmpty()) return Status.SHORT;
        var columns = new HashSet<BlockPos>();
        for (var cell : protectedCells) {
            var pos = cell.pos();
            if (columns.add(pos.atY(0)) && EstateRuntime.blocked(player, level, pos.getX() + .5, pos.getZ() + .5))
                return Status.FORBIDDEN;
        }

        for (var entry : plan.replaced().entrySet()) {
            if (!level.hasChunkAt(entry.getKey()) || level.getBlockState(entry.getKey()) != entry.getValue())
                return Status.BLOCKED;
            var event = new BlockEvent.BreakEvent(level, entry.getKey(), entry.getValue(), player);
            if (NeoForge.EVENT_BUS.post(event).isCanceled()) return Status.FORBIDDEN;
        }
        if (!stillValid.getAsBoolean()) return Status.REJECTED;
        var restoredItems = new ArrayList<ItemStack>();
        var changed = new ArrayList<BlockSnapshot>();
        boolean paid = false;
        level.captureBlockSnapshots = true;
        try {
            for (var cell : plan.additions()) {
                var pos = cell.pos();
                var current = level.getBlockState(pos);
                var prior = plan.replaced().get(pos);
                if (prior == null ? !current.isAir() : current != prior) return Status.BLOCKED;
                var original = BlockSnapshot.create(level.dimension(), level, pos, UPDATE);
                if (prior != null) restoredItems.addAll(ArrayRecovery.contents(level, pos));
                if (!ArrayRecovery.set(level, pos, cell.state(), UPDATE)) return Status.REJECTED;
                changed.add(original);
            }
            level.captureBlockSnapshots = false;
            level.capturedBlockSnapshots.clear();
            var placements = changed.stream().filter(snapshot -> !level.getBlockState(snapshot.getPos()).isAir()).toList();
            boolean cancelled = !placements.isEmpty() && (placements.size() == 1
                    ? EventHooks.onBlockPlace(player, placements.getFirst(), Direction.UP)
                    : EventHooks.onMultiBlockPlace(player, placements, Direction.UP));
            boolean dismantling = placements.isEmpty() && !plan.replaced().isEmpty();
            if (cancelled || free != player.isCreative() || (!dismantling && !stillValid.getAsBoolean())) return Status.REJECTED;
            if (plan.additions().stream().anyMatch(cell -> !cell.matches(level.getBlockState(cell.pos())))
                    || !formed.getAsBoolean()) return Status.REJECTED;
            for (var debit : debits) {
                if (!ItemStack.matches(inventory.getItem(debit.slot()), debit.before())) return Status.SHORT;
            }
            for (var debit : debits) inventory.getItem(debit.slot()).shrink(debit.count());
            inventory.setChanged();
            paid = true;
            finish.run();

            for (var original : changed) {
                var pos = original.getPos();
                var state = level.getBlockState(pos);
                state.onPlace(level, pos, original.getState(), false);
                level.markAndNotifyBlock(pos, level.getChunkAt(pos), original.getState(), state, UPDATE, 512);
            }
            for (var stack : restoredItems) player.getInventory().placeItemBackInInventory(stack);
            player.inventoryMenu.broadcastChanges();
            return Status.COMPLETE;
        } finally {
            level.captureBlockSnapshots = false;
            level.capturedBlockSnapshots.clear();
            if (!paid) {
                level.restoringBlockSnapshots = true;
                try {
                    for (var original : changed.reversed()) original.restore(UPDATE);
                } finally {
                    level.restoringBlockSnapshots = false;
                }
            }
        }
    }
}
