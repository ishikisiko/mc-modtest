package com.example.yuanxian.housing;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;

/** 每次传送或施工独占一组区块票。离岛和施工同时进行时不会提前撤掉对方的票。 */
final class ChunkLease implements AutoCloseable {
    private static final TicketType<UUID> TYPE = TicketType.create("yuanxian_housing", UUID::compareTo);
    private final ServerLevel level;
    private final UUID id = UUID.randomUUID();
    private final List<ChunkPos> chunks = new ArrayList<>();

    ChunkLease(ServerLevel level, BlockPos min, BlockPos max) {
        this.level = level;
        try {
            for (int z = min.getZ() >> 4; z <= max.getZ() >> 4; z++) {
                for (int x = min.getX() >> 4; x <= max.getX() >> 4; x++) {
                    var chunk = new ChunkPos(x, z);
                    level.getChunkSource().addRegionTicket(TYPE, chunk, 2, id);
                    chunks.add(chunk);
                }
            }
        } catch (RuntimeException failure) {
            close();
            throw failure;
        }
    }

    boolean ready() {
        for (var chunk : chunks) {
            if (level.getChunkSource().getChunkNow(chunk.x, chunk.z) == null) return false;
        }
        return true;
    }

    boolean empty() {
        for (var chunk : chunks) {
            var loaded = level.getChunkSource().getChunkNow(chunk.x, chunk.z);
            if (loaded == null) return false;
            for (var section : loaded.getSections()) if (!section.hasOnlyAir()) return false;
        }
        return true;
    }

    @Override public void close() {
        for (var chunk : chunks) level.getChunkSource().removeRegionTicket(TYPE, chunk, 2, id);
        chunks.clear();
    }
}
