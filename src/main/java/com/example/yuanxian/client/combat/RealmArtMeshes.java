package com.example.yuanxian.client.combat;

import com.example.yuanxian.resources.AppearanceResources;
import com.example.yuanxian.combat.art.RealmArtTimeline;
import com.mojang.logging.LogUtils;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;

/** Packed, tick-aligned geometry. The cache bounds decompressed assets across long sessions. */
final class RealmArtMeshes {
    private static final Logger LOG = LogUtils.getLogger();
    private static final int CACHE_BYTES = 64 * 1024 * 1024;
    private static final Map<ResourceLocation, Mesh> CACHE = new LinkedHashMap<>(16, .75F, true);
    private static final int TRIANGLE_BYTES = 30;
    private static final int BEAM_BYTES = 22;
    private static final int SPRITE_BYTES = 13;
    private static int cacheSize;

    record Frame(int triangles, int beams, int sprites, ByteBuffer geometry) {
        int beamOffset() { return triangles * TRIANGLE_BYTES; }
        int spriteOffset() { return beamOffset() + beams * BEAM_BYTES; }
    }
    record Mesh(List<List<Frame>> phases, int bytes) {}

    private RealmArtMeshes() {}

    static void clear() {
        CACHE.clear();
        cacheSize = 0;
    }

    static Mesh get(RealmArtTimeline art) {
        Mesh cached = CACHE.get(art.id());
        if (cached != null) return cached;
        Mesh loaded;
        try {
            loaded = read(art);
        } catch (IOException e) {
            LOG.error("无法读取绝技特效 {}", art.id(), e);
            loaded = new Mesh(List.of(), 0);
        }
        while (!CACHE.isEmpty() && (cacheSize + loaded.bytes() > CACHE_BYTES || CACHE.size() >= 24)) {
            var oldest = CACHE.entrySet().iterator();
            cacheSize -= oldest.next().getValue().bytes();
            oldest.remove();
        }
        CACHE.put(art.id(), loaded);
        cacheSize += loaded.bytes();
        return loaded;
    }

    private static Mesh read(RealmArtTimeline art) throws IOException {
        String path = "/assets/yuanxian/realm_art_fx/" + art.id().getPath() + ".rfx";
        return read(path, art.phases().size());
    }

    static List<Frame> implement(ResourceLocation id) throws IOException {
        return read("assets/yuanxian/implement_fx/" + id.getPath() + ".rfx", 1).phases().getFirst();
    }

    private static Mesh read(String path, int expectedPhases) throws IOException {
        try (var source = AppearanceResources.open(path)) {
            if (source == null) throw new IOException("Missing " + path);
            try (var in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(source)))) {
                if (in.readInt() != 0x59585232) throw new IOException("Invalid mesh header");
                int count = in.readUnsignedByte();
                if (count != expectedPhases) throw new IOException("Invalid phase count");
                var phases = new java.util.ArrayList<List<Frame>>();
                int bytes = 0;
                for (int i = 0; i < count; i++) {
                    int samples = in.readUnsignedByte();
                    if (samples < 2 || samples > 42) throw new IOException("Invalid sample count");
                    var frames = new java.util.ArrayList<Frame>();
                    for (int j = 0; j < samples; j++) {
                        int triangles = in.readUnsignedShort(), beams = in.readUnsignedShort(), sprites = in.readUnsignedShort();
                        if (triangles > 780 || beams > 1024 || sprites > 180) throw new IOException("Oversized FX frame");
                        int size = triangles * TRIANGLE_BYTES + beams * BEAM_BYTES + sprites * SPRITE_BYTES;
                        byte[] geometry = in.readNBytes(size);
                        if (geometry.length != size) throw new IOException("Truncated FX frame");
                        frames.add(new Frame(triangles, beams, sprites, ByteBuffer.wrap(geometry).asReadOnlyBuffer()));
                        bytes += size;
                    }
                    phases.add(List.copyOf(frames));
                }
                if (in.read() != -1) throw new IOException("Unexpected FX data");
                return new Mesh(List.copyOf(phases), bytes);
            }
        }
    }
}
