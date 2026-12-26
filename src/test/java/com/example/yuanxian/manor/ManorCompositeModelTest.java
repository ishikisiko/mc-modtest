package com.example.yuanxian.manor;

import com.example.yuanxian.manor.ArchitectureCatalog.Layer;
import com.example.yuanxian.resources.BuiltinResources;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ManorCompositeModelTest {
    @Test void everyRegisteredModelHasATextureAndEveryMixedWindowKeepsBothLayers() throws Exception {
        var catalog = ArchitectureCatalog.get();
        var textures = new HashSet<>(catalog.textures());
        textures.addAll(catalog.bookTextures());
        for (var texture : textures) {
            if (texture.getNamespace().equals("minecraft")) continue;
            String path = "assets/" + texture.getNamespace() + "/textures/" + texture.getPath() + ".png";
            try (var stream = BuiltinResources.open(path)) {
                assertNotNull(stream, path);
                assertEquals(0x89, stream.read(), path);
            }
        }
        int mixed = 0, glowing = 0, fractional = 0;
        Set<String> families = new HashSet<>();
        var cutCounts = new java.util.HashMap<String, Integer>();
        for (var row : catalog.family("wayside").getAsJsonArray("banks")) {
            var bank = row.getAsJsonObject();
            cutCounts.put(bank.get("id").getAsString(), bank.getAsJsonArray("cuts").size());
        }
        assertTrue(cutCounts.containsValue(1));
        assertTrue(cutCounts.values().stream().anyMatch(n -> n > 1 && n < 32));
        for (String id : catalog.ids()) {
            var profiles = catalog.profiles(id);
            assertTrue(!profiles.isEmpty() && profiles.size() <= 32, id);
            if (cutCounts.containsKey(id)) assertEquals(cutCounts.get(id).intValue(), profiles.size(), id);
            if (catalog.mesh(id) != null) continue;
            for (var profile : profiles) {
                var layers = EnumSet.noneOf(Layer.class);
                for (var part : profile.model().parts()) {
                    var finish = part.finish();
                    layers.add(finish.layer());
                    if (finish.light() > 0) glowing++;
                    if (finish.uv() != null) fractional++;
                    if (finish.texture().getNamespace().equals("yuanxian"))
                        families.add(finish.texture().getPath().split("/")[1]);
                }
                assertFalse(layers.isEmpty() && profile.books().isEmpty(), id);
                if (!profile.translucentMaterials().isEmpty() && layers.contains(Layer.TRANSLUCENT)
                        && layers.contains(Layer.SOLID)) mixed++;
            }
        }
        assertTrue(mixed > 0, "木框与玻璃应使用各自的渲染层");
        assertTrue(fractional > 0 && glowing > 0, "缺少自定义 UV 或宗门灯罩表面");
        assertTrue(families.containsAll(Set.of("lord_manors", "qianji", "tianheng", "quarters",
                "dungeon", "wayside", "sect_courts", "sect_furniture")), families::toString);
    }
}
