package com.example.yuanxian.orchard;

import com.example.yuanxian.regiongen.BayTerracesGuard;
import com.example.yuanxian.regiongen.GradedPiece;
import com.example.yuanxian.wilderness.WildernessRules;
import java.util.EnumSet;
import java.util.function.BiConsumer;
import java.util.function.IntBinaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

final class OrchardSanctuaryPiece extends StructurePiece implements GradedPiece {
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private final OrchardSanctuary.Choice site;

    OrchardSanctuaryPiece(OrchardSanctuary.Choice site) {
        super(OrchardContent.SANCTUARY_PIECE.get(), 0, site.bounds());
        this.site = site;
    }

    OrchardSanctuaryPiece(CompoundTag tag) {
        super(OrchardContent.SANCTUARY_PIECE.get(), tag);
        site = new OrchardSanctuary.Choice(OrchardCourt.ALL.get(tag.getInt("court")),
                Rotation.valueOf(tag.getString("turn")), BlockPos.of(tag.getLong("origin")));
    }

    @Override protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putInt("court", site.court().id);
        tag.putString("turn", site.turn().name());
        tag.putLong("origin", site.origin().asLong());
    }

    @Override public BayTerracesGuard.Reservation reservation() {
        return new BayTerracesGuard.Reservation(boundingBox.minX(), boundingBox.minY(), boundingBox.minZ(),
                boundingBox.maxX(), boundingBox.maxZ(), at -> {
                    var column = site.column(at);
                    return column != null && column.core();
                });
    }

    @Override public void prepareTerrain(WorldGenLevel level, ChunkGenerator generator, ChunkAccess chunk) {
        var clip = ownedBounds(boundingBox, chunk.getPos());
        if (clip == null) return;
        grade(level, clip, (x, z) -> chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x & 15, z & 15),
                (at, state) -> chunk.setBlockState(at, state, false));
        Heightmap.primeHeightmaps(chunk, EnumSet.of(Heightmap.Types.WORLD_SURFACE_WG, Heightmap.Types.OCEAN_FLOOR_WG));
    }

    /** 地坪以下封实池底，外缘按原来的地表逐列收坡。山壁和桥洞的上层构件留到装饰阶段。 */
    private void grade(WorldGenLevel level, BoundingBox clip, IntBinaryOperator top,
                       BiConsumer<BlockPos, BlockState> write) {
        var at = new BlockPos.MutableBlockPos();
        for (int x = clip.minX(); x <= clip.maxX(); x++) for (int z = clip.minZ(); z <= clip.maxZ(); z++) {
            var column = site.column(at.set(x, 0, z));
            if (column == null) continue;
            int natural = top.applyAsInt(x, z);
            int ground = column.surface(site.origin().getY(), natural);
            if (!column.core() && natural == ground) continue;
            int bottom = Math.max(level.getMinBuildHeight(), Math.min(natural, ground) - 2);
            for (int y = bottom; y < ground; y++) write.accept(at.set(x, y, z), Blocks.STONE.defaultBlockState());
            write.accept(at.set(x, ground, z), column.core() ? Blocks.STONE.defaultBlockState()
                    : Blocks.GRASS_BLOCK.defaultBlockState());
            for (int y = ground + 1; y <= natural; y++) write.accept(at.set(x, y, z), Blocks.AIR.defaultBlockState());
        }
    }

    @Override public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator,
                                       RandomSource random, BoundingBox box, ChunkPos chunk, BlockPos pivot) {
        var clip = ownedBounds(box, chunk);
        if (clip == null) return;
        try (var scope = BayTerracesGuard.ownSlice(level, clip)) {
            // /place structure 不经过雕刻阶段。
            if (!(level instanceof WorldGenRegion)) {
                grade(level, clip, (x, z) -> level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1,
                        (at, state) -> level.setBlock(at, state, FLAGS));
            }
            var palette = site.court().palette(level.registryAccess(), site.turn());
            var at = new BlockPos.MutableBlockPos();
            int base = site.origin().getY();
            for (int x = clip.minX(); x <= clip.maxX(); x++) for (int z = clip.minZ(); z <= clip.maxZ(); z++) {
                var column = site.column(at.set(x, 0, z));
                if (column == null || !column.core()) continue;
                int[] runs = column.runs();
                for (int i = 0; i < runs.length; i += 3) {
                    int from = Math.max(clip.minY(), base + runs[i]);
                    int to = Math.min(clip.maxY(), base + runs[i + 1]);
                    for (int y = from; y <= to; y++) level.setBlock(at.set(x, y, z), palette[runs[i + 2]], FLAGS);
                }
            }
            placeTree(level, clip);
        }
    }

    private void placeTree(WorldGenLevel level, BoundingBox clip) {
        var root = site.at(site.court().root);
        var plan = NingyuanTreePlan.get(site.court().tier, site.treeForm());
        var ages = RandomSource.create(level.getSeed() ^ root.asLong());
        for (var part : plan.cells().entrySet()) {
            var cell = part.getKey();
            var at = root.offset(cell.x(), cell.y(), cell.z());
            if (!clip.isInside(at)) continue;
            // 只按果枝的位置抽成熟度，先生成哪个区块都不会改变其他果枝。
            if (part.getValue().kind() == NingyuanTreePlan.Kind.FRUIT) {
                ages.setSeed(WildernessRules.mix(level.getSeed() ^ at.asLong()));
            }
            var state = OrchardPlacement.state(plan, cell, part.getValue(), true, ages);
            level.setBlock(at, state, FLAGS);
        }
        if (clip.isInside(root)) {
            level.scheduleTick(root, OrchardContent.ROOT.get(), OrchardRules.get().guard().checkTicks());
        }
    }
}
