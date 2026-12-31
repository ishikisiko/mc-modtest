package com.example.yuanxian.orchard;

import com.example.yuanxian.wilderness.WildernessRules;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import net.minecraft.world.level.levelgen.placement.PlacementModifierType;

/** 只用种子和区块坐标选野树。相邻区块可以并行装饰，不读取远处区块或已落地的树。 */
record WildTreeSites(int chance, int minimumSpacing) {
    private static final long SALT = 0x4e494e475955414eL;
    record Site(int x, int z, long priority) {}

    private Site candidate(long seed, int chunkX, int chunkZ) {
        long chunk = ((long) chunkX << 32) | Integer.toUnsignedLong(chunkZ);
        long roll = WildernessRules.mix(seed ^ SALT ^ WildernessRules.mix(chunk));
        if (Math.floorMod(roll, chance) != 0) return null;
        long priority = WildernessRules.mix(roll);
        return new Site(chunkX * 16 + (int) (priority & 15), chunkZ * 16 + (int) (priority >>> 4 & 15), priority);
    }

    Site select(long seed, int chunkX, int chunkZ) {
        Site site = candidate(seed, chunkX, chunkZ);
        if (site == null) return null;
        // 两棵树冲突时只允许优先值较小的候选点留下，恰好相隔规定距离的两点均可保留。
        int reach = minimumSpacing - 1;
        for (int x = (site.x - reach) >> 4; x <= (site.x + reach) >> 4; x++) {
            for (int z = (site.z - reach) >> 4; z <= (site.z + reach) >> 4; z++) {
                Site other = candidate(seed, x, z);
                if (other == null || other.priority >= site.priority) continue;
                int dx = site.x - other.x, dz = site.z - other.z;
                if (dx * dx + dz * dz < minimumSpacing * minimumSpacing) return null;
            }
        }
        return site;
    }

    static final class Placement extends PlacementModifier {
        static final MapCodec<Placement> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                Codec.intRange(1, Integer.MAX_VALUE).fieldOf("chance").forGetter((Placement p) -> p.sites.chance),
                Codec.intRange(1, 256).fieldOf("minimum_spacing").forGetter((Placement p) -> p.sites.minimumSpacing)
        ).apply(instance, Placement::new));
        private final WildTreeSites sites;

        private Placement(int chance, int minimumSpacing) {
            sites = new WildTreeSites(chance, minimumSpacing);
        }

        @Override public Stream<BlockPos> getPositions(PlacementContext context, RandomSource random, BlockPos origin) {
            // 开启结构时，秘境按同一批候选点生成整树；仅在关闭结构的世界保留独立野树。
            if (context.getLevel().getLevel().getServer().getWorldData().worldGenOptions().generateStructures()) {
                return Stream.empty();
            }
            Site site = sites.select(context.getLevel().getSeed(), origin.getX() >> 4, origin.getZ() >> 4);
            return site == null ? Stream.empty() : Stream.of(new BlockPos(site.x, origin.getY(), site.z));
        }

        @Override public PlacementModifierType<?> type() {
            return OrchardContent.TREE_SITES.get();
        }
    }
}
