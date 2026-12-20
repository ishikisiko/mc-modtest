package com.example.yuanxian.worldplan.runtime;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.slf4j.LoggerFactory;

/** 只用于开服时给缺位矿场补选新地块。此时 ChunkMap 仍在构造，不可向它请求区块。 */
final class UnexploredChunks implements Predicate<BoundingBox> {
    private final Path directory;
    private final Map<Path, IntBuffer> headers = new HashMap<>();

    UnexploredChunks(Path directory) {
        this.directory = directory;
    }

    static Predicate<BoundingBox> overworld() {
        var server = ServerLifecycleHooks.getCurrentServer();
        if (server == null || !server.getWorldData().worldGenOptions().generateStructures()) return box -> false;
        return new UnexploredChunks(server.getWorldPath(LevelResource.ROOT).resolve("region"));
    }

    @Override public boolean test(BoundingBox bounds) {
        var first = new ChunkPos(bounds.minX() >> 4, bounds.minZ() >> 4);
        var last = new ChunkPos(bounds.maxX() >> 4, bounds.maxZ() >> 4);
        return ChunkPos.rangeClosed(first, last).allMatch(this::unused);
    }

    private boolean unused(ChunkPos chunk) {
        Path file = directory.resolve("r." + chunk.getRegionX() + "." + chunk.getRegionZ() + ".mca");
        var offsets = headers.computeIfAbsent(file, UnexploredChunks::readOffsets);
        int index = chunk.getRegionLocalX() + chunk.getRegionLocalZ() * ChunkPos.REGION_SIZE;
        return index < offsets.limit() && offsets.get(index) == 0;
    }

    // 只读 Anvil 首扇区的区块位置表。任何已有记录都避开，包括部分生成的区块。
    private static IntBuffer readOffsets(Path file) {
        int count = ChunkPos.REGION_SIZE * ChunkPos.REGION_SIZE;
        try (var stream = Files.newInputStream(file)) {
            byte[] header = stream.readNBytes(count * Integer.BYTES);
            if (header.length != count * Integer.BYTES) throw new IOException("区块位置表不完整");
            return ByteBuffer.wrap(header).asIntBuffer();
        } catch (NoSuchFileException absent) {
            return IntBuffer.allocate(count);
        } catch (IOException error) {
            LoggerFactory.getLogger(UnexploredChunks.class).warn("无法核对区块位置，跳过该区域：{}", file, error);
            return IntBuffer.allocate(0);
        }
    }
}
