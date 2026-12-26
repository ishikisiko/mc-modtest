package com.example.yuanxian.wilderness.dungeon;

import com.example.yuanxian.wilderness.WildernessRules;
import com.example.yuanxian.wilderness.dungeon.DungeonLayout.Approach;
import com.example.yuanxian.wilderness.habitat.HabitatLayout;
import com.example.yuanxian.wilderness.landmark.LandmarkLayout;
import com.example.yuanxian.worldplan.FieldBiomeLayout;
import com.example.yuanxian.worldplan.WorldPlan;
import com.example.yuanxian.worldplan.mine.StarterMineGeneration;
import com.example.yuanxian.worldplan.roads.RoadLayout;
import com.example.yuanxian.worldplan.wonder.FieldEncounterSites;
import com.example.yuanxian.worldplan.wonder.FoldedRidge;
import com.example.yuanxian.worldplan.wonder.LotusMountain;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Rotation;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.SplittableRandom;

/** Survey complete reservations after the final road/sect selection. No terrain chunks are requested. */
public final class DungeonPlanner {
    private record Candidate(int x, int z, int floor, Rotation rotation, int relief,
                             Approach approach, int wetSamples, int depth) {
        long distanceSquared(Candidate other) {
            long dx = x - other.x, dz = z - other.z;
            return dx * dx + dz * dz;
        }
    }

    private final WorldPlan world;
    private final FieldBiomeLayout ground;
    private final RoadLayout roads;
    private final StarterMineGeneration mines;
    private final HabitatLayout habitats;
    private final LotusMountain lotus;
    private final FoldedRidge ridge;
    private final List<FieldEncounterSites.Site> arenas;
    private final LandmarkLayout landmarks;
    private final DungeonRules rules;
    private final DungeonRules.Placement limits;
    private final int minY, maxY, radius;
    private final List<DungeonLayout.Site> selected = new ArrayList<>();

    public DungeonPlanner(WorldPlan world, FieldBiomeLayout ground, RoadLayout roads, StarterMineGeneration mines,
                          HabitatLayout habitats, LotusMountain lotus, FoldedRidge ridge,
                          List<FieldEncounterSites.Site> arenas, LandmarkLayout landmarks, int minY, int maxY) {
        this.world = world;
        this.ground = ground;
        this.roads = roads;
        this.mines = mines;
        this.habitats = habitats;
        this.lotus = lotus;
        this.ridge = ridge;
        this.arenas = arenas;
        this.landmarks = landmarks;
        this.minY = minY;
        this.maxY = maxY;
        rules = world.rules().dungeons;
        limits = rules.placement();
        radius = rules.forms().stream().mapToInt(DungeonRules.Form::radius).max().orElseThrow() + limits.skirt();
    }

    public DungeonLayout plan() {
        // 每轮每种布局各作一次甲陵和乙陵。后一轮改变配对间隔，八州可见四种古陵的全部六种组合。
        var tombs = new ArrayList<>(rules.tombs());
        var random = new SplittableRandom(WildernessRules.mix(world.seed()));
        for (int i = tombs.size() - 1; i > 0; i--) Collections.swap(tombs, i, random.nextInt(i + 1));
        for (int regionIndex = 0; regionIndex < world.regions().size(); regionIndex++) {
            var region = world.regions().get(regionIndex);
            int spacing = 1 + regionIndex / tombs.size() % (tombs.size() - 1);
            List<Candidate> sites = choose(region);
            // 绕六处落点的中心排一圈，同类建筑占相对的两个位置。各州轮换起点。
            double cx = sites.stream().mapToInt(Candidate::x).average().orElseThrow();
            double cz = sites.stream().mapToInt(Candidate::z).average().orElseThrow();
            sites.sort(Comparator.comparingDouble(c -> StrictMath.atan2(c.z() - cz, c.x() - cx)));
            Collections.rotate(sites, Math.floorMod(WildernessRules.mix(world.seed() ^ region.id().hashCode()), sites.size()));
            for (int i = 0; i < sites.size(); i++) {
                int group = i / rules.forms().size() + 1;
                var form = rules.forms().get(i % rules.forms().size());
                var site = sites.get(i);
                String id = region.id() + "_" + form.id() + "_" + group;
                if (form.id().equals("tomb")) {
                    int index = regionIndex + (group - 1) * spacing;
                    form = tombs.get(index % tombs.size());
                }
                var objectives = DungeonLayout.objectives(form,world.seed(),id);
                if (group == 2 && form.lampGuard() != null) {
                    var first = selected.get(selected.size() - rules.forms().size());
                    objectives = DungeonLayout.pairedObjectives(first.objectives(), form, objectives);
                }
                var origin = new BlockPos(site.x(),site.floor()-form.entry().getY(),site.z());
                selected.add(new DungeonLayout.Site(id,region.id(),group,form,origin,site.rotation(),
                        form.radius()+limits.skirt(),origin.getY()-limits.foundation(),site.approach(),objectives,
                        DungeonLayout.planRooms(form, world.seed(), id)));
            }
        }
        return new DungeonLayout(rules,selected);
    }

    private List<Candidate> choose(WorldPlan.Region host) {
        var random = new SplittableRandom(WildernessRules.mix(world.seed() ^ WildernessRules.mix(host.id().hashCode())));
        double[] center = world.geometry().unwarp(host.x(),host.z());
        var candidates = new ArrayList<Candidate>();
        for (int i = 0; i < limits.samples(); i++) {
            double r = StrictMath.sqrt(random.nextDouble()) * world.rules().coreRadius / 2;
            double angle = random.nextDouble() * Math.PI * 2;
            int x = (int)Math.round(center[0]+r*StrictMath.cos(angle));
            int z = (int)Math.round(center[1]+r*StrictMath.sin(angle));
            survey(host,x,z,random,candidates);
        }
        Comparator<Candidate> order = Comparator.comparing(Candidate::approach)
                .thenComparingInt(Candidate::wetSamples).thenComparingInt(Candidate::depth)
                .thenComparingInt(c -> Math.max(0,c.relief()-limits.preferredRelief()));
        candidates.sort(order);
        var choice = group(candidates,limits.preferredDistance(),Approach.LAND);
        if (choice != null) return choice;

        // 海岸州的陆地有时集中在一条狭长的岸带。补查全州后再决定是否需要水路。
        int step = limits.grid();
        int edge = world.rules().coreRadius;
        int startX = -edge + random.nextInt(step);
        int startZ = -edge + random.nextInt(step);
        for (int x = startX; x <= edge; x += step) {
            for (int z = startZ; z <= edge; z += step) survey(host,x,z,random,candidates);
        }
        candidates.sort(order);
        for (int spacing : new int[]{limits.preferredDistance(), limits.minimumDistance()}) {
            choice = group(candidates,spacing,Approach.LAND);
            if (choice != null) return choice;
            choice = group(candidates,spacing,Approach.SHORE);
            if (choice != null) return choice;
        }
        choice = group(candidates,limits.preferredDistance(),Approach.WATER);
        if (choice != null) return choice;
        choice = group(candidates,limits.minimumDistance(),Approach.WATER);
        if (choice != null) return choice;

        throw new IllegalStateException("古迹选址不足：seed=" + world.seed() + "，州=" + host.id()
                + "，有效候选=" + candidates.size() + "，最小间距=" + limits.minimumDistance());
    }

    private List<Candidate> group(List<Candidate> candidates, int spacing, Approach last) {
        int count = limits.setsPerRegion() * rules.forms().size();
        int size = 0;
        while (size < candidates.size() && candidates.get(size).approach().compareTo(last) <= 0) size++;
        if (size < count) return null;
        // 只更新候选到最近已选点的距离，避免在全州网格上枚举六元组。
        // 首轮达到理想间距后按地形择优；失败则换起点，始终取最远的可用位置。
        long minimum = (long) spacing * spacing;
        long[] nearest = new long[size];
        for (int attempt = 0; attempt < count; attempt++) {
            Arrays.fill(nearest, attempt == 0 ? (long) limits.preferredDistance() * limits.preferredDistance() : Long.MAX_VALUE);
            var choice = new ArrayList<Candidate>(count);
            choice.add(candidates.get(attempt * size / count));
            while (choice.size() < count) {
                Candidate added = choice.getLast();
                int farthest = 0;
                for (int i = 0; i < size; i++) {
                    nearest[i] = Math.min(nearest[i], added.distanceSquared(candidates.get(i)));
                    if (nearest[i] > nearest[farthest]) farthest = i;
                }
                if (nearest[farthest] < minimum) break;
                choice.add(candidates.get(farthest));
            }
            if (choice.size() == count) return choice;
        }
        return null;
    }

    private void survey(WorldPlan.Region host, int x, int z, SplittableRandom random, List<Candidate> candidates) {
        int halo = radius+limits.buffer();
        if (!world.ownsCoreRectangle(host,x-halo,z-halo,x+halo,z+halo)) return;
        for (var site : selected) {
            int dx = site.origin().getX()-x, dz = site.origin().getZ()-z;
            if ((long)dx*dx+(long)dz*dz < (long)limits.minimumDistance()*limits.minimumDistance()) return;
        }
        if (occupied(x-halo,z-halo,x+halo,z+halo)) return;
        int low = maxY, high = minY, water = minY, wet = 0, depth = 0;
        int step = radius/2;
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
            var column = ground.surface(x+dx*step,z+dz*step);
            if (column.lava()) return;
            int surface = Math.max(column.height(),column.liquidY());
            low = Math.min(low,surface);
            high = Math.max(high,surface);
            if (high-low > limits.maximumRelief()) return;
            if (column.height() < column.liquidY()) {
                wet++;
                water = Math.max(water,column.liquidY());
                depth = Math.max(depth,column.liquidY()-column.height());
            }
        }
        int first = random.nextInt(4);
        Candidate best = null;
        for (int i = 0; i < 4; i++) {
            var turn = Rotation.values()[(i+first)%4];
            var candidate = landing(x,z,turn,high-low,water,wet,depth);
            if (candidate == null) continue;
            if (best == null || candidate.approach().compareTo(best.approach()) < 0) best = candidate;
            if (best.approach() == Approach.LAND || wet > 0 && best.approach() == Approach.SHORE) break;
        }
        if (best != null) candidates.add(best);
    }

    private Candidate landing(int x, int z, Rotation turn, int relief, int water, int wet, int depth) {
        var front = new BlockPos(0,0,-radius).rotate(turn);
        var approach = ground.surface(x+front.getX(),z+front.getZ());
        if (approach.lava()) return null;
        int low = Math.max(approach.height(),approach.liquidY()), high = low;
        int waterline = approach.liquidY();
        boolean byWater = approach.height() < approach.liquidY();
        if (byWater) water = Math.max(water,approach.liquidY());
        for (var form : rules.forms()) {
            var entry = form.entry().rotate(turn);
            var at = ground.surface(x+entry.getX(),z+entry.getZ());
            if (at.lava()) return null;
            waterline = Math.max(waterline,at.liquidY());
            int surface = Math.max(at.height(),at.liquidY());
            low = Math.min(low,surface);
            high = Math.max(high,surface);
            if (at.height() < at.liquidY()) water = Math.max(water,at.liquidY());
        }
        // 海面以下的深度由地基填实。把可接坡的高差留在水面以上，保证各座正门干燥。
        int floor = Math.max(approach.height(),waterline);
        if (water > minY) floor = Math.max(floor,water+limits.entranceRelief());
        if (floor-low > limits.entranceRelief() || high-floor > limits.entranceRelief()) return null;
        for (var form : rules.forms()) {
            int base = floor-form.entry().getY();
            if (base < minY+limits.foundation() || base+form.size().get(1) > maxY) return null;
        }
        Approach kind = water == minY ? Approach.LAND : byWater ? Approach.WATER : Approach.SHORE;
        return new Candidate(x,z,floor,turn,relief,kind,wet,depth);
    }

    /** 已有建筑、官道、支路和野外设施的共用避让检查，不含本轮古迹。 */
    public boolean occupied(int x0, int z0, int x1, int z1) {
        if (world.intersectsCity(x0,z0,x1,z1) || world.intersectsSects(x0,z0,x1,z1)
                || world.intersectsSettlements(x0,z0,x1,z1)
                || lotus != null && lotus.intersects(x0,z0,x1,z1)
                || ridge != null && ridge.intersects(x0,z0,x1,z1)
                || mines.intersects(x0,minY,z0,x1,maxY,z1)
                || landmarks.intersects(x0,minY,z0,x1,maxY,z1)) return true;
        for (var site : arenas) if (site.bounds().intersects(x0,z0,x1,z1)) return true;
        int r = habitats.rules().integer("site_radius");
        for (var site : habitats.sites()) {
            if (site.x()+r >= x0 && site.x()-r <= x1 && site.z()+r >= z0 && site.z()-r <= z1) return true;
        }
        for (int cx=x0>>4; cx<=x1>>4; cx++) for (int cz=z0>>4; cz<=z1>>4; cz++) {
            long chunk = ChunkPos.asLong(cx,cz);
            if (roads.slice(chunk) != null || roads.foundingChunks().contains(chunk)) return true;
        }
        return false;
    }
}
