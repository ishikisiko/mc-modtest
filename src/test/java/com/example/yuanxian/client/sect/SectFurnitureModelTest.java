package com.example.yuanxian.client.sect;

import com.example.yuanxian.manor.ArchitectureCatalog;
import com.example.yuanxian.manor.ManorCatalog;
import java.util.ArrayList;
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
            var sides = catalog.facings(name);
            assertEquals(shapes.size() * sides.size(), cells.size());
            for (int index = 0; index < shapes.size(); index++) {
                var shape = shapes.get(index).getAsJsonObject();
                byte[] faces = null;
                for (var side : sides) {
                    var attributes = new ArrayList<String>();
                    if (sides.size() > 1) attributes.add("facing=" + side.getSerializedName());
                    if (shapes.size() > 1) attributes.add("shape=" + index);
                    var pose = cells.get(String.join(",", attributes));
                    assertNotNull(pose, name);
                    assertEquals(ManorCatalog.turn(side), pose.turns());
                    if (faces != null) assertSame(faces, pose.faces(), name);
                    faces = pose.faces();
                }
                assertNotNull(faces);
                assertFalse(catalog.profiles(name).get(index).collision().isEmpty(), name);
                boolean glowing = false;
                for (int offset = 5; offset < faces.length; offset += 7)
                    glowing |= (faces[offset] & 32) != 0;
                assertEquals(glowing, shape.get("light").getAsInt() > 0, name + " shape=" + index);
            }
        }
        assertTrue(meshes.isEmpty(), "客户端存在未注册的家具组");
    }

    @Test
    void asymmetricVertexTurnsClockwiseAroundTheBlockCentre() {
        int[] point = {11, 34, 97};
        for (int[] expected : new int[][]{{31, 34, 11}, {117, 34, 31}, {97, 34, 117}, {11, 34, 97}}) {
            SectFurnitureModel.rotate(point, 1);
            assertArrayEquals(expected, point);
        }
    }
}
