package com.example.yuanxian.resources;

import com.example.yuanxian.sim.data.SimResources;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.GameShuttingDownEvent;
import org.slf4j.LoggerFactory;

/** 供注册、结构摘要和离线计算读取配套原件。允许覆盖的资源由游戏 ResourceManager 读取。 */
public final class BuiltinResources {
    private static volatile ContentBundle bundle;

    public static void initialize(ModContainer mod) {
        var info = mod.getModInfo();
        var file = info.getOwningFile().getFile();
        if (!Files.isRegularFile(file.findResource("META-INF", "yuanxian-split.json"))) return;
        Path folder = config().resolve("content");
        try {
            var loaded = mount(folder, file.getFilePath(), info.getVersion().toString(), FMLEnvironment.dist.isClient());
            NeoForge.EVENT_BUS.addListener((GameShuttingDownEvent event) -> {
                try {
                    loaded.close();
                } catch (IOException error) {
                    LoggerFactory.getLogger(BuiltinResources.class).warn("关闭源仙配套资源失败", error);
                }
            });
            LoggerFactory.getLogger(BuiltinResources.class).info("已校验源仙配套内容：{}，{}", folder, FMLEnvironment.dist);
        } catch (IOException error) {
            throw new UncheckedIOException(error.getMessage(), error);
        }
    }

    static ContentBundle mount(Path folder, Path jar, String version, boolean client) throws IOException {
        var loaded = ContentBundle.load(folder, jar, version, client);
        bundle = loaded;
        SimResources.bind(BuiltinResources::open, loaded::paths);
        return loaded;
    }

    static Path config() {
        return FMLPaths.CONFIGDIR.get().resolve("yuanxian");
    }

    static ContentBundle bundle() {
        return bundle;
    }

    public static InputStream open(String path) throws IOException {
        String key = path.startsWith("/") ? path.substring(1) : path;
        if (!PackedResourceStore.validPath(key)) throw new IOException("非法内置资源路径：" + path);
        if (bundle != null && bundle.contains(key)) return bundle.open(key);
        InputStream direct = BuiltinResources.class.getResourceAsStream("/" + key);
        return direct != null ? direct : Holder.STORE.open(key);
    }

    private static final class Holder {
        static final PackedResourceStore STORE = load();

        private static PackedResourceStore load() {
            try {
                return PackedResourceStore.classpath();
            } catch (IOException error) {
                throw new UncheckedIOException("无法读取当前共享资源", error);
            }
        }
    }

    private BuiltinResources() {}
}
