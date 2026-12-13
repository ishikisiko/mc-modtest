package com.example.yuanxian.wilderness.dungeon;

import com.example.yuanxian.wilderness.WildernessRules;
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
import java.util.Comparator;
import java.util.List;
import java.util.SplittableRandom;

/** Survey complete reservations after the final road/sect selection. No terrain chunks are requested. */
public final class DungeonPlanner {
    private record Candidate(int x, int z, int floor, Rotation rotation, int relief) {
        boolean apart(int otherX, int otherZ, int distance) {
            long dx = x - otherX, dz = z - otherZ;
            return dx * dx + dz * dz >= (long) distance * distance;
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
        for (WorldPlan.Region region : world.regions()) {
            List<Candidate> sites = choose(region);
            for (int i = 0; i < sites.size(); i++) {
                var form = rules.forms().get(i);
                var site = sites.get(i);
                String id = region.id() + "_" + form.id();
                var origin = new BlockPos(site.x(),site.floor()-form.entry().getY(),site.z());
                selected.add(new DungeonLayout.Site(id,region.id(),form,origin,site.rotation(),
                        form.radius()+limits.skirt(),origin.getY()-limits.foundation(),
                        DungeonLayout.objectives(form,world.seed(),id)));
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
        // Order only by terrain cost. Ties retain the world's seeded survey order.
        candidates.sort(Comparator.comparingInt(c -> Math.max(0,c.relief()-limits.preferredRelief())));
        var choice = group(candidates,limits.preferredDistance());
        if (choice != null) return choice;
        choice = group(candidates,limits.minimumDistance());
        if (choice != null) return choice;

        // A crowded province gets a deterministic expanding search, not a missing building.
        int step = limits.grid();
        int cx = (int)center[0], cz = (int)center[1];
        for (int r = 0; r <= 2 * world.rules().coreRadius; r += step) {
            int previous = candidates.size();
            for (int d = -r; d <= r; d += step) {
                survey(host,cx+d,cz-r,random,candidates);
                if (r > 0) survey(host,cx+d,cz+r,random,candidates);
                if (Math.abs(d) < r) {
                    survey(host,cx-r,cz+d,random,candidates);
                    survey(host,cx+r,cz+d,random,candidates);
                }
            }
            if (previous == candidates.size()) continue;
            choice = group(candidates,limits.minimumDistance());
            if (choice != null) return choice;
        }
        throw new IllegalStateException("古迹选址不足：seed=" + world.seed() + "，州=" + host.id()
                + "，有效候选=" + candidates.size() + "，最小间距=" + limits.minimumDistance());
    }

    private List<Candidate> group(List<Candidate> candidates, int spacing) {
        for (int a = 0; a < candidates.size(); a++) {
            Candidate first = candidates.get(a);
            for (int b = a+1; b < candidates.size(); b++) {
                Candidate second = candidates.get(b);
                if (!first.apart(second.x(),second.z(),spacing)) continue;
                for (int c = b+1; c < candidates.size(); c++) {
                    Candidate third = candidates.get(c);
                    if (first.apart(third.x(),third.z(),spacing) && second.apart(third.x(),third.z(),spacing))
                        return List.of(first,second,third);
                }
            }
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
        int low = maxY, high = minY;
        int step = radius/2;
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
            var column = ground.surface(x+dx*step,z+dz*step);
            if (!dry(column)) return;
            low = Math.min(low,column.height());
            high = Math.max(high,column.height());
            if (high-low > limits.maximumRelief()) return;
        }
        Rotation rotation = Rotation.values()[random.nextInt(4)];
        var front = new BlockPos(0,0,-radius).rotate(rotation);
        int floor = ground.height(x+front.getX(),z+front.getZ());
        for (var form : rules.forms()) {
            var entry = form.entry().rotate(rotation);
            var landing = ground.surface(x+entry.getX(),z+entry.getZ());
            if (!dry(landing) || Math.abs(landing.height()-floor) > limits.entranceRelief()
                    || floor-form.entry().getY() < minY+limits.foundation()
                    || floor-form.entry().getY()+form.size().get(1) > maxY) return;
        }
        candidates.add(new Candidate(x,z,floor,rotation,high-low));
    }

    private boolean dry(FieldBiomeLayout.Column column) {
        return !column.lava() && column.height() >= column.liquidY();
    }

    private boolean occupied(int x0, int z0, int x1, int z1) {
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
