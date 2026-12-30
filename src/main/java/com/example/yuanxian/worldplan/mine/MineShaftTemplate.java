package com.example.yuanxian.worldplan.mine;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import java.util.stream.StreamSupport;
import net.minecraft.core.BlockPos;
import static com.example.yuanxian.worldplan.mine.StarterMineDefinition.bounded;
import static com.example.yuanxian.worldplan.mine.StarterMineDefinition.integer;

/** 竖井用到的横向矿道、井楼和构件表。坐标以井心为原点，矿道的 y 从本层脚面起算。 */
public final class MineShaftTemplate {
    /** 序号与 tools/starter_mine/shafts.py 的 MODES 一致。WALL 由井身施工登记。 */
    enum Mode { AIR, SET, SKIN, FLOOR, WALL }

    record Cell(BlockPos pos, Mode mode, int state) {}
    record Level(List<Cell> cells, BlockPos bench) {}
    /** 可按实际距离截短的长巷，shift 为各进尺的侧移。 */
    record Lane(int length, List<Integer> shift, List<Cell> cells) {}
    record Design(int half, int bucketLevel, int bucketAbove, List<Level> levels, List<Cell> head) {
        /** 马头门外第一格到井心的距离。 */
        int reach() { return half + 5; }
    }
    record Window(int level, int shortest, int closedAt, Lane lane, List<Cell> platform, List<Cell> face) {}
    record Sign(BlockPos pos, int state, String nbt) {}
    record Pad(int halfX, int halfZ, int blend, int spread, int clearance) {}
    record Siting(int shortest, int longest, int laneStep, int side, int sideStep, int minDepth, int maxDepth,
                  int windowShift, int cover, double rock) {}

    final List<String> palette;
    final int deepBelow;
    final Map<Integer, Integer> deep;
    final Design great, surface;
    final Window window;
    final Lane link;
    final Sign sign;
    final Pad pad;
    final Siting siting;
    final BlockPos centre;
    final List<Integer> depths;
    private final Map<String, Integer> parts = new HashMap<>();
    private final boolean[] full;

    MineShaftTemplate(JsonObject data) {
        var states = new ArrayList<String>();
        for (var entry : data.getAsJsonArray("palette")) {
            String state = entry.getAsString();
            if (!state.equals("yuanxian:tin_ore") && !state.matches("minecraft:[a-z0-9_]+(?:\\[[a-z0-9_=,]+])?"))
                throw new IllegalArgumentException("矿井材料不在允许范围：" + state);
            states.add(state);
        }
        if (states.isEmpty() || states.size() > 128 || new HashSet<>(states).size() != states.size())
            throw new IllegalArgumentException("矿井材料表无效");
        palette = List.copyOf(states);
        full = new boolean[palette.size()];
        for (int i = 0; i < full.length; i++) {
            String state = palette.get(i);
            String name = state.substring(state.indexOf(':') + 1).split("\\[")[0];
            full[i] = !name.matches("air|water|chain|cauldron|pointed_dripstone|.*(fence|lantern|slab|stairs|sign)");
        }
        for (var part : data.getAsJsonObject("parts").entrySet()) parts.put(part.getKey(), state(part.getValue().getAsInt()));
        deepBelow = integer(data, "deep_below_y", -64, 64);
        var swaps = new HashMap<Integer, Integer>();
        for (var row : data.getAsJsonArray("deep"))
            swaps.put(state(row.getAsJsonArray().get(0).getAsInt()), state(row.getAsJsonArray().get(1).getAsInt()));
        deep = Map.copyOf(swaps);

        var g = data.getAsJsonObject("great");
        great = design(g);
        var w = g.getAsJsonObject("window");
        window = new Window(integer(w, "level", 0, great.levels().size() - 1), integer(w, "shortest", 8, 64),
                integer(w, "closed_at", 8, 64), lane(w), cells(w, "platform"), cells(w, "face"));
        link = lane(g.getAsJsonObject("link"));
        var s = g.getAsJsonObject("sign");
        sign = new Sign(point(s.getAsJsonArray("pos")), state(integer(s, "state", 0, 127)), s.get("nbt").toString());
        var p = g.getAsJsonObject("pad");
        pad = new Pad(integer(p, "half_x", 10, 32), integer(p, "half_z", 10, 32), integer(p, "blend", 1, 16),
                integer(p, "maximum_spread", 1, 24), integer(p, "clearance", 12, 48));
        var r = g.getAsJsonObject("siting");
        var range = r.getAsJsonArray("lane");
        siting = new Siting(bounded(range.get(0).getAsInt(), 8, link.length()), bounded(range.get(1).getAsInt(), 8, link.length()),
                integer(r, "lane_step", 1, 16), integer(r, "side", 0, 48), integer(r, "side_step", 1, 16),
                integer(r, "minimum_depth", 60, 200), integer(r, "maximum_depth", 60, 240),
                integer(r, "window_shift", 0, 12), integer(r, "cover", 2, 32), r.get("minimum_rock").getAsDouble());
        if (window.closedAt() + 4 > window.lane().length() || window.shortest() > window.closedAt()
                || siting.shortest() > siting.longest() || siting.minDepth() > siting.maxDepth()
                || siting.rock() < 0 || siting.rock() > 1)
            throw new IllegalArgumentException("大矿洞竖井选址范围不合法");

        var small = data.getAsJsonObject("surface");
        surface = design(small);
        centre = point(small.getAsJsonArray("centre"));
        depths = numbers(small, "depths", 8, 60);
        if (depths.size() != surface.levels().size()) throw new IllegalArgumentException("矿井层数与井深不一致");
    }

    int part(String name) {
        var index = parts.get(name);
        if (index == null) throw new IllegalArgumentException("矿井缺少构件：" + name);
        return index;
    }

    boolean full(int state) { return full[state]; }

    private int state(int index) { return bounded(index, 0, palette.size() - 1); }

    private Design design(JsonObject data) {
        var levels = new ArrayList<Level>();
        for (var entry : data.getAsJsonArray("levels")) {
            var level = entry.getAsJsonObject();
            levels.add(new Level(cells(level, "cells"), level.has("bench") ? point(level.getAsJsonArray("bench")) : null));
        }
        var bucket = data.getAsJsonArray("bucket");
        return new Design(integer(data, "half_core", 1, 4), bounded(bucket.get(0).getAsInt(), 0, levels.size() - 1),
                bounded(bucket.get(1).getAsInt(), 0, 8), List.copyOf(levels), cells(data, "head"));
    }

    private Lane lane(JsonObject data) {
        var shift = numbers(data, "shift", -8, 8);
        int length = integer(data, "length", 8, 96);
        if (shift.size() != length) throw new IllegalArgumentException("矿巷走向长度不一致");
        return new Lane(length, shift, cells(data, "cells"));
    }

    private static List<Integer> numbers(JsonObject data, String key, int low, int high) {
        return StreamSupport.stream(data.getAsJsonArray(key).spliterator(), false)
                .map(v -> bounded(v.getAsInt(), low, high)).toList();
    }

    private List<Cell> cells(JsonObject data, String key) {
        var rows = data.getAsJsonArray(key);
        if (rows.isEmpty() || rows.size() > 16000) throw new IllegalArgumentException("矿井方块数量无效：" + key);
        var result = new ArrayList<Cell>(rows.size());
        var seen = new HashSet<BlockPos>();
        for (var entry : rows) {
            var row = entry.getAsJsonArray();
            int[] n = IntStream.range(0, 5).map(i -> row.get(i).getAsInt()).toArray();
            var pos = new BlockPos(bounded(n[0], -96, 96), bounded(n[1], -8, 32), bounded(n[2], -48, 48));
            if (row.size() != 5 || !seen.add(pos)) throw new IllegalArgumentException("矿井方块重复或不完整：" + pos);
            result.add(new Cell(pos, Mode.values()[bounded(n[3], 0, Mode.FLOOR.ordinal())], state(n[4])));
        }
        return List.copyOf(result);
    }

    private static BlockPos point(JsonArray row) {
        if (row.size() != 3) throw new IllegalArgumentException("矿井坐标不完整");
        return new BlockPos(bounded(row.get(0).getAsInt(), -128, 128), bounded(row.get(1).getAsInt(), -128, 128),
                bounded(row.get(2).getAsInt(), -128, 128));
    }
}
