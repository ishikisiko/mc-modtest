package com.example.yuanxian.worldplan.mine;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectList;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.structure.pools.JigsawJunction;

/**
 * 单个候选的地下勘测。复用原版插值单元与含水层，不建区块。
 * 噪声设置保留完整高度供含水层查地表，只展开需要核对的地下单元。
 */
final class CavernTerrain {
    static final byte AIR = 0, SOLID = 1, FLUID = 2;
    private final RandomState state;
    private final NoiseGeneratorSettings settings;
    private final Aquifer.FluidPicker fluids;
    private final int bottom, height;
    private final Long2ObjectOpenHashMap<byte[]> tiles = new Long2ObjectOpenHashMap<>();

    CavernTerrain(RandomState state, NoiseGeneratorSettings settings, int top) {
        this.state = state;
        this.settings = settings;
        var noise = settings.noiseSettings();
        bottom = noise.minY();
        int cell = noise.getCellHeight();
        height = Math.min(noise.height(), Math.ceilDiv(top + 1 - bottom, cell) * cell);
        // 与 1.21.1 NoiseBasedChunkGenerator.createFluidPicker 的主世界分界一致。
        var lava = new Aquifer.FluidStatus(-54, Blocks.LAVA.defaultBlockState());
        var sea = new Aquifer.FluidStatus(settings.seaLevel(), settings.defaultFluid());
        fluids = (x, y, z) -> y < Math.min(-54, settings.seaLevel()) ? lava : sea;
    }

    byte at(int x, int y, int z) {
        // 窗口外一律不允许施工。
        if (y < bottom || y >= bottom + height) return FLUID;
        long key = ChunkPos.asLong(x >> 4, z >> 4);
        byte[] data = tiles.get(key);
        if (data == null) {
            data = new Tile(x & ~15, z & ~15).read();
            tiles.put(key, data);
        }
        return data[index(x, y, z)];
    }

    private int index(int x, int y, int z) {
        return ((x & 15) * 16 + (z & 15)) * height + y - bottom;
    }

    private final class Tile extends NoiseChunk {
        private final int x0, z0;

        Tile(int x0, int z0) {
            super(16 / settings.noiseSettings().getCellWidth(), state, x0, z0, settings.noiseSettings(),
                    new Beardifier(ObjectList.<Beardifier.Rigid>of().iterator(), ObjectList.<JigsawJunction>of().iterator()),
                    settings, fluids, Blender.empty());
            this.x0 = x0;
            this.z0 = z0;
        }

        byte[] read() {
            byte[] data = new byte[256 * height];
            int w = settings.noiseSettings().getCellWidth();
            int h = settings.noiseSettings().getCellHeight();
            initializeForFirstCellX();
            for (int cx = 0; cx < 16 / w; cx++) {
                advanceCellX(cx);
                for (int cz = 0; cz < 16 / w; cz++) {
                    for (int cy = height / h - 1; cy >= 0; cy--) {
                        selectCellYZ(cy, cz);
                        for (int dy = h - 1; dy >= 0; dy--) {
                            int y = bottom + cy * h + dy;
                            updateForY(y, (double) dy / h);
                            for (int dx = 0; dx < w; dx++) {
                                int x = x0 + cx * w + dx;
                                updateForX(x, (double) dx / w);
                                for (int dz = 0; dz < w; dz++) {
                                    int z = z0 + cz * w + dz;
                                    updateForZ(z, (double) dz / w);
                                    var block = getInterpolatedState();
                                    if (block != null && block.isAir()) continue;
                                    data[index(x, y, z)] = block != null && !block.getFluidState().isEmpty() ? FLUID : SOLID;
                                }
                            }
                        }
                    }
                }
                swapSlices();
            }
            stopInterpolation();
            return data;
        }
    }
}
