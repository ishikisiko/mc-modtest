package com.example.yuanxian.orchard;

import com.example.yuanxian.region.runtime.RegionRuntimeService;
import com.example.yuanxian.wilderness.WildernessRules;
import com.example.yuanxian.worldplan.runtime.PlannedChunkGenerator;
import com.mojang.serialization.MapCodec;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

/** 仍以野树的树根为抽取点。原生结构保存完整地界，各区块只施工自己的那一段。 */
public final class OrchardSanctuary extends Structure {
    static final MapCodec<OrchardSanctuary> CODEC = simpleCodec(OrchardSanctuary::new);

    private OrchardSanctuary(StructureSettings settings) {
        super(settings);
    }

    @Override public StructureType<?> type() {
        return OrchardContent.SANCTUARY.get();
    }

    record Choice(OrchardCourt court, Rotation turn, BlockPos origin) {
        BlockPos at(BlockPos local) {
            return origin.offset(local.rotate(turn));
        }

        OrchardCourt.Column column(BlockPos world) {
            Rotation inverse = switch (turn) {
                case CLOCKWISE_90 -> Rotation.COUNTERCLOCKWISE_90;
                case COUNTERCLOCKWISE_90 -> Rotation.CLOCKWISE_90;
                default -> turn;
            };
            return court.column(world.subtract(origin).rotate(inverse));
        }

        BoundingBox bounds() {
            return BoundingBox.fromCorners(at(court.lower), at(court.upper));
        }

        int treeForm() {
            return (court.form & 4) | ((court.form + turn.ordinal()) & 3);
        }

        Choice raised(int height) {
            return new Choice(court, turn, origin.above(height));
        }
    }

    static Choice choose(WildTreeSites.Site site, String profile) {
        long draw = WildernessRules.mix(site.priority());
        String ceiling = WildernessRules.bundled().region(profile)
                .map(r -> r.beast().max().realmId()).orElse("");
        int tier = OrchardRules.get().wildTier(ceiling, (draw >>> 11) * 0x1.0p-53);
        var court = OrchardCourt.choose(tier, draw);
        var turn = Rotation.values()[(int)(site.priority() >>> 8 & 3)];
        var origin = new BlockPos(site.x(), 0, site.z()).subtract(court.root.rotate(turn));
        return new Choice(court, turn, origin);
    }

    private static Choice choose(WildTreeSites.Site site, ChunkGenerator generator) {
        String profile = generator instanceof PlannedChunkGenerator planned
                ? planned.plan().profileAt(site.x(), site.z())
                : RegionRuntimeService.regionAt(site.x(), site.z()).orElse("");
        return choose(site, profile);
    }

    /** 树根相距足够远时，偏在一侧的峡谷和接坡区仍可能相交。只比较确定的候选，不查相邻区块。 */
    private static boolean overlaps(long seed, WildTreeSites.Site site, BoundingBox own, ChunkGenerator generator) {
        var sites = OrchardRules.get().sites();
        int reach = OrchardCourt.MAX_REACH;
        for (int x = (own.minX() - reach) >> 4; x <= (own.maxX() + reach) >> 4; x++) {
            for (int z = (own.minZ() - reach) >> 4; z <= (own.maxZ() + reach) >> 4; z++) {
                var other = sites.select(seed, x, z);
                if (other == null || other.priority() >= site.priority()) continue;
                var box = choose(other, generator).bounds();
                if (own.intersects(box.minX(), box.minZ(), box.maxX(), box.maxZ())) return true;
            }
        }
        return false;
    }

    private static int floor(GenerationContext context, int x, int z) {
        return context.chunkGenerator().getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG,
                context.heightAccessor(), context.randomState());
    }

    @Override protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        var chunk = context.chunkPos();
        var site = OrchardRules.get().sites().select(context.seed(), chunk.x, chunk.z);
        if (site == null) return Optional.empty();
        var generator = context.chunkGenerator();
        var layout = choose(site, generator);
        var footprint = layout.bounds();
        if (generator instanceof PlannedChunkGenerator planned) {
            var plan = planned.plan();
            var spawn = plan.spawn();
            int margin = plan.rules().spawnPadRadius + plan.rules().spawnSkirt;
            if (footprint.intersects(spawn.x() - margin, spawn.z() - margin, spawn.x() + margin, spawn.z() + margin))
                return Optional.empty();
            var habitats = planned.habitats();
            int radius = habitats.rules().integer("site_radius");
            for (var h : habitats.sites()) {
                if (footprint.intersects(h.x() - radius, h.z() - radius, h.x() + radius, h.z() + radius))
                    return Optional.empty();
            }
        }
        var court = layout.court;
        var entrance = layout.at(court.entry);
        int threshold = floor(context, entrance.getX(), entrance.getZ());
        int rootGround = floor(context, site.x(), site.z());
        int low = Math.min(rootGround, threshold), high = Math.max(rootGround, threshold);
        // 入口接原地表。取内圈九点，排除水面和会把入口截成断崖的陡坡。
        var middle = footprint.getCenter();
        int rx = footprint.getXSpan() / 2 - court.apron;
        int rz = footprint.getZSpan() / 2 - court.apron;
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            int y = floor(context, middle.getX() + dx * rx, middle.getZ() + dz * rz);
            low = Math.min(low, y);
            high = Math.max(high, y);
        }
        if (low <= generator.getSeaLevel() || high - low > court.relief
                || overlaps(context.seed(), site, footprint, generator)) return Optional.empty();
        var fitted = layout.raised(threshold - entrance.getY());
        var box = fitted.bounds();
        if (box.minY() < context.heightAccessor().getMinBuildHeight()
                || box.maxY() >= context.heightAccessor().getMaxBuildHeight()) return Optional.empty();
        return Optional.of(new GenerationStub(new BlockPos(site.x(), rootGround, site.z()),
                pieces -> pieces.addPiece(new OrchardSanctuaryPiece(fitted))));
    }
}
