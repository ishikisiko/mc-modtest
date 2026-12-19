package com.example.yuanxian.resources;

import com.google.gson.Gson;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.FallbackResourceManager;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class ContentBundleTest {
    @TempDir Path root;
    private final Map<String, Object> parts = new HashMap<>();
    private static final String RECIPE = "data/yuanxian/recipe/test.json";
    private static final String ASSET = "assets/yuanxian/textures/test.png";

    @BeforeAll static void start() {
        if (LoadingModList.get() == null) LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @BeforeEach void setup() throws IOException {
        file("core", "test.class");
        file("world", "data/yuanxian/structure/test.nbt");
        file("rules", RECIPE, "data/c/tags/item/test.json", "data/minecraft/tags/item/test.json");
        file("art", ASSET);
        for (String name : List.of("blocks", "guide", "combat")) file(name, "assets/yuanxian/" + name + "/test.json");
    }

    private Path path(String name) {
        return root.resolve(name.equals("core") ? "core.jar" : name + ".zip");
    }

    private void file(String name, String... entries) throws IOException {
        try (var zip = new ZipOutputStream(Files.newOutputStream(path(name)))) {
            for (String entry : entries) {
                zip.putNextEntry(new ZipEntry(entry));
                zip.write(42);
                zip.closeEntry();
            }
        }
        String side = List.of("core", "world", "rules").contains(name) ? "both" : "client";
        byte[] content = Files.readAllBytes(path(name));
        parts.put(name, Map.of("side", side, "bytes", content.length, "sha256", PackedResourceStore.sha(content)));
        var manifest = Map.of("schema", 1, "version", "1", "mod", "yuanxian", "parts", parts);
        Files.writeString(root.resolve("bundle.json"), new Gson().toJson(manifest));
    }

    private ContentBundle load(boolean client) throws IOException {
        return ContentBundle.load(root, path("core"), "1", client);
    }

    @Test void serverSkipsClientFilesButRequiresBothSharedPacks() throws IOException {
        Files.delete(path("art"));
        try (var server = load(false)) {
            assertTrue(server.contains(RECIPE));
            assertFalse(server.contains(ASSET));
            assertEquals(java.util.Set.of("yuanxian", "minecraft", "c"), server.namespaces("data"));
        }
        assertTrue(assertThrows(IOException.class, () -> load(true)).getMessage().contains("art.zip"));
        Files.delete(path("world"));
        assertTrue(assertThrows(IOException.class, () -> load(false)).getMessage().contains("world.zip"));
    }

    @Test void rejectsMixedVersionsCorruptionAndAmbiguousPaths() throws IOException {
        assertThrows(IOException.class, () -> ContentBundle.load(root, path("core"), "2", true));
        byte[] original = Files.readAllBytes(path("rules"));
        byte[] damaged = original.clone();
        damaged[20] ^= 1;
        Files.write(path("rules"), damaged);
        assertTrue(assertThrows(IOException.class, () -> load(false)).getMessage().contains("rules.zip"));
        Files.write(path("rules"), original);
        file("guide", ASSET);
        assertTrue(assertThrows(IOException.class, () -> load(true)).getMessage().contains("重复"));
        file("guide", "data/yuanxian/recipe/invalid.json");
        assertThrows(IOException.class, () -> load(true));
        file("rules", "data/yuanxian/../private");
        assertThrows(IOException.class, () -> load(false));
        Files.writeString(path("core"), "mixed");
        assertTrue(assertThrows(IOException.class, () -> load(true)).getMessage().contains("core.jar"));
    }

    @Test void resourceManagerSeesBothNamespacesAndLocalOverridesAfterReload() throws IOException {
        try (var content = load(true)) {
            checkLayer(content, PackType.SERVER_DATA, "tuning", RECIPE);
            checkLayer(content, PackType.CLIENT_RESOURCES, "appearance", ASSET);
        }
    }

    @Test void gameExitKeepsIntegratedServerReadsAliveUntilItsPackCloses() throws IOException {
        var content = load(true);
        var folder = Files.createDirectories(root.resolve("appearance"));
        var location = SharedResourcePack.overrides(PackType.CLIENT_RESOURCES, "appearance", folder).location();
        try (var server = new SharedResourcePack(location, PackType.SERVER_DATA, PackedResourceStore.classpath(), content);
             var client = new SharedResourcePack(location, PackType.CLIENT_RESOURCES, PackedResourceStore.classpath(), content)) {
            var pending = server.getResource(PackType.SERVER_DATA, ResourceLocation.parse("yuanxian:recipe/test.json"));
            assertNotNull(pending);
            content.close();
            client.close();
            client.close();
            try (var stream = pending.get()) { assertEquals(42, stream.read()); }
        }
        assertThrows(IllegalStateException.class, content::retain);
    }

    private void checkLayer(ContentBundle content, PackType type, String name, String path) throws IOException {
        Path folder = root.resolve(name);
        Files.createDirectories(folder.resolve(path).getParent());
        var pack = SharedResourcePack.overrides(type, name, folder);
        var id = ResourceLocation.parse("yuanxian:" + path.split("/", 3)[2]);
        try (var base = new SharedResourcePack(pack.location(), type, PackedResourceStore.classpath(), content);
             var local = pack.open()) {
            var manager = new FallbackResourceManager(type, "yuanxian");
            manager.push(base);
            manager.push(local);
            try (var stream = manager.open(id)) { assertEquals(42, stream.read()); }
            Files.write(folder.resolve(path), new byte[]{12});
            try (var stream = manager.open(id)) { assertEquals(12, stream.read()); }
            Files.delete(folder.resolve(path));
            try (var stream = manager.open(id)) { assertEquals(42, stream.read()); }
            assertTrue(manager.listResources(id.getPath().split("/")[0], id::equals).containsKey(id));
        }
    }
}
