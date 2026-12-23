package com.example.yuanxian.arrayterminal;

import com.example.yuanxian.arrayterminal.ArrayBlueprint.Cell;
import com.example.yuanxian.arrayterminal.ArrayTerminalMenu.Status;
import com.example.yuanxian.industry.MachineBlock;
import com.example.yuanxian.logistics.LogisticsNetwork;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Uses the terminal's same placement hooks, permission checks, inventory snapshots and rollback. */
public final class WorkshopSite {
    private final ArrayTerminalBuild.Plan plan;
    private final List<Cell> cells;
    private final Map<ArrayBlueprint,Integer> arrays;

    public WorkshopSite(ServerPlayer player, List<Cell> cells, ItemStack terminal, Map<BlockPos,Map<Item,Integer>> plugins,
                        Map<Item,Integer> prepaid, Map<ArrayBlueprint,Integer> arrays) {
        this.arrays = Map.copyOf(arrays);
        this.cells = List.copyOf(cells);
        var check = ArrayTerminalBuild.inspectCells(player, null, cells, terminal, Set.of());
        var cost = new LinkedHashMap<Item,Integer>();
        for (var cell : check.additions()) {
            if (cell.air()) continue;
            if (cell.state().getBlock() instanceof MachineBlock && cell.state().getValue(MachineBlock.PART) != 0) continue;
            cost.merge(cell.item(), 1, Integer::sum);
            plugins.getOrDefault(cell.pos(), Map.of()).forEach((item, count) -> cost.merge(item, count, Integer::sum));
        }
        prepaid.forEach((item, count) -> cost.computeIfPresent(item, (k,n) -> n > count ? n-count : null));
        Status status = check.status();
        if (status == Status.SHORT || status == Status.READY) {
            status = !player.isCreative() && cost.entrySet().stream().anyMatch(e -> check.backpack().getOrDefault(e.getKey(),0)<e.getValue())
                    ? Status.SHORT : Status.READY;
            for (var cell : cells) {
                var state = player.level().getBlockState(cell.pos());
                if (state.isAir()) continue;
                if (state.getBlock() instanceof MachineBlock && (state != cell.state()
                        || !MachineBlock.mayReuse(player, cell.pos()))
                        || LogisticsNetwork.endpoint(state) && !LogisticsNetwork.samePort(state, cell.state())) {
                    status = Status.BLOCKED;
                    break;
                }
            }
        }
        if (status == Status.READY && !arrays.isEmpty()) {
            var proposed = new LinkedHashMap<BlockPos,net.minecraft.world.level.block.state.BlockState>();
            for (var cell : check.additions()) proposed.put(cell.pos(), cell.state());
            if (arrays.entrySet().stream().anyMatch(e -> e.getKey().projected(player.level(), proposed) < e.getValue()))
                status = Status.BLOCKED;
        }
        plan = new ArrayTerminalBuild.Plan(0, status, check.marks(), check.additions(), cost, check.backpack(), Map.of());
    }

    public Map<Item,Integer> missing() {
        var result = new LinkedHashMap<Item,Integer>();
        plan.cost().forEach((item,n) -> {
            int need = n-plan.backpack().getOrDefault(item,0);
            if (need > 0) result.put(item, need);
        });
        return result;
    }

    public Status status() { return plan.status(); }
    public List<Cell> additions() { return plan.additions(); }
    public Status place(ServerPlayer player, BooleanSupplier valid, BooleanSupplier formed, Runnable finish) {
        return ArrayTerminalBuild.place(player, plan, cells, valid,
                () -> formed.getAsBoolean() && arrays.entrySet().stream()
                        .allMatch(e -> e.getKey().formed(player.level()) >= e.getValue()), finish);
    }
}
