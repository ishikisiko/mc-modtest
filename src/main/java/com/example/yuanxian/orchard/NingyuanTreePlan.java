package com.example.yuanxian.orchard;

import com.google.gson.JsonObject;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The approved block layouts, with the same origin at the foot of every trunk.
 * A stored form is enough to reconstruct the original footprint when grafting. */
public record NingyuanTreePlan(int tier, int form, Map<Cell, Piece> cells) {
    public static final int FORMS = 8;
    public static final Cell ROOT = new Cell(0, 0, 0);
    private static final int[][] SIDES = {{1,0,0},{-1,0,0},{0,1,0},{0,-1,0},{0,0,1},{0,0,-1}};

    public record Cell(int x, int y, int z) {
        Cell add(int dx, int dy, int dz) { return new Cell(x + dx, y + dy, z + dz); }

        Cell transform(int form) {
            int u = form < 4 ? x : -x;
            return switch (form % 4) {
                case 1 -> new Cell(-z, y, u);
                case 2 -> new Cell(-u, y, -z);
                case 3 -> new Cell(z, y, -u);
                default -> new Cell(u, y, z);
            };
        }
    }

    public enum Kind {
        LOG, WOOD_X, WOOD_Y, WOOD_Z, LEAVES, BLOOM, FRUIT, TASSEL, TIP;

        public boolean wood() { return this == LOG || this == WOOD_X || this == WOOD_Y || this == WOOD_Z; }
        public boolean leaf() { return this == LEAVES || this == BLOOM; }

        static Kind decode(char code, int form) {
            return switch (code) {
                case 'L' -> LOG;
                case 'x' -> form % 2 == 0 ? WOOD_X : WOOD_Z;
                case 'y' -> WOOD_Y;
                case 'z' -> form % 2 == 0 ? WOOD_Z : WOOD_X;
                case 'g' -> LEAVES;
                case 'f' -> BLOOM;
                case '*' -> FRUIT;
                case '|' -> TASSEL;
                case 'v' -> TIP;
                default -> throw new IllegalArgumentException("Unknown tree cell " + code);
            };
        }
    }

    public record Piece(Kind kind, int distance) {}

    boolean guarded(boolean wild) {
        return wild && tier > 1;
    }

    private static final List<NingyuanTreePlan> PLANS = load();

    public static NingyuanTreePlan get(int tier, int form) {
        if (tier < 1 || tier > 3 || form < 0 || form >= FORMS) throw new IllegalArgumentException("Invalid tree form");
        return PLANS.get((tier - 1) * FORMS + form);
    }

    private static List<NingyuanTreePlan> load() {
        var forms = OrchardRules.read("forms");
        var plans = new ArrayList<NingyuanTreePlan>();
        for (int tier = 1; tier <= 3; tier++) {
            var shape = forms.getAsJsonObject(Integer.toString(tier));
            for (int form = 0; form < FORMS; form++) plans.add(parse(shape, tier, form));
        }
        return List.copyOf(plans);
    }

    private static NingyuanTreePlan parse(JsonObject shape, int tier, int form) {
        int x0 = shape.get("x0").getAsInt(), z0 = shape.get("z0").getAsInt();
        var layers = shape.getAsJsonArray("layers");
        var parts = new LinkedHashMap<Cell, Piece>();
        var queue = new ArrayDeque<Cell>();
        for (int y = 0; y < layers.size(); y++) {
            var layer = layers.get(y).getAsJsonArray();
            for (int z = 0; z < layer.size(); z++) {
                String row = layer.get(z).getAsString();
                for (int x = 0; x < row.length(); x++) {
                    char code = row.charAt(x);
                    if (code == '.') continue;
                    Cell cell = new Cell(x0 + x, y, z0 + z).transform(form);
                    Kind kind = Kind.decode(code, form);
                    parts.put(cell, new Piece(kind, kind.leaf() ? 7 : 0));
                    if (kind.wood()) queue.add(cell);
                }
            }
        }
        // Vanilla decay follows face-adjacent leaves up to distance six.
        while (!queue.isEmpty()) {
            Cell cell = queue.removeFirst();
            int next = parts.get(cell).distance + 1;
            if (next >= 7) continue;
            for (int[] side : SIDES) {
                var adjacent = cell.add(side[0], side[1], side[2]);
                var piece = parts.get(adjacent);
                if (piece != null && piece.distance > next) {
                    parts.put(adjacent, new Piece(piece.kind, next));
                    queue.add(adjacent);
                }
            }
        }
        if (!parts.get(ROOT).kind.wood() || parts.values().stream().anyMatch(piece -> piece.distance >= 7))
            throw new IllegalArgumentException("Unattached canopy in tier " + tier);
        return new NingyuanTreePlan(tier, form, Collections.unmodifiableMap(parts));
    }
}
