package com.example.yuanxian.client.forging.jei;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class OreGenerationTest {
    @Test void heightProfilesConserveAttemptsIncludingNegativeLevelsAndOddSpans() {
        for (boolean triangle : List.of(false, true)) {
            for (int max : List.of(-24, -23, -8, 0, 55, 56)) {
                var band = new OreGeneration.Band(-24, max, 9, 2, 16, triangle);
                assertEquals(4.5, IntStream.rangeClosed(-64, 319).mapToDouble(band::weight).sum(), 1e-9);
                assertEquals(0, band.weight(-25));
                assertEquals(0, band.weight(max + 1));
                assertEquals(band.weight(-24), band.weight(max));
            }
        }
    }

    @Test void variantsShareOnePageAndEachMaterialAppearsOnlyOnce() {
        var pages = OreGeneration.all();
        assertEquals(14, pages.size());
        assertEquals(pages.size(), pages.stream().map(OreGeneration::id).distinct().count());
        for (var page : pages) {
            assertFalse(page.toolName().isEmpty());
            assertFalse(page.description().isEmpty());
            assertTrue(page.areas().size() <= 2);
            assertTrue(page.products().size() + (page.ingot().isEmpty() ? 0 : 1) <= 3);
        }
        var spirits = pages.stream().filter(p -> p.id().equals("spirit_stone_ore")).findFirst().orElseThrow();
        assertEquals(3, spirits.bands().size());
        assertEquals(2, spirits.drops().size());
        assertEquals(1, spirits.products().size());
        assertTrue(spirits.weight(-24) > spirits.weight(-25));
        assertEquals(0, spirits.weight(64));
        var gold = pages.stream().filter(p -> p.id().equals("gengjin_ore")).findFirst().orElseThrow();
        assertEquals(List.of("yuanxian:gengjin_sand", "yuanxian:gengjin_core"),
                gold.products().stream().map(OreGeneration.Drop::item).toList());
        assertFalse(gold.drops().get(1).silk());
    }

    @Test void tinProfilesBelongToDifferentBiomesAndDoNotAddTheirWeights() {
        var tin = OreGeneration.all().stream().filter(p -> p.id().equals("tin_ore")).findFirst().orElseThrow();
        assertEquals(1, tin.bands().size());
        assertNotNull(tin.ordinary());
        assertEquals(0, tin.weight(tin.ordinary().high()));
        assertTrue(tin.ordinary().weight(tin.ordinary().high()) > 0);
        assertEquals(tin.bands().getFirst().attempts(), IntStream.rangeClosed(0, tin.axisEnd()).mapToDouble(tin::weight).sum(), 1e-9);
    }
}
