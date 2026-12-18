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
            for (var conn : hub.connectors()) {
                planConnector(conn, road, reserved, maximumFlight, earthwork, ground);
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
                    var replacements = flight(rows, flight, facing, road, earthwork, ground);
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

    /** 将错台枢纽的整排连接带转为正式全宽直楼梯（高差为偶数且满足坡度与土方约束时）。 */
    private static void planConnector(RoadJunctionPlanner.Connector conn, Map<Long, Cell> road, LongSet reserved,
                                      int maximumFlight, int earthwork, ToIntBiFunction<Integer, Integer> ground) {
        var uphill = conn.uphill();
        int dx = uphill.getStepX(), dz = uphill.getStepZ();
        int steps = conn.steps();
        var lowerRow = conn.row(0);
        var upperRow = conn.row(steps - 1);
        Integer lowerFeet = null, upperFeet = null;
        for (var p : lowerRow) {
            var adj = carriage(road, p.x() - dx, p.z() - dz);
            if (adj == null || adj.stairFacing() != null || adj.cut().split()) return;
            if (lowerFeet == null) lowerFeet = adj.feet2();
            else if (lowerFeet != adj.feet2()) return;
        }
        for (var p : upperRow) {
            var adj = carriage(road, p.x() + dx, p.z() + dz);
            if (adj == null || adj.stairFacing() != null || adj.cut().split()) return;
            if (upperFeet == null) upperFeet = adj.feet2();
            else if (upperFeet != adj.feet2()) return;
        }
        if (lowerFeet == null || upperFeet == null) return;
        int rise = upperFeet - lowerFeet;
        if (rise < 2 || (rise & 1) != 0 || (lowerFeet & 1) != 0) return;
        int flight = rise / 2;
        if (flight > maximumFlight || steps < flight * 2 - 1) return;

        var changes = new LinkedHashMap<Long, Cell>();
        for (int r = 0; r < steps; r++) {
            int feet = r < flight ? lowerFeet + 2 * (r + 1) : upperFeet;
            Direction stair = r < flight ? uphill : null;
            for (var p : conn.row(r)) {
                var old = carriage(road, p.x(), p.z());
                if (old == null || old.existing() || old.stairFacing() != null || old.cut().split()
                        || reserved.contains(old.key())) return;
                if (Math.abs(feet - ground.applyAsInt(old.x(), old.z()) * 2) > earthwork * 2) return;
                changes.put(old.key(), new Cell(old.x(), old.z(), feet, false, old.band(), -1, stair));
            }
        }
        Treads planned = (x, z) -> {
            var cell = changes.get(Cell.key(x, z));
            return cell == null ? carriage(road, x, z) : cell;
        };
        for (var cell : changes.values()) {
            boolean fits = cell.stairFacing() == null ? adjacentTreadsFit(cell, planned) : attached(cell, planned);
            if (!fits) return;
        }
        road.putAll(changes);
        for (long key : changes.keySet()) reserved.add(key);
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
                                           int earthwork, ToIntBiFunction<Integer, Integer> ground) {
        int first = rows.getFirst().getFirst().feet2(), last = rows.get(size * 2).getFirst().feet2();
        boolean ascending = last > first;
        Direction uphill = ascending ? along : along.getOpposite();
        int bottom = Math.min(first, last);
        var changes = new LinkedHashMap<Long, Cell>();
        for (int i = 1; i < size * 2; i++) {
            int offset = ascending ? i : size * 2 - i;
            int feet = bottom + 2 * Math.min(size, offset);
            Direction stair = offset <= size ? uphill : null;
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
