package com.example.yuanxian.wilderness.arena;

import com.example.yuanxian.wilderness.arena.ArenaRules.Column;
import com.example.yuanxian.wilderness.arena.ArenaRules.Form;
import com.example.yuanxian.wilderness.arena.ArenaRules.Landform;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/** 模板只转一次。生成、寻路提示、场地交互和怪物站位都按同一个原点寻址。 */
public final class ArenaLayout {
    public record Site(Form form, BlockPos center, Rotation turn, BoundingBox box) {
        public String id() { return form.id(); }
        public Landform kind() { return form.landform(); }
        public BlockPos block(BlockPos local) { return center.offset(local.rotate(turn)); }
        public BlockPos block(int x, int y, int z) { return block(new BlockPos(x, y, z)); }
        public BlockPos home() { return block(form.home()); }
        public BlockPos start() { return block(form.start()); }
        public BlockPos entrance() { return block(form.entry()); }
        public BoundingBox trigger() {
            int[] a = form.trigger();
            return BoundingBox.fromCorners(block(a[0],a[1],a[2]), block(a[3],a[4],a[5]));
        }
        public boolean near(BlockPos pos, int radius) {
            return start().closerThan(pos,radius) || kind()!=Landform.MOON_POOL && entrance().closerThan(pos,radius);
        }
    }

    record Work(Site site, int x, int z, Column column) {}

    static final class Slice {
        final List<Work> jobs = new ArrayList<>();
        final Work[] at = new Work[256];
        void add(Work job) {
            int index = index(job.x(),job.z());
            if (at[index] != null) throw new IllegalArgumentException("首领场地的施工列重叠");
            at[index] = job;
            jobs.add(job);
        }
        static int index(int x,int z) { return (x & 15) + (z & 15) * 16; }
    }

    final ArenaPlacement.Palette palette = new ArenaPlacement.Palette();
    private final List<Site> sites;
    private final Map<String,String> missing;
    private final Long2ObjectOpenHashMap<Slice> chunks = new Long2ObjectOpenHashMap<>();

    ArenaLayout(List<Site> selected, Map<String,String> missing) {
        this.sites = List.copyOf(selected);
        this.missing = Map.copyOf(missing);
        for (var site : sites) {
            for (Column column : site.form().columns()) {
                var p = site.block(column.x(),0,column.z());
                var slice = chunks.computeIfAbsent(ChunkPos.asLong(p), (long ignored) -> new Slice());
                slice.add(new Work(site,p.getX(),p.getZ(),column));
            }
        }
    }

    public static ArenaLayout empty() { return new ArenaLayout(List.of(),Map.of()); }
    public List<Site> sites() { return sites; }
    public Map<String,String> missing() { return missing; }
    Slice slice(ChunkPos pos) { return chunks.get(pos.toLong()); }

    public boolean reserved(int x, int y, int z) {
        var slice = chunks.get(ChunkPos.asLong(x >> 4,z >> 4));
        if (slice == null) return false;
        var work = slice.at[Slice.index(x,z)];
        // 接坡区允许原生植被照常装饰。整株树只有实际触及建筑或战斗净空才会被撤销。
        return work != null && work.column().owns() && y >= work.site().box().minY() && y <= work.site().box().maxY();
    }

    public boolean intersects(BoundingBox bounds) {
        for (var site : sites) if (site.box().intersects(bounds)) return true;
        return false;
    }
}
