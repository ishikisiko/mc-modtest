package com.example.yuanxian.talisman.array;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Shared by formation, the construction terminal, component collision and client presentation. */
public final class TalismanArrayLayout {
    public enum Part { CORE, BASE, FRAME, PORT }
    public record Cell(BlockPos local, Part part, Direction outlet, Map<Direction, VoxelShape> shapes) {
        public Direction outward(Direction front) {
            return switch (outlet) {
                case SOUTH -> front;
                case NORTH -> front.getOpposite();
                case EAST -> front.getCounterClockWise();
                case WEST -> front.getClockWise();
                case null, default -> null;
            };
        }
    }
    public record Form(int width, int depth, int height, List<Cell> cells, List<Cell> sockets,
                       Map<BlockPos, Cell> indexed) {}
    public record Settings(int ticks, int batch, int stoneYield, List<Integer> quantities,
                           int routes, int paperYield, int inkYield) {}
    private record Offset(BlockPos relative, Direction front) {}
    private record Definition(List<Form> forms, Settings settings, Map<Part, List<Offset>> offsets) {}
    public static final int CORE_Y = 2;
    public static final int CORE_Z = -4;
    public static final int TIERS = 3;

    private TalismanArrayLayout() {}

    private static final class Holder {
        private static final Definition DATA = read();
    }

    public static Settings settings() { return Holder.DATA.settings(); }
    public static Form form(int tier) { return Holder.DATA.forms().get(tier - 1); }
    public static BlockPos world(BlockPos root, Direction front, BlockPos local) {
        return root.relative(front.getCounterClockWise(), local.getX())
                .relative(front, local.getZ() - CORE_Z).above(local.getY() - CORE_Y);
    }
    public static BlockPos local(BlockPos root, Direction front, BlockPos world) {
        var right = front.getCounterClockWise();
        var delta = world.subtract(root);
        return new BlockPos(delta.getX() * right.getStepX() + delta.getZ() * right.getStepZ(),
                delta.getY() + CORE_Y, delta.getX() * front.getStepX() + delta.getZ() * front.getStepZ() + CORE_Z);
    }

    @FunctionalInterface
    public interface OwnerCheck {
        boolean has(BlockPos root, Direction front, BlockPos local);
    }

    public static boolean visitOwners(BlockPos pos, Part part, OwnerCheck check) {
        for (var offset : Holder.DATA.offsets().get(part)) {
            var anchor = pos.offset(-offset.relative().getX(), -offset.relative().getY(), -offset.relative().getZ());
            if (check.has(anchor, offset.front(), local(anchor, offset.front(), pos))) return true;
        }
        return false;
    }

    private static Definition read() {
        try (var stream = TalismanArrayLayout.class.getResourceAsStream("/data/yuanxian/talisman_array/layout.json")) {
            if (stream == null) throw new IllegalStateException("缺少拓符阵阵图");
            var data = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            var rawForms = data.getAsJsonArray("tiers");
            if (data.get("schema").getAsInt() != 1 || rawForms.size() != TIERS)
                throw new IllegalArgumentException("拓符阵阵图版本无效");
            var sizes = data.getAsJsonArray("sizes");
            var forms = new ArrayList<Form>();
            for (int tier = 0; tier < TIERS; tier++) {
                var rows = rawForms.get(tier).getAsJsonArray();
                var dims = sizes.get(tier).getAsJsonArray();
                var cells = new ArrayList<Cell>();
                var sockets = new ArrayList<Cell>();
                var indexed = new HashMap<BlockPos, Cell>();
                for (var value : rows) {
                    var row = value.getAsJsonArray();
                    var local = new BlockPos(number(row, 0), number(row, 1), number(row, 2));
                    var role = Part.valueOf(row.get(3).getAsString().toUpperCase(java.util.Locale.ROOT));
                    int x = number(row, 4), z = number(row, 5);
                    Direction outlet = x == 0 && z == 0 ? null : Direction.fromDelta(x, 0, z);
                    var shapes = new EnumMap<Direction, VoxelShape>(Direction.class);
                    for (var front : Direction.Plane.HORIZONTAL) shapes.put(front, shape(row, front));
                    var cell = new Cell(local, role, outlet, Map.copyOf(shapes));
                    if (indexed.put(local, cell) != null) throw new IllegalArgumentException("拓符阵重复格");
                    cells.add(cell);
                    if (outlet != null) sockets.add(cell);
                }
                forms.add(new Form(number(dims, 0), number(dims, 1), number(dims, 2),
                        List.copyOf(cells), List.copyOf(sockets), Map.copyOf(indexed)));
            }
            var params = data.getAsJsonObject("parameters");
            var quantities = new ArrayList<Integer>();
            for (var v : params.getAsJsonArray("order_limits")) quantities.add(v.getAsInt());
            var settings = new Settings(params.get("ticks").getAsInt(), params.get("batch").getAsInt(),
                    params.get("stone_yield").getAsInt(), List.copyOf(quantities), params.get("routes").getAsInt(),
                    params.get("paper_yield").getAsInt(), params.get("ink_yield").getAsInt());
            var offsets = new EnumMap<Part, List<Offset>>(Part.class);
            for (var part : Part.values()) offsets.put(part, new ArrayList<>());
            for (var cell : forms.getLast().cells()) for (var front : Direction.Plane.HORIZONTAL)
                offsets.get(cell.part()).add(new Offset(world(BlockPos.ZERO, front, cell.local()), front));
            return new Definition(List.copyOf(forms), settings, offsets);
        } catch (Exception e) {
            throw new IllegalStateException("无法读取拓符阵阵图", e);
        }
    }

    private static int number(JsonArray a, int i) { return a.get(i).getAsInt(); }

    private static VoxelShape shape(JsonArray row, Direction front) {
        var right = front.getCounterClockWise();
        double x0 = number(row, 6) / 1024.0 - .5, z0 = number(row, 8) / 1024.0 - .5;
        double x1 = number(row, 9) / 1024.0 - .5, z1 = number(row, 11) / 1024.0 - .5;
        double a = .5 + right.getStepX() * x0 + front.getStepX() * z0;
        double b = .5 + right.getStepX() * x1 + front.getStepX() * z1;
        double c = .5 + right.getStepZ() * x0 + front.getStepZ() * z0;
        double d = .5 + right.getStepZ() * x1 + front.getStepZ() * z1;
        return Shapes.box(Math.min(a, b), number(row, 7) / 1024.0, Math.min(c, d),
                Math.max(a, b), number(row, 10) / 1024.0, Math.max(c, d));
    }
}
