package com.example.yuanxian.industry;

import com.example.yuanxian.alchemy.array.AlchemyArrayBlockEntity;
import com.example.yuanxian.block.entity.AlchemyFurnaceBlockEntity;
import com.example.yuanxian.forging.PreparationBlockEntity;
import com.example.yuanxian.forging.array.ForgingArrayBlockEntity;
import com.example.yuanxian.logistics.LogisticsNetwork;
import com.example.yuanxian.talisman.array.TalismanArrayEntity;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** A short-lived snapshot. A station has exactly one production slot unless it exposes separate print heads. */
final class WorkshopNetwork {
    record Station(BlockPos pos, String type, int tier, MachineEntity machine, int distance, int lane) {
        boolean supports(IndustrialRecipe recipe) {
            if (!type.equals(recipe.station())) return false;
            if (!type.equals("forge")) return true;
            return tier >= WorkshopLayout.requiredTier(recipe);
        }

        boolean charged(IndustrialRecipe step) {
            return machine != null && machine.lightning > 0 && step.inputs().containsKey(IndustryRules.LIGHTNING);
        }
    }
    private record Visit(BlockPos pos, int distance) {}
    private final Map<BlockPos,BlockState> connected = new LinkedHashMap<>();
    private final List<Station> stations = new ArrayList<>();
    private final Set<Station> assigned = new HashSet<>();
    private final ServerLevel level;
    private final MachineEntity root;
    private final long second;
    private final boolean[] links = new boolean[5];
    private int watts;
    private static final Map<String,String> TYPES = types();

    static boolean supported(String id) {
        return TYPES.containsKey(id) || id.equals("yuanxian:transport_pipe") || id.equals("minecraft:barrel");
    }

    private static Map<String,String> types() {
        Map<String,String> ids = new HashMap<>();
        for (String key : IndustryRules.config().machinePrices().keySet())
            ids.put(IndustryRules.stationBlock(key, 0), key);
        ids.put("yuanxian:forging_array_controller", "forge");
        ids.put("yuanxian:alchemy_array_controller", "alchemy");
        return Map.copyOf(ids);
    }

    WorkshopNetwork(ServerLevel level, MachineEntity root) {
        this.level = level;
        this.root = root;
        second = level.getGameTime() / 20;
        scan();
        watts = root.powerLimit();
        for (var a : stations) {
            if (a.machine == null || !a.machine.hasCore()) continue;
            int element = a.machine.spec().element();
            for (var b : stations) {
                if (b.machine == null || !b.machine.hasCore() || b.machine.spec().element() != (element + 1) % 5) continue;
                if (linked(a.pos, b.pos)) links[element] = true;
            }
        }
    }

    Map<BlockPos,BlockState> connected() { return connected; }
    boolean connected(int element) { return links[element]; }
    int size() { return stations.size(); }
    int watts() { return watts; }
    boolean supports(IndustrialRecipe recipe) { return stations.stream().anyMatch(s -> s.supports(recipe)); }

    private void scan() {
        var limits = IndustryRules.config();
        var visited = new HashSet<BlockPos>();
        var queue = new ArrayDeque<Visit>();
        queue.add(new Visit(root.getBlockPos(), 0));
        visited.add(root.getBlockPos());
        while (!queue.isEmpty() && connected.size() < limits.maxNodes() && stations.size() < limits.maxStations()) {
            var visit = queue.removeFirst();
            var pos = visit.pos();
            var state = level.getBlockState(pos);
            if (state.getBlock() instanceof MachineBlock machine) {
                var entity = MachineBlock.root(level, pos);
                if (entity == null || !root.sameOwner(entity) || !entity.formed()) continue;
                if (state.getValue(MachineBlock.PART) == 0)
                    stations.add(new Station(pos, machine.spec.id(), 0, entity, visit.distance, 0));
            } else if (LogisticsNetwork.endpoint(state)) {
                stations.add(new Station(pos, "packing", 0, null, visit.distance, 0));
            } else if (!LogisticsNetwork.pipe(state)) {
                if (state.getBlock() instanceof com.example.yuanxian.forging.array.ForgingArrayBlock block
                        && block.role() != com.example.yuanxian.forging.array.ForgingArrayRules.Role.CONTROLLER) {
                    var forge = com.example.yuanxian.forging.array.ForgingArrayPattern.controller(level, pos);
                    if (forge != null && visited.add(forge.getBlockPos()))
                        queue.add(new Visit(forge.getBlockPos(), visit.distance+1));
                    continue;
                }
                if (state.getBlock() instanceof com.example.yuanxian.talisman.array.TalismanArrayBlock array
                        && !(level.getBlockEntity(pos) instanceof TalismanArrayEntity)) {
                    var owner = com.example.yuanxian.talisman.array.TalismanArrayPattern.lineOwner(level, pos, array.role());
                    if (owner != null && visited.add(owner.getBlockPos()))
                        queue.add(new Visit(owner.getBlockPos(), visit.distance+1));
                    continue;
                }
                if (state.is(net.minecraft.world.level.block.Blocks.BARREL)) {
                    if (visit.distance > 0) connected.put(pos, state);
                    continue;
                }
                String key = TYPES.get(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
                if (key == null) continue;
                var entity = level.getBlockEntity(pos);
                int tier = 0, lanes = 1;
                if (key.equals("mining") && !com.example.yuanxian.production.ProductionKind.MINE.formed(
                        level, pos, state.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING)))
                    continue;
                if (entity instanceof ForgingArrayBlockEntity forge) {
                    if (!forge.formed()) continue;
                    tier = forge.tier().ordinal();
                } else if (entity instanceof TalismanArrayEntity array) {
                    tier = array.currentTier();
                    if (tier <= 0) continue;
                    lanes = array.freeLineHeads();
                } else if (entity instanceof AlchemyArrayBlockEntity alchemy && alchemy.tier().ordinal() == 0) {
                    continue;
                }
                for (int lane = 0; lane < lanes; lane++) stations.add(new Station(pos, key, tier, null, visit.distance, lane));
            }
            connected.put(pos, state);
            for (var side : Direction.values()) {
                var next = pos.relative(side);
                if (visited.contains(next) || !level.hasChunkAt(next) || !level.isPositionEntityTicking(next)) continue;
                var neighbor = level.getBlockState(next);
                if (!LogisticsNetwork.lineStep(state, side, neighbor)) continue;
                visited.add(next);
                queue.add(new Visit(next, visit.distance+1));
            }
        }
    }

    private boolean linked(BlockPos start, BlockPos end) {
        int distance = IndustryRules.config().resonanceDistance();
        if (start.distManhattan(end) > distance) return false;
        var queue = new ArrayDeque<Visit>();
        var seen = new HashSet<BlockPos>();
        queue.add(new Visit(start, 0));
        seen.add(start);
        while (!queue.isEmpty()) {
            var current = queue.removeFirst();
            if (current.distance >= distance) continue;
            for (var side : Direction.values()) {
                var pos = current.pos.relative(side);
                if (pos.equals(end)) return true;
                var state = connected.get(pos);
                if (state != null && LogisticsNetwork.pipe(state) && seen.add(pos)
                        && LogisticsNetwork.lineStep(connected.get(current.pos), side, state))
                    queue.add(new Visit(pos, current.distance + 1));
            }
        }
        return false;
    }

    private boolean idle(Station station, BlockEntity be) {
        if (station.machine != null && station.machine != root && station.machine.busy()) return false;
        if (be instanceof ForgingArrayBlockEntity forge) return !forge.locked() && forge.freshCheck().formed();
        if (be instanceof PreparationBlockEntity ding) return !ding.active();
        if (be instanceof AlchemyFurnaceBlockEntity furnace) return !furnace.active();
        if (be instanceof AlchemyArrayBlockEntity array) return !array.active() && !array.enabled() && !array.golemFurnace().busy();
        return !(be instanceof Container c) || c.isEmpty() || station.type.equals("mining");
    }

    Station find(IndustrialRecipe recipe) {
        for (Station station : stations) {
            if (!station.supports(recipe) || assigned.contains(station)) continue;
            var be = level.getBlockEntity(station.pos);
            if (be == null || !idle(station, be)) continue;
            var data = be.getPersistentData();
            if (data.getLong("YxLineCycle") == second+1 && (data.getInt("YxLineMask") & 1 << station.lane) != 0) continue;
            return station;
        }
        return null;
    }

    void reserve(Station station, int power) {
        if (power > watts || !assigned.add(station)) throw new IllegalStateException("Station overbooked");
        var data = level.getBlockEntity(station.pos).getPersistentData();
        int previous = data.getLong("YxLineCycle") == second+1 ? data.getInt("YxLineMask") : 0;
        data.putLong("YxLineCycle", second+1);
        data.putInt("YxLineMask", previous | 1 << station.lane);
        watts -= power;
    }
}
