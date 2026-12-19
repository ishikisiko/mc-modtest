package com.example.yuanxian.resources;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Set;
import java.util.TreeMap;
import java.util.zip.ZipFile;

/** 一次启动只使用一份配套清单。普通 ZIP 条目和共享组均按游戏中的逻辑路径索引。 */
final class ContentBundle implements AutoCloseable {
    private static final List<String> SHARED = List.of("core", "world", "rules");
    private static final List<String> CLIENT = List.of("blocks", "art", "combat", "guide");
    private final List<ZipFile> archives = new ArrayList<>();
    private final List<PackedResourceStore> stores = new ArrayList<>();
    private final NavigableMap<String, PackedResourceStore.Source> index = new TreeMap<>();
    private final Map<String, Set<String>> namespaces = new HashMap<>();
    private int openPacks;
    private boolean closing;
    private boolean closed;

    static ContentBundle load(Path folder, Path jar, String version, boolean client) throws IOException {
        var result = new ContentBundle();
        try {
            Path manifest = folder.resolve("bundle.json");
            if (!Files.isRegularFile(manifest) || Files.size(manifest) > 65536) {
                throw new IOException("缺少有效的配套清单：" + manifest);
            }
            JsonObject root = JsonParser.parseString(Files.readString(manifest)).getAsJsonObject();
            if (root.get("schema").getAsInt() != 1 || !root.get("mod").getAsString().equals("yuanxian")
                    || !version.equals(root.get("version").getAsString())) {
                throw new IOException("配套清单与源仙 " + version + " 不匹配：" + manifest);
            }
            var parts = root.getAsJsonObject("parts");
            if (parts.size() != SHARED.size() + CLIENT.size()) throw new IOException("配套清单中分包数量错误");
            for (String name : SHARED) {
                Path file = name.equals("core") ? jar : folder.resolve(name + ".zip");
                verify(parts, name, "both", file);
                if (!name.equals("core")) result.add(file, false);
            }
            for (String name : CLIENT) {
                if (!parts.has(name)) throw new IOException("配套清单缺少 " + name);
                if (client) {
                    Path file = folder.resolve(name + ".zip");
                    verify(parts, name, "client", file);
                    result.add(file, true);
                }
            }
            return result;
        } catch (IOException | RuntimeException error) {
            try {
                result.close();
            } catch (IOException close) {
                error.addSuppressed(close);
            }
            if (error instanceof IOException io) throw io;
            throw new IOException("无法解析源仙配套清单或资源：" + folder, error);
        }
    }

    private static void verify(JsonObject parts, String name, String side, Path file) throws IOException {
        if (!Files.isRegularFile(file)) throw new IOException("缺少源仙配套文件：" + file);
        JsonObject part = parts.getAsJsonObject(name);
        if (part == null || !side.equals(part.get("side").getAsString())
                || Files.size(file) != part.get("bytes").getAsLong()
                || !sha256(file).equals(part.get("sha256").getAsString())) {
            throw new IOException("源仙配套文件与 bundle.json 不一致，请使用同一套文件：" + file);
        }
    }

    private static String sha256(Path file) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (var input = new DigestInputStream(Files.newInputStream(file), digest)) {
                input.transferTo(OutputStream.nullOutputStream());
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }

    private void add(Path file, boolean clientOnly) throws IOException {
        var zip = new ZipFile(file.toFile());
        archives.add(zip);
        PackedResourceStore.Source direct = key -> {
            var entry = zip.getEntry(key);
            return entry == null ? null : zip.getInputStream(entry);
        };
        var entries = zip.entries();
        var seen = new HashSet<String>();
        while (entries.hasMoreElements()) {
            var entry = entries.nextElement();
            if (entry.isDirectory()) continue;
            String path = entry.getName();
            if (!seen.add(path) || !PackedResourceStore.validPath(path)) {
                throw new IOException(file + " 中存在重复或无效路径：" + path);
            }
            if (!path.startsWith(PackedResourceStore.ROOT)) put(path, direct, clientOnly);
        }
        if (seen.contains(PackedResourceStore.ROOT + "manifest.json")) {
            var store = PackedResourceStore.load(direct);
            stores.add(store);
            PackedResourceStore.Source packed = store::open;
            for (String path : store.entries().keySet()) put(path, packed, clientOnly);
        }
    }

    private void put(String path, PackedResourceStore.Source source, boolean clientOnly) throws IOException {
        String[] fields = path.split("/", 3);
        if (fields.length != 3 || !(fields[0].equals("assets") || !clientOnly && fields[0].equals("data"))) {
            throw new IOException("资源不属于该安装端：" + path);
        }
        if (index.putIfAbsent(path, source) != null) throw new IOException("配套文件重复提供资源：" + path);
        namespaces.computeIfAbsent(fields[0], key -> new HashSet<>()).add(fields[1]);
    }

    Set<String> namespaces(String directory) {
        return namespaces.getOrDefault(directory, Set.of());
    }

    Iterable<String> paths(String prefix) {
        return index.subMap(prefix, true, prefix + '\uffff', false).navigableKeySet();
    }

    boolean contains(String path) {
        return index.containsKey(path);
    }

    InputStream open(String path) throws IOException {
        var source = index.get(path);
        return source == null ? null : source.open(path);
    }

    void clearCaches() {
        stores.forEach(PackedResourceStore::clearCache);
    }

    synchronized void retain() {
        if (closed) throw new IllegalStateException("源仙配套资源已关闭");
        openPacks++;
    }

    synchronized void release() throws IOException {
        if (openPacks == 0) throw new IllegalStateException("重复释放源仙配套资源");
        openPacks--;
        clearCaches();
        if (closing) close();
    }

    // 退出客户端时先发 GameShuttingDownEvent，内置服务器此时仍可能在保存或生成区块。
    // 最后一份游戏资源包关闭后再关 ZIP；普通 F3+T 和 /reload 只释放缓存。
    @Override public synchronized void close() throws IOException {
        closing = true;
        if (closed || openPacks != 0) return;
        closed = true;
        stores.forEach(PackedResourceStore::close);
        IOException failure = null;
        for (ZipFile archive : archives) {
            try {
                archive.close();
            } catch (IOException error) {
                if (failure == null) failure = error;
                else failure.addSuppressed(error);
            }
        }
        if (failure != null) throw failure;
    }
}
