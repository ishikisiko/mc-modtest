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
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.List;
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

    @Test void everyPlacementColumnMatchesTheAuthoredGeometryAndLandform() throws Exception {
        var layouts = json("data/yuanxian/sect_blueprints/catalog.json").getAsJsonArray("layouts");
        assertFalse(layouts.isEmpty());
        for (var layout : layouts) {
            String resource = layout.getAsJsonObject().get("resource").getAsString();
            var spec = json("data/" + resource.replace(':', '/'));
            var form = spec.getAsJsonObject("form");
            if (form == null) continue;
            int width = spec.getAsJsonArray("size").get(0).getAsInt();
            int depth = spec.getAsJsonArray("size").get(2).getAsInt();
            var runtime = SectForms.read(width, depth, spec.get("max_y").getAsInt(), form);
            String layoutId = spec.get("id").getAsString().split(":", 2)[1];
            Path original = Path.of("blueprints/sects/forms").resolve(layoutId).resolve("form.bin.gz");
            byte[] author;
            try (var gzip = new GZIPInputStream(Files.newInputStream(original))) { author = gzip.readAllBytes(); }
            assertEquals(form.get("runs").getAsInt() * 10, author.length, layoutId);
            for (boolean landscape : List.of(false, true)) {
                var indices = new HashMap<String,Integer>();
                var materials = form.getAsJsonArray("materials");
                for (int i = 0; i < materials.size(); i++) {
                    var material = materials.get(i).getAsJsonObject();
                    if (material.get("landform").getAsBoolean() == landscape)
                        assertNull(indices.put(material.get("state").getAsString(), i));
                }
                var expected = MessageDigest.getInstance("SHA-256");
                var input = ByteBuffer.wrap(author).order(ByteOrder.LITTLE_ENDIAN);
                for (int i = 0; i < author.length; i += 10) {
                    int material = Short.toUnsignedInt(input.getShort(i + 8));
                    if (materials.get(material).getAsJsonObject().get("landform").getAsBoolean() == landscape)
                        expected.update(author, i, 10);
                }
                var actual = MessageDigest.getInstance("SHA-256");
                var row = ByteBuffer.allocate(10).order(ByteOrder.LITTLE_ENDIAN);
                for (int z = 0; z < depth; z++) for (int x = 0; x < width; x++) {
                    row.putShort(0, (short)x).putShort(2, (short)z);
                    runtime.visit(x, z, landscape, (bottom, end, state) -> {
                        row.putShort(4,(short)bottom).putShort(6,(short)(end-bottom)).putShort(8,indices.get(state).shortValue());
                        actual.update(row.array());
                    });
                }
                assertArrayEquals(expected.digest(), actual.digest(), layoutId + " landform=" + landscape);
            }
        }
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
