package com.example.yuanxian.forging.array;

import com.example.yuanxian.forging.array.ForgingArrayRules.Tier;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

/** Only the installed parts carry collision, using the boxes exported with their formed mesh. */
final class ForgingArrayCollision {
    private static final VoxelShape SELECTABLE = Shapes.box(.35, 0, .35, .65, .125, .65);
    private static class Holder {
        static final Map<Tier, Map<Direction, Map<BlockPos, VoxelShape>>> SHAPES = load();
    }

    private ForgingArrayCollision() { }

    static VoxelShape shape(BlockGetter world, BlockPos part, ForgingArrayRules.Role role, boolean outline) {
        var root = ForgingArrayPattern.findOwner(world, part, role, false);
        if (root == null) return Shapes.block();
        var tier = root.tier();
        if (tier == Tier.NONE) return Shapes.block();
        var facing = root.getBlockState().getValue(ForgingArrayBlock.FACING);
        var shape = localShape(tier, facing, part.subtract(root.getBlockPos()));
        // A hidden grip point can still be mined to undo a ring. This is selection only.
        return shape.isEmpty() && outline ? SELECTABLE : shape;
    }

    static VoxelShape localShape(Tier tier, Direction facing, BlockPos relativePart) {
        return Holder.SHAPES.get(tier).get(facing).getOrDefault(relativePart, Shapes.empty());
    }

    private static VoxelShape apron(Direction direction) {
        return switch (direction) {
            case NORTH -> Shapes.box(0, 0, 0, 1, .98, .0625);
            case SOUTH -> Shapes.box(0, 0, .9375, 1, .98, 1);
            case WEST -> Shapes.box(0, 0, 0, .0625, .98, 1);
            case EAST -> Shapes.box(.9375, 0, 0, 1, .98, 1);
            default -> Shapes.empty();
        };
    }

    private static Map<Tier, Map<Direction, Map<BlockPos, VoxelShape>>> load() {
        var result = new EnumMap<Tier, Map<Direction, Map<BlockPos, VoxelShape>>>(Tier.class);
        for (var tier : Tier.FORMED) result.put(tier, load(tier));
        return Map.copyOf(result);
    }

    private static Map<Direction, Map<BlockPos, VoxelShape>> load(Tier tier) {
        String path = "/assets/yuanxian/forging_array/" + tier.meshFile();
        try (var stream = ForgingArrayCollision.class.getResourceAsStream(path)) {
            if (stream == null) throw new IllegalStateException("Missing forging array mesh " + path);
            var root = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            var boxes = root.getAsJsonArray("collision_boxes");
            var layout = ForgingArrayRules.get().layout(tier);
            var all = new EnumMap<Direction, Map<BlockPos, VoxelShape>>(Direction.class);
            for (var facing : Direction.Plane.HORIZONTAL) {
                var shapes = new HashMap<BlockPos, VoxelShape>();
                var right = facing.getClockWise();
                var back = facing.getOpposite();
                var seats = new HashMap<BlockPos, com.example.yuanxian.machine.ChamberHost.Seat>();
                for (var seat : ForgingArrayPattern.chamberSeats(BlockPos.ZERO, facing, tier))
                    seats.put(seat.pos(), seat);
                for (var cell : layout.cells()) {
                    if (cell.role() == ForgingArrayRules.Role.AIR) continue;
                    VoxelShape shape = Shapes.empty();
                    for (var element : boxes) {
                        var box = element.getAsJsonArray();
                        var lo = box.get(0).getAsJsonArray();
                        var hi = box.get(1).getAsJsonArray();
                        double x0 = Math.max(0, lo.get(0).getAsDouble() + .5 - cell.x());
                        double x1 = Math.min(1, hi.get(0).getAsDouble() + .5 - cell.x());
                        double y0 = Math.max(0, lo.get(1).getAsDouble() - 1 - cell.y());
                        double y1 = Math.min(1, hi.get(1).getAsDouble() - 1 - cell.y());
                        double z0 = Math.max(0, lo.get(2).getAsDouble() + ForgingArrayRules.CENTER_Z + .5 - cell.z());
                        double z1 = Math.min(1, hi.get(2).getAsDouble() + ForgingArrayRules.CENTER_Z + .5 - cell.z());
                        if (x0 >= x1 || y0 >= y1 || z0 >= z1) continue;
                        double ax = .5 + right.getStepX() * (x0 - .5) + back.getStepX() * (z0 - .5);
                        double az = .5 + right.getStepZ() * (x0 - .5) + back.getStepZ() * (z0 - .5);
                        double bx = .5 + right.getStepX() * (x1 - .5) + back.getStepX() * (z1 - .5);
                        double bz = .5 + right.getStepZ() * (x1 - .5) + back.getStepZ() * (z1 - .5);
                        shape = Shapes.or(shape, Shapes.box(Math.min(ax, bx), y0, Math.min(az, bz),
                                Math.max(ax, bx), y1, Math.max(az, bz)));
                    }
                    var pos = ForgingArrayPattern.worldPos(BlockPos.ZERO, facing, cell);
                    var seat = seats.get(pos);
                    if (seat != null) for (Direction side : Direction.Plane.HORIZONTAL)
                        if (seat.faces(side)) shape = Shapes.or(shape, apron(side));
                    if (!shape.isEmpty()) shapes.put(pos, shape.optimize());
                }
                all.put(facing, Map.copyOf(shapes));
            }
            return Map.copyOf(all);
        } catch (IOException error) {
            throw new IllegalStateException("Cannot load forging array collision " + path, error);
        }
    }
}
