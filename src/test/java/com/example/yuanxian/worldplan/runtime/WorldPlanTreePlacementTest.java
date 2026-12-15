package com.example.yuanxian.worldplan.runtime;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class WorldPlanTreePlacementTest {
    @BeforeAll static void bootstrap() {
        if (LoadingModList.get() == null) {
            LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        }
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test void rootOrCanopyEnteringTheReservationSkipsTheWholeTree() {
        var trunk = new BlockPos(15, 75, 3);
        var root = trunk.below();
        var leaf = trunk.east().above(4);
        var batch = new WorldPlanTreePlacement.Batch();
        batch.add(root, Blocks.DIRT.defaultBlockState(), 19, 512);
        batch.add(trunk, Blocks.OAK_LOG.defaultBlockState(), 19, 512);
        batch.add(leaf, Blocks.OAK_LEAVES.defaultBlockState(), 19, 512);
        for (var blocked : List.of(root, trunk, leaf)) {
            var committed = new ArrayList<WorldPlanTreePlacement.Write>();
            assertFalse(batch.replay(pos -> !pos.equals(blocked), committed::add));
            assertTrue(committed.isEmpty(), "blocked " + blocked + " left a partial tree");
        }
    }

    @Test void successfulTreeReadsItsStagedBlocksAndKeepsVanillaWriteOrder() {
        var root = new BlockPos.MutableBlockPos(15, 74, 3);
        var batch = new WorldPlanTreePlacement.Batch();
        batch.add(root, Blocks.DIRT.defaultBlockState(), 19, 512);
        BlockPos leaf = root.move(1, 5, 0).immutable();
        batch.add(leaf, Blocks.OAK_LEAVES.defaultBlockState(), 19, 512);
        batch.add(leaf, Blocks.FLOWERING_AZALEA_LEAVES.defaultBlockState(), 19, 512);
        assertSame(Blocks.DIRT.defaultBlockState(), batch.stateAt(new BlockPos(15, 74, 3)));
        assertSame(Blocks.FLOWERING_AZALEA_LEAVES.defaultBlockState(), batch.stateAt(leaf));
        assertNull(batch.stateAt(leaf.east()));
        var committed = new ArrayList<WorldPlanTreePlacement.Write>();
        assertTrue(batch.replay(pos -> true, committed::add));
        assertEquals(List.of(new BlockPos(15, 74, 3), leaf, leaf), committed.stream().map(WorldPlanTreePlacement.Write::pos).toList());
        assertSame(Blocks.OAK_LEAVES.defaultBlockState(), committed.get(1).state());
        assertSame(Blocks.FLOWERING_AZALEA_LEAVES.defaultBlockState(), committed.get(2).state());
    }
}
