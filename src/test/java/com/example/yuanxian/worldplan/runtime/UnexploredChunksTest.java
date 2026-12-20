package com.example.yuanxian.worldplan.runtime;

import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class UnexploredChunksTest {
    @Test void oneExistingChunkBlocksConstructionEvenAcrossRegionBoundaries(@TempDir Path terrain) throws Exception {
        var header = ByteBuffer.allocate(ChunkPos.REGION_SIZE * ChunkPos.REGION_SIZE * Integer.BYTES);
        header.putInt((ChunkPos.REGION_SIZE - 1) * Integer.BYTES, 0x201);
        var region = terrain.resolve("r.-1.0.mca");
        Files.write(region, header.array());
        var unused = new UnexploredChunks(terrain);
        assertFalse(unused.test(new BoundingBox(-1, -50, 0, 30, 40, 18)));
        assertTrue(unused.test(new BoundingBox(-31, -50, 16, 30, 40, 31)));
        assertArrayEquals(header.array(), Files.readAllBytes(region));
        assertFalse(Files.exists(terrain.resolve("r.0.0.mca")));
    }
}
