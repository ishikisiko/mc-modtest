package com.example.yuanxian.resources;

import com.example.yuanxian.alchemy.AlchemyRules;
import com.example.yuanxian.combat.art.ArtDefinition;
import com.example.yuanxian.entity.flight.FlyingSwordRules;
import com.example.yuanxian.forging.ForgingRules;
import com.example.yuanxian.kitchen.KitchenRules;
import com.example.yuanxian.manor.ArchitectureCatalog;
import com.example.yuanxian.sect.SectBlueprint;
import com.example.yuanxian.sim.commerce.SupplyRules;
import com.example.yuanxian.sim.fate.NpcFatePool;
import com.example.yuanxian.worldplan.roads.RoadRules;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.StreamSupport;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.PackSource;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** 由 yxBundleTest 在独立进程里执行，测试路径只有成品核心，没有源码资源目录。 */
class InstalledBundleTest {
    @Test void bothSidesUseTheActualInstallation() throws Exception {
        if (LoadingModList.get() == null) LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        Path root = Path.of(System.getProperty("yuanxian.bundle"));
        String version = System.getProperty("yuanxian.bundleVersion");
        Path jar = root.resolve("mods/yuanxian-" + version + ".jar");
        Path folder = root.resolve("config/yuanxian/content");
        assertEquals(jar, Path.of(BuiltinResources.class.getProtectionDomain().getCodeSource().getLocation().toURI()));
        assertNull(getClass().getResource(AlchemyRules.RESOURCE));
        try (var server = BuiltinResources.mount(folder, jar, version, false)) {
            assertNotNull(RoadRules.load());
            assertFalse(SectBlueprint.all().isEmpty());
            assertFalse(AlchemyRules.get().recipes().isEmpty());
            assertFalse(ArtDefinition.all().isEmpty());
            assertFalse(ForgingRules.get().recipes().isEmpty());
            assertFalse(KitchenRules.get().meals.isEmpty());
            assertFalse(FlyingSwordRules.get().swords().isEmpty());
            assertFalse(SupplyRules.get().allGoods().isEmpty());
            assertFalse(NpcFatePool.bundled().entries().isEmpty());
            readOne(server, "data/yuanxian/structure/province_capitals/", ".nbt");
            assertFalse(server.paths("assets/yuanxian/blockstates/").iterator().hasNext());
            try (var ordinary = BuiltinResources.open("data/yuanxian/loot_table/blocks/alchemy_array_casing.json")) {
                assertNotNull(ordinary);
                assertTrue(ordinary.read() >= 0);
            }
            assertFalse(ArchitectureCatalog.get().ids().isEmpty());
            readComponent(PackType.SERVER_DATA, "loot_table/blocks/");
        }
        try (var client = BuiltinResources.mount(folder, jar, version, true)) {
            readOne(client, "assets/yuanxian/models/block/", ".json");
            readOne(client, "assets/yuanxian/models/equipment/forging/", ".obj");
            readOne(client, "assets/yuanxian/realm_art_fx/", ".rfx");
            readOne(client, "assets/yuanxian/realm_art_fx/", ".scene");
            readOne(client, "assets/yuanxian/guides/", ".md");
            // 菜单字体和图标在类初始化时读取，缺一个文件按 H 就会崩溃。
            for (String name : List.of("Sprites", "Glyphs"))
                Class.forName("com.example.yuanxian.client.hmenu." + name);
            client.clearCaches();
            readOne(client, "assets/yuanxian/blockstates/", ".json");
            readComponent(PackType.CLIENT_RESOURCES, "blockstates/");
            readComponent(PackType.CLIENT_RESOURCES, "models/block/");
            readComponent(PackType.CLIENT_RESOURCES, "models/item/");
        }
    }

    private static void readComponent(PackType type, String prefix) throws IOException {
        var location = new PackLocationInfo("test/installed", Component.literal("构件目录"),
                PackSource.BUILT_IN, Optional.empty());
        var catalog = ArchitectureCatalog.get();
        String id = catalog.ids().stream().filter(name -> !catalog.fixed(name)).findFirst().orElseThrow();
        var key = ResourceLocation.fromNamespaceAndPath("yuanxian", prefix + id + ".json");
        try (var pack = new SharedResourcePack(location, type, PackedResourceStore.classpath())) {
            var source = pack.getResource(type, key);
            assertNotNull(source, key::toString);
            try (var stream = source.get()) {
                assertTrue(stream.read() >= 0, key::toString);
            }
        }
    }

    private static void readOne(ContentBundle bundle, String prefix, String suffix) throws IOException {
        String name = StreamSupport.stream(bundle.paths(prefix).spliterator(), false)
                .filter(n -> n.endsWith(suffix)).findFirst().orElseThrow();
        try (var stream = BuiltinResources.open(name)) {
            assertNotNull(stream, name);
            assertTrue(stream.read() >= 0, name);
        }
    }
}
