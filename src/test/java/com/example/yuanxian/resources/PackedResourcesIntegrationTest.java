package com.example.yuanxian.resources;

import com.example.yuanxian.manor.ArchitectureCatalog;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PackedResourcesIntegrationTest {
    private static JsonObject json(String name) throws Exception {
        try (var in = BuiltinResources.open(name)) {
            assertNotNull(in, name);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    /** 预期集合和摘要来自合并器。不能用打包器自己的清单证明没有遗漏或串组。 */
    private static Set<String> expectedInventory(JsonObject raw) throws Exception {
        var rules = json("yuanxian_packed/rules.json");
        var extensions = rules.getAsJsonArray("client_model_extensions").asList().stream().map(v -> v.getAsString()).toList();
        Set<String> names = new TreeSet<>();
        for (String path : raw.keySet()) {
            if ((path.startsWith("data/yuanxian/structure/") && path.endsWith(".nbt"))
                    || (path.startsWith("assets/yuanxian/models/") && extensions.stream().anyMatch(path::endsWith))) {
                names.add(path);
            }
        }
        assertTrue(raw.has(ArchitectureCatalog.PATH));
        try (var catalog = BuiltinResources.open(ArchitectureCatalog.PATH)) {
            assertNotNull(catalog);
            assertEquals(raw.get(ArchitectureCatalog.PATH).getAsString(), PackedResourceStore.sha(catalog.readAllBytes()));
        }
        assertFalse(raw.keySet().stream().anyMatch(p -> p.contains("/models/block/") && p.contains("/shape_")));
        for (String id : ArchitectureCatalog.get().ids()) {
            assertFalse(raw.has("assets/yuanxian/blockstates/" + id + ".json"));
            assertFalse(raw.has("assets/yuanxian/models/item/" + id + ".json"));
            assertFalse(raw.has("data/yuanxian/loot_table/blocks/" + id + ".json"));
        }
        return names;
    }

    @Test void everyActualModelAndStructureRestoresOriginalBytes() throws Exception {
        var rules = json("yuanxian_packed/rules.json");
        Path inventory = Path.of(System.getProperty("yuanxian.testResourceInventory"));
        try (var store = PackedResourceStore.classpath(); var input = Files.newBufferedReader(inventory)) {
            var raw = JsonParser.parseReader(input).getAsJsonObject();
            Set<String> expected = expectedInventory(raw);
            assertFalse(expected.isEmpty());
            var missing = new TreeSet<>(expected);
            missing.removeAll(store.entries().keySet());
            var unexpected = new TreeSet<>(store.entries().keySet());
            unexpected.removeAll(expected);
            assertTrue(missing.isEmpty(), () -> "遗漏资源：" + missing.stream().limit(12).toList());
            assertTrue(unexpected.isEmpty(), () -> "多余资源：" + unexpected.stream().limit(12).toList());
            for (var entry : store.entries().values()) {
                try (var expanded = getClass().getResourceAsStream("/" + entry.path())) {
                    assertNull(expanded, entry.path());
                }
                try (var in = store.open(entry.path())) {
                    byte[] value = in.readAllBytes();
                    assertEquals(entry.bytes(), value.length, entry.path());
                    assertTrue(raw.has(entry.path()), entry.path());
                    assertEquals(raw.get(entry.path()).getAsString(), entry.sha256(), entry.path());
                    assertEquals(entry.sha256(), PackedResourceStore.sha(value), entry.path());
                    if (entry.path().endsWith(".nbt")) {
                        assertEquals(0x1f, value[0] & 255, entry.path());
                        assertEquals(0x8b, value[1] & 255, entry.path());
                    }
                }
            }
            assertTrue(store.stats().get("cached_bytes") <= rules.get("cache_bytes").getAsLong());
            assertTrue(store.stats().get("cached_groups") <= rules.get("cache_groups").getAsLong());
        }
    }
}
