package com.example.yuanxian.resources;

import java.io.IOException;
import java.io.InputStream;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

/** 客户端模型和二进制特效按当前资源包顺序读取。离线渲染仍能直接读取内置文件。 */
public final class AppearanceResources {
    private static volatile ResourceManager manager;

    public static void bind(ResourceManager resources) {
        manager = resources;
    }

    public static InputStream open(String path) throws IOException {
        String key = path.startsWith("/") ? path.substring(1) : path;
        if (!key.startsWith("assets/yuanxian/") || !PackedResourceStore.validPath(key)) {
            throw new IOException("非法源仙外观路径：" + path);
        }
        ResourceManager current = manager;
        if (current != null) {
            var id = ResourceLocation.fromNamespaceAndPath("yuanxian", key.substring("assets/yuanxian/".length()));
            var resource = current.getResource(id);
            if (resource.isPresent()) return resource.get().open();
        }
        return BuiltinResources.open(key);
    }

    private AppearanceResources() {}
}
