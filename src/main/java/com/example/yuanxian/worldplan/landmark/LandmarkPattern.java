package com.example.yuanxian.worldplan.landmark;

import com.example.yuanxian.resources.BuiltinResources;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jetbrains.annotations.Nullable;

/** 一格只有一个地址，生成模板、碰撞、识别和区块网格共用该地址。 */
public record LandmarkPattern(LandmarkKind kind, int columnX, int columnZ, Cell controller,
                              List<Cell> cells, List<Group> groups, int radius, int height) {
    private static final int CORE = 15;
    private static final int RUBBING = 16;
    private static final Index INDEX = load();

    public record Cell(LandmarkKind kind, int index, int x, int y, int z, int role, int page, long mask) {
        public BlockPos anchor(BlockPos pos) {
            return pos.offset(-x, -y, -z);
        }

        public boolean rubbingStone() {
            return kind == LandmarkKind.DONGHUANG && role == RUBBING;
        }

        public boolean matches(BlockState state) {
            if (role == CORE) {
                return state.is(CapitalLandmarkContent.DISPLAY.get())
                        && state.getValue(CapitalLandmarkContent.Display.KIND) == kind.ordinal();
            }
            return state.is(CapitalLandmarkContent.SURFACE.get())
                    && state.getValue(LandmarkSurfaceBlock.PAGE) == page;
        }
    }

    public record Group(int dx, int dz, List<Cell> cells) {
        boolean matches(LevelChunk chunk, BlockPos root) {
            var cursor = new BlockPos.MutableBlockPos();
            for (Cell cell : cells) {
                cursor.setWithOffset(root, cell.x(), cell.y(), cell.z());
                if (!cell.matches(chunk.getBlockState(cursor))) return false;
            }
            return true;
        }
    }

    private record Index(List<LandmarkPattern> patterns, Cell[] byAddress, int count) {}

    static int pages() {
        return INDEX.byAddress.length / 256;
    }

    public static int count() {
        return INDEX.count;
    }

    public static LandmarkPattern get(int kind) {
        return INDEX.patterns.get(kind);
    }

    public static List<LandmarkPattern> all() {
        return INDEX.patterns;
    }

    static @Nullable Cell lookup(int page, int x, int z) {
        return INDEX.byAddress[page * 256 + (z & 15) * 16 + (x & 15)];
    }

    public static @Nullable Cell cell(BlockState state, BlockPos pos) {
        if (state.is(CapitalLandmarkContent.DISPLAY.get())) {
            return get(state.getValue(CapitalLandmarkContent.Display.KIND)).controller;
        }
        if (!state.is(CapitalLandmarkContent.SURFACE.get())) return null;
        return lookup(state.getValue(LandmarkSurfaceBlock.PAGE), pos.getX(), pos.getZ());
    }

    boolean aligned(BlockPos root) {
        return columnX == (root.getX() & 15) && columnZ == (root.getZ() & 15);
    }

    private static Index load() {
        String path = "data/yuanxian/capital_landmark/assembly.bin.gz";
        try (var stream = new GZIPInputStream(BuiltinResources.open(path));
             var input = new DataInputStream(new BufferedInputStream(stream))) {
            if (input.readInt() != 0x59584c32) throw new IOException("地标格表格式无效");
            int pages = input.readUnsignedShort();
            if (pages < 1 || pages > 4096 || input.readUnsignedByte() != LandmarkKind.values().length)
                throw new IOException("地标页数或数量无效");
            Cell[] addresses = new Cell[pages * 256];
            List<LandmarkPattern> patterns = new ArrayList<>();
            int index = 0;
            for (LandmarkKind kind : LandmarkKind.values()) {
                if (!input.readUTF().equals(kind.id())) throw new IOException("地标次序与注册表不符");
                int ox = input.readUnsignedByte(), oz = input.readUnsignedByte(), count = input.readInt();
                if (ox > 15 || oz > 15 || count < 2 || count > 65536) throw new IOException("地标范围无效");
                List<Cell> cells = new ArrayList<>(count);
                Map<ChunkPos, List<Cell>> groups = new LinkedHashMap<>();
                var offsets = new HashSet<Integer>();
                Cell controller = null;
                int radius = 0, height = 0;
                for (int i = 0; i < count; i++) {
                    int x = input.readByte(), y = input.readByte(), z = input.readByte();
                    int role = input.readUnsignedByte(), page = input.readUnsignedShort();
                    long mask = input.readLong();
                    if (y < 0 || mask == 0 || role < 1 || role > RUBBING
                            || !offsets.add((x & 255) << 16 | (y << 8) | (z & 255)))
                        throw new IOException("地标构件重叠或无效");
                    Cell cell = new Cell(kind, index++, x, y, z, role, page, mask);
                    if (role == CORE) {
                        if (controller != null || page != 65535 || (x | y | z) != 0)
                            throw new IOException("地标核心位置无效");
                        controller = cell;
                    } else {
                        int address = page * 256 + ((oz + z) & 15) * 16 + ((ox + x) & 15);
                        if (page >= pages || addresses[address] != null) throw new IOException("地标地址冲突");
                        addresses[address] = cell;
                    }
                    cells.add(cell);
                    radius = Math.max(radius, Math.max(Math.abs(x), Math.abs(z)));
                    height = Math.max(height, y + 1);
                    var section = new ChunkPos((ox + x) >> 4, (oz + z) >> 4);
                    groups.computeIfAbsent(section, ignored -> new ArrayList<>()).add(cell);
                }
                if (controller == null) throw new IOException("未找到地标核心");
                var parts = new ArrayList<Group>();
                groups.forEach((chunk, entries) -> parts.add(new Group(chunk.x, chunk.z, List.copyOf(entries))));
                patterns.add(new LandmarkPattern(kind, ox, oz, controller, List.copyOf(cells), List.copyOf(parts), radius, height));
            }
            if (input.read() != -1) throw new IOException("地标格表末尾有多余数据");
            return new Index(List.copyOf(patterns), addresses, index);
        } catch (IOException error) {
            throw new UncheckedIOException("无法读取八州地标格表", error);
        }
    }
}
