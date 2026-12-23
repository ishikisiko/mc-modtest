package com.example.yuanxian.worldplan;

import com.google.gson.JsonObject;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;
import java.util.zip.GZIPInputStream;

/** 同一套宗门内，每种相对高度、长度和材质排列只存一份。 */
public final class SectForms {
    private static final int MAGIC = 0x53454331; // SEC1
    private static final int LAYER_BYTES = 6;
    private final int width, depth;
    private final ByteBuffer data;
    private final int[] profiles;
    private final int references, bases, indexBytes;
    private final List<Material> materials;

    record Material(String state, boolean landform) {}
    @FunctionalInterface public interface Visitor {
        void accept(int bottom, int end, String state);
    }

    SectForms(int width, int depth, int maxY, List<Material> materials, int expectedRuns, byte[] raw) {
        this.width = width;
        this.depth = depth;
        this.materials = List.copyOf(materials);
        data = ByteBuffer.wrap(raw).asReadOnlyBuffer();
        if (data.remaining() < 12 || data.getInt() != MAGIC) throw invalid();
        data.order(ByteOrder.LITTLE_ENDIAN);
        if (ushort(data.getShort()) != width || ushort(data.getShort()) != depth) throw invalid();
        int cells = Math.multiplyExact(width, depth);
        int count = data.getInt();
        if (count < 1 || count > Math.min(cells, expectedRuns) + 1) throw invalid();
        indexBytes = count <= 65536 ? 2 : 4;
        profiles = new int[count];
        int[] tops = new int[count];
        for (int id = 0; id < count; id++) {
            if (data.remaining() < 2) throw invalid();
            int layers = ushort(data.getShort());
            if ((id == 0) != (layers == 0) || layers * LAYER_BYTES > data.remaining()) throw invalid();
            profiles[id] = data.position();
            int end = 0;
            for (int layer = 0; layer < layers; layer++) {
                int offset = ushort(data.getShort());
                int size = ushort(data.getShort());
                int material = ushort(data.getShort());
                if ((layer == 0 && offset != 0) || size == 0 || offset < end || material >= materials.size()) throw invalid();
                end = offset + size;
            }
            tops[id] = end;
        }
        if (data.remaining() != (long) cells * (indexBytes + 2)) throw invalid();
        references = data.position();
        bases = references + cells * indexBytes;
        long runs = 0;
        for (int cell = 0; cell < cells; cell++) {
            int id = reference(cell), base = baseHeight(cell);
            if (id < 0 || id >= count || (id == 0 && base != 0) || base + tops[id] > maxY + 1) throw invalid();
            runs += layerCount(id);
        }
        if (runs != expectedRuns) throw invalid();
    }

    static SectForms read(int width, int depth, int maxY, JsonObject form) {
        if (form == null) return null;
        var palette = form.getAsJsonArray("materials").asList().stream().map(element -> {
            var row = element.getAsJsonObject();
            return new Material(row.get("state").getAsString(), row.get("landform").getAsBoolean());
        }).toList();
        if (palette.isEmpty() || palette.size() > 16384 || !form.has("encoding")
                || !"column_profiles_v1".equals(form.get("encoding").getAsString()))
            throw invalid();
        int runs = form.get("runs").getAsInt();
        if (runs < 1 || runs > 2_000_000) throw invalid();
        byte[] payload = SectTerrain.verifiedResource(form.get("resource").getAsString(), form.get("sha256").getAsString(), 8 * 1024 * 1024);
        int cells = Math.multiplyExact(width, depth);
        int limit = Math.toIntExact(12L + 2L * (Math.min(cells, runs) + 1) + (long) runs * LAYER_BYTES + 6L * cells);
        try (var stream = new GZIPInputStream(new ByteArrayInputStream(payload))) {
            byte[] raw = stream.readNBytes(limit + 1);
            if (raw.length > limit) throw invalid();
            return new SectForms(width, depth, maxY, palette, runs, raw);
        } catch (IOException e) {
            throw new IllegalArgumentException("无法读取宗门柱剖面", e);
        }
    }

    private static IllegalArgumentException invalid() {
        return new IllegalArgumentException("宗门柱剖面、材质或高度索引无效");
    }

    private static int ushort(short value) { return Short.toUnsignedInt(value); }
    private int reference(int cell) {
        int offset = references + cell * indexBytes;
        return indexBytes == 2 ? ushort(data.getShort(offset)) : data.getInt(offset);
    }
    private int baseHeight(int cell) { return ushort(data.getShort(bases + cell * 2)); }
    private int layerCount(int id) { return ushort(data.getShort(profiles[id] - 2)); }

    /** 仅判断脚下是否为建筑施工格；同一列更低的天然洞穴不在保护范围内。 */
    public boolean builtFloor(int x, int y, int z) {
        if (x < 0 || z < 0 || x >= width || z >= depth || y < 0) return false;
        int cell = z * width + x, id = reference(cell), relative = y - baseHeight(cell);
        int offset = profiles[id], end = offset + LAYER_BYTES * layerCount(id);
        for (; offset < end; offset += LAYER_BYTES) {
            int bottom = ushort(data.getShort(offset));
            if (relative < bottom) return false;
            if (relative < bottom + ushort(data.getShort(offset + 2))) {
                return !materials.get(ushort(data.getShort(offset + 4))).landform();
            }
        }
        return false;
    }

    public void visit(int x, int z, boolean landform, Visitor visitor) {
        if (x < 0 || z < 0 || x >= width || z >= depth) return;
        int cell = z * width + x, id = reference(cell), base = baseHeight(cell);
        int offset = profiles[id], end = offset + LAYER_BYTES * layerCount(id);
        for (; offset < end; offset += LAYER_BYTES) {
            var material = materials.get(ushort(data.getShort(offset + 4)));
            if (material.landform() == landform) {
                int bottom = base + ushort(data.getShort(offset));
                visitor.accept(bottom, bottom + ushort(data.getShort(offset + 2)), material.state());
            }
        }
    }
}
