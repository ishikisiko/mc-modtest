package com.example.yuanxian.wilderness.landmark;

import com.example.yuanxian.wilderness.WildernessRules;
import com.example.yuanxian.wilderness.habitat.HabitatLayout;
import com.example.yuanxian.worldplan.FieldBiomeLayout;
import com.example.yuanxian.worldplan.ProvincialBiomeRules;
import com.example.yuanxian.worldplan.TerraceSpillways;
import com.example.yuanxian.worldplan.WorldPlan;
import com.example.yuanxian.worldplan.mine.StarterMineGeneration;
import com.example.yuanxian.worldplan.roads.RoadLayout;
import com.example.yuanxian.worldplan.roads.RoadRules;
import com.example.yuanxian.worldplan.wonder.FieldEncounterSites;
import com.example.yuanxian.worldplan.wonder.FoldedRidge;
import com.example.yuanxian.worldplan.wonder.HeavenStair;
import com.example.yuanxian.worldplan.wonder.LotusMountain;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Rotation;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;

/** Optional sites are selected against the finished terrain and reservations without loading chunks. */
public final class LandmarkLayout {
    public record RoadPoint(String route,int x,int z,double station,String from,String to) {}
    public record Site(String id,LandmarkRules.Form form,LandmarkRules.Layer layer,BlockPos origin,
                       Rotation rotation,RoadPoint road,BlockPos target,String inscription) {
        public BlockPos block(BlockPos local) {
            return origin.offset(transform(form,rotation,local.getX(),local.getY(),local.getZ()));
        }
        /** 世界坐标所在列对应的作者坐标，可以落在占地以外。 */
        BlockPos local(int x,int z) {
            int a=x-origin.getX(),b=z-origin.getZ();
            return switch(rotation){
                case NONE->new BlockPos(a,0,b);
                case CLOCKWISE_90->new BlockPos(b,0,form.depth()-1-a);
                case CLOCKWISE_180->new BlockPos(form.width()-1-a,0,form.depth()-1-b);
                case COUNTERCLOCKWISE_90->new BlockPos(form.width()-1-b,0,a);
            };
        }
        /** 世界坐标所在列的作者地面高度，相对结构基准。 */
        public int surfaceAt(int x,int z) {
            var at=local(x,z);
            return form.surfaceAt(at.getX(),at.getZ());
        }
        public BlockPos marker(String key) {
            BlockPos pos=form.marker(key);
            return pos==null?null:block(pos);
        }
        public BlockPos entrance() { return block(form.entry()); }
        public int width() { return swapsAxes(rotation)?form.depth():form.width(); }
        public int depth() { return swapsAxes(rotation)?form.width():form.depth(); }
        public int maxX() { return origin.getX()+width()-1; }
        public int maxZ() { return origin.getZ()+depth()-1; }
        public int minY() { return origin.getY()+form.bottom()-5; }
        public int maxY() { return origin.getY()+form.top()+2; }
        public boolean contains(int x,int y,int z) {
            return x>=origin.getX()&&x<=maxX()&&z>=origin.getZ()&&z<=maxZ()&&y>=minY()&&y<=maxY();
        }
        /** 索道站台门外的平地，不长树。 */
        boolean atLanding(int x,int y,int z) {
            return form.terrain()==LandmarkRules.Terrain.LIFT&&y>=minY()&&y<=maxY()&&LandmarkGround.away(this,x,z)<=LandmarkGround.APRON;
        }
    }

    private final LandmarkRules rules;
    private final List<Site> sites;
    private final Map<String,String> shortfalls;
    private final Map<Long,List<Site>> chunks;

    private LandmarkLayout(LandmarkRules rules,List<Site> sites,Map<String,String> shortfalls) {
        this.rules=rules;
        this.sites=List.copyOf(sites);
        this.shortfalls=java.util.Collections.unmodifiableMap(new LinkedHashMap<>(shortfalls));
        Map<Long,List<Site>> byChunk=new HashMap<>();
        for(Site site:sites) {
            int skirt=LandmarkGround.SKIRT;
            for(int x=site.origin().getX()-skirt>>4;x<=site.maxX()+skirt>>4;x++)
                for(int z=site.origin().getZ()-skirt>>4;z<=site.maxZ()+skirt>>4;z++)
                    byChunk.computeIfAbsent(ChunkPos.asLong(x,z),k->new ArrayList<>()).add(site);
        }
        byChunk.replaceAll((key,list)->List.copyOf(list));
        chunks=Map.copyOf(byChunk);
    }

    public static LandmarkLayout empty(){return new LandmarkLayout(null,List.of(),Map.of());}
    public LandmarkRules rules(){return rules;}
    public List<Site> sites(){return sites;}
    public Map<String,String> shortfalls(){return shortfalls;}
    public List<Site> at(ChunkPos chunk){return chunks.getOrDefault(chunk.toLong(),List.of());}
    public boolean reserved(int x,int y,int z){
        return chunks.getOrDefault(ChunkPos.asLong(x>>4,z>>4),List.of()).stream().anyMatch(site->site.contains(x,y,z)||site.atLanding(x,y,z));
    }
    public boolean intersects(int x0,int y0,int z0,int x1,int y1,int z1) {
        return sites.stream().anyMatch(site->site.origin().getX()<=x1&&site.maxX()>=x0
            &&site.origin().getZ()<=z1&&site.maxZ()>=z0&&site.minY()<=y1&&site.maxY()>=y0);
    }

    public static LandmarkLayout plan(WorldPlan world,FieldBiomeLayout fields,RoadLayout roads,RoadRules roadRules,
                                      StarterMineGeneration mines,HabitatLayout habitats,LotusMountain lotus,
                                      FoldedRidge ridge,List<FieldEncounterSites.Site> encounters,int minY,int maxY) {
        if(world.rules().landmarks==null||fields==null)return empty();
        return new Planner(world,fields,roads,roadRules,mines,habitats,lotus,ridge,encounters,minY,maxY).plan();
    }

    static BlockPos transform(LandmarkRules.Form form,Rotation rotation,int x,int y,int z) {
        return switch(rotation){
            case NONE->new BlockPos(x,y,z);
            case CLOCKWISE_90->new BlockPos(form.depth()-1-z,y,x);
            case CLOCKWISE_180->new BlockPos(form.width()-1-x,y,form.depth()-1-z);
            case COUNTERCLOCKWISE_90->new BlockPos(z,y,form.width()-1-x);
        };
    }

    private static boolean swapsAxes(Rotation rotation) {
        return rotation==Rotation.CLOCKWISE_90||rotation==Rotation.COUNTERCLOCKWISE_90;
    }

    private enum Reject { REGION,BIOME,WATER,SLOPE,ROAD,OWNED,SPACING }

    private static final class Planner {
        final WorldPlan world;
        final FieldBiomeLayout fields;
        final RoadLayout roads;
        final RoadRules roadRules;
        final StarterMineGeneration mines;
        final HabitatLayout habitats;
        final LotusMountain lotus;
        final FoldedRidge ridge;
        final List<FieldEncounterSites.Site> encounters;
        final List<TerraceSpillways.Fall> waterfalls;
        final LandmarkRules rules;
        final List<Site> found=new ArrayList<>();
        final Map<String,String> shortfalls=new LinkedHashMap<>();
        final Map<String,List<BlockPos>> anchors=new HashMap<>();
        final Map<String,List<RoadPoint>> regionRoads=new HashMap<>();
        final Map<String,List<Candidate>> crossings=new HashMap<>();
        /** 找到这么多处合格的陡坡后就从中挑选。 */
        static final int CLIFF_CHOICES=48;
        final RoadGrid grid;
        final int minY,maxY;
        final int roadTarget;

        Planner(WorldPlan world,FieldBiomeLayout fields,RoadLayout roads,RoadRules roadRules,
                StarterMineGeneration mines,HabitatLayout habitats,LotusMountain lotus,FoldedRidge ridge,
                List<FieldEncounterSites.Site> encounters,int minY,int maxY) {
            this.world=world;this.fields=fields;this.roads=roads;this.roadRules=roadRules;this.mines=mines;
            this.habitats=habitats;this.lotus=lotus;this.ridge=ridge;this.encounters=encounters;
            this.waterfalls = fields.waterfalls();
            this.rules=world.rules().landmarks;this.minY=minY;this.maxY=maxY;
            roadTarget=rules.budget(world.rules().coreRadius).base().values().stream().mapToInt(i->i).sum()
                *rules.terrain("base_road_percent")/100;
            grid=new RoadGrid(roads,rules.terrain("road_sample_step"));
            for(var point:grid.points) {
                String region=world.coreRegionAt(point.x(),point.z()).map(WorldPlan.Region::id).orElse("");
                if(!region.isEmpty())regionRoads.computeIfAbsent(region,k->new ArrayList<>()).add(point);
            }
            for(var site:fields.provincialSites())
                anchors.computeIfAbsent(site.profile().biome(),k->new ArrayList<>()).add(new BlockPos(site.x(),site.base(),site.z()));
            for(var site:encounters)
                anchors.computeIfAbsent(site.domain().biome(),k->new ArrayList<>()).add(site.home());
        }

        LandmarkLayout plan() {
            var budget=rules.budget(world.rules().coreRadius);
            // 过境点不能随意挪远，先给五段没有关隘的官道留出碑亭位置。
            for (var border : rules.borders) chooseStele(border);
            // Find an example of each form before allocating its repeat slots.
            for(var layer:List.of(LandmarkRules.Layer.BASE,LandmarkRules.Layer.WILD)) {
                var slots=budget.slots(layer);
                int rounds=slots.values().stream().mapToInt(i->i).max().orElse(0);
                for(int round=0;round<rounds;round++)for(var form:rules.forms.values()) {
                    if(slots.getOrDefault(form.id(),0)>round)choose(form,layer,round);
                }
            }
            rules.regional.forEach((key, rule) -> {
                for (String region : rule.regions()) chooseRegional(rules.forms.get(key), region);
            });
            if(!shortfalls.isEmpty())org.slf4j.LoggerFactory.getLogger(LandmarkLayout.class)
                .warn("野外结构落点缺位，seed={}，实际 {} 处，缺位={}",world.seed(),found.size(),shortfalls);
            return new LandmarkLayout(rules,found,shortfalls);
        }

        private void chooseStele(LandmarkRules.Border border) {
            var form = rules.forms.get("border_stele");
            String id = form.id() + "_" + border.from() + "_" + border.to();
            var rejected = new EnumMap<Reject, Integer>(Reject.class);
            var candidates = BorderStele.approaches(world, roads, rules, border);
            int low = rules.terrain("border_entry_min"), high = rules.terrain("border_entry_max");
            for (var approach : candidates) {
                RoadPoint road = approach.road();
                Rotation rotation = approach.rotation();
                var offset = transform(form, rotation, form.entry().getX(), 0, form.entry().getZ());
                Direction back = rotation.rotate(Direction.NORTH);
                for (int distance = low; distance <= high; distance++) {
                    int x = road.x() + back.getStepX() * distance - offset.getX();
                    int z = road.z() + back.getStepZ() * distance - offset.getZ();
                    var fit = fit(id, form, LandmarkRules.Layer.REGIONAL, rotation, x, z, rejected, null, approach);
                    if (fit != null) {
                        found.add(fit.site());
                        return;
                    }
                }
            }
            shortfalls.put(id, candidates.isEmpty() ? "没有可用的官道过境段" : "州界附近没有可步行到达的空地 " + rejected);
        }

        private void chooseRegional(LandmarkRules.Form form, String region) {
            String id = form.id() + "_" + region;
            var rejected = new EnumMap<Reject, Integer>(Reject.class);
            var random = new SplittableRandom(WildernessRules.mix(world.seed() ^ WildernessRules.mix(id.hashCode())));
            if (form.terrain() == LandmarkRules.Terrain.BRIDGE) {
                if (chooseWaterside(id, form, region, LandmarkRules.Layer.REGIONAL, random, rejected)) return;
            } else {
                var host = world.regions().stream().filter(r -> r.id().equals(region)).findFirst().orElseThrow();
                int radius = rules.terrain("regional_survey_radius");
                for (int n = 0; n < rules.terrain("attempts_per_slot"); n++) {
                    int x = host.x() + random.nextInt(-radius, radius + 1);
                    int z = host.z() + random.nextInt(-radius, radius + 1);
                    Rotation rotation = Rotation.values()[random.nextInt(4)];
                    var fit = fit(id, form, LandmarkRules.Layer.REGIONAL, rotation, x, z, rejected, region, null);
                    if (fit != null) {
                        found.add(fit.site());
                        return;
                    }
                }
            }
            shortfalls.put(id, "本州没有合适的" + (form.terrain() == LandmarkRules.Terrain.BRIDGE ? "窄水道" : "野外空地") + rejected);
        }

        /** 先从相应地貌里找水面、冰湖或熔岩，再按各自的入口和桥头复查岸线。 */
        private boolean chooseWaterside(String id, LandmarkRules.Form form, String region, LandmarkRules.Layer layer,
                                        SplittableRandom random, Map<Reject, Integer> rejected) {
            var fluid = switch (form.terrain()) {
                case CHASM -> ProvincialBiomeRules.Fluid.LAVA;
                case FROZEN_SHORE -> ProvincialBiomeRules.Fluid.ICE;
                default -> ProvincialBiomeRules.Fluid.WATER;
            };
            int step = rules.terrain("river_survey_step");
            var centers = new ArrayList<BlockPos>();
            for (var site : fields.provincialSites()) {
                var profile = site.profile();
                if (!profile.region().equals(region) || profile.terrain().fluid() != fluid) continue;
                if (!form.biome().isEmpty() && !profile.biome().equals(form.biome())) continue;
                int radius = Math.max(profile.width(), profile.depth()) / 2;
                for (int dx = -radius; dx <= radius; dx += step) for (int dz = -radius; dz <= radius; dz += step)
                    centers.add(new BlockPos(site.x() + dx, 0, site.z() + dz));
            }
            java.util.Collections.shuffle(centers, new java.util.Random(random.nextLong()));
            var rotations = form.terrain() == LandmarkRules.Terrain.FROZEN_SHORE
                    ? List.of(Rotation.values()) : List.of(Rotation.NONE, Rotation.CLOCKWISE_90);
            for (var center : centers) {
                var column = fields.surface(center.getX(), center.getZ());
                if (!wet(column) || column.lava() != (fluid == ProvincialBiomeRules.Fluid.LAVA)) continue;
                if (!form.biome().isEmpty() && !isBiome(column, form.biome())) continue;
                for (Rotation rotation : rotations) {
                    int x = center.getX() - (swapsAxes(rotation) ? form.depth() : form.width()) / 2;
                    int z = center.getZ() - (swapsAxes(rotation) ? form.width() : form.depth()) / 2;
                    var fit = fit(id, form, layer, rotation, x, z, rejected, region, null);
                    if (fit != null) {
                        found.add(fit.site());
                        return true;
                    }
                }
            }
            return false;
        }

        void choose(LandmarkRules.Form form,LandmarkRules.Layer layer,int slot) {
            String id=form.id()+"_"+layer.name().toLowerCase(java.util.Locale.ROOT)+"_"+slot;
            var seed=WildernessRules.mix(world.seed()^WildernessRules.mix(id.hashCode()));
            var random=new SplittableRandom(seed);
            List<BlockPos> sites=anchors.getOrDefault(form.biome(),List.of());
            if(form.terrain()==LandmarkRules.Terrain.LIFT) {
                chooseCliff(id,form,layer,seed,sites);
                return;
            }
            boolean coast=form.terrain()==LandmarkRules.Terrain.SHORE||form.terrain()==LandmarkRules.Terrain.BRIDGE;
            int attempts=rules.terrain(coast?"water_attempts_per_slot":"attempts_per_slot"),radius=rules.terrain("survey_radius");
            List<RoadPoint> routePoints=regionRoads.getOrDefault(form.region(),List.of());
            // 本州没有对应群系时，能沿路落点的结构仍可放在官道旁。
            boolean onlyRoad=sites.isEmpty()&&layer==LandmarkRules.Layer.BASE&&rules.canUseRoadside(form)&&!routePoints.isEmpty();
            if(sites.isEmpty()&&!onlyRoad) {
                shortfalls.put(id,"对应群系未选出合适地块");
                return;
            }
            boolean seekRoad=layer==LandmarkRules.Layer.BASE&&!coast&&!routePoints.isEmpty()
                &&found.stream().filter(s->s.layer()==LandmarkRules.Layer.BASE&&s.road()!=null).count()<roadTarget;
            var rejected=new EnumMap<Reject,Integer>(Reject.class);
            if (form.terrain() == LandmarkRules.Terrain.CHASM || form.terrain() == LandmarkRules.Terrain.FROZEN_SHORE) {
                if (!chooseWaterside(id, form, form.region(), layer, random, rejected)) {
                    String reason = form.terrain() == LandmarkRules.Terrain.CHASM ? "没有两岸可通行的窄熔沟" : "没有适合靠船的冰岸";
                    shortfalls.put(id, reason + " " + rejected);
                }
                return;
            }
            if (form.marker("waterfall_view") != null && chooseOverlook(id, form, layer, seed, rejected)) return;
            if(form.terrain()==LandmarkRules.Terrain.BRIDGE){
                var points=new ArrayList<>(crossings.computeIfAbsent(form.id(),unused->surveyCrossings(form,sites)));
                java.util.Collections.shuffle(points,new java.util.Random(seed));
                for(var point:points){
                    Stat fit=fit(id,form,layer,point.rotation(),point.x(),point.z(),rejected);
                    if(fit!=null){found.add(fit.site());return;}
                }
            }
            Stat best=null;
            for(int n=0;n<attempts;n++) {
                boolean near=onlyRoad||seekRoad&&n%3!=2;
                var rotation=Rotation.values()[random.nextInt(4)];
                int x,z;
                if(near) {
                    var route=routePoints.get(random.nextInt(routePoints.size()));
                    int offset=random.nextInt(rules.terrain("road_site_min"),rules.terrain("road_site_max")+1);
                    double angle=random.nextDouble(Math.PI*2);
                    x=route.x()+(int)Math.round(Math.cos(angle)*offset);
                    z=route.z()+(int)Math.round(Math.sin(angle)*offset);
                } else {
                    var anchor=sites.get(n%sites.size());
                    double angle=random.nextDouble(Math.PI*2),range=Math.sqrt(random.nextDouble())*radius;
                    x=anchor.getX()+(int)Math.round(Math.cos(angle)*range);
                    z=anchor.getZ()+(int)Math.round(Math.sin(angle)*range);
                }
                Stat fit=fit(id,form,layer,rotation,x,z,rejected);
                if(fit!=null&&(best==null||fit.score()>best.score()))best=fit;
                if(best!=null&&(!seekRoad||best.score()>=12||n>=attempts/3))break;
            }
            if(best==null)shortfalls.put(id,"候选耗尽 "+rejected);
            else found.add(best.site());
        }

        private record Stat(Site site,int score) {}
        private record Candidate(int x,int z,Rotation rotation) {}

        /** The authored opening looks along local +Z. Prefer a dry bank facing the front of a fall. */
        private boolean chooseOverlook(String id, LandmarkRules.Form form, LandmarkRules.Layer layer, long seed,
                                       Map<Reject, Integer> rejected) {
            var falls = new ArrayList<>(waterfalls);
            java.util.Collections.shuffle(falls, new java.util.Random(seed));
            var eye = form.marker("waterfall_view");
            int nearest = rules.terrain("waterfall_view_min"), farthest = rules.terrain("waterfall_view_max");
            for (var fall : falls) {
                Rotation facing = fall.dx() > 0 ? Rotation.CLOCKWISE_90 : fall.dx() < 0 ? Rotation.COUNTERCLOCKWISE_90
                        : fall.dz() > 0 ? Rotation.CLOCKWISE_180 : Rotation.NONE;
                var offset = transform(form, facing, eye.getX(), eye.getY(), eye.getZ());
                for (int d = nearest; d <= farthest; d += 4) {
                    int x = fall.x() + d * fall.dx(), z = fall.z() + d * fall.dz();
                    var fit = fit(id, form, layer, facing, x - offset.getX(), z - offset.getZ(), rejected);
                    if (fit == null) continue;
                    int y = fit.site().marker("waterfall_view").getY();
                    int targetY = (fall.top() + fall.bottom()) / 2;
                    boolean clear = true;
                    for (int n = 1; n < d; n++) {
                        int floor = fields.height(fall.x() + n * fall.dx(), fall.z() + n * fall.dz());
                        if (floor > targetY + (y - targetY) * (double)n / d) { clear = false; break; }
                    }
                    if (clear) {
                        found.add(fit.site());
                        return true;
                    }
                }
            }
            return false;
        }

        /** 先在对应群系里找落差合适的陡坡，找不到再看全州。合格的几处里取沿路且动土最少的一处。 */
        private void chooseCliff(String id,LandmarkRules.Form form,LandmarkRules.Layer layer,long seed,List<BlockPos> anchors) {
            var rejected=new EnumMap<Reject,Integer>(Reject.class);
            for(boolean wide:rules.canLeaveBiome(form)?new boolean[]{false,true}:new boolean[]{false}) {
                var points=surveyCliffs(form,anchors,wide);
                java.util.Collections.shuffle(points,new java.util.Random(seed));
                Stat best=null;
                int work=0,seen=0;
                for(var point:points) {
                    Stat fit=fit(id,form,layer,point.rotation(),point.x(),point.z(),rejected);
                    if(fit==null)continue;
                    int moved=earthwork(fit.site());
                    if(best==null||fit.score()>best.score()||fit.score()==best.score()&&moved<work){best=fit;work=moved;}
                    if(++seen==CLIFF_CHOICES)break;
                }
                if(best!=null){found.add(best.site());return;}
            }
            shortfalls.put(id,"候选耗尽 "+rejected);
        }

        private List<Candidate> surveyCliffs(LandmarkRules.Form form,List<BlockPos> anchors,boolean wide) {
            var result=new ArrayList<Candidate>();
            if(wide) {
                int step=rules.terrain("lift_region_step"),radius=world.rules().coreRadius/step*step;
                for(int x=-radius;x<=radius;x+=step)for(int z=-radius;z<=radius;z+=step)
                    if(inRegion(form.region(),x,z))addCliffs(form,x,z,result);
            } else {
                int step=rules.terrain("lift_survey_step"),radius=rules.terrain("survey_radius");
                for(var anchor:anchors)for(int dx=-radius;dx<=radius;dx+=step)for(int dz=-radius;dz<=radius;dz+=step)
                    if(rangeSquared(dx,dz)<=square(radius)&&isBiome(fields.surface(anchor.getX()+dx,anchor.getZ()+dz),form.biome()))
                        addCliffs(form,anchor.getX()+dx,anchor.getZ()+dz,result);
            }
            return result;
        }

        /** 把下站入口放在这一列，四个朝向里留下落差和站距相称的。 */
        private void addCliffs(LandmarkRules.Form form,int x,int z,List<Candidate> result) {
            BlockPos low=form.marker("lower_entry"),high=form.marker("upper_entry");
            var foot=fields.surface(x,z);
            if(wet(foot)||foot.lava())return;
            for(var rotation:Rotation.values()) {
                BlockPos a=transform(form,rotation,low.getX(),0,low.getZ()),b=transform(form,rotation,high.getX(),0,high.getZ());
                int rise=fields.height(x-a.getX()+b.getX(),z-a.getZ()+b.getZ())-foot.height();
                if(Math.abs(rise-high.getY()+low.getY())<=liftSlack())result.add(new Candidate(x-a.getX(),z-a.getZ(),rotation));
            }
        }

        /** 两站各削填一半时，自然落差与站距最多能差多少。 */
        private int liftSlack() {return 2*rules.terrain("maximum_terrain_cut");}

        private int earthwork(Site site) {
            int moved=0,skirt=LandmarkGround.SKIRT;
            for(int x=site.origin().getX()-skirt;x<=site.maxX()+skirt;x++)for(int z=site.origin().getZ()-skirt;z<=site.maxZ()+skirt;z++) {
                var column=fields.surface(x,z);
                moved+=Math.abs(settled(site,x,z,column)-column.height());
            }
            return moved;
        }

        private int settled(Site site,int x,int z,FieldBiomeLayout.Column column) {
            return LandmarkGround.settled(site,rules,x,z,LandmarkGround.away(site,x,z),column);
        }

        private List<Candidate> surveyCrossings(LandmarkRules.Form form,List<BlockPos> anchors) {
            int step=rules.terrain("bridge_survey_step"),radius=rules.terrain("survey_radius");
            int halfSpan=form.depth()/2;
            var result=new ArrayList<Candidate>();
            for(var anchor:anchors)for(int dx=-radius;dx<=radius;dx+=step)for(int dz=-radius;dz<=radius;dz+=step){
                if(rangeSquared(dx,dz)>square(radius))continue;
                int x=anchor.getX()+dx,z=anchor.getZ()+dz;
                var center=fields.surface(x,z);
                if(!wet(center)||!isBiome(center,form.biome()))continue;
                for(var rotation:List.of(Rotation.NONE,Rotation.CLOCKWISE_90)){
                    boolean acrossX=swapsAxes(rotation);
                    var first=fields.surface(x-(acrossX?halfSpan:0),z-(acrossX?0:halfSpan));
                    var other=fields.surface(x+(acrossX?halfSpan:0),z+(acrossX?0:halfSpan));
                    if(wet(first)||wet(other)||Math.abs(first.height()-other.height())>2)continue;
                    result.add(new Candidate(x-(acrossX?halfSpan:form.width()/2),
                        z-(acrossX?form.width()/2:halfSpan),rotation));
                }
            }
            return List.copyOf(result);
        }

        Stat fit(String id,LandmarkRules.Form form,LandmarkRules.Layer layer,Rotation rotation,int x,int z,
                 Map<Reject,Integer> rejected) {
            return fit(id, form, layer, rotation, x, z, rejected, form.region(), null);
        }

        private Stat fit(String id, LandmarkRules.Form form, LandmarkRules.Layer layer, Rotation rotation, int x, int z,
                         Map<Reject, Integer> rejected, String region, BorderStele.Approach stele) {
            int width=swapsAxes(rotation)?form.depth():form.width(),depth=swapsAxes(rotation)?form.width():form.depth();
            int xx=x+width-1,zz=z+depth-1,cx=x+width/2,cz=z+depth/2;
            var entry=transform(form,rotation,form.entry().getX(),0,form.entry().getZ()).offset(x,0,z);
            if (stele == null) {
                if (!inRegion(region, cx, cz) || !inRegion(region, entry.getX(), entry.getZ())) return reject(rejected, Reject.REGION);
            } else {
                var link = stele.road();
                if (!inRegion(link.from(), cx, cz) && !inRegion(link.to(), cx, cz)) return reject(rejected, Reject.REGION);
            }
            var center=fields.surface(cx,cz);
            var shore=fields.surface(entry.getX(),entry.getZ());
            boolean nativeBiome=isBiome(center,form.biome())||isBiome(shore,form.biome());
            boolean roadside=layer==LandmarkRules.Layer.BASE&&rules.canUseRoadside(form);
            boolean anywhere=rules.canLeaveBiome(form) || layer == LandmarkRules.Layer.REGIONAL;
            if (layer == LandmarkRules.Layer.REGIONAL && form.terrain() == LandmarkRules.Terrain.LAND && stele == null) {
                var allowed = rules.regional.get(form.id()).biomes();
                if (center.biome() != null || shore.biome() != null
                        || !allowed.contains(fields.apply(world.sample(cx, cz), cx, cz).biome())) return reject(rejected, Reject.BIOME);
            }
            if(!nativeBiome&&!roadside&&!anywhere)return reject(rejected,Reject.BIOME);
            int wildDistance=rules.terrain("wild_road_min")+rules.terrain("road_sample_step");
            var road=stele == null ? grid.nearest(entry.getX(),entry.getZ(),wildDistance) : stele.road();
            int nearMin=rules.terrain("road_site_min"),nearMax=rules.terrain("road_site_max");
            int roadDistance=road==null?Integer.MAX_VALUE:
                (int)Math.round(Math.sqrt(rangeSquared(road.x()-entry.getX(),road.z()-entry.getZ())));
            if(stele == null && roadDistance<nearMin || layer==LandmarkRules.Layer.WILD&&roadDistance<wildDistance)
                return reject(rejected,Reject.ROAD);
            var link=roadDistance<=nearMax&&form.terrain()!=LandmarkRules.Terrain.SUBMERGED
                &&walkableApproach(entry,road)?road:null;
            if (stele != null && link == null) return reject(rejected, Reject.ROAD);
            if(!nativeBiome&&!anywhere&&link==null)return reject(rejected,Reject.BIOME);
            int margin=rules.terrain("reservation_margin");
            if (waterfalls.stream().anyMatch(f -> f.x() >= x - margin && f.x() <= xx + margin
                    && f.z() >= z - margin && f.z() <= zz + margin)) return reject(rejected, Reject.WATER);
            if(world.intersectsCity(x-margin,z-margin,xx+margin,zz+margin)
                ||world.intersectsSects(x-margin,z-margin,xx+margin,zz+margin)
                ||world.intersectsSettlements(x-margin,z-margin,xx+margin,zz+margin)
                ||world.heavenStair().filter(stair -> stair.intersects(x,z,xx,zz,HeavenStair.SLOPE+margin)).isPresent()
                ||lotus!=null&&lotus.intersects(x-margin,z-margin,xx+margin,zz+margin)
                ||ridge!=null&&ridge.intersects(x-margin,z-margin,xx+margin,zz+margin)
                ||encounters.stream().anyMatch(s->s.bounds().intersects(x-margin,z-margin,xx+margin,zz+margin)))
                return reject(rejected,Reject.OWNED);
            int minimum=rules.terrain("minimum_spacing"),same=rules.repeatSpacing(form);
            if(found.stream().anyMatch(s->rangeSquared(s.origin().getX()+s.width()/2-cx,s.origin().getZ()+s.depth()/2-cz)
                        <square(s.form().id().equals(form.id())?same:minimum)))
                return reject(rejected,Reject.SPACING);
            int y=shore.height()-form.surfaceAt(form.entry().getX(),form.entry().getZ());
            switch(form.terrain()){
                case LAND -> { if(wet(shore)||wet(center))return reject(rejected,Reject.WATER); }
                case FROZEN_SHORE -> {
                    y = center.liquidY();
                    var bank = form.marker("bank");
                    if (!wet(shore) || shore.liquidY() != y
                            || !joinsDeck(atColumn(form, rotation, x, z, bank), y + bank.getY())
                            || !joinsDeck(atColumn(form, rotation, x, z, bank.north()), y + bank.getY()))
                        return reject(rejected, Reject.WATER);
                }
                case CHASM -> {
                    if (wet(shore) || wet(atColumn(form, rotation, x, z, form.marker("far_end"))))
                        return reject(rejected, Reject.WATER);
                    y = center.liquidY() - 1 - form.marker("lava").getY();
                }
                case SUBMERGED -> {
                    y=center.liquidY()-1;
                    if(!wet(center)||center.lava()||center.height()>y-2||center.height()<y-8)
                        return reject(rejected,Reject.WATER);
                }
                case SHORE -> {
                    var pos=form.marker("raft");
                    var water=pos==null?center:atColumn(form,rotation,x,z,pos);
                    if(!wet(water)||water.lava()||wet(shore)||Math.abs(water.liquidY()-shore.height())>2)
                        return reject(rejected,Reject.WATER);
                    y=water.liquidY();
                }
                case BRIDGE -> {
                    if (form.marker("far_end") != null) {
                        y = center.liquidY();
                        if (!wet(center) || center.lava() || !riverBanks(form, rotation, x, z, y))
                            return reject(rejected, Reject.WATER);
                        break;
                    }
                    var farEnd=new BlockPos(form.width()/2,0,0);
                    var far=atColumn(form,rotation,x,z,farEnd);
                    y=Math.max(center.liquidY(),Math.min(shore.height(),far.height()));
                    var nearBank=atColumn(form,rotation,x,z,form.entry().south());
                    var farBank=atColumn(form,rotation,x,z,farEnd.north());
                    if(!joinsDeck(shore,y)||!joinsDeck(far,y)||!wet(center)||center.lava()
                        ||!joinsDeck(nearBank,y)||!joinsDeck(farBank,y))
                        return reject(rejected,Reject.WATER);
                }
                case LIFT -> {
                    var lowEntry=form.marker("lower_entry");
                    var highEntry=form.marker("upper_entry");
                    var low=atColumn(form,rotation,x,z,lowEntry);
                    var high=atColumn(form,rotation,x,z,highEntry);
                    int spare=high.height()-low.height()-highEntry.getY()+lowEntry.getY();
                    if(wet(low)||wet(high)||low.lava()||high.lava()||Math.abs(spare)>liftSlack())
                        return reject(rejected,Reject.SLOPE);
                    y=low.height()+Math.floorDiv(spare,2);
                }
            }
            double nearestStop=link==null?Double.POSITIVE_INFINITY:found.stream()
                .filter(s->s.road()!=null&&s.road().route().equals(link.route()))
                .mapToDouble(s->Math.abs(s.road().station()-link.station())).min().orElse(Double.POSITIVE_INFINITY);
            if(nearestStop<rules.terrain("road_step_min"))return reject(rejected,Reject.SPACING);
            var temp=new Site(id,form,layer,new BlockPos(x,y,z),rotation,link,null,stele == null ? null : stele.inscription());
            int skirt = stele != null || form.terrain() == LandmarkRules.Terrain.CHASM
                    || form.terrain() == LandmarkRules.Terrain.FROZEN_SHORE ? LandmarkGround.SKIRT : 0;
            if(temp.minY()<minY||temp.maxY()>=maxY||roads.intersects(world,roadRules,x-skirt,temp.minY(),z-skirt,xx+skirt,temp.maxY(),zz+skirt)
                ||mines.intersects(x,temp.minY(),z,xx,temp.maxY(),zz)
                ||habitats.sites().stream().anyMatch(s->s.x()+habitats.rules().integer("site_radius")+margin>=x
                    &&s.x()-habitats.rules().integer("site_radius")-margin<=xx
                    &&s.z()+habitats.rules().integer("site_radius")+margin>=z
                    &&s.z()-habitats.rules().integer("site_radius")-margin<=zz))
                return reject(rejected,Reject.OWNED);
            if(!fitsGround(temp))return reject(rejected,Reject.SLOPE);
            if(form.marker("raft")!=null&&!raftWater(temp))return reject(rejected,Reject.WATER);
            BlockPos target=form.id().equals("shell_beacon")?beaconTarget(cx,cz):null;
            if(form.id().equals("shell_beacon")&&target==null)return reject(rejected,Reject.WATER);
            int score=link==null?4:nearestStop<=rules.terrain("road_step_target")||!Double.isFinite(nearestStop)?12:8;
            return new Stat(target == null ? temp : new Site(id,form,layer,temp.origin(),rotation,link,target,null),score);
        }

        private boolean riverBanks(LandmarkRules.Form form, Rotation rotation, int x, int z, int water) {
            var first = form.entry();
            var last = form.marker("far_end");
            for (var end : List.of(first, last)) {
                int height = water + form.surfaceAt(end.getX(), end.getZ());
                var outside = end.getX() == 0 ? end.west() : end.east();
                if (!joinsDeck(atColumn(form, rotation, x, z, end), height)
                        || !joinsDeck(atColumn(form, rotation, x, z, outside), height)) return false;
            }
            // 石墩两侧都应留有流水，桥孔不能陷进岸土。
            for (int u : new int[]{form.width()/2 - 3, form.width()/2 + 2}) {
                var stream = atColumn(form, rotation, x, z, new BlockPos(u, 0, first.getZ()));
                if (!wet(stream) || stream.lava() || stream.liquidY() != water) return false;
            }
            return true;
        }

        private boolean joinsDeck(FieldBiomeLayout.Column column,int height) {
            return !wet(column)&&!column.lava()&&Math.abs(column.height()-height)<=1;
        }

        private boolean walkableApproach(BlockPos entry,RoadPoint road) {
            int x=entry.getX(),z=entry.getZ();
            int dx=Math.abs(road.x()-x),dz=Math.abs(road.z()-z);
            int sx=Integer.signum(road.x()-x),sz=Integer.signum(road.z()-z);
            int progressX=0,progressZ=0,previous=fields.height(x,z);
            while(progressX<dx||progressZ<dz){
                if((2*progressX+1)*dz<(2*progressZ+1)*dx){
                    x+=sx;progressX++;
                }else{
                    z+=sz;progressZ++;
                }
                var roadCell=roads.at(x,z);
                if(roadCell!=null)return roads.towerAt(x,z)==null && !roadCell.obstructed()
                        && Math.abs(Math.floorDiv(roadCell.feet2(),2)-previous)<=1;
                var col=fields.surface(x,z);
                if(wet(col)||col.lava()||Math.abs(col.height()-previous)>1)return false;
                previous=col.height();
            }
            return false;
        }

        private boolean fitsGround(Site site) {
            var form=site.form();
            var mode=form.terrain();
            int fill=rules.terrain("maximum_foundation_depth"),cut=rules.terrain("maximum_terrain_cut");
            if(mode==LandmarkRules.Terrain.LIFT)return liftClear(site,cut)&&landingsHold(site)&&leadsAway(site);
            if (mode == LandmarkRules.Terrain.CHASM || mode == LandmarkRules.Terrain.FROZEN_SHORE)
                return fitsBanks(site, cut, fill);
            if (site.layer() == LandmarkRules.Layer.REGIONAL && mode == LandmarkRules.Terrain.LAND) {
                for (int x = site.origin().getX(); x <= site.maxX(); x++) for (int z = site.origin().getZ(); z <= site.maxZ(); z++) {
                    var col = fields.surface(x, z);
                    int ground = site.origin().getY() + site.surfaceAt(x, z);
                    if (wet(col) || col.lava() || ground < col.liquidY() || ground != settled(site, x, z, col)) return false;
                }
                return true;
            }
            for(int x=1;x<form.width();x+=3)for(int z=1;z<form.depth();z+=3) {
                var pos=site.block(new BlockPos(x,0,z));var col=fields.surface(pos.getX(),pos.getZ());
                if(col.lava())return false;
                int delta=col.height()-site.origin().getY()-form.surfaceAt(x,z);
                if(mode==LandmarkRules.Terrain.SUBMERGED) {
                    if(!wet(col)||delta>cut||delta< -fill-2)return false;
                } else if(mode==LandmarkRules.Terrain.LAND&& (delta>cut||delta< -fill))return false;
                else if(mode!=LandmarkRules.Terrain.LAND&& (delta>cut+1||delta< -fill-4))return false;
            }
            return true;
        }

        /** 冰壳和桥台按同一液面施工。绕开落差、异种液体和需要大幅削填的岸坡。 */
        private boolean fitsBanks(Site site, int cut, int fill) {
            var form = site.form();
            boolean chasm = form.terrain() == LandmarkRules.Terrain.CHASM;
            int level = chasm ? site.marker("lava").getY() + 1 : site.origin().getY();
            if (chasm && !spansLava(site, level)) return false;
            for (int x = site.origin().getX(); x <= site.maxX(); x++) for (int z = site.origin().getZ(); z <= site.maxZ(); z++) {
                var column = fields.surface(x, z);
                if (!isBiome(column, form.biome())) return false;
                if (wet(column)) {
                    if (column.liquidY() != level) return false;
                } else {
                    int ground = Math.max(level, site.origin().getY() + site.surfaceAt(x, z));
                    if (column.height() < ground - fill || column.height() > ground + cut) return false;
                }
            }
            return true;
        }

        /** 桥下要有贯穿占地的熔岩，桥头两侧各留两格宽的干地，沿施工后的坡面能走出占地。 */
        private boolean spansLava(Site site, int level) {
            var form = site.form();
            int mid = form.marker("lava").getX();
            for (int z = 0; z < form.depth(); z++) {
                var pos = site.block(new BlockPos(mid, 0, z));
                var column = fields.surface(pos.getX(), pos.getZ());
                if (!column.lava() || !wet(column) || column.liquidY() != level) return false;
            }
            for (var end : List.of(form.entry(), form.marker("far_end"))) {
                int step = end.getX() == 0 ? -1 : 1;
                for (int dz = -1; dz <= 0; dz++) {
                    int last = site.origin().getY();
                    for (int n = 0; n <= LandmarkGround.SKIRT + 1; n++) {
                        var at = site.block(end.offset(n * step, 0, dz));
                        var column = fields.surface(at.getX(), at.getZ());
                        if (wet(column) || !isBiome(column, form.biome())) return false;
                        int height = settled(site, at.getX(), at.getZ(), column);
                        if (Math.abs(height - last) > 1) return false;
                        last = height;
                    }
                }
            }
            return true;
        }

        private boolean raftWater(Site site) {
            BlockPos center=site.marker("raft");
            for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++){
                var column=fields.surface(center.getX()+dx,center.getZ()+dz);
                if(!wet(column)||column.lava()||column.liquidY()!=center.getY())return false;
            }
            return true;
        }

        private boolean liftClear(Site site,int cut) {
            var lower=site.marker("lift_low_center");
            var upper=site.marker("lift_high_center");
            int rise=upper.getY()-lower.getY();
            for(int i=0;i<=rise;i++){
                int x=lower.getX()+(int)Math.round((upper.getX()-lower.getX())*(double)i/rise);
                int z=lower.getZ()+(int)Math.round((upper.getZ()-lower.getZ())*(double)i/rise);
                for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++)
                    if(fields.height(x+dx,z+dz)>lower.getY()+i+cut)return false;
            }
            return true;
        }

        /** 站台和门外两格须能在动土限度内整平。 */
        private boolean landingsHold(Site site) {
            int skirt=LandmarkGround.SKIRT;
            for(int x=site.origin().getX()-skirt;x<=site.maxX()+skirt;x++)for(int z=site.origin().getZ()-skirt;z<=site.maxZ()+skirt;z++) {
                if(LandmarkGround.away(site,x,z)>LandmarkGround.APRON)continue;
                var column=fields.surface(x,z);
                var at=site.local(x,z);
                boolean high=at.getX()<site.form().width()/2,outside=at.getX()<0||at.getX()>=site.form().width();
                int ground=site.origin().getY()+site.form().landings().stream().filter(pad->pad.west()==high).findFirst().orElseThrow().y();
                int height=settled(site,x,z,column);
                if(column.lava()||(outside||!high)&&wet(column)||(high&&!outside?height>ground:height!=ground))return false;
            }
            return true;
        }

        /** 从两站门外出发，沿整好的坡面一步一格，都能走出一段距离。 */
        private boolean leadsAway(Site site) {
            int reach=rules.terrain("lift_exit_reach");
            for(var pad:site.form().landings()) {
                int door=pad.west()?pad.minX()-1:pad.maxX()+1;
                var start=site.block(new BlockPos(door,0,(pad.minZ()+pad.maxZ())/2));
                var heights=new HashMap<Long,Integer>();
                var queue=new java.util.ArrayDeque<BlockPos>();
                var first=new BlockPos(start.getX(),site.origin().getY()+pad.y(),start.getZ());
                queue.add(first);heights.put(first.atY(0).asLong(),first.getY());
                boolean out=false;
                while(!queue.isEmpty()&&!out) {
                    var at=queue.remove();
                    for(var side:net.minecraft.core.Direction.Plane.HORIZONTAL) {
                        int x=at.getX()+side.getStepX(),z=at.getZ()+side.getStepZ();
                        if(x>=site.origin().getX()&&x<=site.maxX()&&z>=site.origin().getZ()&&z<=site.maxZ()
                            ||heights.containsKey(BlockPos.asLong(x,0,z)))continue;
                        var column=fields.surface(x,z);
                        int height=settled(site,x,z,column);
                        if(wet(column)||column.lava()||Math.abs(height-at.getY())>1)continue;
                        heights.put(BlockPos.asLong(x,0,z),height);
                        if(Math.max(Math.abs(x-first.getX()),Math.abs(z-first.getZ()))>=reach){out=true;break;}
                        queue.add(new BlockPos(x,height,z));
                    }
                }
                if(!out)return false;
            }
            return true;
        }

        private BlockPos beaconTarget(int x,int z) {
            int distance=rules.interaction("beacon_shore_distance");
            for(int n=8;n<=distance;n+=8)for(int i=0;i<12;i++){
                double angle=i*Math.PI/6;
                int px=x+(int)Math.round(n*Math.cos(angle)),pz=z+(int)Math.round(n*Math.sin(angle));
                var col=fields.surface(px,pz);
                if(wet(col)||col.lava())continue;
                var edge=fields.surface(px+(int)Math.round(5*Math.cos(angle)),pz+(int)Math.round(5*Math.sin(angle)));
                if(wet(edge)&&!edge.lava()&&col.height()<=edge.liquidY()+3)return new BlockPos(px,col.height(),pz);
            }
            return null;
        }

        private boolean inRegion(String region,int x,int z) {
            return world.coreRegionAt(x,z).map(WorldPlan.Region::id).filter(region::equals).isPresent();
        }
        private FieldBiomeLayout.Column atColumn(LandmarkRules.Form form,Rotation rotation,int x,int z,BlockPos anchor) {
            BlockPos pos=transform(form,rotation,anchor.getX(),0,anchor.getZ());
            return fields.surface(x+pos.getX(),z+pos.getZ());
        }
    }

    private static boolean wet(FieldBiomeLayout.Column col){return col.height()<col.liquidY();}
    private static boolean isBiome(FieldBiomeLayout.Column col,String id){return id.equals(col.biome());}
    private static long square(int a){return (long)a*a;}
    private static long rangeSquared(int x,int z){return square(x)+square(z);}
    private static <T> T reject(Map<Reject,Integer> rejects,Reject why){rejects.merge(why,1,Integer::sum);return null;}

    private static final class RoadGrid {
        final List<RoadPoint> points=new ArrayList<>();
        final Map<Long,List<RoadPoint>> indexed=new HashMap<>();
        RoadGrid(RoadLayout roads,int step) {
            for(var line:roads.routes()) {
                var path=line.points();
                double station=0,previous=-step;
                for(int i=0;i<path.size();i++){
                    var point=path.get(i);
                    if(i>0)station+=roads.walkingDistance(path.get(i-1),point);
                    if(station-previous<step&&i!=path.size()-1)continue;
                    previous=station;
                    var anchor=new RoadPoint(line.id(),point.x(),point.z(),station,line.from,line.to);
                    points.add(anchor);
                    indexed.computeIfAbsent(ChunkPos.asLong(point.x()>>7,point.z()>>7),k->new ArrayList<>()).add(anchor);
                }
            }
        }
        RoadPoint nearest(int x,int z,int radius) {
            RoadPoint best=null;long distance=square(radius)+1;
            for(int sx=(x-radius)>>7;sx<=(x+radius)>>7;sx++)
                for(int sz=(z-radius)>>7;sz<=(z+radius)>>7;sz++)
                    for(var p:indexed.getOrDefault(ChunkPos.asLong(sx,sz),List.of())) {
                        long d=rangeSquared(p.x()-x,p.z()-z);
                        if(d<distance){distance=d;best=p;}
                    }
            return best;
        }
    }
}
