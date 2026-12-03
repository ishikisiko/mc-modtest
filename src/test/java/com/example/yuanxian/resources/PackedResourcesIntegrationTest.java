package com.example.yuanxian.resources;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PackedResourcesIntegrationTest {
    private static JsonObject json(String name) throws Exception {
        try (var in = BuiltinResources.open(name)) {
            assertNotNull(in, name);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    /** 源目录来自当前 Gradle source set，新增模型、结构和构件族自动纳入。 */
    private static Set<String> expectedInventory() throws Exception {
        var rules = json("yuanxian_packed/rules.json");
        var extensions = rules.getAsJsonArray("client_model_extensions").asList().stream().map(v -> v.getAsString()).toList();
        var excludes = System.getProperty("yuanxian.testResourceExcludes", "").lines()
                .filter(s -> !s.isBlank()).map(s -> FileSystems.getDefault().getPathMatcher("glob:" + s)).toList();
        Set<String> names = new TreeSet<>();
        for (String dir : System.getProperty("yuanxian.testResourceRoots").split(Pattern.quote(File.pathSeparator))) {
            Path root = Path.of(dir);
            for (String relative : List.of("data/yuanxian/structure", "assets/yuanxian/models")) {
                Path folder = root.resolve(relative);
                if (!Files.isDirectory(folder)) continue;
                try (var files = Files.walk(folder)) {
                    files.filter(Files::isRegularFile).map(root::relativize)
                            .filter(p -> excludes.stream().noneMatch(pattern -> pattern.matches(p)))
                            .map(p -> p.toString().replace(File.separatorChar, '/'))
                            .filter(s -> relative.startsWith("data/") ? s.endsWith(".nbt") : extensions.stream().anyMatch(s::endsWith))
                            .forEach(names::add);
                }
            }
        }
        for (var origin : rules.getAsJsonArray("catalogs")) {
            for (var entry : json(origin.getAsString()).getAsJsonArray("banks")) {
                String bank = entry.getAsJsonObject().get("id").getAsString();
                names.add("assets/yuanxian/blockstates/" + bank + ".json");
                names.add("data/yuanxian/loot_table/blocks/" + bank + ".json");
            }
        }
        return names;
    }

    @Test void everyActualModelStructureAndLinkedResourceRestoresOriginalBytes() throws Exception {
        var rules = json("yuanxian_packed/rules.json");
        try (var store = PackedResourceStore.classpath()) {
            Set<String> expected = expectedInventory();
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
                    assertEquals(entry.sha256(), PackedResourceStore.sha(value), entry.path());
                    if (entry.path().endsWith(".nbt")) {
                        assertEquals(0x1f, value[0] & 255, entry.path());
                        assertEquals(0x8b, value[1] & 255, entry.path());
                    } else if (entry.path().contains("/models/block/") && entry.path().contains("/shape_")) {
                        assertTrue(JsonParser.parseString(new String(value, StandardCharsets.UTF_8))
                                .getAsJsonObject().has("parent"), entry.path());
                    }
                }
            }
            assertTrue(store.stats().get("cached_bytes") <= rules.get("cache_bytes").getAsLong());
            assertTrue(store.stats().get("cached_groups") <= rules.get("cache_groups").getAsLong());
        }
    }
}
