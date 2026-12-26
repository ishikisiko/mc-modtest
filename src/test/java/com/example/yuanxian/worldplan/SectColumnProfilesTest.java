package com.example.yuanxian.worldplan;

import com.example.yuanxian.manor.ArchitectureCatalog;
import com.example.yuanxian.resources.BuiltinResources;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.GZIPInputStream;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SectColumnProfilesTest {
    private static JsonObject json(String path) throws Exception {
        try (var in = BuiltinResources.open(path)) {
            assertNotNull(in, path);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private record Details(Set<String> lamps, Set<String> furniture, Set<String> rugs, Set<String> materials) {}

    private static Details details() throws Exception {
        var result = new Details(new HashSet<>(), new HashSet<>(), new HashSet<>(), new HashSet<>());
        for (var entry : ArchitectureCatalog.get().family("wayside").getAsJsonArray("banks")) {
            var bank = entry.getAsJsonObject();
            if (bank.get("waterlogged").getAsBoolean()) continue;
            String id = bank.get("id").getAsString();
            int count = bank.getAsJsonArray("profiles").size();
            for (var facing : List.of("north", "east", "south", "west")) {
                for (int i = 0; i < count; i++) {
                    String suffix = count == 1 ? "" : ",shape=" + i;
                    result.materials.add("yuanxian:" + id + "[facing=" + facing + suffix + "]");
                }
            }
        }
        var banks = ArchitectureCatalog.get().family("sect").getAsJsonArray("banks");
        for (var entry : banks) {
            var bank = entry.getAsJsonObject();
            var shapes = bank.getAsJsonArray("profiles");
            String id = bank.get("id").getAsString();
            var sides = ArchitectureCatalog.get().facings(id);
            for (int shape = 0; shape < shapes.size(); shape++) {
                for (var side : sides) {
                    var properties = new ArrayList<String>();
                    if (side != sides.getFirst()) properties.add("facing=" + side.getSerializedName());
                    if (shape > 0) properties.add("shape=" + shape);
                    String state = "yuanxian:" + id;
                    if (!properties.isEmpty()) state += "[" + String.join(",", properties) + "]";
                    if (bank.has("mesh")) result.furniture.add(state);
                    else if (id.startsWith("sect_detail_rug_")) result.rugs.add(state);
                    else if (shapes.get(shape).getAsJsonObject().get("light").getAsInt() > 0)
                        result.lamps.add(state);
                }
            }
        }
        return result;
    }

    private static boolean fixture(String state) {
        return state.startsWith("yuanxian:scripture_shelf[") || state.startsWith("yuanxian:linlang_counter[");
    }

    private static boolean interiorEdit(String before, String after, Details details) {
        if (before.equals("minecraft:air"))
            return fixture(after) || details.lamps.contains(after) || details.furniture.contains(after) || details.materials.contains(after)
                || after.startsWith("minecraft:chain[") || after.startsWith("minecraft:dark_oak_fence[");
        if (details.rugs.contains(after))
            return Set.of("minecraft:spruce_planks", "minecraft:cut_sandstone", "minecraft:smooth_sandstone",
                    "minecraft:smooth_stone").contains(before);
        if (fixture(before)) return after.equals("minecraft:air");
        if (details.lamps.contains(before)) return details.lamps.contains(after) || after.equals("minecraft:air");
        return before.equals("minecraft:spruce_planks") && after.startsWith("minecraft:spruce_door[")
            || before.equals("minecraft:cut_sandstone") && after.equals("minecraft:ochre_froglight");
    }

    private record Cell(int x, int y, int z) {}

    private static Set<Cell> roofCells(JsonObject court, JsonObject plan) {
        var center = court.getAsJsonArray("center");
        int x = center.get(0).getAsInt(), y = center.get(1).getAsInt(), z = center.get(2).getAsInt();
        var axis = court.getAsJsonArray("direction");
        int dx = axis.get(0).getAsInt(), dz = axis.get(1).getAsInt();
        var cells = new HashSet<Cell>();
        for (var entry : plan.getAsJsonArray("zones")) {
            var box = entry.getAsJsonArray();
            for (int u = box.get(0).getAsInt(); u <= box.get(3).getAsInt(); u++)
                for (int h = box.get(1).getAsInt(); h <= box.get(4).getAsInt(); h++)
                    for (int v = box.get(2).getAsInt(); v <= box.get(5).getAsInt(); v++)
                        cells.add(new Cell(x - dz*u - dx*v, y + h, z + dx*u - dz*v));
        }
        if (plan.has("ties")) {
            var ties = plan.getAsJsonArray("ties");
            for (var post : ties.get(0).getAsJsonArray()) for (var bay : ties.get(2).getAsJsonArray()) {
                int u = post.getAsInt(), v = bay.getAsInt();
                cells.add(new Cell(x - dz*u - dx*v, y + ties.get(1).getAsInt(), z + dx*u - dz*v));
            }
        }
        return cells;
    }

    // 作者表和成品表只对仍在使用的材质共享身份。山石与建筑即便同材也不能交换施工层。
    private record Palette(Map<Boolean, Map<String, Integer>> indices, String[] names) {}

    private static Palette align(JsonArray authored, JsonArray packed) {
        Map<Boolean, Map<String, Integer>> indices = Map.of(false, new HashMap<>(), true, new HashMap<>());
        Map<Boolean, Map<String, Integer>> slots = Map.of(false, new HashMap<>(), true, new HashMap<>());
        var names = new String[authored.size() + packed.size() + 1];
        names[0] = "minecraft:air";
        for (int i = 0; i < authored.size(); i++) {
            var m = authored.get(i).getAsJsonObject();
            names[i+1] = m.get("state").getAsString();
            assertNull(slots.get(m.get("landform").getAsBoolean()).put(names[i+1], i+1));
        }
        for (int i = 0; i < packed.size(); i++) {
            var m = packed.get(i).getAsJsonObject();
            boolean land = m.get("landform").getAsBoolean();
            String state = m.get("state").getAsString();
            String origin = m.has("source") ? m.get("source").getAsString() : state;
            int slot = slots.get(land).getOrDefault(origin, authored.size() + i + 1);
            names[slot] = origin;
            assertNull(indices.get(land).put(state, slot));
        }
        return new Palette(indices, names);
    }

    private static Set<Cell> deckCells(String layout) throws Exception {
        var input = Path.of("blueprints/sects/furnishings/layouts", layout + ".json");
        var rooms = JsonParser.parseString(Files.readString(input)).getAsJsonObject().getAsJsonArray("rooms");
        var cells = new HashSet<Cell>();
        for (var room : rooms) {
            var deck = room.getAsJsonObject().getAsJsonArray("deck");
            if (deck == null) continue;
            int rotation = deck.get(5).getAsInt();
            for (int i = 0; i < deck.get(3).getAsInt(); i++) for (int j = 0; j < deck.get(4).getAsInt(); j++) {
                int dx = i, dz = j;
                for (int q = 0; q < rotation; q++) {
                    int last = dx;
                    dx = dz;
                    dz = -last;
                }
                cells.add(new Cell(deck.get(0).getAsInt()+dx, deck.get(1).getAsInt()-1, deck.get(2).getAsInt()+dz));
            }
        }
        return cells;
    }

    @Test void everyPlacementColumnMatchesTheAuthoredGeometryAndLandform() throws Exception {
        var layouts = json("data/yuanxian/sect_blueprints/catalog.json").getAsJsonArray("layouts");
        assertEquals(18, layouts.size());
        var details = details();
        assertFalse(details.lamps.isEmpty());
        assertFalse(details.rugs.isEmpty());
        var roofs = JsonParser.parseString(Files.readString(Path.of("blueprints/sects/court_roofs.json"))).getAsJsonObject();
        var manifests = new ArrayList<JsonObject>();
        var lights = new HashSet<String>();
        for (var layout : layouts) {
            String resource = layout.getAsJsonObject().get("resource").getAsString();
            var spec = json("data/" + resource.replace(':', '/'));
            manifests.add(spec);
            for (var item : spec.getAsJsonObject("form").getAsJsonArray("materials")) {
                var m = item.getAsJsonObject();
                if (details.lamps.contains(m.get("state").getAsString())) lights.add(m.get("source").getAsString());
            }
        }
        details.lamps.clear();
        details.lamps.addAll(lights);
        for (var spec : manifests) {
            var form = spec.getAsJsonObject("form");
            int width = spec.getAsJsonArray("size").get(0).getAsInt();
            int depth = spec.getAsJsonArray("size").get(2).getAsInt();
            int height = spec.get("max_y").getAsInt() + 1;
            var runtime = SectForms.read(width, depth, height - 1, form);
            String layoutId = spec.get("id").getAsString().split(":", 2)[1];
            var deck = deckCells(layoutId);
            int furnished = 0, roofCount = 0;
            var roof = roofCells(spec.getAsJsonObject("arena"), roofs.getAsJsonObject(layoutId));
            Path original = Path.of("blueprints/sects/forms").resolve(layoutId).resolve("form.bin.gz");
            ByteBuffer input;
            try (var gzip = new GZIPInputStream(Files.newInputStream(original))) {
                input = ByteBuffer.wrap(gzip.readAllBytes()).order(ByteOrder.LITTLE_ENDIAN);
            }
            var authored = JsonParser.parseString(Files.readString(original.resolveSibling("form.json"))).getAsJsonObject();
            var palette = align(authored.getAsJsonObject("form").getAsJsonArray("materials"), form.getAsJsonArray("materials"));
            var names = palette.names();
            // 院顶按开间核对，其他区域的逐格差异仍须来自室内陈设、灯具或原定设施。
            int[] expected = new int[height], actual = new int[height];
            int[] runs = {0};
            for (int z = 0; z < depth; z++) for (int x = 0; x < width; x++) {
                Arrays.fill(expected, 0);
                Arrays.fill(actual, 0);
                while (input.hasRemaining() && input.getShort(input.position()) == x
                        && input.getShort(input.position() + 2) == z) {
                    input.position(input.position() + 4);
                    int bottom = input.getShort(), count = input.getShort();
                    Arrays.fill(expected, bottom, bottom + count, input.getShort() + 1);
                }
                for (var layer : palette.indices().entrySet()) {
                    boolean land = layer.getKey();
                    runtime.visit(x, z, land, (bottom, end, state) -> {
                        Arrays.fill(actual, bottom, end, layer.getValue().get(state));
                        runs[0]++;
                    });
                }
                if (Arrays.equals(expected, actual)) continue;
                for (int y = 0; y < height; y++) if (expected[y] != actual[y]) {
                    String before = names[expected[y]], after = names[actual[y]];
                    if (roof.contains(new Cell(x, y, z))) {
                        assertTrue(before.startsWith("yuanxian:sect_detail_") || Set.of("minecraft:air", "detail:lacquer",
                                "minecraft:dark_oak_wood", "minecraft:spruce_planks", "minecraft:dark_oak_planks",
                                "minecraft:stripped_mangrove_wood", "minecraft:stripped_spruce_wood").contains(before), before);
                        if (!after.equals("minecraft:air")) {
                            assertTrue(details.materials.contains(after), after);
                            roofCount++;
                        }
                        continue;
                    }
                    if (after.equals("minecraft:spruce_slab[type=top,waterlogged=false]")) {
                        assertEquals("minecraft:air", before);
                        assertTrue(deck.remove(new Cell(x, y, z)), layoutId);
                        continue;
                    }
                    if (details.furniture.contains(after) || details.materials.contains(after)) furnished++;
                    assertTrue(interiorEdit(before, after, details),
                        layoutId + " " + x + "," + y + "," + z + " " + before + " -> " + after);
                }
            }
            assertTrue(deck.isEmpty(), layoutId);
            assertTrue(furnished > 0, layoutId);
            assertTrue(roofCount > 0, layoutId);
            assertFalse(input.hasRemaining());
            assertEquals(form.get("runs").getAsInt(), runs[0]);
            for (var shelf : spec.getAsJsonArray("shelves")) checkFloor(runtime, shelf.getAsJsonObject());
            checkFloor(runtime, spec.getAsJsonObject("linlang"));
        }
    }

    private static void checkFloor(SectForms runtime, JsonObject fixture) {
        var p = fixture.getAsJsonArray("reader");
        int x = p.get(0).getAsInt(), y = p.get(1).getAsInt(), z = p.get(2).getAsInt();
        assertTrue(runtime.builtFloor(x, y - 1, z));
        assertFalse(runtime.builtFloor(x, y, z));
        assertFalse(runtime.builtFloor(x, -1, z));
        assertFalse(runtime.builtFloor(-1, y - 1, z));
    }

    @Test void rejectsInvalidReferencesAndCountsBeforePlacement() {
        var bytes = ByteBuffer.allocate(26).putInt(0x53454331).order(ByteOrder.LITTLE_ENDIAN);
        bytes.putShort((short)1).putShort((short)1).putInt(2);
        bytes.putShort((short)0).putShort((short)1).putShort((short)0).putShort((short)2).putShort((short)0);
        bytes.putShort((short)1).putShort((short)4);
        var palette = List.of(new SectForms.Material("minecraft:stone", true));
        var form = new SectForms(1, 1, 8, palette, 1, bytes.array());
        form.visit(0, 0, true, (low, high, state) -> { assertEquals(4, low); assertEquals(6, high); });
        assertThrows(IllegalArgumentException.class, () -> new SectForms(1, 1, 4, palette, 1, bytes.array()));
        bytes.putShort(22, (short)7);
        assertThrows(IllegalArgumentException.class, () -> new SectForms(1, 1, 8, palette, 1, bytes.array()));
    }
}
