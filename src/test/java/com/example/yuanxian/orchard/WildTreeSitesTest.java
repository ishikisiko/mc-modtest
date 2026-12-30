package com.example.yuanxian.orchard;

import java.util.ArrayList;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WildTreeSitesTest {
    @Test void wildRootsKeepTheirDistanceAcrossChunkBoundariesInEitherGenerationOrder() {
        var rules = OrchardRules.read("rules").getAsJsonObject("worldgen");
        int chance = rules.get("rarity").getAsInt();
        int spacing = rules.get("minimum_spacing").getAsInt();
        assertEquals(72, chance);
        assertEquals(64, spacing);
        var candidates = new WildTreeSites(chance, 1);
        var sites = new WildTreeSites(chance, spacing);
        for (long seed : new long[]{0, -20261231}) {
            var kept = new ArrayList<WildTreeSites.Site>();
            int attempts = 0;
            for (int x = -128; x < 128; x++) {
                for (int z = -128; z < 128; z++) {
                    var candidate = candidates.select(seed, x, z);
                    if (candidate != null) attempts++;
                    var site = sites.select(seed, x, z);
                    if (site == null) continue;
                    assertEquals(candidate, site);
                    assertEquals(x, site.x() >> 4);
                    assertEquals(z, site.z() >> 4);
                    for (var previous : kept) {
                        int dx = site.x() - previous.x(), dz = site.z() - previous.z();
                        assertTrue(dx * dx + dz * dz >= spacing * spacing);
                    }
                    kept.add(site);
                }
            }
            assertEquals(256.0 * 256 / chance, attempts, 100);
            assertTrue(kept.size() > attempts / 2 && kept.size() < attempts);
            for (var site : kept.reversed()) {
                assertEquals(site, sites.select(seed, site.x() >> 4, site.z() >> 4));
            }
        }
    }
}
