package com.example.yuanxian.wilderness.arena;

import com.example.yuanxian.wilderness.WildernessRules;
import com.example.yuanxian.wilderness.arena.ArenaLayout.Site;
import com.example.yuanxian.wilderness.arena.ArenaRules.Form;
import com.example.yuanxian.wilderness.arena.ArenaRules.Landform;
import com.example.yuanxian.wilderness.dungeon.DungeonLayout;
import com.example.yuanxian.wilderness.dungeon.DungeonPlanner;
import com.example.yuanxian.worldplan.FieldBiomeLayout;
import com.example.yuanxian.worldplan.WorldPlan;
import com.example.yuanxian.worldplan.wonder.HeavenStair;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.SplittableRandom;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.slf4j.LoggerFactory;

/** 在已完成的州域地形上择址。比选时以场地实际需要的挖填量为准，不在生成区块时重新抽点。 */
public final class ArenaPlanner {
    private record Point(int x,int z) {}
    private record Candidate(Site site, double cost) {}
    private final FieldBiomeLayout fields;
    private final WorldPlan world;
    private final DungeonPlanner reservations;
    private final DungeonLayout dungeons;
    private final ArenaRules rules;
    private final ArenaRules.Survey survey;
    private final List<Site> selected = new ArrayList<>();

    public ArenaPlanner(FieldBiomeLayout fields, DungeonPlanner reservations, DungeonLayout dungeons) {
        this.fields = fields;
        this.world = fields.world();
        this.reservations = reservations;
        this.dungeons = dungeons;
        this.rules = world.rules().dungeons.arenas();
        this.survey = rules.survey();
    }

    public ArenaLayout plan() {
        var log = LoggerFactory.getLogger(ArenaPlanner.class);
        var missing = new LinkedHashMap<String,String>();
        for (var form : rules.grounds()) {
            Site site;
            if (form.landform() == Landform.PEAK) {
                site = world.heavenStair().map(stair -> peak(form,stair)).orElse(null);
            } else {
                site = find(form);
            }
            if (site == null) {
                String why = form.landform() == Landform.PEAK ? "通天之阶缺位" : "未找到避开既有设施的合适地形";
                missing.put(form.id(),why);
                log.warn("首领场地 {}：{}，种子 {}",form.title(),why,world.seed());
            } else {
                selected.add(site);
                log.info("首领场地 {} {}，入口 {}，基准 {}，旋转 {}",form.title(),form.id(),
                        site.entrance().toShortString(),site.center().toShortString(),site.turn());
            }
        }
        return new ArenaLayout(selected,missing);
    }

    private static Site peak(Form form, HeavenStair stair) {
        var center = new BlockPos(stair.x(),stair.baseY(),stair.z());
        var rotation = Rotation.values()[stair.rotation()];
        return new Site(form,center,rotation,BoundingBox.fromCorners(center.offset(form.entry().rotate(rotation)),
                center.offset(form.home().rotate(rotation))).inflatedBy(8));
    }

    private Site find(Form form) {
        var points = new ArrayList<Point>();
        int radius = 0, top = 52;
        for (var c : form.columns()) {
            radius = Math.max(radius,Math.max(Math.abs(c.x()),Math.abs(c.z())));
            int[] runs = c.runs();
            if (runs.length > 0) top = Math.max(top,runs[runs.length-2]);
        }
        int separation = radius + survey.edge();
        var random = new SplittableRandom(WildernessRules.mix(world.seed() ^ form.id().hashCode()));
        if (form.landform() == Landform.SHORE) {
            // 先找东海有海岸的地段，再检查朝向。珊瑚海中央没有能接上岸坪的陆地。
            var host = world.regions().stream().filter(r -> r.id().equals(form.region())).findFirst().orElseThrow();
            double[] center = world.geometry().unwarp(host.x(),host.z());
            int range = world.rules().coreRadius / 2;
            int step = survey.step() * 2;
            for (int dx = -range; dx <= range; dx += step) for (int dz = -range; dz <= range; dz += step) {
                int x = (int)Math.round(center[0])+dx, z = (int)Math.round(center[1])+dz;
                if (in(form,x,z)) points.add(new Point(x,z));
            }
        } else {
            for (var site : fields.provincialSites()) {
                if (!site.profile().biome().equals(form.biome())) continue;
                int range = Math.max(site.profile().depth(),site.profile().width()) / 2;
                for (int dz=-range; dz<=range; dz+=survey.step()) for (int dx=-range; dx<=range; dx+=survey.step())
                    points.add(new Point(site.x()+dx,site.z()+dz));
            }
        }
        for (int i = points.size()-1; i>0; i--) Collections.swap(points,i,random.nextInt(i+1));
        var choices = new ArrayList<Candidate>();
        int found = 0;
        for (Point p : points) {
            if (!compatible(form,p.x(),p.z()) || !free(form,p.x(),p.z(),separation)) continue;
            var best = evaluate(form,p.x(),p.z(),radius,top);
            if (best == null) continue;
            choices.add(best);
            if (++found == survey.maxSamples()) break;
        }
        // 细排前几处岸线，消除粗网格恰好落在陡岸的偏差。
        choices.sort(Comparator.comparingDouble(Candidate::cost));
        Candidate best = choices.isEmpty() ? null : choices.getFirst();
        int refine = survey.step()/2;
        for (int i=0; i<Math.min(survey.beam(),choices.size()); i++) {
            var center = choices.get(i).site().center();
            for (int u=-1;u<=1;u++) for (int v=-1;v<=1;v++) {
                if (u==0 && v==0) continue;
                int x=center.getX()+u*refine, z=center.getZ()+v*refine;
                if (!compatible(form,x,z) || !free(form,x,z,separation)) continue;
                var next = evaluate(form,x,z,radius,top);
                if (next != null && next.cost() < best.cost()) best=next;
            }
        }
        return best == null ? null : best.site();
    }

    private boolean in(Form form,int x,int z) {
        var region = world.coreRegionAt(x,z);
        return region.isPresent() && region.get().id().equals(form.region());
    }

    private boolean compatible(Form form,int x,int z) {
        var c = fields.surface(x,z);
        if (form.landform()==Landform.SHORE)
            return c.height() <= world.rules().seaLevel + 1 && c.height() >= world.rules().seaLevel - 15;
        return form.biome().equals(c.biome());
    }

    private boolean free(Form form,int x,int z,int r) {
        for (int dx=-r;dx<=r;dx+=r) for (int dz=-r;dz<=r;dz+=r) if (!in(form,x+dx,z+dz)) return false;
        if (reservations.occupied(x-r,z-r,x+r,z+r) || dungeons.intersects(x-r,-64,z-r,x+r,320,z+r)
                || world.heavenStair().filter(h -> h.intersects(x-r,z-r,x+r,z+r,HeavenStair.SLOPE)).isPresent())
            return false;
        for (var other : selected) if (other.box().intersects(x-r,z-r,x+r,z+r)) return false;
        return true;
    }

    private Candidate evaluate(Form form,int x,int z,int radius,int top) {
        var kind = form.landform();
        int[] levels = new int[25];
        int wet=0, highestWater=Integer.MIN_VALUE;
        int sample=0;
        for (int dx=-24;dx<=24;dx+=12) for (int dz=-24;dz<=24;dz+=12) {
            var c = fields.surface(x+dx,z+dz);
            if (c.lava() || kind != Landform.SHORE && !form.biome().equals(c.biome())) return null;
            if (c.height() < c.liquidY()) {
                wet++;
                highestWater=Math.max(highestWater,c.liquidY());
            }
            levels[sample++]=Math.max(c.height(),c.liquidY());
        }
        Arrays.sort(levels);
        int middle = levels[levels.length/2];
        int base = switch (kind) {
            case SHORE -> world.rules().seaLevel;
            case RIDGE -> middle+2;
            case RIFT -> levels[18];
            case LAKE -> wet>0 ? highestWater : middle;
            case FEN -> wet>0 ? highestWater+1 : middle+1;
            default -> Math.max(middle,highestWater);
        };
        if (base+top>320 || kind == Landform.SHORE && (wet<6 || wet==levels.length)) return null;
        int waterCost = switch (kind) {
            case FEN,LAKE -> (levels.length-wet)*2;
            case SHORE -> 0;
            default -> wet*2;
        };
        double relief=levels[levels.length-1]-levels[0];
        var origin=new BlockPos(x,base,z);
        Candidate best=null;
        for (Rotation turn : Rotation.values()) {
            var entry = origin.offset(form.entry().rotate(turn));
            var access = fields.surface(entry.getX(),entry.getZ());
            if (kind == Landform.SHORE && access.height()<base) continue;
            double cost = waterCost + relief + Math.abs(entry.getY()-access.height())*2;
            if (kind == Landform.SHORE) {
                var sea=origin.offset(new BlockPos(0,0,24).rotate(turn));
                if (fields.height(sea.getX(),sea.getZ())>=base) continue;
                // 入口后面应当接陆地，避开只有一列露出水面的沙洲。
                for (int dx : new int[]{-16, 0, 16}) {
                    var land=origin.offset(new BlockPos(dx,0,-38).rotate(turn));
                    var bank=fields.surface(land.getX(),land.getZ());
                    if (bank.height()<=bank.liquidY()) cost+=36;
                }
            }
            for (var tree : form.trees()) {
                var at=origin.offset(new BlockPos(tree.x(),0,tree.z()).rotate(turn));
                var soil=fields.surface(at.getX(),at.getZ());
                if (soil.height()<soil.liquidY() || soil.lava()) cost+=8;
            }
            // 取场地轮廓、入口和接坡上的样本，避免峡谷架空或一面深挖。
            int stride=Math.max(1,form.columns().size()/48);
            for (int i=0;i<form.columns().size();i+=stride) {
                var col=form.columns().get(i);
                var p=origin.offset(new BlockPos(col.x(),col.height(),col.z()).rotate(turn));
                var ground=fields.surface(p.getX(),p.getZ());
                int desired=col.distance()>0 ? base : p.getY();
                cost+=Math.abs(desired-Math.max(ground.height(),ground.liquidY()))/8.;
            }
            if (best==null || cost<best.cost()) {
                var bounds=new BoundingBox(x-radius,base-34,z-radius,x+radius,base+top,z+radius);
                best=new Candidate(new Site(form,origin,turn,bounds),cost);
            }
        }
        return best;
    }
}
