package com.example.yuanxian.regiongen;

import com.example.yuanxian.orchard.OrchardSanctuary;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;

/** 在洞穴雕刻后按区块整地，随后为本体保留装饰净空的原生结构。 */
public interface GradedPiece {
    static boolean handles(Structure structure) {
        return structure instanceof BayTerracesStructure || structure instanceof OrchardSanctuary;
    }

    BoundingBox getBoundingBox();

    default BoundingBox ownedBounds(BoundingBox box, ChunkPos chunk) {
        var bounds = getBoundingBox();
        int minX = Math.max(box.minX(), Math.max(chunk.getMinBlockX(), bounds.minX()));
        int maxX = Math.min(box.maxX(), Math.min(chunk.getMaxBlockX(), bounds.maxX()));
        int minZ = Math.max(box.minZ(), Math.max(chunk.getMinBlockZ(), bounds.minZ()));
        int maxZ = Math.min(box.maxZ(), Math.min(chunk.getMaxBlockZ(), bounds.maxZ()));
        return minX > maxX || minZ > maxZ ? null : new BoundingBox(minX, box.minY(), minZ, maxX, box.maxY(), maxZ);
    }

    void prepareTerrain(WorldGenLevel level, ChunkGenerator generator, ChunkAccess chunk);
    BayTerracesGuard.Reservation reservation();
}
