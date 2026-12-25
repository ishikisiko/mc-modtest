package com.example.yuanxian.client.sect;

import com.example.yuanxian.manor.ArchitectureCatalog;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SectFurnitureModelTest {
    @Test
    void packedFacesMatchRegisteredShapesBlockstatesAndLights() throws Exception {
        var meshes = SectFurnitureModel.read();
        assertFalse(meshes.isEmpty());
        var catalog = ArchitectureCatalog.get();
        for (var entry : catalog.family("sect").getAsJsonArray("banks")) {
            var bank = entry.getAsJsonObject();
            String name = bank.get("id").getAsString();
            if (!name.startsWith("sect_detail_furniture_")) continue;
            assertEquals("yuanxian:block/sect_furniture", catalog.mesh(name));
            var cells = meshes.remove(ResourceLocation.fromNamespaceAndPath("yuanxian", name));
            assertNotNull(cells, name);
            var shapes = bank.getAsJsonArray("profiles");
            assertEquals(cells.size(), shapes.size());
            for (int index = 0; index < shapes.size(); index++) {
                var shape = shapes.get(index).getAsJsonObject();
                var faces = cells.get("shape=" + index);
                assertNotNull(faces, name);
                assertFalse(catalog.profiles(name).get(index).collision().isEmpty(), name);
                boolean glowing = false;
                for (int offset = 5; offset < faces.length; offset += 7)
                    glowing |= (faces[offset] & 32) != 0;
                assertEquals(glowing, shape.get("light").getAsInt() > 0, name + " shape=" + index);
            }
        }
        assertTrue(meshes.isEmpty(), "客户端存在未注册的家具组");
    }
}
