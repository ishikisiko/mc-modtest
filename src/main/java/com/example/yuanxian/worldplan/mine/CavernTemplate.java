package com.example.yuanxian.worldplan.mine;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import static com.example.yuanxian.worldplan.mine.StarterMineDefinition.integer;
import static com.example.yuanxian.worldplan.mine.StarterMineDefinition.text;

/** 装卸场脚面为零，沿负 Z 过桥。洞厅本身不在模板中。 */
public final class CavernTemplate {
    record Cell(BlockPos pos, int palette) {}
    record Anchor(BlockPos start, int step) {}
    record Cart(BlockPos pos, boolean loaded) {}

    public final String name, region;
    final BlockPos arrival, waystone, bottomExit, mainFace, sideFace;
    final List<String> palette;
    final List<Cell> cells;
    final List<Anchor> anchors;
    final List<Cart> carts;
    final BoundingBox bounds;
    final long salt;
    final int radius, attempts, surveys, minFloor, maxFloor, cover;
    final int adjustment, step, fits, bridgeDrop;
    final int hallRadius, clearHeight, requiredArea, span, rise, drop, footing;

    CavernTemplate(JsonObject data) {
        name = text(data, "name");
        region = text(data, "region");
        arrival = point(data.getAsJsonArray("arrival"), 3);
        waystone = point(data.getAsJsonArray("waystone"), 3);
        bottomExit = point(data.getAsJsonArray("bottom_exit"), 3);
        mainFace = point(data.getAsJsonArray("main_face"), 3);
        sideFace = point(data.getAsJsonArray("side_face"), 3);
        var rules = data.getAsJsonObject("placement");
        salt = rules.get("seed_salt").getAsBigDecimal().longValueExact();
        radius = integer(rules, "search_radius", 64, 8192);
        attempts = integer(rules, "maximum_candidates", 1, 4096);
        surveys = integer(rules, "maximum_surveys", 1, Math.min(attempts, 32));
        adjustment = integer(rules, "adjustment_radius", 0, 16);
        step = integer(rules, "adjustment_step", 2, 16);
        fits = integer(rules, "maximum_fits_per_survey", 1, 64);
        bridgeDrop = integer(rules, "minimum_bridge_drop", 4, 16);
        minFloor = integer(rules, "minimum_floor_y", -58, -8);
        maxFloor = integer(rules, "maximum_floor_y", minFloor, 0);
        cover = integer(rules, "minimum_cover", 6, 48);
        hallRadius = integer(rules, "hall_radius", 16, 64);
        clearHeight = integer(rules, "clear_height", 6, 24);
        int width = 2 * hallRadius + 1;
        requiredArea = integer(rules, "minimum_connected_area", 1, width * width);
        span = integer(rules, "minimum_span", 8, width);
        rise = integer(rules, "maximum_anchor_rise", 16, 80);
        drop = integer(rules, "maximum_pier_drop", 16, 64);
        footing = integer(rules, "stone_footing_height", 1, drop);
        var states = new ArrayList<String>();
        for (var entry : data.getAsJsonArray("palette")) {
            String state = entry.getAsString();
            if (!state.matches("minecraft:[a-z0-9_]+(?:\\[[a-z0-9_=,]+])?"))
                throw new IllegalArgumentException("洞厅设施只能使用原版方块：" + state);
            states.add(state);
        }
        if (states.isEmpty() || states.size() > 128) throw new IllegalArgumentException("洞厅材料表无效");
        palette = List.copyOf(states);
        var blocks = new ArrayList<Cell>();
        var positions = new HashSet<BlockPos>();
        for (var entry : data.getAsJsonArray("cells")) {
            var row = entry.getAsJsonArray();
            var pos = point(row, 4);
            int index = row.get(3).getAsBigDecimal().intValueExact();
            if (index < 0 || index >= palette.size() || !positions.add(pos) || positions.size() > 64000)
                throw new IllegalArgumentException("洞厅方块越界或重复：" + pos);
            blocks.add(new Cell(pos, index));
        }
        cells = List.copyOf(blocks);
        bounds = BoundingBox.encapsulatingPositions(positions).orElseThrow();
        if (bounds.minY() < -drop || bounds.maxY() > rise || !positions.contains(arrival)
                || !positions.contains(waystone) || !positions.contains(waystone.above())
                || !positions.contains(bottomExit) || bottomExit.getY() >= 0)
            throw new IllegalArgumentException("洞厅关键落点或高度越界");
        var supports = new ArrayList<Anchor>();
        for (var entry : data.getAsJsonArray("anchors")) {
            var row = entry.getAsJsonArray();
            var pos = point(row, 4);
            int step = row.get(3).getAsBigDecimal().intValueExact();
            if ((step != -1 && step != 1) || supports.size() >= 256 || !bounds.isInside(pos))
                throw new IllegalArgumentException("洞厅支点越界");
            supports.add(new Anchor(pos, step));
        }
        anchors = List.copyOf(supports);
        var vehicles = new ArrayList<Cart>();
        for (var entry : data.getAsJsonArray("minecarts")) {
            var row = entry.getAsJsonArray();
            var pos = point(row, 4);
            if (!positions.contains(pos) || vehicles.size() >= 16) throw new IllegalArgumentException("洞厅矿车越界");
            vehicles.add(new Cart(pos, row.get(3).getAsBoolean()));
        }
        carts = List.copyOf(vehicles);
    }

    private static BlockPos point(JsonArray row, int length) {
        if (row == null || row.size() != length) throw new IllegalArgumentException("洞厅坐标不完整");
        return new BlockPos(coordinate(row, 0), coordinate(row, 1), coordinate(row, 2));
    }

    private static int coordinate(JsonArray row, int index) {
        return StarterMineDefinition.bounded(row.get(index).getAsBigDecimal().intValueExact(), -128, 128);
    }
}
