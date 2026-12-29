package com.example.yuanxian.worldplan.mine;

import com.example.yuanxian.compat.waystones.WaystonesBootstrap;
import com.example.yuanxian.worldplan.WorldPlan;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import static com.example.yuanxian.worldplan.mine.StarterMinePlacement.write;

/** 只在原版装饰完成后施工本区块。柱脚、吊链取本列最终岩层，不读相邻区块。 */
final class CavernPlacement {
    private CavernPlacement() {}

    /** 地表阶段整平井口，避免装饰阶段在井楼上长树。 */
    static void surface(WorldPlan world, CavernSite site, ChunkAccess chunk) {
        if (site.shaft != null) CavernShaft.level(world, site.shaft.template, site.frame, chunk, true);
    }

    static void place(WorldPlan world, CavernSite site, WorldGenLevel level, ChunkAccess chunk) {
        works(site, level, chunk);
        if (site.shaft == null) return;
        CavernShaft.level(world, site.shaft.template, site.frame, chunk, false);
        MineShaftPlacement.place(site.shaft, site.frame, chunk);
        MineShaftPlacement.sign(site.shaft, site.frame, chunk);
    }

    private static void works(CavernSite site, WorldGenLevel level, ChunkAccess chunk) {
        var slice = site.slice(chunk.getPos());
        if (slice == null) return;
        if (!(chunk instanceof ProtoChunk) || chunk instanceof ImposterProtoChunk
                || chunk.getPersistedStatus().isOrAfter(ChunkStatus.FEATURES))
            throw new IllegalStateException("东荒矿场不能重复施工或回填已生成区块");

        var palette = site.palette.stream()
                .map(id -> StarterMinePlacement.parse(level, id).rotate(site.plot().rotation())).toList();
        for (var anchor : slice.anchors) anchor(site, chunk, anchor);
        for (var pos : slice.seal) {
            if (!chunk.getFluidState(pos).isEmpty())
                write(chunk, pos, Blocks.DEEPSLATE.defaultBlockState(), null);
        }

        for (var pos : slice.fill) {
            if (!chunk.getBlockState(pos).isCollisionShapeFullBlock(chunk, pos))
                write(chunk, pos, (pos.getY() < 0 ? Blocks.DEEPSLATE : Blocks.STONE).defaultBlockState(), null);
        }

        // 由 ProtoChunk 在首次加载时按实际方块初始化空桶、熔炉等方块实体。
        var dummy = new CompoundTag();
        dummy.putString("id", "DUMMY");
        for (var cell : slice.cells) {
            var block = palette.get(cell.palette());
            write(chunk, cell.pos(), block, block.hasBlockEntity() ? dummy : null);
        }
        var exit = site.bottomExit();
        if (chunk.getPos().equals(new net.minecraft.world.level.ChunkPos(exit))) {
            var floor = exit.below();
            if (!chunk.getBlockState(floor).isCollisionShapeFullBlock(chunk, floor))
                write(chunk, floor, Blocks.COBBLED_DEEPSLATE.defaultBlockState(), null);
        }
        if (chunk.getPos().equals(new net.minecraft.world.level.ChunkPos(site.waystone())))
            WaystonesBootstrap.placeCavernStone(site, chunk);
    }

    private static void anchor(CavernSite site, ChunkAccess chunk, CavernTemplate.Anchor anchor) {
        var start = anchor.start();
        int base = site.plot().origin().getY();
        int low = Math.max(base - site.template.drop, chunk.getMinBuildHeight() + 5);
        int high = Math.min(base + site.template.rise, chunk.getMaxBuildHeight() - 1);
        var cursor = start.mutable();
        int dy = anchor.step();
        int footingTop = low;
        while (cursor.getY() >= low && cursor.getY() <= high) {
            var rock = chunk.getBlockState(cursor);
            if (rock.isCollisionShapeFullBlock(chunk, cursor)) break;
            if (!rock.getFluidState().isEmpty()) footingTop = Math.max(footingTop, cursor.getY());
            cursor.move(0, dy, 0);
        }
        // 雕刻器偶尔会打穿薄顶，失去支点时不在半空留下断链。
        if (dy > 0 && cursor.getY() > high) return;
        int end = cursor.getY();
        for (int y = start.getY(); y != end; y += dy) {
            var material = dy > 0 ? Blocks.CHAIN
                    : y - Math.max(end, footingTop) <= site.template.footing ? Blocks.DEEPSLATE_BRICKS : Blocks.SPRUCE_LOG;
            write(chunk, cursor.setY(y), material.defaultBlockState(), null);
        }
    }
}
