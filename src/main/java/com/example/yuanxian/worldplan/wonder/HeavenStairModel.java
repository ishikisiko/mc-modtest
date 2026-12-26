package com.example.yuanxian.worldplan.wonder;

import com.example.yuanxian.resources.BuiltinResources;
import com.example.yuanxian.worldplan.WorldPlanRules;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import java.util.zip.GZIPInputStream;

/** 通天之阶的施工列。坐标为模型本地坐标，镇口朝 z 负方向，y 从模型底面算起。 */
final class HeavenStairModel {
    record Arena(String name, int x, int y, int z, double radius) {}
    record Tree(int y, ResourceLocation feature) {}

    /** 列在接坡范围以外。 */
    static final int FAR = 127;
    /** 列在山体内。减去这个数是到山脚线的距离。 */
    static final int INSIDE = 128;
    private static final String ROOT = "/data/yuanxian/worldplan/heaven_stair";
    private static final int LIMIT = 16 << 20;
    private static volatile HeavenStairModel loaded;

    final String sha256;
    final int minX, minZ, width, depth, margin, top;
    final int[] gate, summit;
    final List<Arena> arenas;
    final Map<Integer, Tree> trees;
    final List<String> palette;
    private final int span, columns, runs;
    private final byte[] data;
    private final int[] offsets;

    static HeavenStairModel load(String sha256) {
        var model = loaded;
        if (model == null || !model.sha256.equals(sha256)) {
            try {
                model = new HeavenStairModel(sha256);
            } catch (IOException | NoSuchAlgorithmException e) {
                throw new IllegalStateException("通天之阶施工数据无法读取", e);
            }
            loaded = model;
        }
        return model;
    }

    private HeavenStairModel(String sha256) throws IOException, NoSuchAlgorithmException {
        this.sha256 = sha256;
        byte[] meta = read(".json", false);
        if (!digest(meta).equals(sha256)) throw new IOException("通天之阶清单摘要不符");
        JsonObject json = JsonParser.parseString(new String(meta, StandardCharsets.UTF_8)).getAsJsonObject();
        if (json.get("schema").getAsInt() != 1) throw new IOException("通天之阶清单版本不符");
        int[] origin = ints(json, "origin", 2), size = ints(json, "size", 3);
        minX = origin[0];
        minZ = origin[1];
        width = size[0];
        depth = size[2];
        margin = json.get("margin").getAsInt();
        if (margin != HeavenStair.SLOPE) throw new IOException("通天之阶接坡宽度不符");
        gate = ints(json, "gate", 3);
        summit = ints(json, "summit", 3);
        var stages = new ArrayList<Arena>();
        for (var value : json.getAsJsonArray("arenas")) {
            var stage = value.getAsJsonObject();
            int[] center = ints(stage, "center", 3);
            stages.add(new Arena(stage.get("name").getAsString(), center[0], center[1], center[2],
                    stage.get("radius").getAsDouble()));
        }
        arenas = List.copyOf(stages);
        var roots = new HashMap<Integer, Tree>();
        for (var value : json.getAsJsonArray("trees")) {
            var entry = value.getAsJsonArray();
            int index = column(entry.get(0).getAsInt(), entry.get(2).getAsInt());
            int y = entry.get(1).getAsInt();
            if (index < 0 || y < 1 || y >= size[1] || roots.put(index,
                    new Tree(y, ResourceLocation.parse(entry.get(3).getAsString()))) != null)
                throw new IOException("通天之阶树木根位无效");
        }
        trees = Map.copyOf(roots);
        var states = new ArrayList<String>();
        for (var value : json.getAsJsonArray("palette")) states.add(value.getAsString());
        palette = List.copyOf(states);
        data = read(".bin.gz", true);
        if (!digest(data).equals(json.get("columns_sha256").getAsString())) throw new IOException("通天之阶施工列摘要不符");
        span = width + 2 * margin;
        columns = 2 * span * (depth + 2 * margin);
        runs = columns + 2 * width * depth;
        offsets = new int[width * depth];
        int at = runs, highest = 0;
        for (int i = 0; i < offsets.length; i++) {
            offsets[i] = at;
            int y = data[columns + i] & 255;
            for (int n = data[columns + offsets.length + i] & 255; n > 0; n--, at += 3) {
                if (state(at) >= palette.size()) throw new IOException("通天之阶施工材质无效");
                y += data[at + 2] & 255;
            }
            highest = Math.max(highest, y);
        }
        if (at != data.length || (at - runs) / 3 != json.get("runs").getAsInt() || highest > size[1])
            throw new IOException("通天之阶施工列长度不符");
        top = highest;
    }

    private static byte[] read(String suffix, boolean compressed) throws IOException {
        try (InputStream input = BuiltinResources.open(ROOT + suffix)) {
            if (input == null) throw new IOException("缺少 " + ROOT + suffix);
            try (InputStream stream = compressed ? new GZIPInputStream(input) : input) {
                byte[] bytes = stream.readNBytes(LIMIT + 1);
                if (bytes.length > LIMIT) throw new IOException("施工数据过大 " + ROOT + suffix);
                return bytes;
            }
        }
    }

    private static String digest(byte[] bytes) throws NoSuchAlgorithmException {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    }

    private static int[] ints(JsonObject json, String key, int length) throws IOException {
        JsonArray list = json.getAsJsonArray(key);
        if (list == null || list.size() != length) throw new IOException("通天之阶清单缺少 " + key);
        return WorldPlanRules.JSON.fromJson(list, int[].class);
    }

    /** 含接坡带的列号，范围以外为 -1。 */
    int field(int x, int z) {
        int u = x - minX + margin, v = z - minZ + margin;
        return u < 0 || v < 0 || u >= span || v >= depth + 2 * margin ? -1 : v * span + u;
    }

    int ground(int field) { return data[field] & 255; }

    int edge(int field) { return data[columns / 2 + field] & 255; }

    /** 山体内的施工列，范围以外为 -1。 */
    int column(int x, int z) {
        int u = x - minX, v = z - minZ;
        return u < 0 || v < 0 || u >= width || v >= depth ? -1 : v * width + u;
    }

    int start(int column) { return data[columns + column] & 255; }

    int runs(int column) { return data[columns + offsets.length + column] & 255; }

    int offset(int column) { return offsets[column]; }

    int state(int offset) { return (data[offset] & 255) << 8 | data[offset + 1] & 255; }

    int length(int offset) { return data[offset + 2] & 255; }

    int end(int column) {
        int y = start(column);
        for (int n = runs(column), at = offsets[column]; n > 0; n--, at += 3) y += length(at);
        return y;
    }
}
