package com.example.yuanxian.worldplan.roads;

import com.example.yuanxian.worldplan.WorldPlan;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import java.util.EnumSet;

/** Before-feature writer, after carvers. Uses only its target ProtoChunk, never ServerLevel#setBlock. */
public final class RoadChunkPlacement {
    private RoadChunkPlacement(){}
    public static void place(WorldPlan world,RoadGeneration generation,ChunkAccess chunk){
        RoadLayout layout=generation.await();RoadLayout.Slice slice=layout.slice(chunk.getPos().toLong());if(slice==null)return;
        if(!(chunk instanceof ProtoChunk)||chunk instanceof ImposterProtoChunk||chunk.getPersistedStatus().isOrAfter(ChunkStatus.FULL))throw new IllegalStateException("官道仅允许在本区块生成阶段写入，不覆盖已生成区块");
        var rules=generation.rules();var cells=slice.cells();
        var work = new RoadConstruction[cells.size()];
        for (int i = 0; i < cells.size(); i++) {
            var c = cells.get(i);
            work[i] = layout.construction(world, rules, c);
            if (c.chunk() != chunk.getPos().toLong() || !layout.permits(world, rules, c)
                    || work[i].low() < chunk.getMinBuildHeight() || work[i].high() >= chunk.getMaxBuildHeight())
                throw new IllegalStateException("官道生成列越过当前区块、保护范围或世界高度："+c.x()+","+c.z());
        }
        var at=new BlockPos.MutableBlockPos();
        try(var placement=RoadGuardrailBlock.placing()){
            for(int i = 0; i < cells.size(); i++){
                var c = cells.get(i);
                var column = work[i].blocks(world, rules, c, c.fixture() == RoadPlan.Fixture.SIGNPOST
                        ? layout.guide(c.x(), c.z()) : null);
                int low = work[i].low(), high = work[i].high();
                for(int y=low;y<=high;y++){
                    at.set(c.x(),y,c.z());
                    BlockState before=chunk.setBlockState(at,column[y-low],false);if(before!=null&&before.hasBlockEntity())chunk.removeBlockEntity(at);
                }
            }
        }
        Heightmap.primeHeightmaps(chunk,EnumSet.of(Heightmap.Types.WORLD_SURFACE_WG,Heightmap.Types.OCEAN_FLOOR_WG));
    }
}
