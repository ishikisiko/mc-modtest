package com.example.yuanxian.worldplan.mine;

import com.example.yuanxian.worldplan.mine.CavernSite.Plot;
import com.example.yuanxian.worldplan.mine.CavernSite.Rails;
import com.example.yuanxian.worldplan.mine.CavernTemplate.Cell;
import com.example.yuanxian.worldplan.mine.CavernTemplate.Descent;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * 模板里的栏杆沿平台四周写满，这里按洞壁取舍：外侧有落差且连成一段才铺，贴着岩壁的整段去掉。
 * 夹在岩壁之间的一两格豁口用岩石补上，栏杆不会单独冒出来，也不会挡住岩面上的矿。
 */
final class CavernRails {
    private static final String FENCE = "minecraft:spruce_fence";
    private static final int MIN_RUN = 3, MIN_DROP = 2;

    record Fitted(List<Cell> cells, List<String> palette) {}

    private final CavernTemplate def;
    private final Plot plot;
    private final CavernTerrain terrain;
    private final Map<BlockPos, String> model = new HashMap<>();
    private final Map<BlockPos, List<BlockPos>> links = new HashMap<>();

    private CavernRails(CavernTemplate def, Plot plot, CavernTerrain terrain) {
        this.def = def;
        this.plot = plot;
        this.terrain = terrain;
        for (var cell : def.descent(plot.lift()).cells()) model.put(cell.pos(), def.palette.get(cell.palette()));
    }

    static Rails fit(CavernTemplate def, Plot plot, CavernTerrain terrain) {
        return new CavernRails(def, plot, terrain).fit();
    }

    private Rails fit() {
        var rails = model.keySet().stream().filter(this::fence).sorted().toList();
        for (var pos : rails) links.put(pos, neighbors(pos));
        var kept = new HashSet<BlockPos>();
        for (var pos : rails) if (!openSides(pos).isEmpty()) kept.add(pos);
        // 两段之间只隔一两格岩石或平地时连起来。
        var bridge = new HashSet<BlockPos>();
        for (var pos : rails) if (!kept.contains(pos)) {
            var ends = links.get(pos);
            if (ends.stream().filter(kept::contains).count() >= 2
                    || ends.stream().anyMatch(kept::contains) && ends.stream().anyMatch(n -> !kept.contains(n)
                    && links.get(n).stream().anyMatch(m -> !m.equals(pos) && kept.contains(m)))) bridge.add(pos);
        }
        kept.addAll(bridge);

        var fill = new ArrayList<BlockPos>();
        var seen = new HashSet<BlockPos>();
        for (var start : rails) {
            if (!kept.contains(start) || seen.contains(start)) continue;
            var run = run(start, kept);
            seen.addAll(run);
            if (run.size() >= MIN_RUN) continue;
            var beyond = new HashSet<BlockPos>();
            for (var pos : run) for (var next : links.get(pos)) if (!run.contains(next)) beyond.add(next);
            // 整条栏杆原本就这么短，或者旁边是平台边沿，补石会很突兀，照旧铺。
            if (beyond.isEmpty() || beyond.stream().anyMatch(p -> !backed(p))) {
                kept.addAll(beyond);
                continue;
            }
            for (var pos : run) for (var side : openSides(pos)) for (int dy = 0; dy < 2; dy++) {
                var gap = pos.relative(side).above(dy);
                if (!model.containsKey(gap) && !fill.contains(gap)) fill.add(gap);
            }
            kept.removeAll(run);
        }
        return new Rails(rails.stream().filter(p -> !kept.contains(p)).toList(), List.copyOf(fill));
    }

    private boolean fence(BlockPos pos) { return model.getOrDefault(pos, "").startsWith(FENCE); }

    private Set<BlockPos> run(BlockPos start, Set<BlockPos> kept) {
        var run = new HashSet<BlockPos>();
        var queue = new ArrayDeque<>(List.of(start));
        while (!queue.isEmpty()) {
            var pos = queue.poll();
            if (!run.add(pos)) continue;
            for (var next : links.get(pos)) if (kept.contains(next)) queue.add(next);
        }
        return run;
    }

    /** 同层或沿梯段上下一级相接。中间隔着一根立柱时仍算同一段。 */
    private List<BlockPos> neighbors(BlockPos pos) {
        var result = new ArrayList<BlockPos>();
        for (var side : Direction.Plane.HORIZONTAL) {
            var next = pos.relative(side);
            if (fence(next)) result.add(next);
            else if (built(next) && fence(next.relative(side))) result.add(next.relative(side));
            else for (int dy : new int[]{-1, 1}) if (fence(next.above(dy))) result.add(next.above(dy));
        }
        return result;
    }

    /** 对侧能站人，这一侧又是空的，而且往下至少落两格。 */
    private List<Direction> openSides(BlockPos pos) {
        var result = new ArrayList<Direction>();
        for (var side : Direction.Plane.HORIZONTAL) {
            var out = pos.relative(side);
            if (!built(pos.relative(side.getOpposite()).below()) || solid(out)) continue;
            boolean drop = true;
            for (int dy = 1; dy <= MIN_DROP; dy++) if (solid(out.below(dy))) drop = false;
            if (drop) result.add(side);
        }
        return result;
    }

    /** 走道外侧紧贴岩壁。 */
    private boolean backed(BlockPos pos) {
        for (var side : Direction.Plane.HORIZONTAL)
            if (built(pos.relative(side.getOpposite()).below()) && !built(pos.relative(side).below())
                    && !model.containsKey(pos.relative(side)) && solid(pos.relative(side))) return true;
        return false;
    }

    /** 模板写下的实体构件，不含净空、栏杆和灯。 */
    private boolean built(BlockPos pos) {
        var block = model.get(pos);
        return block != null && !block.equals("minecraft:air") && !block.startsWith(FENCE)
                && !block.startsWith("minecraft:lantern") && !block.startsWith("minecraft:chain");
    }

    private boolean solid(BlockPos pos) {
        if (model.containsKey(pos)) return built(pos);
        var at = plot.at(pos);
        return terrain.at(at.getX(), at.getY(), at.getZ()) == CavernTerrain.SOLID;
    }

    /** 去掉不铺的栏杆，邻近栏杆也收回朝向它的横杆。 */
    static Fitted dress(CavernTemplate def, Descent descent, Rails rails) {
        var bare = new HashSet<>(rails.bare());
        var palette = new ArrayList<>(def.palette);
        int air = palette.indexOf("minecraft:air");
        var cells = new ArrayList<Cell>();
        for (var cell : descent.cells()) {
            String block = def.palette.get(cell.palette());
            if (!block.startsWith(FENCE)) {
                cells.add(cell);
                continue;
            }
            if (bare.contains(cell.pos())) {
                cells.add(new Cell(cell.pos(), air));
                continue;
            }
            for (var side : Direction.Plane.HORIZONTAL)
                if (bare.contains(cell.pos().relative(side))) block = block.replace(side.getName() + "=true", side.getName() + "=false");
            int index = palette.indexOf(block);
            if (index < 0) {
                index = palette.size();
                palette.add(block);
            }
            cells.add(new Cell(cell.pos(), index));
        }
        return new Fitted(cells, List.copyOf(palette));
    }
}
