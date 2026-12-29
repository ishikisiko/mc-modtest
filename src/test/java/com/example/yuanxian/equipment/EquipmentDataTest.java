package com.example.yuanxian.equipment;

import static org.junit.jupiter.api.Assertions.*;
import com.example.yuanxian.equipment.immortal.ImmortalMeshData;
import java.io.InputStreamReader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

final class EquipmentDataTest {
    private static final String ENTRY = """
            {"id":"yuanxian:sample_helmet","slot":"head","material":"minecraft:iron",
             "durability_multiplier":15,"model":"yuanxian:immortal_equipment/sample.json",
             "texture":"yuanxian:textures/immortal_equipment/sample.png"}
            """;
    private static String catalogue(String entries) { return "{\"version\":1,\"items\":[" + entries + "]}"; }

    @Test void arbitraryAuthoredItemIdentityDoesNotNeedJavaRegistrationChanges() {
        var items = EquipmentCatalogue.parse(new StringReader(catalogue(ENTRY)));
        assertEquals("yuanxian:sample_helmet",items.getFirst().id().toString());
        assertEquals("head",items.getFirst().type().getSlot().getName());
        assertEquals(165,items.getFirst().type().getDurability(items.getFirst().durabilityMultiplier()));
    }

    @Test void duplicateIdentityUnknownSlotAndMaterialFailClosed() {
        assertThrows(IllegalArgumentException.class,()->EquipmentCatalogue.parse(new StringReader(catalogue(ENTRY+","+ENTRY))));
        for (String bad : new String[]{ENTRY.replace("\"head\"","\"hand\""),ENTRY.replace("minecraft:iron","minecraft:diamond"),
                ENTRY.replace("sample_helmet","../sample"),ENTRY.replace(":15",":0")})
            assertThrows(IllegalArgumentException.class,()->EquipmentCatalogue.parse(new StringReader(catalogue(bad))));
    }

    @Test void bundledItemsCoverAllFourSlotsWithTheirWornMesh() throws Exception {
        assertEquals(4,EquipmentCatalogue.bundled().size());
        for(var entry:EquipmentCatalogue.bundled()) {
            var path="/assets/"+entry.model().getNamespace()+"/"+entry.model().getPath();
            try(var stream=EquipmentDataTest.class.getResourceAsStream(path)) {
                assertNotNull(stream);
                var mesh=ImmortalMeshData.parse(new InputStreamReader(stream,StandardCharsets.UTF_8));
                assertEquals(entry.texture().toString(),mesh.texture());
                for(boolean slim:new boolean[]{false,true})
                    assertTrue(mesh.surfaces().stream().anyMatch(s->s.slot().equals(entry.type().getSlot().getName())&&s.fits(slim)));
            }
        }
    }
}
