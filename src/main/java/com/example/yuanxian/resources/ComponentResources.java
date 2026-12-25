package com.example.yuanxian.resources;

import com.example.yuanxian.manor.ArchitectureCatalog;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.IoSupplier;

/** 只提供原版按注册名查找的入口。所有造型、朝向及物品变体都由总目录处理。 */
final class ComponentResources {
    private static final IoSupplier<InputStream> DROP = json("""
            {"type":"minecraft:block","pools":[{"rolls":1,"entries":[
              {"type":"minecraft:dynamic","name":"yuanxian:architecture"}
            ]}]}
            """);
    private final Map<String, IoSupplier<InputStream>> files;

    private ComponentResources(PackType type) {
        var result = new HashMap<String, IoSupplier<InputStream>>();
        for (String id : ArchitectureCatalog.get().ids()) {
            if (type == PackType.SERVER_DATA) {
                result.put("loot_table/blocks/" + id + ".json", DROP);
            } else {
                String model = "yuanxian:block/" + id;
                result.put("blockstates/" + id + ".json", json("{\"variants\":{\"\":{\"model\":\"" + model + "\"}}}"));
                result.put("models/block/" + id + ".json", json("""
                        {"parent":"minecraft:block/block","loader":"yuanxian:architecture","bank":"%s"}
                        """.formatted(id)));
                result.put("models/item/" + id + ".json", json("{\"parent\":\"" + model + "\"}"));
            }
        }
        files = Map.copyOf(result);
    }

    private static final class Client { static final ComponentResources FILES = new ComponentResources(PackType.CLIENT_RESOURCES); }
    private static final class Server { static final ComponentResources FILES = new ComponentResources(PackType.SERVER_DATA); }

    static ComponentResources of(PackType type) {
        return type == PackType.CLIENT_RESOURCES ? Client.FILES : Server.FILES;
    }

    private static IoSupplier<InputStream> json(String text) {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        return () -> new ByteArrayInputStream(bytes);
    }

    IoSupplier<InputStream> get(String path) { return files.get(path); }

    void list(String prefix, PackResources.ResourceOutput output) {
        String start = prefix.isEmpty() ? "" : prefix + "/";
        files.forEach((path, source) -> {
            if (path.startsWith(start)) output.accept(ResourceLocation.fromNamespaceAndPath("yuanxian", path), source);
        });
    }
}
