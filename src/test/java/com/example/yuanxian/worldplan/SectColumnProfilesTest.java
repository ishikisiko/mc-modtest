package com.example.yuanxian.worldplan;

import com.example.yuanxian.resources.BuiltinResources;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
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

    private static Set<String> lanterns() throws Exception {
        var result = new HashSet<String>();
        try (var source = BuiltinResources.open("data/yuanxian/sect_blueprints/court_components.json.gz");
             var stream = new GZIPInputStream(source)) {
            var banks = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonArray();
            for (var entry : banks) {
                var bank = entry.getAsJsonObject();
                var shapes = bank.getAsJsonArray("shapes");
                for (int shape = 0; shape < shapes.size(); shape++) {
                    if (shapes.get(shape).getAsJsonObject().get("light").getAsInt() > 0)
                        result.add("yuanxian:" + bank.get("id").getAsString() + "[shape=" + shape + "]");
                }
            }
        }
        return result;
    }

    private static boolean fixture(String state) {
        return state.startsWith("yuanxian:scripture_shelf[") || state.startsWith("yuanxian:linlang_counter[");
    }

    private static boolean interiorEdit(String before, String after, Set<String> lamps) {
        if (before.equals("minecraft:air"))
            return fixture(after) || lamps.contains(after) || after.startsWith("minecraft:chain[")
                || after.startsWith("minecraft:dark_oak_fence[");
        if (fixture(before)) return after.equals("minecraft:air");
        if (lamps.contains(before)) return lamps.contains(after) || after.equals("minecraft:air");
        return before.equals("minecraft:spruce_planks") && after.startsWith("minecraft:spruce_door[")
            || before.equals("minecraft:cut_sandstone") && after.equals("minecraft:ochre_froglight");
    }

    @Test void everyPlacementColumnMatchesTheAuthoredGeometryAndLandform() throws Exception {
        var layouts = json("data/yuanxian/sect_blueprints/catalog.json").getAsJsonArray("layouts");
        assertEquals(18, layouts.size());
        var lamps = lanterns();
        assertFalse(lamps.isEmpty());
        for (var layout : layouts) {
            String resource = layout.getAsJsonObject().get("resource").getAsString();
            var spec = json("data/" + resource.replace(':', '/'));
            var form = spec.getAsJsonObject("form");
            int width = spec.getAsJsonArray("size").get(0).getAsInt();
            int depth = spec.getAsJsonArray("size").get(2).getAsInt();
            int height = spec.get("max_y").getAsInt() + 1;
            var runtime = SectForms.read(width, depth, height - 1, form);
            String layoutId = spec.get("id").getAsString().split(":", 2)[1];
            Path original = Path.of("blueprints/sects/forms").resolve(layoutId).resolve("form.bin.gz");
            ByteBuffer input;
            try (var gzip = new GZIPInputStream(Files.newInputStream(original))) {
                input = ByteBuffer.wrap(gzip.readAllBytes()).order(ByteOrder.LITTLE_ENDIAN);
            }
            // 同名石材可同时用于山体和建筑，两种施工层分别索引。
            var indices = Map.of(false, new HashMap<String, Integer>(), true, new HashMap<String, Integer>());
            var materials = form.getAsJsonArray("materials");
            var names = new String[materials.size() + 1];
            names[0] = "minecraft:air";
            for (int i = 0; i < materials.size(); i++) {
                var material = materials.get(i).getAsJsonObject();
                names[i + 1] = material.get("state").getAsString();
                assertNull(indices.get(material.get("landform").getAsBoolean()).put(names[i + 1], i + 1));
            }
            // 加灯和迁移设施会分割原始分段。按格比对，只有明确的室内施工可以不同。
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
                for (var layer : indices.entrySet()) {
                    boolean land = layer.getKey();
                    runtime.visit(x, z, land, (bottom, end, state) -> {
                        Arrays.fill(actual, bottom, end, layer.getValue().get(state));
                        runs[0]++;
                    });
                }
                if (Arrays.equals(expected, actual)) continue;
                for (int y = 0; y < height; y++) if (expected[y] != actual[y]) {
                    String before = names[expected[y]], after = names[actual[y]];
                    assertTrue(interiorEdit(before, after, lamps),
                        layoutId + " " + x + "," + y + "," + z + " " + before + " -> " + after);
                }
            }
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
