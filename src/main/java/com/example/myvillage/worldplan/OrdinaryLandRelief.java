package com.example.myvillage.worldplan;

import com.example.myvillage.worldplan.roads.RoadLayout;
import com.example.myvillage.worldplan.wonder.FoldedRidge;
import com.example.myvillage.worldplan.wonder.LotusMountain;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.world.level.ChunkPos;

import static com.example.myvillage.region.runtime.RegionGeometry.noise;
import static com.example.myvillage.region.runtime.RegionGeometry.smooth;

final class OrdinaryLandRelief {
    private final FieldBiomeLayout base;
    private final LotusMountain lotus;
    private final FoldedRidge ridge;
    private final LongSet foundingRoadChunks = new LongOpenHashSet();

    OrdinaryLandRelief(FieldBiomeLayout base, RoadLayout roads, LotusMountain lotus, FoldedRidge ridge) {
        this.base = base;
        this.lotus = lotus;
        this.ridge = ridge;
        for (var road : roads.foundingRoutes()) {
            int width = road.width / 2;
            for (var p : road.points()) {
                for (int cz = (p.z() - width) >> 4; cz <= (p.z() + width) >> 4; cz++) {
                    for (int cx = (p.x() - width) >> 4; cx <= (p.x() + width) >> 4; cx++) {
                        foundingRoadChunks.add(ChunkPos.asLong(cx, cz));
                    }
                }
            }
        }
    }

    int height(int x, int z, int height, double exposed) {
        var world = base.world();
        var rules = world.rules();
        var relief = rules.surfaceRelief;
        int shore = rules.seaLevel + relief.shoreClearance();
        if (height <= shore || exposed <= 0 || relief.strength() == 0) return height;

        double district = noise(world.seed() ^ 0x6A07F33E2L, x / relief.districtScale(), z / relief.districtScale());
        double ruggedness = smooth(.5 + district / relief.districtBlend());
        double rise = relief.plainRise() + (relief.rockyRise() - relief.plainRise()) * ruggedness;
        double rampWidth = relief.plainRamp() + (relief.rockyRamp() - relief.plainRamp()) * ruggedness;

        // 台面随位置缓慢升降，使同类陡坎分布在不同标高。
        double warp = noise(world.seed() ^ 0x558697C11L, x / relief.levelWarpScale(), z / relief.levelWarpScale());
        double origin = shore + warp * relief.levelWarpAmplitude();
        double level = (height - origin) / rise;
        double lower = StrictMath.floor(level);
        double ramp = smooth((level - lower - (1 - rampWidth) * .5) / rampWidth);
        double reshaped = origin + (lower + ramp) * rise;

        double strength = relief.strength() * exposed * smooth((double)(height - shore) / relief.shoreBlend());
        if (Math.abs(reshaped - height) * strength < .5) return height;
        strength *= base.foundationClearance(x, z, foundingRoadChunks);
        if (lotus != null) strength *= ProvincialBiomeLayout.landmarkMargin(x, z, lotus::intersects);
        if (ridge != null) strength *= ProvincialBiomeLayout.landmarkMargin(x, z, ridge::intersects);
        return Math.clamp(height + (int)Math.round((reshaped - height) * strength), rules.minHeight, rules.maxHeight);
    }
}
