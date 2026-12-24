package com.example.yuanxian.sect;

import com.example.yuanxian.resources.BuiltinResources;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;

/**
 * 一套宗门形制里能走通的路线和山门以内的范围，坐标都是蓝图内坐标。
 * 由 {@code tools/sect_blueprints/routines.py} 按实际方块算出；所有路线都从山门出发，合起来是一棵树。
 */
public final class SectRoutes {
    /** {@code kind} 为 arena、scripture、linlang、quarters、alchemy 或 court。 */
    public record Stop(String kind, BlockPos cell) { }

    private static final Map<String, Optional<SectRoutes>> LOADED = new ConcurrentHashMap<>();
    private final List<Stop> stops;
    private final Map<BlockPos, BlockPos> parents = new HashMap<>();
    private final Map<BlockPos, Integer> depths = new LinkedHashMap<>();
    private final int[] xs, zs;
    private final int floor;

    SectRoutes(JsonObject json) {
        if (json.get("schema").getAsInt() != 1) throw new IllegalArgumentException("宗门路线格式不支持");
        floor = json.get("floor").getAsInt();
        JsonArray outline = json.getAsJsonArray("grounds");
        if (outline.size() < 3) throw new IllegalArgumentException("宗门范围至少要三个顶点");
        xs = new int[outline.size()];
        zs = new int[outline.size()];
        for (int i = 0; i < xs.length; i++) {
            var point = outline.get(i).getAsJsonArray();
            xs[i] = point.get(0).getAsInt();
            zs[i] = point.get(1).getAsInt();
        }
        List<Stop> found = new ArrayList<>();
        for (var element : json.getAsJsonArray("stops")) {
            var row = element.getAsJsonObject();
            BlockPos last = null;
            for (var corner : row.getAsJsonArray("path")) {
                BlockPos next = cell(corner.getAsJsonArray());
                last = last == null ? link(next, null) : extend(last, next);
            }
            found.add(new Stop(row.get("kind").getAsString(), last));
        }
        stops = List.copyOf(found);
    }

    public static Optional<SectRoutes> find(String layout) {
        return LOADED.computeIfAbsent(layout, SectRoutes::load);
    }

    private static Optional<SectRoutes> load(String layout) {
        String path = "data/yuanxian/sect_routes/" + layout.substring(layout.indexOf(':') + 1) + ".json";
        try (var in = BuiltinResources.open(path)) {
            return in == null ? Optional.empty() : Optional.of(new SectRoutes(
                    JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject()));
        } catch (IOException ex) {
            throw new IllegalStateException("无法读取宗门路线：" + layout, ex);
        }
    }

    private static BlockPos cell(JsonArray p) {
        return new BlockPos(p.get(0).getAsInt(), p.get(1).getAsInt(), p.get(2).getAsInt());
    }

    private BlockPos link(BlockPos cell, BlockPos parent) {
        if (!depths.containsKey(cell)) {
            depths.put(cell, parent == null ? 0 : depths.get(parent) + 1);
            if (parent != null) parents.put(cell, parent);
        }
        return cell;
    }

    /** 转折点之间步长不变，逐格补回。 */
    private BlockPos extend(BlockPos from, BlockPos to) {
        int dx = to.getX() - from.getX(), dy = to.getY() - from.getY(), dz = to.getZ() - from.getZ();
        int steps = Math.abs(dx) + Math.abs(dz);
        if (steps == 0 || dx != 0 && dz != 0 || dy % steps != 0) throw new IllegalArgumentException("宗门路线不连续：" + to);
        BlockPos at = from;
        for (int i = 0; i < steps; i++) at = link(at.offset(dx / steps, dy / steps, dz / steps), at);
        return at;
    }

    public List<Stop> stops() { return stops; }

    /** 从山门走到这一处的逐格路线。 */
    public List<BlockPos> approach(Stop stop) { return between(depths.keySet().iterator().next(), stop.cell()); }

    /** 在范围之内且不低于最低一处通道下方的岩层；更深的天然洞穴不算宗门。 */
    public boolean contains(int x, int y, int z) {
        if (y < floor) return false;
        for (int i = 0, j = xs.length - 1; i < xs.length; j = i++) {
            if ((long) (xs[i] - xs[j]) * (z - zs[j]) - (long) (zs[i] - zs[j]) * (x - xs[j]) < 0) return false;
        }
        return true;
    }

    /** 路线上离 {@code from} 最近的一格，超出 {@code reach} 则没有。 */
    public Optional<BlockPos> nearest(BlockPos from, int reach) {
        BlockPos best = null;
        double distance = (double) reach * reach;
        for (BlockPos cell : depths.keySet()) {
            double d = cell.distSqr(from);
            if (d <= distance && (best == null || d < distance)) {
                best = cell;
                distance = d;
            }
        }
        return Optional.ofNullable(best);
    }

    /** 两处路线格之间的逐格走法，含两端。先退到共同的岔口，再走向目的地。 */
    public List<BlockPos> between(BlockPos from, BlockPos to) {
        if (!depths.containsKey(from) || !depths.containsKey(to)) throw new IllegalArgumentException("不在宗门路线上");
        List<BlockPos> out = new ArrayList<>(), back = new ArrayList<>();
        BlockPos a = from, b = to;
        while (!a.equals(b)) {
            if (depths.get(a) >= depths.get(b)) {
                out.add(a);
                a = parents.get(a);
            } else {
                back.add(b);
                b = parents.get(b);
            }
        }
        out.add(a);
        Collections.reverse(back);
        out.addAll(back);
        return List.copyOf(out);
    }
}
