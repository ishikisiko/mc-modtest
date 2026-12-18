package com.example.yuanxian.worldplan.roads;

import com.example.yuanxian.worldplan.roads.RoadAStar.Point;
import com.example.yuanxian.worldplan.roads.RoadPlan.Cell;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.Direction;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntBiFunction;

final class RoadStairPlanner {
    private static final Direction[] HORIZONTAL = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};

    @FunctionalInterface
    interface Treads {
        Cell at(int x, int z);
    }

    record Flight(int size, boolean spaced) {
        int rise2(int offset) {
            return 2 * (spaced ? (offset + 1) / 2 : Math.min(size, offset));
        }

        boolean stair(int offset) {
            return spaced ? (offset & 1) != 0 : offset <= size;
        }
    }

    private RoadStairPlanner() {}

    static List<Cell> plan(List<Cell> halfBlockRoad, List<RoadPlan> routes, List<Cell> fixed,
                           int maximumFlight, int earthwork, ToIntBiFunction<Integer, Integer> ground) {
        return plan(halfBlockRoad, routes, List.of(), fixed, maximumFlight, earthwork, ground);
    }

    static List<Cell> plan(List<Cell> halfBlockRoad, List<RoadPlan> routes, List<RoadJunctionPlanner.Hub> hubs,
                           List<Cell> fixed, int maximumFlight, int earthwork,
                           ToIntBiFunction<Integer, Integer> ground) {
        var road = RoadNetworkGeometry.index(halfBlockRoad);
        plan(road, routes, hubs, fixed, maximumFlight, earthwork, ground);
        return List.copyOf(road.values());
    }

    static void plan(Map<Long, Cell> road, List<RoadPlan> routes, List<RoadJunctionPlanner.Hub> hubs,
                     List<Cell> fixed, int maximumFlight, int earthwork, ToIntBiFunction<Integer, Integer> ground) {
        LongSet reserved = new LongOpenHashSet();
        for (var cell : fixed) reserved.add(cell.key());
        for (var hub : hubs) {
            for (var c : hub.pad()) reserved.add(c.key());
            for (var conn : hub.connectors()) {
                planConnector(conn, road, reserved, maximumFlight, earthwork, ground);
                // 接点锁高时整段保留半砖，后面的普通直路扫描也不能把中间几排单独改成楼梯。
                for (var p : conn.points()) reserved.add(Cell.key(p.x(), p.z()));
            }
        }
        for (var route : routes) {
            var line = route.centerline();
            int radius = route.width() / 2;
            for (int i = 1; i + 2 < line.size(); i++) {
                var from = line.get(i);
                var to = line.get(i + 1);
                var facing = Direction.fromDelta(to.x() - from.x(), 0, to.z() - from.z());
                if (facing == null) continue;
                var rows = straightRows(line, i, facing, radius, maximumFlight, road, reserved);
                int flight = (rows.size() - 1) / 2;
                while (flight > 0) {
                    var replacements = flight(rows, flight, facing, road, earthwork, ground, false);
                    if (replacements != null) {
                        road.putAll(replacements);
                        for (var row : rows.subList(0, flight * 2 + 1)) for (var cell : row) reserved.add(cell.key());
                        break;
                    }
                    flight--;
                }
            }
        }
    }

    /** 平场间先试连续楼梯。如果侧路紧贴着坡面，隔一级保留一排整石落脚面。 */
    private static void planConnector(RoadJunctionPlanner.Connector conn, Map<Long, Cell> road, LongSet reserved,
                                      int maximumFlight, int earthwork, ToIntBiFunction<Integer, Integer> ground) {
        int flight = (conn.steps() + 1) / 2;
        if (flight < 1 || flight > maximumFlight || conn.steps() != 2 * flight - 1) return;
        var rows = new ArrayList<List<Cell>>();
        int lower = 0;
        // -1 和 steps 正好是两侧台地的第一排，均只读。
        for (int i = -1; i <= conn.steps(); i++) {
            var row = new ArrayList<Cell>();
            for (var p : conn.row(i)) {
                var c = carriage(road, p.x(), p.z());
                if (c == null || c.existing() || c.stairFacing() != null || c.cut().split()) return;
                if (i >= 0 && i < conn.steps() && reserved.contains(c.key())) return;
                if (i == -1 && row.isEmpty()) lower = c.feet2();
                if ((lower & 1) != 0 || c.feet2() != lower + i + 1) return;
                row.add(c);
            }
            rows.add(row);
        }

        var changes = flight(rows, flight, conn.uphill(), road, earthwork, ground, false);
        if (changes == null && flight > 1)
            changes = flight(rows, flight, conn.uphill(), road, earthwork, ground, true);
        if (changes != null) road.putAll(changes);
    }

    private static List<List<Cell>> straightRows(List<Point> path, int start, Direction along, int radius,
                                                 int maximumFlight, Map<Long, Cell> road, LongSet reserved) {
        int dx = along.getStepX(), dz = along.getStepZ();
        var first = path.get(start);
        var center = carriage(road, first.x(), first.z());
        if (center == null || (center.feet2() & 1) != 0) return List.of();
        var next = path.get(start + 1);
        var second = carriage(road, next.x(), next.z());
        if (second == null || Math.abs(second.feet2() - center.feet2()) != 1) return List.of();
        int sign = second.feet2() - center.feet2();
        var rows = new ArrayList<List<Cell>>();
        for (int i = 0; i <= maximumFlight * 2 && start + i < path.size() - 1; i++) {
            var point = path.get(start + i);
            if (point.x() != first.x() + dx * i || point.z() != first.z() + dz * i) break;
            var row = openRow(road, reserved, point, dz, -dx, radius, center.feet2() + i * sign);
            if (row.isEmpty()) break;
            rows.add(row);
        }
        return rows;
    }

    private static List<Cell> openRow(Map<Long, Cell> road, LongSet reserved, Point point, int dx, int dz,
                                       int radius, int feet) {
        int x = point.x(), z = point.z(), side = radius + 1;
        if (carriage(road, x - side * dx, z - side * dz) != null
                || carriage(road, x + side * dx, z + side * dz) != null) return List.of();
        var row = new ArrayList<Cell>();
        for (int i = -radius; i <= radius; i++) {
            var cell = carriage(road, x + i * dx, z + i * dz);
            if (cell == null || cell.feet2() != feet || cell.existing()
                    || cell.stairFacing() != null || cell.cut().split() || reserved.contains(cell.key())) return List.of();
            row.add(cell);
        }
        return row;
    }

    private static Map<Long, Cell> flight(List<List<Cell>> rows, int size, Direction along, Map<Long, Cell> road,
                                           int earthwork, ToIntBiFunction<Integer, Integer> ground, boolean spaced) {
        int first = rows.getFirst().getFirst().feet2(), last = rows.get(size * 2).getFirst().feet2();
        boolean ascending = last > first;
        Direction uphill = ascending ? along : along.getOpposite();
        int bottom = Math.min(first, last);
        var flight = new Flight(size, spaced);
        var changes = new LinkedHashMap<Long, Cell>();
        for (int i = 1; i < size * 2; i++) {
            int offset = ascending ? i : size * 2 - i;
            int feet = bottom + flight.rise2(offset);
            Direction stair = flight.stair(offset) ? uphill : null;
            for (Cell old : rows.get(i)) {
                if (Math.abs(feet - ground.applyAsInt(old.x(), old.z()) * 2) > earthwork * 2) return null;
                var replacement = new Cell(old.x(), old.z(), feet, false, old.band(), -1, stair);
                changes.put(old.key(), replacement);
            }
        }
        Treads planned = (x, z) -> {
            var cell = changes.get(Cell.key(x, z));
            return cell == null ? carriage(road, x, z) : cell;
        };
        for (var cell : changes.values()) {
            boolean fits = cell.stairFacing() == null ? adjacentTreadsFit(cell, planned) : attached(cell, planned);
            if (!fits) return null;
        }
        return changes;
    }

    private static Cell carriage(Map<Long, Cell> cells, int x, int z) {
        var cell = cells.get(Cell.key(x, z));
        return cell != null && cell.band() < 2 ? cell : null;
    }

    static boolean attached(Cell stair, Treads road) {
        var facing = stair.stairFacing();
        int dx = facing.getStepX(), dz = facing.getStepZ();
        var low = road.at(stair.x() - dx, stair.z() - dz);
        var high = road.at(stair.x() + dx, stair.z() + dz);
        return low != null && low.band() < 2 && low.feet2() == stair.feet2() - 2
                && high != null && high.band() < 2 && adjacentTreadsFit(stair, road);
    }

    private static boolean adjacentTreadsFit(Cell cell, Treads road) {
        for (var side : HORIZONTAL) {
            var other = road.at(cell.x() + side.getStepX(), cell.z() + side.getStepZ());
            if (other != null && other.band() < 2 && !walkable(cell, other, side)) return false;
        }
        return true;
    }

    static boolean walkable(Cell left, Cell right, Direction towardRight) {
        var towardLeft = towardRight.getOpposite();
        return Math.abs(edge(left, towardRight, false) - edge(right, towardLeft, false)) <= 1
                && Math.abs(edge(left, towardRight, true) - edge(right, towardLeft, true)) <= 1;
    }

    private static int edge(Cell cell, Direction side, boolean positiveHalf) {
        var facing = cell.stairFacing();
        if (facing == null) return cell.edge2(side);
        if (facing == side) return cell.feet2();
        if (facing == side.getOpposite()) return cell.feet2() - 1;
        boolean upper = (facing.getAxisDirection() == Direction.AxisDirection.POSITIVE) == positiveHalf;
        return cell.feet2() - (upper ? 0 : 1);
    }
}
