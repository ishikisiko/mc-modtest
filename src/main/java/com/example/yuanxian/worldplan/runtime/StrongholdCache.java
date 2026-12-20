package com.example.yuanxian.worldplan.runtime;

import com.example.yuanxian.worldplan.WorldPlanRules;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterList;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

/** 仅保存本世界已算完的原版要塞环。坐标顺序与原版找眼、定位、生成共用的列表一致。 */
public final class StrongholdCache {
    private static final Logger LOG = LoggerFactory.getLogger(StrongholdCache.class);

    record Snapshot(String checksum, List<Long> chunks) {
        static final Codec<Snapshot> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("checksum").forGetter(Snapshot::checksum),
                Codec.LONG.listOf(1, 4095).fieldOf("chunks").forGetter(Snapshot::chunks)
        ).apply(i, Snapshot::new));

        Snapshot {
            chunks = List.copyOf(chunks);
        }

        static Snapshot capture(String key, List<ChunkPos> positions) {
            var chunks = positions.stream().map(ChunkPos::toLong).toList();
            return new Snapshot(WorldPlanRules.sha256(key + chunks), chunks);
        }

        boolean matches(String key, int count) {
            return chunks.size() == count && checksum.equals(WorldPlanRules.sha256(key + chunks));
        }
    }

    private volatile Snapshot saved;
    private String terrainKey;
    private final ThreadLocal<Executor> scheduling = new ThreadLocal<>();

    void restore(Optional<Snapshot> snapshot) { saved = snapshot.orElse(null); }
    Optional<Snapshot> snapshot() { return Optional.ofNullable(saved); }

    /** 同名数据包可以改写噪声和洞穴群系，不能只按种子或包名复用。 */
    void bind(String surface, BiomeSource delegate, NoiseGeneratorSettings settings) {
        terrainKey = null;
        var server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        try {
            var registries = server.registryAccess();
            var ops = registries.createSerializationContext(JsonOps.INSTANCE);
            var input = new JsonObject();
            input.addProperty("surface", surface);
            input.add("source", BiomeSource.CODEC.encodeStart(ops, delegate).getOrThrow());
            input.add("settings", NoiseGeneratorSettings.DIRECT_CODEC.encodeStart(ops, settings).getOrThrow());
            input.add("noise", definitions(ops, registries.registryOrThrow(Registries.NOISE), NormalNoise.NoiseParameters.DIRECT_CODEC));
            input.add("density", definitions(ops, registries.registryOrThrow(Registries.DENSITY_FUNCTION), DensityFunction.DIRECT_CODEC));
            input.add("biomes", definitions(ops, registries.registryOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST),
                    MultiNoiseBiomeSourceParameterList.DIRECT_CODEC));
            terrainKey = WorldPlanRules.sha256(WorldPlanRules.canonical(input));
        } catch (RuntimeException error) {
            LOG.warn("无法确认地形输入，本次按原版规则重新计算要塞位置", error);
        }
    }

    private static <T> JsonObject definitions(DynamicOps<JsonElement> ops, Registry<T> registry, Codec<T> codec) {
        var result = new JsonObject();
        registry.entrySet().forEach(e -> result.add(e.getKey().location().toString(),
                codec.encodeStart(ops, e.getValue()).getOrThrow()));
        return result;
    }

    static String key(String terrain, long seed, ConcentricRingsStructurePlacement placement) {
        if (terrain == null || placement.count() == 0) return null;
        var preferred = new ArrayList<String>();
        for (var biome : placement.preferredBiomes()) {
            var id = biome.unwrapKey();
            if (id.isEmpty()) return null;
            preferred.add(id.get().location().toString());
        }
        preferred.sort(String::compareTo);
        return "strongholds/1:" + terrain + ":" + seed + ":" + placement.distance() + ":"
                + placement.spread() + ":" + placement.count() + ":" + preferred;
    }

    public Executor executor(Executor fallback) {
        var current = scheduling.get();
        return current == null ? fallback : current;
    }

    public CompletableFuture<List<ChunkPos>> positions(long seed, ConcentricRingsStructurePlacement placement,
                                                       Supplier<CompletableFuture<List<ChunkPos>>> vanilla) {
        return positions(key(terrainKey, seed, placement), placement.count(), vanilla);
    }

    CompletableFuture<List<ChunkPos>> positions(String key, int count, Supplier<CompletableFuture<List<ChunkPos>>> vanilla) {
        var snapshot = saved;
        if (key != null && snapshot != null && snapshot.matches(key, count)) {
            LOG.info("复用存档中的 {} 个要塞位置", snapshot.chunks().size());
            return CompletableFuture.completedFuture(snapshot.chunks().stream().map(ChunkPos::new).toList());
        }
        saved = null;
        // 原版在调用线程分配每个候选的随机源，再提交独立搜索。不要占满维度启动也要用的 Worker-Main。
        int parallelism = Math.clamp(Runtime.getRuntime().availableProcessors() - 1, 1, 6);
        var pool = Executors.newFixedThreadPool(parallelism, Thread.ofPlatform().daemon().name("Yuanxian-Stronghold-", 1).factory());
        long start = System.nanoTime();
        scheduling.set(pool);
        try {
            return vanilla.get().thenApply(result -> {
                if (key != null && result.size() == count) saved = Snapshot.capture(key, result);
                LOG.info("要塞定位完成：{} 处，{} 线程，{} ms", result.size(), parallelism, (System.nanoTime() - start) / 1_000_000);
                return result;
            });
        } finally {
            scheduling.remove();
            pool.shutdown(); // 已提交的任务照常跑完，不在创建维度时等待。
        }
    }
}
