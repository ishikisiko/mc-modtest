package com.example.yuanxian.wilderness.arena;

import com.example.yuanxian.region.runtime.RegionGeometry;
import com.example.yuanxian.wilderness.arena.ArenaLayout.Site;
import com.example.yuanxian.wilderness.arena.ArenaRules.Landform;
import com.example.yuanxian.worldplan.FieldBiomeLayout;
import com.example.yuanxian.worldplan.runtime.WorldPlanVegetationPlacement;
import com.mojang.brigadier.StringReader;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;

/** 场地只认当前区块的施工列。先接坡，再让群系撒草木，最后落下实体构件。 */
public final class ArenaPlacement {
    private ArenaPlacement() {}

    /** 同一份图纸被多条区块生成线程使用；注册完成之后才按需解码方块。 */
    static final class Palette {
        private final Map<String,BlockState> states = new ConcurrentHashMap<>();
        BlockState state(RegistryAccess access, Site site, int index) {
            String name = site.form().palette().get(index);
            return states.computeIfAbsent(name, key -> {
                try {
                    return BlockStateParser.parseForBlock(access.lookupOrThrow(Registries.BLOCK),
                            new StringReader(key), false).blockState();
                } catch (Exception e) {
                    throw new IllegalArgumentException(site.id() + " 的场地方块无效：" + key,e);
                }
            }).rotate(site.turn());
        }
    }

    static int blend(int natural, int desired, double distance, int width) {
        double t = Math.clamp(distance/width,0,1);
        return (int)Math.round(desired+(natural-desired)*t*t*(3-2*t));
    }

    public static void grade(ArenaLayout layout, FieldBiomeLayout fields, ChunkAccess chunk) {
        var slice = layout.slice(chunk.getPos());
        if (slice == null) return;
        int rim = fields.world().rules().dungeons.arenas().survey().rim();
        long seed = fields.world().seed();
        var pos = new BlockPos.MutableBlockPos();
        for (var job : slice.jobs) {
            var c = job.column();
            int x=job.x(), z=job.z(), base=job.site().center().getY();
            var natural=fields.surface(x,z);
            var kind=job.site().kind();
            int from=natural.height(), water=natural.liquidY();
            int height=base+c.height();
            if (!c.owns()) {
                // 细微的凹凸只作用在过渡带中间。最后一圈原封不动，连原有水面一并保留。
                if (c.distance() >= rim || natural.lava()) continue;
                double offset=RegionGeometry.noise(seed ^ 0x52494dL, x/6., z/6.);
                height=blend(from,height,c.distance()+offset,rim);
                if (height==from) continue;
                if (from<water && kind!=Landform.SHORE && kind!=Landform.FEN && kind!=Landform.LAKE)
                    height=Math.min(height,water-1);
            }
            boolean wet=kind==Landform.SHORE || kind==Landform.FEN;
            int surface=c.owns() ? wet ? base-(kind==Landform.FEN ? 1 : 0) : height : water;
            // 原有高处的局部水池不能沿新挖的斜坡泄进峡谷。
            if (!c.owns() && from>=water && !wet) height=Math.max(height,water);
            int bed=from;
            pos.set(x,from-1,z);
            while (bed>from-8 && !chunk.getBlockState(pos.setY(bed-1)).blocksMotion()) bed--;
            if (!c.owns() && bed==from-8) continue;
            var top=chunk.getBlockState(pos.setY(bed-1));
            if (!top.blocksMotion()) top=Blocks.STONE.defaultBlockState();
            var stone = top.is(BlockTags.DIRT) || top.is(BlockTags.SAND) || top.is(Blocks.GRAVEL)
                    ? Blocks.STONE.defaultBlockState() : top;
            if (c.owns()) {
                if (kind==Landform.LAKE) top=stone=Blocks.BLUE_ICE.defaultBlockState();
                if (kind==Landform.RIDGE) top=Blocks.SNOW_BLOCK.defaultBlockState();
                if (kind==Landform.FEN) top=(height<surface ? Blocks.MUD : Blocks.GRASS_BLOCK).defaultBlockState();
                if (kind==Landform.SHORE && height<surface) top=Blocks.GRAVEL.defaultBlockState();
            }
            // 真正开挖的只有地表到新地坪之间。保留坡下矿层和非施工列的天然洞口。
            int bottom = Math.min(bed,height)-1;
            if (c.owns()) bottom = Math.min(bottom,height-4);
            for (int y=bottom;y<height;y++) {
                if (y<bed && y<height-1 && chunk.getBlockState(pos.setY(y)).blocksMotion()) continue;
                var state=y==height-1 ? top : y>=height-3 && top.is(BlockTags.DIRT) ? Blocks.DIRT.defaultBlockState() : stone;
                chunk.setBlockState(pos.setY(y),state,false);
            }
            int limit=Math.max(Math.max(from,water),surface);
            for (int y=height;y<limit;y++) {
                var material=y>=surface ? Blocks.AIR : kind==Landform.LAKE && y==surface-1 ? Blocks.PACKED_ICE : Blocks.WATER;
                chunk.setBlockState(pos.setY(y),material.defaultBlockState(),false);
            }
        }
    }

    public static void place(ArenaLayout layout, WorldGenLevel level, ChunkAccess chunk, ChunkGenerator generator) {
        var slice=layout.slice(chunk.getPos());
        if (slice==null) return;
        var pos=new BlockPos.MutableBlockPos();
        for (var work:slice.jobs) {
            var site=work.site();
            int[] runs=work.column().runs();
            for (int i=0;i<runs.length;i+=3) {
                var state=layout.palette.state(level.registryAccess(),site,runs[i+2]);
                for (int y=runs[i];y<runs[i+1];y++)
                    chunk.setBlockState(pos.set(work.x(),site.center().getY()+y,work.z()),state,false);
            }
        }
        for (var site:layout.sites()) for (var tree:site.form().trees()) {
            var root=site.block(tree.x(),0,tree.z());
            if (!chunk.getPos().equals(new net.minecraft.world.level.ChunkPos(root))) continue;
            grow(level,chunk,generator,root,tree);
        }
    }

    /** 只选树种、种植点和土壤，树干、枝叶、藤蔓与存活检查都由原版 TreeFeature 负责。 */
    private static void grow(WorldGenLevel level, ChunkAccess chunk, ChunkGenerator generator, BlockPos root, ArenaRules.Tree tree) {
        var configured=level.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE).get(tree.feature());
        if (configured==null || configured.feature()!=Feature.TREE) throw new IllegalArgumentException("场地树种无效：" + tree.feature());
        int y=chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,root.getX()&15,root.getZ()&15)+1;
        var pos=root.atY(y);
        if (!level.ensureCanWrite(pos) || WorldPlanVegetationPlacement.reserved(level,pos)) return;
        var soil=chunk.getBlockState(pos.below());
        if (soil.is(BlockTags.LOGS) || soil.hasBlockEntity() || !soil.blocksMotion()) return;
        var random=RandomSource.create(level.getSeed() ^ pos.asLong());
        boolean patch=!soil.is(BlockTags.DIRT);
        if (patch) chunk.setBlockState(pos.below(),Blocks.GRASS_BLOCK.defaultBlockState(),false);
        if (!configured.place(level,generator,random,pos) && patch) chunk.setBlockState(pos.below(),soil,false);
    }
}
