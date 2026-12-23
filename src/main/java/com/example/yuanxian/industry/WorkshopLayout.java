package com.example.yuanxian.industry;

import com.example.yuanxian.arrayterminal.ArrayBlueprint;
import com.example.yuanxian.arrayterminal.ArrayBlueprint.Cell;
import com.example.yuanxian.arrayterminal.FixedAssembly;
import com.example.yuanxian.production.ProductionKind;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.ListTag;

/** A bill of machines independent of the customer's current supply of raw materials. */
record WorkshopLayout(Map<String,Integer> stations) {
    private static final Direction FRONT = Direction.NORTH;
    private static final String PORT = "yuanxian:logistics_interface";
    private static final String PIPE = "yuanxian:transport_pipe";

    static int requiredTier(IndustrialRecipe step) {
        if (step.station().equals("talisman")) return 1;
        if (!step.furnace()) return 0;
        if (step.equipment()) return IndustryRules.equipment(step).tier().ordinal();
        return IndustryRules.tier(step.realm());
    }

    static WorkshopLayout forProduct(IndustrialRecipe product, LinePlanner.Route route) {
        var plan = IndustryRules.planner().plan(List.of(new LinePlanner.Request(product, product.count())), Map.of(), route);
        var bill = new LinkedHashMap<String,Integer>();
        for (var step : plan.batches().keySet()) bill.merge(step.station(), requiredTier(step), Math::max);
        if (IndustryRules.config().machines().stream().noneMatch(machine -> bill.containsKey(machine.id())))
            bill.put("rolling_mill", 0);
        return new WorkshopLayout(Collections.unmodifiableMap(bill));
    }

    int value() {
        int price = 0;
        for (var entry : stations.entrySet()) {
            int unit = IndustryRules.config().machinePrices().get(entry.getKey());
            price += TradeRates.percent(unit, TradeRates.RATES.hardwareScale().get(entry.getValue()));
        }
        return price;
    }

    boolean serves(LinePlanner.Plan order) {
        for (var step : order.batches().keySet()) {
            if (stations.getOrDefault(step.station(), -1) < requiredTier(step)) return false;
        }
        return true;
    }

    ListTag build() {
        var rows = new ListTag();
        int x = 0;
        for (var spec : IndustryRules.config().machines()) {
            if (!stations.containsKey(spec.id())) continue;
            rows.add(WorkshopBlueprint.cell(new BlockPos(x, 0, 0), "yuanxian:" + spec.id(), FRONT, 0));
            x += spec.horizontal() ? spec.size() : 1;
        }
        // Independent input and output runs do not share a pipe with each other or the workstations.
        rows.add(WorkshopBlueprint.cell(new BlockPos(-3, 0, 0), "minecraft:barrel", FRONT, 0));
        port(rows, new BlockPos(-2, 0, 0), Direction.WEST, true);
        port(rows, new BlockPos(-1, 0, 0), Direction.EAST, false);
        port(rows, new BlockPos(0, 0, -1), Direction.SOUTH, true);
        port(rows, new BlockPos(0, 0, -2), Direction.NORTH, false);
        rows.add(WorkshopBlueprint.cell(new BlockPos(0, 0, -3), "minecraft:barrel", FRONT, 0));

        int start = 0, last = -1;
        for (var station : stations.entrySet()) {
            String key = station.getKey();
            if (key.equals("packing") || IndustryContent.MACHINES.containsKey(key)) continue;
            int tier = station.getValue();
            String block = IndustryRules.stationBlock(key, tier == 0 ? 0 : 2);
            List<Cell> shape;
            if (key.equals("mining")) {
                shape = FixedAssembly.production(ProductionKind.MINE, BlockPos.ZERO, FRONT).cells();
            } else if (tier > 0) {
                var family = key.equals("forge") ? ArrayBlueprint.Family.FORGING : ArrayBlueprint.Family.TALISMAN;
                shape = new ArrayBlueprint(family, BlockPos.ZERO, FRONT).cells(tier);
            } else {
                rows.add(WorkshopBlueprint.cell(new BlockPos(start, 0, 4), block, FRONT, 0));
                port(rows, new BlockPos(start, 0, 3), Direction.SOUTH, false);
                last = start;
                start += 2;
                continue;
            }
            int left = shape.stream().mapToInt(c -> c.pos().getX()).min().orElseThrow();
            int right = shape.stream().mapToInt(c -> c.pos().getX()).max().orElseThrow();
            int bottom = shape.stream().mapToInt(c -> c.pos().getY()).min().orElseThrow();
            int near = shape.stream().mapToInt(c -> c.pos().getZ()).min().orElseThrow();
            var anchor = new BlockPos(start - left, -bottom, 4 - near);
            rows.add(WorkshopBlueprint.cell(anchor, block, FRONT, tier));
            // The mining port must face its controller; arrays accept any validated exterior member.
            var edge = key.equals("mining") ? anchor : shape.stream().filter(c -> !c.air())
                    .map(Cell::pos).min(Comparator.<BlockPos>comparingInt(BlockPos::getZ).thenComparingInt(BlockPos::getY))
                    .orElseThrow().offset(anchor);
            port(rows, edge.north(), Direction.SOUTH, false);
            last = edge.getX();
            for (int y = 1; y <= edge.getY(); y++)
                rows.add(WorkshopBlueprint.cell(new BlockPos(last, y, 2), PIPE, FRONT, 0));
            start += right - left + 2;
        }
        if (last >= 0) {
            port(rows, new BlockPos(0, 0, 1), FRONT, false);
            for (int i = 0; i <= last; i++)
                rows.add(WorkshopBlueprint.cell(new BlockPos(i, 0, 2), PIPE, FRONT, 0));
        }
        return rows;
    }

    private static void port(ListTag layout, BlockPos pos, Direction side, boolean extract) {
        var row = WorkshopBlueprint.cell(pos, PORT, side, 0);
        row.putBoolean("Extract", extract);
        layout.add(row);
    }
}
