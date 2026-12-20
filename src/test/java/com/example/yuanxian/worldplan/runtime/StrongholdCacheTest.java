package com.example.yuanxian.worldplan.runtime;

import net.minecraft.SharedConstants;
import net.minecraft.core.HolderSet;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

import static org.junit.jupiter.api.Assertions.*;

class StrongholdCacheTest {
    private static final List<ChunkPos> RINGS = List.of(new ChunkPos(-151, 89), new ChunkPos(210, -50));

    @BeforeAll static void bootstrap() {
        if (LoadingModList.get() == null) {
            LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        }
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test void savedRingsRetainOrderAndSkipScheduling() {
        var snapshot = StrongholdCache.Snapshot.capture("same", RINGS);
        var nbt = StrongholdCache.Snapshot.CODEC.encodeStart(NbtOps.INSTANCE, snapshot).getOrThrow();
        var cache = new StrongholdCache();
        cache.restore(Optional.of(StrongholdCache.Snapshot.CODEC.parse(NbtOps.INSTANCE, nbt).getOrThrow()));
        assertEquals(RINGS, cache.positions("same", 2, () -> fail("unexpected biome search")).join());
        assertFalse(snapshot.matches("same", 1));
        assertFalse(new StrongholdCache.Snapshot(snapshot.checksum(), snapshot.chunks().reversed()).matches("same", 2));
    }

    @Test void changedInputsInvalidateTheSnapshot() {
        var placement = new ConcentricRingsStructurePlacement(32, 3, 2, HolderSet.empty());
        String key = StrongholdCache.key("terrain", 7, placement);
        assertNotNull(key);
        assertNotEquals(key, StrongholdCache.key("terrain", 8, placement));
        assertNotEquals(key, StrongholdCache.key("changed", 7, placement));
        assertNotEquals(key, StrongholdCache.key("terrain", 7,
                new ConcentricRingsStructurePlacement(32, 4, 2, HolderSet.empty())));
        var cache = new StrongholdCache();
        cache.restore(Optional.of(StrongholdCache.Snapshot.capture(key, RINGS)));
        var search = new CompletableFuture<List<ChunkPos>>();
        var result = cache.positions("updated", 2, () -> search);
        assertTrue(cache.snapshot().isEmpty());
        search.complete(RINGS.reversed());
        assertEquals(RINGS.reversed(), result.join());
        assertTrue(cache.snapshot().orElseThrow().matches("updated", 2));
    }

    @Test void searchWorkersDrainWithoutRetainingTheExecutorOrSavingFailures() {
        var cache = new StrongholdCache();
        Executor fallback = Runnable::run;
        var caller = Thread.currentThread();
        var result = cache.positions("key", 2, () -> CompletableFuture.supplyAsync(() -> {
            assertNotSame(caller, Thread.currentThread());
            return RINGS;
        }, cache.executor(fallback)));
        assertSame(fallback, cache.executor(fallback));
        assertEquals(RINGS, result.join());
        assertThrows(IllegalStateException.class, () -> cache.positions("other", 2, () -> {
            throw new IllegalStateException("scheduling failed");
        }));
        assertSame(fallback, cache.executor(fallback));
        assertTrue(cache.snapshot().isEmpty());
        cache.positions("other", 2, () -> CompletableFuture.completedFuture(List.of(RINGS.getFirst()))).join();
        assertTrue(cache.snapshot().isEmpty());
    }
}
