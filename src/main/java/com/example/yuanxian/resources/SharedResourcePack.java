package com.example.yuanxian.resources;

import com.example.yuanxian.YuanxianMod;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.AbstractPackResources;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddPackFindersEvent;
import org.jetbrains.annotations.Nullable;

/** 共享组和外置配套资源使用同一层级；整合包作者只需提供要覆盖的标准资源。 */
@EventBusSubscriber(modid = YuanxianMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public final class SharedResourcePack extends AbstractPackResources {
    public enum Artwork {
        TREES("trees", "源仙树木"),
        GROUND("ground", "源仙地表"),
        WORKBLOCKS("workblocks", "源仙工作方块");

        private final ResourceLocation location;
        private final String title;

        Artwork(String folder, String title) {
            this.location = ResourceLocation.fromNamespaceAndPath(YuanxianMod.MOD_ID, "resourcepacks/" + folder);
            this.title = title;
        }

        public String id() { return "mod/" + location; }
    }
    private final PackedResourceStore store;
    private final PackType type;
    private final ContentBundle bundle;
    private boolean closed;

    public SharedResourcePack(PackLocationInfo location, PackType type, PackedResourceStore store) {
        this(location, type, store, BuiltinResources.bundle());
    }

    SharedResourcePack(PackLocationInfo location, PackType type, PackedResourceStore store, ContentBundle bundle) {
        super(location);
        this.type = type;
        this.store = store;
        this.bundle = bundle;
        if (bundle != null) bundle.retain();
    }

    private static SharedResourcePack create(PackLocationInfo location, PackType type) {
        try {
            return new SharedResourcePack(location, type, PackedResourceStore.classpath());
        } catch (IOException error) {
            throw new UncheckedIOException("无法打开当前共享构件资源", error);
        }
    }

    @SubscribeEvent public static void find(AddPackFindersEvent event) {
        PackType type = event.getPackType();
        if (type == PackType.CLIENT_RESOURCES) {
            for (var pack : Artwork.values()) {
                event.addPackFinders(pack.location, type, Component.literal(pack.title),
                        PackSource.BUILT_IN, false, Pack.Position.BOTTOM);
            }
        }
        event.addRepositorySource(consumer -> {
            var location = location("shared_resources", "源仙配套资源");
            Pack pack = Pack.readMetaAndCreate(location, new Pack.ResourcesSupplier() {
                @Override public PackResources openPrimary(PackLocationInfo info) { return create(info, type); }
                @Override public PackResources openFull(PackLocationInfo info, Pack.Metadata metadata) { return create(info, type); }
            }, type, new PackSelectionConfig(true, Pack.Position.BOTTOM, true));
            if (pack == null) throw new IllegalStateException("共享构件资源包元数据错误");
            consumer.accept(pack.hidden());

            String name = type == PackType.SERVER_DATA ? "tuning" : "appearance";
            Path folder = BuiltinResources.config().resolve(name);
            if (Files.isDirectory(folder.resolve(type.getDirectory()))) {
                consumer.accept(overrides(type, name, folder));
            }
        });
    }

    private static PackLocationInfo location(String name, String title) {
        return new PackLocationInfo("yuanxian/" + name, Component.literal(title), PackSource.BUILT_IN, Optional.empty());
    }

    static Pack overrides(PackType type, String name, Path folder) {
        var location = location(name, type == PackType.SERVER_DATA ? "源仙玩法调整" : "源仙外观调整");
        var supplier = new PathPackResources.PathResourcesSupplier(folder) {
            @Override public PackResources openPrimary(PackLocationInfo info) {
                return new PathPackResources(info, folder) {
                    @Override public IoSupplier<InputStream> getRootResource(String... path) {
                        var source = super.getRootResource(path);
                        return source != null ? source : metadata(type, path);
                    }
                };
            }
        };
        Pack pack = Pack.readMetaAndCreate(location, supplier, type, new PackSelectionConfig(true, Pack.Position.TOP, false));
        if (pack == null) throw new IllegalStateException("源仙自定义资源包元数据错误：" + folder);
        return pack.hidden();
    }

    private static @Nullable IoSupplier<InputStream> metadata(PackType type, String... path) {
        if (path.length != 1 || !path[0].equals("pack.mcmeta")) return null;
        int format = SharedConstants.getCurrentVersion().getPackVersion(type);
        byte[] value = ("{\"pack\":{\"pack_format\":" + format + ",\"description\":\"源仙\"}}").getBytes(StandardCharsets.UTF_8);
        return () -> new ByteArrayInputStream(value);
    }

    @Override public @Nullable IoSupplier<InputStream> getRootResource(String... path) {
        return metadata(type, path);
    }

    @Override public @Nullable IoSupplier<InputStream> getResource(PackType requested, ResourceLocation name) {
        if (requested != type) return null;
        String path = type.getDirectory() + "/" + name.getNamespace() + "/" + name.getPath();
        if (store.contains(path)) return () -> store.open(path);
        if (bundle != null && bundle.contains(path)) return () -> bundle.open(path);
        return name.getNamespace().equals("yuanxian") ? ComponentResources.of(type).get(name.getPath()) : null;
    }

    @Override public void listResources(PackType requested, String namespace, String prefix, ResourceOutput output) {
        if (requested != type) return;
        if (namespace.equals("yuanxian")) ComponentResources.of(type).list(prefix, output);
        String root = type.getDirectory() + "/" + namespace + "/";
        String start = prefix.isEmpty() ? root : root + prefix + "/";
        for (String path : store.entries().keySet()) {
            if (path.startsWith(start)) {
                var id = ResourceLocation.fromNamespaceAndPath(namespace, path.substring(root.length()));
                output.accept(id, () -> store.open(path));
            }
        }
        if (bundle == null) return;
        for (String path : bundle.paths(start)) {
            var id = ResourceLocation.fromNamespaceAndPath(namespace, path.substring(root.length()));
            output.accept(id, () -> bundle.open(path));
        }
    }

    @Override public Set<String> getNamespaces(PackType requested) {
        if (requested != type) return Set.of();
        if (bundle == null) return Set.of("yuanxian");
        var namespaces = new HashSet<>(bundle.namespaces(type.getDirectory()));
        namespaces.add("yuanxian");
        return namespaces;
    }

    @Override public boolean isHidden() { return true; }

    @Override public synchronized void close() {
        if (closed) return;
        closed = true;
        store.close();
        try {
            if (bundle != null) bundle.release();
        } catch (IOException error) {
            org.slf4j.LoggerFactory.getLogger(SharedResourcePack.class).warn("释放源仙配套资源失败", error);
        }
    }
}
