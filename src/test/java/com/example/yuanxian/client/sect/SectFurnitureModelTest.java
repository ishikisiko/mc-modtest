package com.example.yuanxian.client.sect;

import com.example.yuanxian.resources.BuiltinResources;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPInputStream;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SectFurnitureModelTest {
    @Test
    void packedFacesMatchRegisteredShapesBlockstatesAndLights() throws Exception {
        var meshes = SectFurnitureModel.read();
        assertFalse(meshes.isEmpty());
        try (var input = BuiltinResources.open("data/yuanxian/sect_blueprints/court_components.json.gz");
             var reader = new InputStreamReader(new GZIPInputStream(input), StandardCharsets.UTF_8)) {
            for (var entry : JsonParser.parseReader(reader).getAsJsonArray()) {
                var bank = entry.getAsJsonObject();
                String name = bank.get("id").getAsString();
                if (!name.startsWith("sect_detail_furniture_")) continue;
                var cells = meshes.remove(ResourceLocation.fromNamespaceAndPath("yuanxian", name));
                assertNotNull(cells, name);
                try (var states = BuiltinResources.open("assets/yuanxian/blockstates/" + name + ".json")) {
                    var block = JsonParser.parseReader(new InputStreamReader(states, StandardCharsets.UTF_8));
                    assertEquals(cells.keySet(), block.getAsJsonObject().getAsJsonObject("variants").keySet(), name);
                }
                var shapes = bank.getAsJsonArray("shapes");
                assertEquals(cells.size(), shapes.size());
                for (int index = 0; index < shapes.size(); index++) {
                    var shape = shapes.get(index).getAsJsonObject();
                    var faces = cells.get("shape=" + index);
                    assertFalse(shape.getAsJsonArray("collision").isEmpty(), name);
                    boolean glowing = false;
                    for (int offset = 5; offset < faces.length; offset += 7)
                        glowing |= (faces[offset] & 32) != 0;
                    assertEquals(glowing, shape.get("light").getAsInt() > 0, name + " shape=" + index);
                }
            }
        }
        assertTrue(meshes.isEmpty(), "客户端存在未注册的家具组");
    }
}
