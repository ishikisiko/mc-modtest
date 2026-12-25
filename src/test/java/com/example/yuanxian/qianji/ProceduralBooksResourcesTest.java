package com.example.yuanxian.qianji;

import com.example.yuanxian.manor.ArchitectureCatalog;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ProceduralBooksResourcesTest {
    @Test void packagedBookGeometryContainsOnlyRegionsAndSharedAlgorithmParameters() {
        var catalog = ArchitectureCatalog.get();
        var rules = ProceduralBooks.rules();
        int procedural = 0;
        assertEquals(rules.roles().size(), catalog.bookTextures().size());
        for (int i = 0; i < rules.roles().size(); i++)
            assertEquals("yuanxian:block/qianji/qianji_" + rules.roles().get(i), catalog.bookTextures().get(i).toString());
        for (var bank : QianjiCatalog.get().banks) {
            for (int i = 0; i < bank.profiles().size(); i++) {
                var profile = bank.profile(i);
                for (var part : profile.model().parts())
                    assertFalse(catalog.bookTextures().contains(part.finish().texture()), "目录不能展开逐本书的面");
                assertEquals(!profile.books().isEmpty(), bank.bookcases().containsKey(i));
                for (var region : profile.books()) {
                    procedural++;
                    for (int seed = 0; seed < rules.patterns(); seed++)
                        for (var b : ProceduralBooks.generate(region, seed, rules)) {
                            assertTrue(b.x0() >= region.x0() && b.x1() <= region.x1());
                            assertTrue(b.y0() >= region.y0() && b.y1() <= region.y1());
                            assertTrue(b.z0() >= region.z0() && b.z1() <= region.z1());
                        }
                }
            }
        }
        assertTrue(procedural > 0, "必须覆盖实际总舵书架");
        assertTrue(QianjiCatalog.get().materials.stream().noneMatch(m -> m.role().equals(rules.markerRole())));
    }
}
