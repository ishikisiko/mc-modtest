package com.example.yuanxian.worldplan;

import com.example.yuanxian.worldplan.FieldBiomeRules.Domain;
import com.example.yuanxian.worldplan.FieldBiomeRules.Kind;
import com.example.yuanxian.worldplan.mine.StarterMineGeneration;
import com.example.yuanxian.worldplan.roads.RoadLayout;
import com.example.yuanxian.worldplan.wonder.FieldEncounterSites;
import com.example.yuanxian.worldplan.wonder.FoldedRidge;
import com.example.yuanxian.worldplan.wonder.HeavenStair;
import com.example.yuanxian.worldplan.wonder.LotusMountain;
import com.example.yuanxian.wilderness.habitat.HabitatLayout;
import net.minecraft.world.level.ChunkPos;
import it.unimi.dsi.fastutil.longs.LongSet;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Seeded biome field over the provincial ground, blended around fixed infrastructure. */
public final class FieldBiomeLayout {
    private record Rect(int minX, int minZ, int maxX, int maxZ) {
        int distance(int x, int z) {
            return Math.max(Math.max(0, Math.max(minX-x, x-maxX)), Math.max(minZ-z, z-maxZ));
        }
    }

    private record EncounterColumn(int height, Domain biome, double coverage) {}
    public record Column(int height, Domain encounter, ProvincialBiomeRules.Profile provincial, int liquidY) {
        public String biome() {
            return provincial != null ? provincial.biome() : encounter == null ? null : encounter.biome();
        }
        public boolean lava() {
            return provincial != null && provincial.terrain().fluid() == ProvincialBiomeRules.Fluid.LAVA;
        }
    }

    private final WorldPlan world;
    private final FieldBiomeRules rules;
    private final FieldBiomeTerrain terrain;
    private final RoadLayout roads;
    private final List<Rect> foundations;
    private final Map<Kind, Rect> arenas;
    private final ProvincialBiomeLayout provincial;
    private final OrdinaryLandRelief relief;
    private final TerraceSpillways spillways;

    public FieldBiomeLayout(WorldPlan world, RoadLayout roads, StarterMineGeneration mines, HabitatLayout habitats) {
        this.world = world;
        this.roads = roads;
        rules = world.rules().fieldBiomes;
        terrain = new FieldBiomeTerrain(world.seed(), world.rules().seaLevel, rules);
        arenas = Map.of();
        provincial = null;
        relief = null;
        spillways = null;
        var shapes = new ArrayList<Rect>();
        for (var r : world.graph().geometry().reservations())
            shapes.add(new Rect(r.minX(), r.minZ(), r.maxX(), r.maxZ()));
        // 接坡带比选址时留的空地宽，起伏和州域群系也要让出来。
        world.heavenStair().map(s -> s.reservation(HeavenStair.SLOPE - rules.foundationClearance))
                .ifPresent(r -> shapes.add(new Rect(r.minX(), r.minZ(), r.maxX(), r.maxZ())));
        var definition = mines.definition();
        mines.layout().ifPresent(m -> shapes.add(new Rect(m.minX(definition), m.minZ(definition),
                m.maxX(definition), m.maxZ(definition))));
        for (var m : mines.regional())
            shapes.add(new Rect(m.minX(definition), m.minZ(definition), m.maxX(definition), m.maxZ(definition)));
        mines.cavern().ifPresent(site -> {
            var box = site.bounds();
            shapes.add(new Rect(box.minX(), box.minZ(), box.maxX(), box.maxZ()));
            site.pad().ifPresent(p -> shapes.add(new Rect(p.minX(), p.minZ(), p.maxX(), p.maxZ())));
        });
        int margin = habitats.rules().integer("site_radius");
        for (var site : habitats.sites())
            shapes.add(new Rect(site.x()-margin, site.z()-margin, site.x()+margin, site.z()+margin));
        foundations = List.copyOf(shapes);
    }

    public FieldBiomeTerrain terrain() { return terrain; }
    public WorldPlan world() { return world; }
    public List<ProvincialBiomeLayout.Site> provincialSites() { return provincial == null ? List.of() : provincial.sites(); }

    private FieldBiomeLayout(FieldBiomeLayout base, Map<Kind, Rect> arenas, ProvincialBiomeLayout provincial,
                             OrdinaryLandRelief relief) {
        world = base.world;
        rules = base.rules;
        terrain = base.terrain;
        roads = base.roads;
        foundations = base.foundations;
        this.arenas = arenas;
        this.provincial = provincial;
        this.relief = relief;
        spillways = provincial == null ? null : TerraceSpillways.plan(this::sealed, provincial.sites(), world.rules());
    }

    public FieldBiomeLayout withProvincial(List<FieldEncounterSites.Site> sites, LotusMountain lotus, FoldedRidge ridge) {
        var bounds = new EnumMap<Kind, Rect>(Kind.class);
        for (var site : sites) {
            var b = site.bounds();
            bounds.put(site.domain().kind(), new Rect(b.minX(), b.minZ(), b.maxX(), b.maxZ()));
        }
        var anchored = new FieldBiomeLayout(this, Map.copyOf(bounds), null, null);
        var provincialLayout = world.rules().provincialBiomes == null ? null : new ProvincialBiomeLayout(anchored, sites, lotus, ridge);
        return new FieldBiomeLayout(anchored, anchored.arenas, provincialLayout, new OrdinaryLandRelief(anchored, roads, lotus, ridge));
    }

    public int height(int x, int z) {
        return surface(x, z).height();
    }

    public List<TerraceSpillways.Fall> waterfalls() {
        return spillways == null ? List.of() : spillways.falls();
    }

    public boolean flowsOverLip(int x, int z) {
        return spillways != null && spillways.isLip(x, z);
    }

    public Column surface(int x, int z) {
        var region = world.coreRegionAt(x,z).orElse(null);
        return surface(x, z, region == null ? "" : region.id(), world.surfaceY(x,z));
    }

    private Column surface(int x, int z, String region, int height) {
        if (spillways != null) {
            var cut = spillways.column(x, z);
            if (cut != null) return cut;
        }
        return sealed(x, z, region, height);
    }

    private Column sealed(int x, int z) {
        var region = world.coreRegionAt(x, z).orElse(null);
        return sealed(x, z, region == null ? "" : region.id(), world.surfaceY(x, z));
    }

    private Column sealed(int x, int z, String region, int height) {
        var column = unsealed(x, z, region, height);
        int level = column.liquidY();
        if (level <= world.rules().seaLevel || column.height() >= level) return column;
        // The higher edge owns the last block of bank. A sealed edge keeps its original top,
        // so this one non-recursive pass cannot uncover a neighbour, even across chunk borders.
        if (exposed(x - 1, z, level) || exposed(x + 1, z, level)
                || exposed(x, z - 1, level) || exposed(x, z + 1, level))
            return new Column(level, column.encounter(), column.provincial(), world.rules().seaLevel);
        return column;
    }

    private boolean exposed(int x, int z, int level) {
        var region = world.coreRegionAt(x, z).orElse(null);
        var neighbour = unsealed(x, z, region == null ? "" : region.id(), world.surfaceY(x, z));
        return Math.max(neighbour.height(), neighbour.liquidY()) < level;
    }

    private Column unsealed(int x, int z, String region, int height) {
        var original = encounterColumn(x, z, rules.region(region), height);
        var field = provincial == null ? null : provincial.surface(region, x, z, original.height());
        var profile = field == null ? null : field.profile();
        int floor = field == null ? original.height() : field.height();
        int liquid = field == null ? world.rules().seaLevel : field.liquidY();
        if (relief != null && floor >= liquid) {
            double coverage = Math.max(original.coverage(), field == null ? 0 : field.coverage());
            floor = Math.max(liquid, relief.height(x, z, floor, 1 - coverage));
        }
        return new Column(floor, profile == null ? original.biome() : null, profile, liquid);
    }

    private Domain domainAt(int x, int z) {
        var region = world.coreRegionAt(x,z).orElse(null);
        return region == null ? null : rules.region(region.id());
    }

    /** Survey the full landform first. Only a validated footprint can keep it at full strength. */
    public boolean canHost(Domain domain, int x, int z) {
        return domainAt(x,z) == domain && clearance(domain.region(),x,z) > domain.biomeWeight();
    }

    public int surveyHeight(Domain domain, int x, int z) {
        return blendedHeight(domain, x, z, world.surfaceY(x, z), clearance(domain.region(), x, z));
    }

    private int blendedHeight(Domain domain, int x, int z, int base, double weight) {
        return (int)Math.floor(base + (terrain.height(domain, x, z) - base) * weight);
    }

    public WorldPlan.Context apply(WorldPlan.Context base, int x, int z) {
        String region = base.core() ? base.regionId() : "";
        var column = surface(x, z, region, base.surfaceY());
        if (column.biome() == null && column.height() == base.surfaceY()) return base;
        String biome = column.biome() == null ? world.biomeAtSurface(world.rules().profile(base.profileId()),x,z,column.height())
                : column.biome();
        return new WorldPlan.Context(base.regionId(),base.displayName(),base.profileId(),base.core(),base.tier(),
                base.qi(),base.danger(),column.height(),biome);
    }

    private EncounterColumn encounterColumn(int x, int z, Domain domain, int base) {
        double weight = domain == null ? 0 : influence(domain,x,z);
        if (weight == 0) return new EncounterColumn(base, null, 0);
        int height = blendedHeight(domain, x, z, base, weight);
        boolean deep = domain.kind() == Kind.TIDE && height < world.rules().seaLevel-rules.tide.maximumBiomeDepth();
        return new EncounterColumn(height, weight > domain.biomeWeight() && !deep ? domain : null,
                ease(weight, domain.biomeWeight()));
    }

    private double influence(Domain domain, int x, int z) {
        double patch = terrain.weight(domain,x,z);
        var arena = arenas.get(domain.kind());
        if (arena != null) {
            int distance = arena.distance(x, z) - domain.clearance();
            patch = Math.max(patch, 1 - ease(distance, rules.arenaBlend));
        }
        return patch == 0 ? 0 : patch * clearance(domain.region(), x, z);
    }

    double foundationClearance(int x, int z, LongSet foundingRoadChunks) {
        int clear = rules.foundationClearance, reach = clear+rules.foundationBlend;
        int nearest = reach;
        for (var foundation : foundations) {
            nearest = Math.min(nearest,foundation.distance(x,z));
            if (nearest <= clear) return 0;
        }
        // Reserve the immediate terrain around each chunk containing a cross-province or sect road.
        for (int cz=(z-reach)>>4;cz<=(z+reach)>>4;cz++) for (int cx=(x-reach)>>4;cx<=(x+reach)>>4;cx++) {
            long chunk = ChunkPos.asLong(cx, cz);
            if (roads.slice(chunk) == null && (foundingRoadChunks == null || !foundingRoadChunks.contains(chunk))) continue;
            int west = cx<<4, north = cz<<4;
            int distance = Math.max(Math.max(west-x,x-west-15),Math.max(north-z,z-north-15));
            nearest = Math.min(nearest,distance);
            if (nearest <= clear) return 0;
        }
        return ease(nearest-clear,rules.foundationBlend);
    }

    double clearance(String regionId, int x, int z) {
        double foundation = foundationClearance(x, z, null);
        if (foundation == 0) return 0;
        double outerDistance = world.rules().coreRadius - StrictMath.hypot(x,z);
        double[] warped = world.geometry().warp(x,z);
        double own = Double.POSITIVE_INFINITY, neighbouring = Double.POSITIVE_INFINITY;
        for (var region : world.regions()) {
            double dx = warped[0]-region.x(), dz = warped[1]-region.z();
            double distance = dx*dx+dz*dz;
            if (region.id().equals(regionId)) own = distance;
            else neighbouring = Math.min(neighbouring,distance);
        }
        double borderDistance = Math.min(outerDistance,(Math.sqrt(neighbouring)-Math.sqrt(own))*.5);
        return foundation * ease(borderDistance, rules.foundationClearance + rules.foundationBlend);
    }

    private static double ease(double distance, double width) {
        double t = Math.clamp(distance/width,0,1);
        return t*t*(3-2*t);
    }
}
