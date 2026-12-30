package com.example.yuanxian.forging.mineral;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.RandomSource;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class MineralFeatureTest {
    @BeforeAll static void prepare() {
        if (LoadingModList.get() == null) {
            LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        }
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test void aSmallVeinCannotBorrowDiagonalOrSeparatedOreForAMother() {
        var start = new BlockPos(-7, -40, -7);
        var host = Set.of(start, start.above(), start.east(), start.above().east(),
                start.south().west(), start.north(2));
        var vein = MineralFeature.connected(start, 6, RandomSource.create(72), host::contains);
        assertEquals(4, vein.size());
        assertEquals(4, new HashSet<>(vein).size());
        assertEquals(6, MineralFeature.connected(start, 6, RandomSource.create(73), p -> true).size());
        assertTrue(MineralFeature.connected(start, 6, RandomSource.create(74), p -> false).isEmpty());
    }

    @Test void evenNegativeChunkCoordinatesLeaveRoomToBuild() {
        for (int x = -32; x < 32; x++) for (int z = -32; z < 32; z++) {
            var point = new BlockPos(x, -41, z);
            assertEquals(Math.floorMod(x, 16) >= 2 && Math.floorMod(x, 16) <= 13
                    && Math.floorMod(z, 16) >= 2 && Math.floorMod(z, 16) <= 13, MineralFeature.rigFitsChunk(point));
        }
        assertTrue(MineralRules.get().strike_limit() > 0);
    }
}
