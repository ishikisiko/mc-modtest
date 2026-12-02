package com.example.yuanxian.qiankun;

import com.example.yuanxian.arrayterminal.ArrayBlueprint.Cell;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Local X/Z follow the south-facing blueprint, and Y=0 is the floor below the core. */
public record QiankunLayout(BlockPos root, Direction front) {
    public static final int CORE_RADIUS = 6;
    public static final int PARCEL_SIZE = 5;
    public static final int REACH = CORE_RADIUS + QiankunShape.RADIUS * PARCEL_SIZE;
    public static final int HEIGHT = 7;

    public List<Cell> cells(long shape) {
        var cells = new LinkedHashMap<BlockPos, Cell>();
        var core = QiankunContent.CORE.get().defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, front)
                .setValue(QiankunCoreBlock.FORMED, shape != QiankunShape.CORE);
        cells.put(root, new Cell(root, core, true));
        floor(cells, 0, 0, false, false, false);
        if (shape == QiankunShape.CORE) return List.copyOf(cells.values());
        var center = span(0);
        for (int z = center.first; z <= center.last; z++)
            for (int x = center.first; x <= center.last; x++)
                if (x != 0 || z != 0) floor(cells, x, z, x == 0, z == 1, Math.abs(x) == CORE_RADIUS || Math.abs(z) == CORE_RADIUS);
        for (int x : new int[]{-4, 4}) for (int z : new int[]{-3, 3}) {
            for (int y = 1; y <= 6; y++) {
                if (y == 5) beam(cells, x, y, z, 3);
                else put(cells, x, y, z, QiankunContent.COLUMN.get().defaultBlockState(), y == 1 ? 1 : y == 6 ? 3 : 2);
            }
        }
        for (int x = -3; x <= 3; x++) {
            beam(cells, x, 5, -3, 1);
            beam(cells, x, 5, 3, 1);
        }
        for (int z = -2; z <= 2; z++) {
            beam(cells, -4, 5, z, 2);
            beam(cells, 4, 5, z, 2);
        }
        socket(cells, -2, 1, 3);
        for (int z = -QiankunShape.RADIUS; z <= QiankunShape.RADIUS; z++) {
            for (int x = -QiankunShape.RADIUS; x <= QiankunShape.RADIUS; x++) {
                if ((x == 0 && z == 0) || (shape & QiankunShape.bit(x, z)) == 0) continue;
                var xs = span(x);
                var zs = span(z);
                int laneX = x == 0 ? 0 : x < 0 ? xs.last : xs.first;
                int laneZ = zs.middle() + 1;
                for (int nz = zs.first; nz <= zs.last; nz++)
                    for (int nx = xs.first; nx <= xs.last; nx++)
                        floor(cells, nx, nz, nx == laneX, nz == laneZ, nz == zs.first || nz == zs.last);
                var rack = rack(x, z);
                for (int i = -1; i <= 1; i++) {
                    socket(cells, rack.x + i, 1, rack.z + 1);
                    beam(cells, rack.x + i, 3, rack.z, 1);
                }
                for (int i : new int[]{-1, 1}) for (int y = 1; y <= 2; y++)
                    put(cells, rack.x + i, y, rack.z, QiankunContent.COLUMN.get().defaultBlockState(), y == 1 ? 1 : 2);
            }
        }

        // Joining any two existing bays adds a raised beam without moving either bay's blocks.
        for (int z = -QiankunShape.RADIUS; z <= QiankunShape.RADIUS; z++) {
            for (int x = -QiankunShape.RADIUS; x <= QiankunShape.RADIUS; x++) {
                if ((shape & QiankunShape.bit(x, z)) == 0) continue;
                if ((shape & QiankunShape.bit(x + 1, z)) != 0)
                    connect(cells, junction(x, z, 1, 0), junction(x + 1, z, -1, 0));
                if ((shape & QiankunShape.bit(x, z + 1)) != 0)
                    connect(cells, junction(x, z, 0, 1), junction(x, z + 1, 0, -1));
            }
        }
        return List.copyOf(cells.values());
    }

    private static Span span(int index) {
        if (index == 0) return new Span(-CORE_RADIUS, CORE_RADIUS);
        int first = CORE_RADIUS + 1 + (Math.abs(index) - 1) * PARCEL_SIZE;
        int last = first + PARCEL_SIZE - 1;
        return index > 0 ? new Span(first, last) : new Span(-last, -first);
    }

    private static Junction rack(int x, int z) {
        var xs = span(x);
        int centerX = x < 0 ? xs.first + 1 : x > 0 ? xs.last - 1 : 4;
        return new Junction(centerX, span(z).middle() - 2);
    }

    private static Junction junction(int x, int z, int dx, int dz) {
        if (x != 0 || z != 0) return rack(x, z);
        return new Junction(dx < 0 ? -4 : 4, dz > 0 ? 3 : -3);
    }

    private void connect(Map<BlockPos, Cell> cells, Junction a, Junction b) {
        for (int x = Math.min(a.x, b.x); x <= Math.max(a.x, b.x); x++) beam(cells, x, 3, a.z, 1);
        for (int z = Math.min(a.z, b.z); z <= Math.max(a.z, b.z); z++) beam(cells, b.x, 3, z, 2);
    }

    private void beam(Map<BlockPos, Cell> cells, int x, int y, int z, int form) {
        form = axis(form);
        var state = QiankunContent.BEAM.get().defaultBlockState();
        var prior = cells.get(at(x, y, z));
        if (prior != null) {
            if (!prior.state().is(state.getBlock())) return;
            if (prior.state().getValue(QiankunPartBlock.FORM) != form) form = 3;
        }
        put(cells, x, y, z, state, form);
    }

    private void floor(Map<BlockPos, Cell> cells, int x, int z, boolean ns, boolean ew, boolean edge) {
        int form = ns && ew ? 4 : ew ? axis(1) : ns ? axis(2) : edge ? 5 : 1;
        put(cells, x, 0, z, QiankunContent.FLOOR.get().defaultBlockState(), form);
    }

    private void socket(Map<BlockPos, Cell> cells, int x, int y, int z) {
        put(cells, x, y, z, QiankunContent.SOCKET.get().defaultBlockState(), 1 + front.get2DDataValue());
    }

    private void put(Map<BlockPos, Cell> cells, int x, int y, int z, BlockState state, int form) {
        var pos = at(x, y, z);
        cells.put(pos, new Cell(pos, state.setValue(QiankunPartBlock.FORM, form), false));
    }

    private int axis(int form) {
        return form < 3 && front.getAxis() == Direction.Axis.X ? 3 - form : form;
    }

    public BlockPos at(int x, int y, int z) {
        return root.relative(front.getCounterClockWise(), x).relative(front, z).above(y - 1);
    }

    private record Span(int first, int last) {
        int middle() { return (first + last) / 2; }
    }

    private record Junction(int x, int z) { }
}
