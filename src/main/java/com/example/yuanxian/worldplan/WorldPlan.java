package com.example.yuanxian.worldplan;

import com.example.yuanxian.region.runtime.*;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonArray;
import com.example.yuanxian.worldplan.capital.CapitalCity;
import com.example.yuanxian.worldplan.capital.CapitalGameBundle;
import com.example.yuanxian.worldplan.wonder.HeavenStair;
import com.example.yuanxian.worldplan.wonder.HeavenStairSurvey;
import java.util.*;
import static com.example.yuanxian.region.runtime.RegionGeometry.*;

/** V1 world grammar and terrain field. No Minecraft, chunk reads, mutable RNG or unbounded cache. */
public final class WorldPlan {
    public record RejectedSectSite(String id,int x,int z) {
        public RejectedSectSite(SectSite site){this(site.id(),site.x(),site.z());}
    }

    public static final class SectPlacementExhausted extends IllegalArgumentException {
        private SectPlacementExhausted(String region,int slot,String blueprint){
            super("无法预留完整宗门地块："+region+" #"+slot+" "+blueprint);
        }
    }

    public record Point(double x,double z) {}
    public record Region(WorldPlanRules.Profile profile,int x,int z,int tier) {public String id(){return profile.id();}}
    public record Border(String a,String b,Point p,Point q,boolean passable,String separator,boolean gate) {
        public Point crossing(){return new Point((p.x+q.x)/2,(p.z+q.z)/2);}
        public String key(){return a+":"+b;}
    }
    public record City(int x,int z,int baseY,int width,int height,int depth,String host) {
        public boolean contains(int wx,int wz,int margin){return wx>=x-margin&&wx<x+width+margin&&wz>=z-margin&&wz<z+depth+margin;}
    }
    public record Spawn(int x,int y,int z,String regionId,boolean raisedIsland) {}
    public record Settlement(String id,String layout,String layoutHash,String host,int x,int offsetY,int z,int rotation,long siteSeed) {}
    public record Position(int x,int y,int z) {}
    public record Qianzhen(String id,String layoutHash,String sceneVersion,String host,int x,int groundY,int z,int rotation,long siteSeed,Position entry) {}
    public record BuildingLocation(String id,String name,Position entry) {}
    public record Context(String regionId,String displayName,String profileId,boolean core,int tier,double qi,double danger,int surfaceY,String biome) {}
    private record GeoEdge(int a,int b,Point p,Point q) {}
    private record Values(double height,double qi,double danger) {}
    private record Outer(long gx,long gz,double x,double z,WorldPlanRules.Profile profile,int tier) {}
    private record OuterWindow(long x, long z, List<Outer> cells) {}
    private record BiomeProbe(long key, String biome) {}
    // 一次群系搜索通常连续访问同一外域格。每条工作线程只保留最近的 5×5 邻域。
    private final ThreadLocal<OuterWindow> outerWindow = new ThreadLocal<>();
    private final ThreadLocal<BiomeProbe[]> biomeProbes = ThreadLocal.withInitial(() -> new BiomeProbe[4096]);
    private final int totalOuterWeight;
    private final long seed;
    private final WorldPlanRules rules;
    private final RegionGeometry geometry;
    private final List<Region> regions;
    private final List<Border> borders;
    private final RegionGraph graph;
    private final City city;
    private final List<CapitalCity> cities;
    private final Spawn spawn;
    private final List<Settlement> settlements;
    private final Qianzhen qianzhen;
    /** 选好后只在宗门排不下时改一次，构造完成后不再变化。 */
    private HeavenStair heavenStair;
    private final List<SectSite> sectSites;
    private final List<SectSite> builtSectSites;
    private final Set<RejectedSectSite> rejectedSites;
    private final Map<String,SectSite> sectById;
    private final String fingerprint;
    private final Map<Long, WorldPlanRules.Tile> tileIndex;

    public WorldPlan(long seed,WorldPlanRules rules) {
        this(seed,rules,List.of());
    }

    public WorldPlan(long seed,WorldPlanRules rules,List<RejectedSectSite> rejectedSites) {
        this.seed=seed;this.rules=rules;
        totalOuterWeight = rules.profiles.stream().mapToInt(WorldPlanRules.Profile::outerWeight).sum();
        this.rejectedSites=Set.copyOf(rejectedSites);
        int maxRejections=rules.sectPlacement==null?0:rules.sectPlacement.siteRelocations();
        if(rules.heavenStair!=null)maxRejections+=rules.heavenStair.alternates();
        if(rejectedSites.size()>maxRejections||this.rejectedSites.size()!=rejectedSites.size())
            throw new IllegalArgumentException("宗门落点的重选记录超出规划限制");
        for(var site:rejectedSites) {
            if(!site.id.matches("sect_site_[a-z_]+_[0-9]+")&&!site.id.equals(HeavenStair.ID)||Math.abs((long)site.x)>rules.coreRadius
                ||Math.abs((long)site.z)>rules.coreRadius||site.x%16!=0||site.z%16!=0)
                throw new IllegalArgumentException("宗门落点的重选记录不合法");
        }
        geometry=new RegionGeometry(seed,rules.coreRadius,rules.warpScale,rules.warpAmplitude);
        List<Region> positioned=positionRegions();List<GeoEdge> adjacency=adjacency(positioned);
        Set<String> backbone=spanningTree(positioned,adjacency);
        regions=assignTiers(positioned,adjacency,backbone);borders=typeBorders(adjacency,backbone);
        List<GenRegion> rs=new ArrayList<>();List<GenEdge> es=new ArrayList<>();
        for(Region r:regions){var p=r.profile;rs.add(new GenRegion(p.id(),p.name(),r.tier,p.role(),new IntRange(p.qiMin(),p.qiMax()),
            new IntRange(p.dangerMin(),p.dangerMax()),p.role().equals("walled")?List.of():List.of("sect"),p.nominalTier(),r.x/RegionPlacement.SCALE,r.z/RegionPlacement.SCALE));}
        for(Border e:borders)es.add(new GenEdge(e.a,e.b,e.passable?RegionContract.EDGE_LIAN:RegionContract.EDGE_GE,
            e.passable?null:(e.separator.equals("sea")?RegionContract.SEP_OCEAN:RegionContract.SEP_MOUNTAIN),e.gate?RegionContract.PASS_GUANAI:null));
        RegionGraph preliminary=new RegionGraph(seed,rules.algorithm,rs.size(),new IntRange(rules.tierMin,rules.tierMax),rules.stepMax,List.copyOf(rs),List.copyOf(es),geometry,rules.progressionOrder);
        if (rules.capitals == null) { city=chooseCity(preliminary); cities=List.of(); }
        else { city=null; cities=chooseCapitals(); }
        Map<Long, WorldPlanRules.Tile> index = new HashMap<>();
        if (rules.city != null) for (var tile : rules.city.tiles()) index.put(((long)tile.x()<<32) ^ (tile.z()&0xffffffffL), tile);
        tileIndex = Map.copyOf(index);
        List<RegionGeometry.Reservation> reservations=new ArrayList<>();
        if (city != null) reservations.add(new RegionGeometry.Reservation(rules.city.id(),city.x,city.z,city.x+city.width-1,city.z+city.depth-1));
        for (var c : cities) { int m=c.margin(); reservations.add(new RegionGeometry.Reservation(c.cityId(),c.x()-m,c.z()-m,c.x()+c.bundle().width+m-1,c.z()+c.bundle().depth+m-1)); }
        spawn=rules.capitals == null ? chooseSpawn(preliminary) : chooseCapitalSpawn();
        settlements=chooseSettlements();
        qianzhen=chooseQianzhen();
        if(rules.settlements!=null)for(var site:settlements){
            int margin=rules.settlements.margin+rules.settlements.structureBuffer,n=rules.settlements.size;
            reservations.add(new RegionGeometry.Reservation(site.id,site.x-margin,site.z-margin,site.x+n+margin-1,site.z+n+margin-1));
        }
        if(qianzhen!=null){
            var r=rules.qianzhen;int m=r.margin+r.structureBuffer;
            reservations.add(new RegionGeometry.Reservation(qianzhen.id,qianzhen.x-m,qianzhen.z-m,qianzhen.x+r.size+m-1,qianzhen.z+r.size+m-1));
        }
        sectSites=chooseWonderAndSects(reservations,preliminary);
        builtSectSites=sectSites.stream().filter(site->!site.foundingOnly()).toList();
        sectById=sectSites.stream().collect(java.util.stream.Collectors.toUnmodifiableMap(SectSite::id,s->s));
        for(var site:sectSites){int m=site.margin()+rules.sects.buffer;reservations.add(new RegionGeometry.Reservation(site.id(),site.x()-m,site.z()-m,site.x()+site.width()+m-1,site.z()+site.depth()+m-1));}
        RegionGeometry reserved=new RegionGeometry(seed,rules.coreRadius,rules.warpScale,rules.warpAmplitude,reservations,sectSites);
        graph=new RegionGraph(seed,rules.algorithm,rs.size(),new IntRange(rules.tierMin,rules.tierMax),rules.stepMax,List.copyOf(rs),List.copyOf(es),reserved,rules.progressionOrder);
        fingerprint=WorldPlanRules.sha256(manifest(false).toString());
    }
    public long seed(){return seed;}
    public WorldPlanRules rules(){return rules;}
    public RegionGraph graph(){return graph;}
    public RegionGeometry geometry(){return geometry;}
    public List<Region> regions(){return regions;}
    /** Exact core ownership without terrain/biome evaluation or graph-coordinate rounding. */
    public Optional<Region> coreRegionAt(int x,int z){
        if(StrictMath.hypot(x,z)>rules.coreRadius)return Optional.empty();
        double[] q=geometry.warp(x,z);return Optional.of(nearest(q[0],q[1]));
    }
    /** 与 sample 的州域归属相同，省去高度、灵气和群系计算，供每刻多次的刷怪查询使用。 */
    public String profileAt(int x,int z){
        return coreRegionAt(x,z).map(Region::id).orElseGet(()->nearestOuter(x,z,neighbourhood(x,z)).profile.id());
    }
    public List<Border> borders(){return borders;}
    public City city(){if(city==null)throw new IllegalStateException("V8 has eight capitals; use cities()/capitalOf instead of a legacy city");return city;}
    public List<CapitalCity> cities(){return cities;}
    public Optional<CapitalCity> capitalOf(String region){return cities.stream().filter(c->c.regionId().equals(region)||c.cityId().equals(region)).findFirst();}
    public Optional<CapitalCity> capitalAt(int x, int z) {
        for (var capital : cities) if (capital.contains(x, z, 0)) return Optional.of(capital);
        return Optional.empty();
    }
    public Optional<Settlement> settlementAt(int x, int z) {
        for (var site : settlements) {
            if (intersects(site, 0, rules.settlements.size, x, z, x, z)) return Optional.of(site);
        }
        return Optional.empty();
    }
    public Optional<CapitalCity> capitalTerrainAt(int x,int z){return cities.stream().filter(c->c.distance(x,z)<c.bundle().blendMargin).findFirst();}
    public Spawn spawn(){return spawn;}
    public List<Settlement> settlements(){return settlements;}
    public Qianzhen qianzhen(){return qianzhen;}
    public List<SectSite> sectSites(){return sectSites;}
    public List<SectSite> builtSectSites(){return builtSectSites;}
    public boolean onSectBuilding(int x, int y, int z) {
        for (var site : builtSectSites) {
            int localX = x - site.x(), localZ = z - site.z();
            if (localX < 0 || localX >= site.width() || localZ < 0 || localZ >= site.depth()) continue;
            var terrain = rules.sects.layout(site.blueprintId()).terrain;
            return terrain.hasForm() && terrain.forms().builtFloor(localX, y - 1 - site.baseY(), localZ);
        }
        return false;
    }
    public Optional<SectSite> sectSite(String id){return Optional.ofNullable(sectById.get(id));}
    public Optional<SectSite> sectAtGate(int x,int z){return sectSites.stream().filter(s->s.gateX()==x&&s.gateZ()==z).findFirst();}
    public boolean intersectsSects(int minX,int minZ,int maxX,int maxZ){
        return sectSites!=null&&sectSites.stream().anyMatch(s->s.intersects(minX,minZ,maxX,maxZ,rules.sects.buffer));
    }
    public boolean intersectsBuiltSects(int minX,int minZ,int maxX,int maxZ){
        return builtSectSites.stream().anyMatch(s->s.intersects(minX,minZ,maxX,maxZ,rules.sects.buffer));
    }
    /** 原始实心地形之上的第一格；海底不会因此被抬到水面。 */
    public int naturalTerrainY(int x,int z){return (int)StrictMath.floor(baseValues(x,z).height);}
    /** WORLD_SURFACE_WG 的无建筑地表，包含海水。 */
    public int naturalSurfaceY(int x,int z){return Math.max(rules.seaLevel,naturalTerrainY(x,z));}
    public Optional<HeavenStair> heavenStair(){return Optional.ofNullable(heavenStair);}
    /** 先定通天之阶，再排宗门。中州有宗门放不下时把山挪到下一处，几处都不行就不放山。 */
    private List<SectSite> chooseWonderAndSects(List<RegionGeometry.Reservation> reservations,RegionGraph preliminary){
        for(var stair:stairSites(reservations)){
            heavenStair=stair;
            var taken=new ArrayList<>(reservations);
            taken.add(stair.reservation(rules.heavenStair.clearance()));
            try{
                var sects=chooseSectSites(taken,preliminary);
                reservations.add(taken.getLast());
                return sects;
            }catch(SectPlacementExhausted crowded){
                heavenStair=null;
            }
        }
        return chooseSectSites(reservations,preliminary);
    }
    private List<HeavenStair> stairSites(List<RegionGeometry.Reservation> reservations){
        var policy=rules.heavenStair;
        if(policy==null)return List.of();
        var refused=rejectedSites.stream().filter(s->s.id.equals(HeavenStair.ID)).toList();
        if(refused.size()>=policy.alternates())return List.of();
        var host=regions.stream().filter(r->r.id().equals(policy.region())).findFirst().orElseThrow();
        var entrance=capitalOf(host.id()).orElseThrow().entrance();
        var found=HeavenStairSurvey.find(seed,policy,geometry.unwarp(host.x,host.z),new int[]{entrance.x(),entrance.z()},
                reservations,roadGap(),(x,z)->{
                    if(coreRegionAt(x,z).orElse(null)!=host)return Integer.MIN_VALUE;
                    int y=naturalTerrainY(x,z);
                    return y<=rules.seaLevel?Integer.MIN_VALUE:y;
                },rules.capitals.maxY);
        return found.stream().filter(s->refused.stream().allMatch(r->HeavenStairSurvey.apart(s,r.x,r.z,policy)))
                .limit(policy.alternates()).toList();
    }
    private List<SectSite> chooseSectSites(List<RegionGeometry.Reservation> reservations,RegionGraph preliminary){
        var r=rules.sects;List<SectSite> chosen=new ArrayList<>();
        int seedSalt=(int)mix(seed);
        var planned=rules.sectOpening==null?null:
                OpeningSectPlanner.plan(preliminary,r,rules.sectOpening,seedSalt,spawn.regionId());
        for(var region:regions){
            if(walled(region))continue;
            double[] center=geometry.unwarp(region.x,region.z);
            List<OpeningSectPlanner.Slot> drafts;
            if(planned!=null)drafts=planned.getOrDefault(region.id(),List.of());
            else{
                String tier=r.tier(preliminary,region.id());
                drafts=new ArrayList<>(r.slots);
                for(int slot=0;slot<r.slots;slot++)
                    drafts.add(new OpeningSectPlanner.Slot(region.id(),slot,
                            r.choose(region.id().hashCode(),seedSalt,slot,tier),-1,false,""));
            }
            List<Integer> slots=new ArrayList<>();
            for(int slot=0;slot<drafts.size();slot++)slots.add(slot);
            slots.sort(Comparator.comparingInt((Integer slot)->{
                var layout=drafts.get(slot).layout();
                return layout.width*layout.depth;
            }).reversed());
            int startOfRegion=chosen.size();
            long normalStream=0x53454354504cL;
            int failed=packRegionSectSites(reservations,region,center,slots,drafts,chosen,normalStream);
            int retries=rules.sectPlacement==null?0:rules.sectPlacement.provinceRetries();
            // 仅清空当前州，先给上轮失败的规格找位置。
            for(int pass=0;failed>=0&&pass<retries;pass++){
                chosen.subList(startOfRegion,chosen.size()).clear();
                var order=new ArrayList<>(slots);
                order.remove(Integer.valueOf(failed));
                order.addFirst(failed);
                long stream=pass==0?normalStream:mix(normalStream+pass);
                failed=packRegionSectSites(reservations,region,center,order,drafts,chosen,stream);
            }
            if(failed>=0)throw new SectPlacementExhausted(region.id(),failed,drafts.get(failed).layout().id);
        }
        return List.copyOf(chosen);
    }
    private int packRegionSectSites(List<RegionGeometry.Reservation> reservations,Region region,double[] center,
            List<Integer> slots,List<OpeningSectPlanner.Slot> drafts,List<SectSite> chosen,long stream){
        var r=rules.sects;
        for(int slot:slots){
            var draft=drafts.get(slot);
            var layout=draft.layout();
            String id=draft.id();
            SectSite accepted=null;
            int bestRise=Integer.MIN_VALUE,matches=0;
            double leastRelief=Double.POSITIVE_INFINITY;
            for(int attempt=0;attempt<r.attempts;attempt++){
                long salt=hash(seed,region.id().hashCode(),(long)slot*r.attempts+attempt,stream);
                double radius=StrictMath.sqrt(unit(salt))*r.radius,angle=unit(mix(salt))*2*StrictMath.PI;
                int x=Math.floorDiv((int)Math.round(center[0]+radius*StrictMath.cos(angle))-layout.width/2,16)*16;
                int z=Math.floorDiv((int)Math.round(center[1]+radius*StrictMath.sin(angle))-layout.depth/2,16)*16;
                if(!rejectedSites.isEmpty()&&rejectedSites.contains(new RejectedSectSite(id,x,z)))continue;
                int m=layout.margin+r.buffer;boolean valid=true;
                for(int dx:new int[]{-m,layout.width/2,layout.width+m-1})for(int dz:new int[]{-m,layout.depth/2,layout.depth+m-1})
                    if(!coreRegionAt(x+dx,z+dz).map(Region::id).orElse("").equals(region.id()))valid=false;
                if(!valid)continue;
                int portSurface=naturalTerrainY(x+layout.portX,z+layout.portZ);
                int base=portSurface-layout.portY;
                int surface=base+layout.entryY;
                if(Math.min(surface,portSurface)<=rules.seaLevel+layout.dryGateMargin)continue;
                if(surface<r.minSurface||surface>r.maxSurface||base<=r.minY||base+layout.maxBlockY>=r.maxY)continue;
                if(layout.terrain.hasCavern()&&naturalTerrainY(x+layout.entryX,z+layout.entryZ)<=rules.seaLevel)continue;
                var site=new SectSite(id,region.id(),x,base,z,x+layout.entryX,surface,z+layout.entryZ,
                        layout.width,layout.depth,layout.margin,layout.id,layout.hash,layout.tier,
                        draft.openingRank(),draft.foundingOnly(),draft.parentSiteId());
                var body=r.footprint(site);var access=r.exitClearance(site);
                for(int px:new int[]{access.minX(),(access.minX()+access.maxX())/2,access.maxX()})
                    for(int pz:new int[]{access.minZ(),(access.minZ()+access.maxZ())/2,access.maxZ()})
                        if(!coreRegionAt(px,pz).map(Region::id).orElse("").equals(region.id()))valid=false;
                if(!valid)continue;
                // 地块各自的禁建区之外还要留一条能转弯的公共通道。不能等封住州界或山门后再试寻路。
                var ring=roadRing(body);
                for(var reserved:reservations)if(overlaps(ring,reserved)||overlaps(access,reserved)){valid=false;break;}
                if(Math.abs((long)spawn.x-(x+layout.width/2))<layout.width/2+m+rules.spawnSkirt&&Math.abs((long)spawn.z-(z+layout.depth/2))<layout.depth/2+m+rules.spawnSkirt)valid=false;
                for(var old:chosen){var oldBody=r.footprint(old);
                    if(overlaps(ring,oldBody)||overlaps(access,oldBody)||overlaps(body,r.exitClearance(old))
                        ||StrictMath.hypot(site.gateX()-old.gateX(),site.gateZ()-old.gateZ())<r.spacing){valid=false;break;}}
                if(!valid||!ownsRoadRing(region,ring))continue;
                if(!layout.terrain.hasCavern()){
                    double relief=siteRelief(layout,x,z,portSurface);
                    if(relief<leastRelief){accepted=site;leastRelief=relief;}
                    if(++matches>=r.reliefSamples)break;
                    continue;
                }
                // Prefer a natural rise behind the entry among the valid surveyed sites.
                int rise=naturalTerrainY(x+layout.width/2,z+layout.depth*3/4)-surface;
                if(rise>bestRise){accepted=site;bestRise=rise;}
                if(++matches>=layout.terrain.surveySamples())break;
            }
            if(accepted==null)return slot;
            chosen.add(accepted);
        }
        return -1;
    }
    /** 地块外一圈与山门地面的高差，水面以下另加；越小，外坡越短，宗门越贴地。 */
    private double siteRelief(SectPlanningRules.Layout layout,int x,int z,int ground){
        int reach=layout.terrain.apron()/2,steps=6;
        double sum=0,worst=0;
        for(int i=0;i<steps;i++){
            int px=x+(2*i+1)*layout.width/(2*steps),pz=z+(2*i+1)*layout.depth/(2*steps);
            int[][] rim={{px,z-reach},{px,z+layout.depth+reach},{x-reach,pz},{x+layout.width+reach,pz}};
            for(int[] point:rim){
                int y=naturalTerrainY(point[0],point[1]);
                double gap=Math.abs(y-ground)+4*Math.max(0,rules.seaLevel+1-y);
                sum+=gap;worst=Math.max(worst,gap);
            }
        }
        return sum/(4*steps)+worst*.25;
    }
    private static boolean overlaps(RegionGeometry.Reservation a,RegionGeometry.Reservation b){
        return a.minX()<=b.maxX()&&a.maxX()>=b.minX()&&a.minZ()<=b.maxZ()&&a.maxZ()>=b.minZ();
    }

    /** 复用山门外转向场的尺度，只影响选址。最终写权限仍然止于原有地块边缘。 */
    private int roadGap() { return rules.sectPlacement == null ? 0 : rules.sects.buffer; }

    private RegionGeometry.Reservation roadRing(RegionGeometry.Reservation plot) {
        int gap = roadGap();
        return new RegionGeometry.Reservation(plot.id(), plot.minX() - gap, plot.minZ() - gap,
                plot.maxX() + gap, plot.maxZ() + gap);
    }

    private boolean ownsRoadRing(Region region, RegionGeometry.Reservation ring) {
        if (roadGap() == 0 || ownsCoreRectangle(region, ring.minX(), ring.minZ(), ring.maxX(), ring.maxZ())) return true;
        // 靠近扭曲州界时保守矩形可能过宽。变换无折叠，检查四边实际列，不缩小转向空间。
        for (int x = ring.minX(); x <= ring.maxX(); x++)
            if (coreRegionAt(x, ring.minZ()).orElse(null) != region || coreRegionAt(x, ring.maxZ()).orElse(null) != region) return false;
        for (int z = ring.minZ(); z <= ring.maxZ(); z++)
            if (coreRegionAt(ring.minX(), z).orElse(null) != region || coreRegionAt(ring.maxX(), z).orElse(null) != region) return false;
        return true;
    }
    public List<BuildingLocation> qianzhenBuildings(){
        if(qianzhen==null)return List.of();var r=rules.qianzhen;
        return r.buildings.stream().map(b->new BuildingLocation(b.id(),b.name(),qianzhenPoint(qianzhen.x,qianzhen.groundY,qianzhen.z,qianzhen.rotation,b.x(),b.y(),b.z()))).toList();
    }
    public String fingerprint(){return fingerprint;}
    private double random(long stream,long n){return unit(hash(seed,n,0,stream));}
    private int range(int lo,int hi,long stream,long n){return lo+(int)(random(stream,n)*(hi-lo+1));}
    private static String edgeKey(String a,String b){return a.compareTo(b)<0?a+":"+b:b+":"+a;}
    private String key(List<Region> rs,GeoEdge e){return edgeKey(rs.get(e.a).id(),rs.get(e.b).id());}

    private List<Region> positionRegions() {
        if (rules.capitals != null) return positionCapitalRegions();
        var anchor=rules.profiles.stream().filter(p->p.role().equals("anchor")).findFirst().orElseThrow();
        var walled=rules.profiles.stream().filter(p->p.role().equals("walled")).findFirst().orElseThrow();
        List<WorldPlanRules.Profile> peripheral=new ArrayList<>(rules.profiles.stream().filter(p->p.role().equals("peripheral")).toList());
        peripheral.sort(Comparator.<WorldPlanRules.Profile>comparingDouble(p->random(11,p.id().hashCode())).thenComparing(WorldPlanRules.Profile::id));
        int count=range(rules.minCount,rules.maxCount,12,0);peripheral=new ArrayList<>(peripheral.subList(0,count-2));
        if(rules.qianzhen!=null&&peripheral.stream().noneMatch(p->p.id().equals(rules.qianzhen.host)))
            peripheral.set(peripheral.size()-1,rules.profile(rules.qianzhen.host));
        List<Region> out=new ArrayList<>();
        out.add(new Region(anchor,(int)Math.round((random(13,0)*2-1)*rules.anchorJitter),(int)Math.round((random(13,1)*2-1)*rules.anchorJitter),rules.tierMax));
        double rotation=random(14,0)*2*StrictMath.PI;
        for(int i=0;i<2;i++){
            double angle=rotation+i*StrictMath.PI+(random(15,i)*2-1)*rules.angularJitter;
            double r=rules.innerMin+random(16,i)*(rules.innerMax-rules.innerMin);
            out.add(new Region(peripheral.get(i),(int)Math.round(StrictMath.cos(angle)*r),(int)Math.round(StrictMath.sin(angle)*r),0));
        }
        List<WorldPlanRules.Profile> outer=new ArrayList<>(peripheral.subList(2,peripheral.size()));outer.add(walled);
        outer.sort(Comparator.<WorldPlanRules.Profile>comparingDouble(p->random(17,p.id().hashCode())).thenComparing(WorldPlanRules.Profile::id));
        for(int i=0;i<outer.size();i++){
            double angle=rotation+StrictMath.PI/(outer.size()+1)+i*2*StrictMath.PI/outer.size()+(random(18,i)*2-1)*rules.angularJitter;
            double r=rules.outerMin+random(19,i)*(rules.outerMax-rules.outerMin);
            out.add(new Region(outer.get(i),(int)Math.round(StrictMath.cos(angle)*r),(int)Math.round(StrictMath.sin(angle)*r),0));
        }
        out.sort(Comparator.comparing(Region::id));return List.copyOf(out);
    }
    private List<Region> positionCapitalRegions() {
        var anchor=rules.profiles.stream().filter(p->p.role().equals("anchor")).findFirst().orElseThrow();
        List<WorldPlanRules.Profile> ring=rules.progressionOrder.stream().map(rules::profile).filter(p->!p.role().equals("anchor")).toList();
        List<Region> out=new ArrayList<>();
        out.add(new Region(anchor,(int)Math.round((random(13,0)*2-1)*rules.anchorJitter),(int)Math.round((random(13,1)*2-1)*rules.anchorJitter),rules.tierMax));
        double rotation=random(14,0)*2*StrictMath.PI;
        // A shared radius preserves cyclic neighbours while the seed rotates the continent.
        double radius=rules.capitals.ringMin+random(19,0)*(rules.capitals.ringMax-rules.capitals.ringMin);
        for(int i=0;i<ring.size();i++) {
            double angle=rotation+i*2*StrictMath.PI/ring.size()+(random(18,i)*2-1)*rules.angularJitter;
            out.add(new Region(ring.get(i),(int)Math.round(StrictMath.cos(angle)*radius),(int)Math.round(StrictMath.sin(angle)*radius),0));
        }
        out.sort(Comparator.comparing(Region::id));return List.copyOf(out);
    }
    /** Half-plane clipped cells: graph neighbours physically share a boundary in the core. */
    private List<GeoEdge> adjacency(List<Region> rs) {
        List<GeoEdge> out=new ArrayList<>();
        for(int i=0;i<rs.size();i++){
            List<Point> polygon=new ArrayList<>();
            for(int a=0;a<64;a++){double theta=a*2*StrictMath.PI/64;polygon.add(new Point((rules.coreRadius-rules.warpAmplitude)*StrictMath.cos(theta),(rules.coreRadius-rules.warpAmplitude)*StrictMath.sin(theta)));}
            Region r=rs.get(i);
            for(int j=0;j<rs.size();j++)if(i!=j){Region q=rs.get(j);polygon=clip(polygon,q.x-r.x,q.z-r.z,((double)q.x*q.x+(double)q.z*q.z-(double)r.x*r.x-(double)r.z*r.z)/2);}
            if(polygon.isEmpty())throw new IllegalArgumentException("Empty core region "+r.id());
            for(int j=i+1;j<rs.size();j++){
                Region q=rs.get(j);double nx=q.x-r.x,nz=q.z-r.z,c=((double)q.x*q.x+(double)q.z*q.z-(double)r.x*r.x-(double)r.z*r.z)/2;
                List<Point> on=polygon.stream().filter(p->Math.abs(nx*p.x+nz*p.z-c)<0.01).toList();
                if(on.size()>=2&&distance(on.getFirst(),on.getLast())>1)out.add(new GeoEdge(i,j,on.getFirst(),on.getLast()));
            }
        }
        out.sort(Comparator.comparing(e->key(rs,e)));return out;
    }
    private static List<Point> clip(List<Point> polygon,double nx,double nz,double c) {
        if(polygon.isEmpty())return polygon;
        List<Point> out=new ArrayList<>();Point prev=polygon.getLast();double vp=nx*prev.x+nz*prev.z-c;
        for(Point next:polygon){double vn=nx*next.x+nz*next.z-c;
            if((vp<=0)!=(vn<=0)){double t=vp/(vp-vn);out.add(new Point(prev.x+t*(next.x-prev.x),prev.z+t*(next.z-prev.z)));}
            if(vn<=0)out.add(next);prev=next;vp=vn;
        }
        return out;
    }
    private Set<String> spanningTree(List<Region> rs,List<GeoEdge> edges) {
        Set<String> available=new HashSet<>();
        for(var edge:edges)available.add(key(rs,edge));
        Set<String> tree=new TreeSet<>();
        for(int i=1;i<rules.progressionOrder.size();i++){
            String edge=edgeKey(rules.progressionOrder.get(i-1),rules.progressionOrder.get(i));
            if(!available.contains(edge))throw new IllegalArgumentException("连续州缺少真实公共边界: "+edge);
            tree.add(edge);
        }
        return Set.copyOf(tree);
    }
    private static boolean walled(Region r){return r.profile.role().equals("walled");}
    private List<Region> assignTiers(List<Region> rs,List<GeoEdge> edges,Set<String> tree) {
        return rs.stream().map(r->new Region(r.profile,r.x,r.z,rules.progressionTier(r.id()))).toList();
    }
    private List<Border> typeBorders(List<GeoEdge> edges,Set<String> tree) {
        List<Border> out=new ArrayList<>();
        for(GeoEdge e:edges){Region a=regions.get(e.a),b=regions.get(e.b);String k=key(regions,e);boolean w=walled(a)||walled(b);
            boolean required=tree.contains(k);
            boolean pass=required||(!w&&Math.abs(a.tier-b.tier)<=rules.stepMax&&random(24,k.hashCode())<rules.extraRouteChance);
            String separator=w?"ridge":(!pass&&random(25,k.hashCode())<rules.seaSeparatorChance?"sea":"ridge");
            out.add(new Border(a.id(),b.id(),e.p,e.q,pass,separator,w&&required));
        }
        return List.copyOf(out);
    }
    private City chooseCity(RegionGraph graph) {
        Region host=regions.stream().filter(r->r.id().equals(rules.city.host())).findFirst().orElseThrow();double[] actual=geometry.unwarp(host.x,host.z);
        for(int attempt=0;attempt<=rules.city.placementAttempts();attempt++){
            double radius=attempt==rules.city.placementAttempts()?0:StrictMath.sqrt(random(30,attempt))*rules.city.placementRadius();double angle=random(31,attempt)*2*StrictMath.PI;
            int x=Math.floorDiv((int)Math.round(actual[0]+radius*StrictMath.cos(angle))-rules.city.width()/2,16)*16;
            int z=Math.floorDiv((int)Math.round(actual[1]+radius*StrictMath.sin(angle))-rules.city.depth()/2,16)*16;
            City candidate=new City(x,z,rules.city.baseY(),rules.city.width(),rules.city.height(),rules.city.depth(),host.id());
            boolean valid=true;int margin=rules.city.skirt()+rules.city.structureBuffer();
            for(int dx:new int[]{-margin,rules.city.width()/2,rules.city.width()+margin})for(int dz:new int[]{-margin,rules.city.depth()/2,rules.city.depth()+margin})valid&=RegionQueries.regionAt(graph,x+dx,z+dz).orElse("").equals(host.id());
            if(valid)return candidate;
        }
        throw new IllegalArgumentException("No safe city reservation in anchor; invalid rules/geometry");
    }
    private List<CapitalCity> chooseCapitals() {
        List<CapitalCity> selected=new ArrayList<>();
        for(CapitalGameBundle bundle:rules.capitals.bundles) {
            Region host=regions.stream().filter(r->r.id().equals(bundle.regionId)).findFirst().orElseThrow();
            double[] center=geometry.unwarp(host.x,host.z); CapitalCity accepted=null;
            for(int attempt=0;attempt<rules.capitals.attempts;attempt++) {
                long salt=hash(seed,bundle.cityId.hashCode(),attempt,0x5638434150L);
                double radius=attempt==0?0:StrictMath.sqrt(unit(salt))*rules.capitals.searchRadius;
                double angle=unit(mix(salt))*2*StrictMath.PI;
                int x=Math.floorDiv((int)Math.round(center[0]+radius*StrictMath.cos(angle))-bundle.width/2,16)*16;
                int z=Math.floorDiv((int)Math.round(center[1]+radius*StrictMath.sin(angle))-bundle.depth/2,16)*16;
                int m=bundle.blendMargin+rules.capitals.structureBuffer;
                // Every warp displacement lies in [-amplitude,+amplitude]^2. A half-plane is
                // linear, so all four expanded corners prove ownership of the COMPLETE rectangle.
                if(!ownsCoreRectangle(host,x-m,z-m,x+bundle.width+m-1,z+bundle.depth+m-1))continue;
                if(!ownsRoadRing(host,roadRing(new RegionGeometry.Reservation(bundle.cityId,x-m,z-m,
                        x+bundle.width+m-1,z+bundle.depth+m-1))))continue;
                int naturalSurface=(int)StrictMath.floor(naturalValues(x+bundle.width/2.0,z+bundle.depth/2.0).height);
                int origin=switch(bundle.verticalMode) {
                    case "absolute" -> bundle.anchorY;
                    case "sea_relative" -> rules.seaLevel-bundle.anchorY;
                    // A land city's terrain anchor follows the water surface, not a submerged seabed.
                    case "terrain_relative" -> Math.clamp(Math.max(naturalSurface,rules.seaLevel),rules.minHeight,rules.maxHeight)-bundle.anchorY;
                    default -> throw new IllegalArgumentException("Unsupported capital vertical mode");
                };
                if(origin<rules.capitals.minY||origin+bundle.height>rules.capitals.maxY)continue;
                var candidate=new CapitalCity(bundle,x,origin,z,rules.capitals.structureBuffer);
                boolean overlap=false;
                for(var previous:selected)if(previous.intersects(x-m,z-m,x+bundle.width+m-1,z+bundle.depth+m-1,previous.margin())){overlap=true;break;}
                if(!overlap){accepted=candidate;break;}
            }
            if(accepted==null)throw new IllegalArgumentException("No complete V8 capital reservation for "+bundle.cityId+"; refusing a seven-city plan");
            selected.add(accepted);
        }
        if(selected.size()!=8)throw new IllegalArgumentException("Incomplete V8 capitals");
        return List.copyOf(selected);
    }
    public boolean ownsCoreRectangle(Region host,int minX,int minZ,int maxX,int maxZ) {
        double warp=rules.warpAmplitude;
        for(double x:new double[]{minX-warp,maxX+warp})for(double z:new double[]{minZ-warp,maxZ+warp}) {
            if(StrictMath.hypot(x,z)>=rules.coreRadius-rules.coreBlend)return false;
            for(var other:regions)if(other!=host) {
                double lhs=(other.x-host.x)*x+(other.z-host.z)*z;
                double rhs=((double)other.x*other.x+(double)other.z*other.z-(double)host.x*host.x-(double)host.z*host.z)/2;
                if(lhs>=rhs)return false;
            }
        }
        return true;
    }
    private Spawn chooseCapitalSpawn() {
        Region first=regions.stream().filter(r->!walled(r)&&!rules.spawnExcludedRegions.contains(r.id()))
            .min(Comparator.comparingInt(Region::tier).thenComparing(Region::id)).orElseThrow();
        var capital = capitalOf(first.id()).orElseThrow();
        var street = rules.spawnStreet;
        if (!street.region().equals(first.id()) || street.x()<2 || street.z()<2
                || street.x()>=capital.bundle().width-2 || street.z()>=capital.bundle().depth-2)
            throw new IllegalArgumentException("初始城街道出生点越界或与开局州序不符");
        int x = capital.x()+street.x(), z = capital.z()+street.z();
        return new Spawn(x,capital.surface(x,z),z,first.id(),false);
    }
    private Spawn chooseSpawn(RegionGraph queryGraph) {
        Region region=regions.stream().filter(r->!walled(r)&&!rules.spawnExcludedRegions.contains(r.id()))
            .min(Comparator.comparingInt(Region::tier).thenComparing(Region::id)).orElseThrow();
        double[] center=geometry.unwarp(region.x,region.z);
        for(int i=0;i<rules.spawnAttempts;i++){
            double angle=random(50,i)*2*StrictMath.PI,radius=StrictMath.sqrt(random(51,i))*rules.spawnSearchRadius;
            int x=(int)Math.round(center[0]+StrictMath.cos(angle)*radius),z=(int)Math.round(center[1]+StrictMath.sin(angle)*radius);
            if(!RegionQueries.regionAt(queryGraph,x,z).orElse("").equals(region.id()))continue;
            double h=baseValues(x,z).height;if(h<rules.spawnMinimumY||h>rules.maxHeight-16)continue;
            if(Math.abs(baseValues(x+8,z).height-h)>4||Math.abs(baseValues(x,z+8).height-h)>4)continue;
            return new Spawn(x,(int)StrictMath.floor(h),z,region.id(),false);
        }
        int x=(int)Math.round(center[0]),z=(int)Math.round(center[1]);
        return new Spawn(x,Math.max(rules.spawnMinimumY,(int)StrictMath.floor(baseValues(x,z).height)),z,region.id(),true);
    }
    public Optional<WorldPlanRules.Tile> cityTile(int chunkX,int chunkZ) {
        if(city==null)return Optional.empty();
        long x=(long)chunkX*16-city.x,z=(long)chunkZ*16-city.z;
        if(x<0||z<0||x>=city.width||z>=city.depth)return Optional.empty();
        return Optional.ofNullable(tileIndex.get((x<<32) ^ (z&0xffffffffL)));
    }
    public boolean reserved(int x,int y,int z) { return reserved(x,y,z,false); }
    public boolean decorationReserved(int x,int y,int z) { return reserved(x,y,z,true); }
    private boolean reserved(int x,int y,int z,boolean decoration) {
        if(heavenStair!=null&&heavenStair.reserves(x,y,z,decoration))return true;
        if(builtSectSites!=null)for(var s:builtSectSites)if(s.intersects(x,z,x,z,0)){
            var terrain=rules.sects.layout(s.blueprintId()).terrain;
            int lx=x-s.x(),lz=z-s.z();
            if(terrain.reserves(lx,y-s.baseY(),lz,naturalTerrainY(x,z)-s.baseY(),rules.seaLevel-s.baseY()))return true;
        }
        if(rules.capitals!=null) {
            for(var c:cities)if(c.contains(x,z,0)&&y>=rules.capitals.minY&&y<rules.capitals.maxY){
                // 城外开阔地可自然装饰；既有整地、矿脉与大型结构的约束仍按原范围。
                if(!decoration||y<c.surface(x,z)-1||c.bundle().decorationColumns.contains(x-c.x(),z-c.z()))return true;
            }
        }
        if(qianzhen!=null&&x>=qianzhen.x&&x<qianzhen.x+rules.qianzhen.size&&z>=qianzhen.z&&z<qianzhen.z+rules.qianzhen.size&&y>=qianzhen.groundY)return true;
        if(rules.settlements!=null)for(var site:settlements){
            var r=rules.settlements;
            if(x>=site.x+r.inset&&x<site.x+r.size-r.inset&&z>=site.z+r.inset&&z<site.z+r.size-r.inset&&y>=site.offsetY+r.baseY){
                if(!decoration)return true;
                int lx=x-site.x,lz=z-site.z;
                for(int turn=0;turn<site.rotation;turn++){
                    int next=lz;lz=r.size-1-lx;lx=next;
                }
                if(r.decorationColumns.contains(lx,lz))return true;
            }
        }
        return(city!=null&&city.contains(x,z,rules.city.margin())&&y>=city.baseY-rules.surfaceSeal&&y<city.baseY+city.height)
            ||(Math.abs((long)x-spawn.x)<=rules.spawnPadRadius&&Math.abs((long)z-spawn.z)<=rules.spawnPadRadius&&y>=spawn.y-1
                &&(rules.clearSpawnCanopy()||y<spawn.y+5));
    }
    public boolean intersectsCity(int minX,int minZ,int maxX,int maxZ) {
        if(rules.capitals!=null) {
            for(var c:cities)if(c.intersects(minX,minZ,maxX,maxZ,c.margin()))return true;
            return false;
        }
        int m=rules.city.structureBuffer()+rules.city.margin();return minX<city.x+city.width+m&&maxX>=city.x-m&&minZ<city.z+city.depth+m&&maxZ>=city.z-m;
    }
    /** 城镇和通天之阶占用的整块地。官道接镇口时单独放行，见 {@link #intersectsTowns}。 */
    public boolean intersectsSettlements(int minX,int minZ,int maxX,int maxZ){
        return heavenStair!=null&&heavenStair.intersects(minX,minZ,maxX,maxZ,rules.heavenStair.clearance())
                ||intersectsTowns(minX,minZ,maxX,maxZ);
    }
    public boolean intersectsTowns(int minX,int minZ,int maxX,int maxZ){
        if(intersectsQianzhen(minX,minZ,maxX,maxZ,true))return true;
        if(rules.settlements==null)return false;
        var r=rules.settlements;
        for(var site:settlements)if(intersects(site,r.margin+r.structureBuffer,r.size,minX,minZ,maxX,maxZ))return true;
        return false;
    }
    public boolean intersectsQianzhen(int minX,int minZ,int maxX,int maxZ,boolean buffer){
        if(qianzhen==null)return false;var r=rules.qianzhen;int m=r.margin+(buffer?r.structureBuffer:0);
        return minX<qianzhen.x+r.size+m&&maxX>=qianzhen.x-m&&minZ<qianzhen.z+r.size+m&&maxZ>=qianzhen.z-m;
    }
    private Position qianzhenPoint(int ox,int oy,int oz,int rotation,int x,int y,int z){
        for(int i=0;i<rotation;i++){int next=rules.qianzhen.size-1-z;z=x;x=next;}
        return new Position(ox+x,oy+y,oz+z);
    }
    private Qianzhen chooseQianzhen(){
        var r=rules.qianzhen;if(r==null)return null;
        var host=regions.stream().filter(p->p.id().equals(r.host)).findFirst().orElseThrow();double[] center=geometry.unwarp(host.x,host.z);
        int half=r.size/2,extent=half+r.margin,clearance=r.structureBuffer+roadGap();
        for(int attempt=0;attempt<r.attempts;attempt++){
            long siteSeed=hash(seed,r.host.hashCode(),attempt,r.salt);double angle=unit(mix(siteSeed))*2*StrictMath.PI;
            double radius=StrictMath.sqrt(unit(mix(siteSeed^0x5149414eL)))*r.searchRadius;
            int cx=Math.floorDiv((int)Math.round(center[0]+radius*StrictMath.cos(angle)),16)*16;
            int cz=Math.floorDiv((int)Math.round(center[1]+radius*StrictMath.sin(angle)),16)*16;
            if(intersectsCity(cx-extent-clearance,cz-extent-clearance,cx+extent+clearance-1,cz+extent+clearance-1)
                    ||intersectsSettlements(cx-extent-clearance,cz-extent-clearance,cx+extent+clearance-1,cz+extent+clearance-1))continue;
            int spawnMargin=extent+clearance+rules.spawnPadRadius+rules.spawnSkirt;
            if(Math.abs(cx-spawn.x)<=spawnMargin&&Math.abs(cz-spawn.z)<=spawnMargin)continue;
            boolean valid=true;
            for(int dx:new int[]{-extent,0,extent-1})for(int dz:new int[]{-extent,0,extent-1}){
                var context=sample(cx+dx,cz+dz);if(!context.core()||!context.regionId().equals(r.host))valid=false;
            }
            if(!valid||!r.biomes.contains(sample(cx,cz).biome()))continue;
            if(!ownsRoadRing(host,new RegionGeometry.Reservation(r.id,cx-extent-clearance,cz-extent-clearance,
                    cx+extent+clearance-1,cz+extent+clearance-1)))continue;
            int[] heights=new int[9];int i=0;
            for(int dx:r.sampleFractions())for(int dz:r.sampleFractions()){
                int value=surfaceY(cx+dx*half,cz+dz*half);heights[i++]=value;
                if(value<rules.seaLevel+r.minAboveSea||value>r.maxSurface)valid=false;
            }
            Arrays.sort(heights);if(!valid||heights[8]-heights[0]>r.maxRelief)continue;
            int floor=heights[4]-1;if(floor+r.height>=320)continue;
            int x=cx-half,z=cz-half,rotation=(int)(siteSeed&3);
            return new Qianzhen(r.id,r.layoutHash,r.sceneVersion,r.host,x,floor,z,rotation,siteSeed,
                    qianzhenPoint(x,floor,z,rotation,r.entryX,r.entryY,r.entryZ));
        }
        return null;
    }
    public Optional<Settlement> settlementChunk(int chunkX,int chunkZ){
        if(rules.settlements==null)return Optional.empty();
        var r=rules.settlements;
        return settlements.stream().filter(site->intersects(site,r.margin,r.size,chunkX*16,chunkZ*16,chunkX*16+15,chunkZ*16+15)).findFirst();
    }
    private static boolean intersects(Settlement site,int margin,int size,int minX,int minZ,int maxX,int maxZ){
        return minX<site.x+size+margin&&maxX>=site.x-margin&&minZ<site.z+size+margin&&maxZ>=site.z-margin;
    }
    private List<Settlement> chooseSettlements(){
        var r=rules.settlements;if(r==null)return List.of();
        List<Settlement> selected=new ArrayList<>();int extent=r.size/2+r.margin,clearance=r.structureBuffer+roadGap();
        for(var region:regions){
            if(selected.size()>=r.maximumSites)break;
            if(!r.allowWalled&&walled(region))continue;
            double[] center=geometry.unwarp(region.x,region.z);
            for(int attempt=0;attempt<r.attempts;attempt++){
                long candidateSeed=hash(seed,region.id().hashCode(),attempt,r.salt);
                double angle=unit(mix(candidateSeed))*2*StrictMath.PI;
                double radius=StrictMath.sqrt(unit(mix(candidateSeed^0x53495445L)))*r.searchRadius;
                int cx=Math.floorDiv((int)Math.round(center[0]+radius*StrictMath.cos(angle)),16)*16;
                int cz=Math.floorDiv((int)Math.round(center[1]+radius*StrictMath.sin(angle)),16)*16;
                if(intersectsCity(cx-extent-clearance,cz-extent-clearance,cx+extent+clearance-1,cz+extent+clearance-1))continue;
                int spawnMargin=extent+clearance+rules.spawnPadRadius+rules.spawnSkirt;
                if(Math.abs(cx-spawn.x)<=spawnMargin&&Math.abs(cz-spawn.z)<=spawnMargin)continue;
                boolean valid=true;
                for(var previous:selected)if(intersects(previous,r.margin+clearance,r.size,cx-extent-r.structureBuffer,
                        cz-extent-r.structureBuffer,cx+extent+r.structureBuffer-1,cz+extent+r.structureBuffer-1)){valid=false;break;}
                if(!valid)continue;
                // Complete footprint stays in one eligible region, including its transition skirt.
                for(int dx:new int[]{-extent,0,extent-1})for(int dz:new int[]{-extent,0,extent-1}){
                    var context=sample(cx+dx,cz+dz);
                    if(!context.core()||!context.regionId().equals(region.id()))valid=false;
                }
                if(!valid||!r.biomes.contains(sample(cx,cz).biome()))continue;
                if(!ownsRoadRing(region,new RegionGeometry.Reservation(region.id(),cx-extent-clearance,
                        cz-extent-clearance,cx+extent+clearance-1,cz+extent+clearance-1)))continue;
                int[] offsets=r.sampleOffsets(),heights=new int[offsets.length*offsets.length];int i=0;
                for(int dx:offsets)for(int dz:offsets){
                    int h=surfaceY(cx+dx,cz+dz);heights[i++]=h;
                    if(h<rules.seaLevel+r.minAboveSea||h>r.maxSurface)valid=false;
                }
                Arrays.sort(heights);
                if(!valid||heights[heights.length-1]-heights[0]>r.maxRelief)continue;
                int offsetY=heights[heights.length/2]-r.anchorLevel;
                if(offsetY+r.baseY< -64||offsetY+r.baseY+r.height>=320)continue;
                selected.add(new Settlement("bay_"+region.id(),r.layout,r.layoutHash,region.id(),cx-r.size/2,offsetY,cz-r.size/2,(int)(candidateSeed&3),candidateSeed));
                break;
            }
        }
        return List.copyOf(selected);
    }
    public int surfaceY(int x,int z){return(int)StrictMath.floor(height(x,z));}
    public double height(double x,double z){return values(x,z).height;}
    private Region nearest(double x,double z) {
        Region best=null;double d=Double.POSITIVE_INFINITY;for(Region r:regions){double q=StrictMath.hypot(x-r.x,z-r.z);if(q<d){d=q;best=r;}}return best;
    }
    private Values coreValues(double x,double z) {
        double[] q=geometry.warp(x,z);Region nearest=nearest(q[0],q[1]);
        double min=StrictMath.hypot(q[0]-nearest.x,q[1]-nearest.z),sum=0,h=0,qi=0,danger=0;
        for(Region r:regions){double w=1-(StrictMath.hypot(q[0]-r.x,q[1]-r.z)-min)/rules.terrainBlend;
            if(w<=0)continue;w=smooth(w);sum+=w;h+=w*profileHeight(r.profile,x,z);qi+=w*r.profile.qi();danger+=w*r.profile.danger();}
        h/=sum;qi/=sum;danger/=sum;
        for(Border e:borders)if(!e.passable||e.gate){
            double influence=1-smooth(segmentDistance(q[0],q[1],e.p,e.q)/rules.boundaryWidth);
            if(e.gate)influence*=smooth(StrictMath.hypot(q[0]-e.crossing().x,q[1]-e.crossing().z)/rules.passWidth);
            if(e.separator.equals("sea"))h=lerp(h,rules.seaLevel-rules.channelDepth,influence);else h+=rules.ridgeLift*influence;
        }
        return new Values(h,qi,danger);
    }
    private double profileHeight(WorldPlanRules.Profile p,double x,double z) {
        long s=seed^mix(p.id().hashCode());double broad=noise(s,x/rules.terrainScale,z/rules.terrainScale);
        double medium=noise(s^0x523ACF21L,x/(rules.terrainScale/2),z/(rules.terrainScale/2));
        double detail=noise(seed^0x13BE7489L,x/rules.detailScale,z/rules.detailScale);
        return p.base()+p.amplitude()*(broad*0.75+medium*0.25)+detail*rules.detailAmplitude;
    }
    private Outer outer(long gx,long gz) {
        long h=hash(seed,gx,gz,40);double x=(gx+0.5+(unit(h)*2-1)*rules.outerJitter)*rules.outerCellSize;
        double z=(gz+0.5+(unit(mix(h))*2-1)*rules.outerJitter)*rules.outerCellSize;
        int pick=(int)(unit(mix(h^41))*totalOuterWeight);
        WorldPlanRules.Profile profile=rules.profiles.getFirst();for(var p:rules.profiles){pick-=p.outerWeight();if(pick<0){profile=p;break;}}
        int tier=Math.max(rules.tierMin,Math.min(rules.tierMax,profile.nominalTier()+range(-rules.stepMax,rules.stepMax,42,h)));
        return new Outer(gx,gz,x,z,profile,tier);
    }
    private List<Outer> neighbourhood(double x,double z) {
        long gx=(long)StrictMath.floor(x/rules.outerCellSize),gz=(long)StrictMath.floor(z/rules.outerCellSize);
        var previous = outerWindow.get();
        if (previous != null && previous.x() == gx && previous.z() == gz) return previous.cells();
        List<Outer> cells=new ArrayList<>(25);
        // Jitter <= .2 and blend <= cellSize/3 bound every contributing cell to this halo.
        for(long dx=-2;dx<=2;dx++)for(long dz=-2;dz<=2;dz++)cells.add(outer(gx+dx,gz+dz));
        var window = new OuterWindow(gx, gz, List.copyOf(cells));
        outerWindow.set(window);
        return window.cells();
    }
    private Outer nearestOuter(double x,double z,List<Outer> cells) {
        Outer best=null;double min=Double.POSITIVE_INFINITY;for(Outer o:cells){double d=StrictMath.hypot(x-o.x,z-o.z);if(d<min){min=d;best=o;}}return best;
    }
    private Values outerValues(double x,double z) {
        List<Outer> cells=neighbourhood(x,z);Outer nearest=nearestOuter(x,z,cells);double min=StrictMath.hypot(x-nearest.x,z-nearest.z),sum=0,h=0,qi=0,danger=0;
        for(Outer o:cells){double w=1-(StrictMath.hypot(x-o.x,z-o.z)-min)/rules.terrainBlend;
            if(w<=0)continue;w=smooth(w);sum+=w;h+=w*profileHeight(o.profile,x,z);qi+=w*o.profile.qi();danger+=w*o.profile.danger();}
        return new Values(h/sum,qi/sum,danger/sum);
    }
    private Values naturalValues(double x,double z) {
        double radius=StrictMath.hypot(x,z),blend=smooth((radius-(rules.coreRadius-rules.coreBlend))/(2*rules.coreBlend));
        Values a=blend>=1?null:coreValues(x,z),b=blend<=0?null:outerValues(x,z);double h,qi,danger;
        if(a==null){h=b.height;qi=b.qi;danger=b.danger;}else if(b==null){h=a.height;qi=a.qi;danger=a.danger;}
        else{h=lerp(a.height,b.height,blend);qi=lerp(a.qi,b.qi,blend);danger=lerp(a.danger,b.danger,blend);}
        return new Values(h,qi,danger);
    }
    private Values baseValues(double x,double z) {
        Values natural=naturalValues(x,z);double h=natural.height,qi=natural.qi,danger=natural.danger;
        if(rules.capitals!=null) {
            h=Math.clamp(h,rules.minHeight,rules.maxHeight);
            for(var c:cities) {
                double pad=1-smooth(c.distance(x,z)/c.bundle().blendMargin);
                if(pad>0)h=lerp(h,c.blendedEdgeSurface((int)StrictMath.floor(x),(int)StrictMath.floor(z)),pad);
            }
        } else {
        double dx=Math.max(Math.max(city.x-x,x-(city.x+city.width-1)),0),dz=Math.max(Math.max(city.z-z,z-(city.z+city.depth-1)),0);
        double pad=1-smooth(StrictMath.hypot(dx,dz)/rules.city.skirt());
        if(pad>0)h=lerp(h,city.baseY+rules.city.surface((int)StrictMath.floor(x-city.x),(int)StrictMath.floor(z-city.z)),pad);
        h=Math.max(rules.minHeight,Math.min(rules.maxHeight,h));
        }
        if(heavenStair!=null)h=heavenStair.height((int)StrictMath.floor(x),(int)StrictMath.floor(z),h);
        qi=Math.max(0,qi+noise(seed^0x71954A1L,x/(rules.terrainScale*2),z/(rules.terrainScale*2))*rules.qiVariation);
        return new Values(h,qi,danger);
    }
    private Values values(double x,double z) {
        // V8 starts at a real authored entry; a synthetic spawn pad must not flatten its streets.
        if(rules.capitals!=null){
            Values v=baseValues(x,z);
            int wx=(int)StrictMath.floor(x), wz=(int)StrictMath.floor(z);
            if(builtSectSites!=null)for(var s:builtSectSites)if(s.intersects(wx,wz,wx,wz,rules.sects.buffer)){
                int lx=wx-s.x(),lz=wz-s.z();
                var terrain=rules.sects.layout(s.blueprintId()).terrain;
                if(terrain.affects(lx,lz))
                    return new Values(terrain.firstAir(s.baseY(),lx,lz,(int)StrictMath.floor(v.height),rules.seaLevel),v.qi,v.danger);
            }
            return v;
        }
        Values v=baseValues(x,z);double d=Math.max(Math.abs(x-spawn.x),Math.abs(z-spawn.z));
        double influence=1-smooth((d-rules.spawnPadRadius)/rules.spawnSkirt);return new Values(lerp(v.height,spawn.y,influence),v.qi,v.danger);
    }
    public boolean allowsStructure(String id,int x,int z) {
        if(id.equals("yuanxian:sect"))return false;
        var policy=rules.structurePolicies.get(id);if(policy==null)return true;Context c=sample(x,z);
        return(policy.allowOuter()||c.core())&&(policy.allowWalled()||!rules.profile(c.profileId()).role().equals("walled"))
            &&c.qi()>=policy.minimumQi()&&c.tier()>=policy.minimumTier()&&c.tier()<=policy.maximumTier();
    }
    public Context sample(int x,int z) {
        Values v=values(x,z);WorldPlanRules.Profile p;String id,name;int tier;boolean core=StrictMath.hypot(x,z)<=rules.coreRadius;
        if(core){double[] q=geometry.warp(x,z);Region r=nearest(q[0],q[1]);p=r.profile;id=p.id();name=p.name();tier=r.tier;}
        else{Outer o=nearestOuter(x,z,neighbourhood(x,z));p=o.profile;id="outer/"+o.gx+"/"+o.gz;name=p.name()+"外域〔"+o.gx+","+o.gz+"〕";tier=o.tier;}
        int surface=(int)StrictMath.floor(v.height);
        return new Context(id,name,p.id(),core,tier,v.qi,v.danger,surface,biomeAtSurface(p,x,z,v.height));
    }

    /** 宗门整好的地里，低洼处和池子仍算陆地，不出现海洋和沙滩。 */
    private int landSurface(int x,int z,int surface){
        if(surface<=rules.seaLevel+2&&builtSectSites!=null)for(var s:builtSectSites){
            int lx=x-s.x(),lz=z-s.z();
            if(lx>=0&&lz>=0&&lx<s.width()&&lz<s.depth()&&rules.sects.layout(s.blueprintId()).terrain.weight(lx,lz)==1)
                return rules.seaLevel+3;
        }
        return surface;
    }
    String biomeAtSurface(WorldPlanRules.Profile profile, int x, int z, double height) {
        if(heavenStair!=null&&height>rules.seaLevel){
            var wonder=heavenStair.biome(x,z);
            if(wonder!=null)return wonder;
        }
        int surface=landSurface(x,z,(int)StrictMath.floor(height));
        if(surface<rules.seaLevel-8)return "minecraft:deep_ocean";
        if(surface<rules.seaLevel)return "minecraft:ocean";
        if(surface<=rules.seaLevel+2)return "minecraft:beach";
        return rules.ecotone.apply(x, z, rules.ecotone.landBiome(seed, profile, x, z), this::probeBiome);
    }
    // 相邻列的过渡带探针会重复命中同一点。只缓存选址完成后的原始群系，不能用过渡后的结果递推。
    private String probeBiome(int x, int z) {
        if (fingerprint == null) return originalBiomeAt(x, z);
        long key = ((long) x << 32) | (z & 0xffffffffL);
        var probes = biomeProbes.get();
        int slot = (int) mix(key) & (probes.length - 1);
        var probe = probes[slot];
        if (probe == null || probe.key() != key) {
            probe = new BiomeProbe(key, originalBiomeAt(x, z));
            probes[slot] = probe;
        }
        return probe.biome();
    }
    /** Raw provincial cell, never the output of another transition. */
    public String originalBiomeAt(int x,int z){
        int surface=landSurface(x,z,surfaceY(x,z));
        if(surface<rules.seaLevel-8)return "minecraft:deep_ocean";
        if(surface<rules.seaLevel)return "minecraft:ocean";
        if(surface<=rules.seaLevel+2)return "minecraft:beach";
        WorldPlanRules.Profile p;
        if(StrictMath.hypot(x,z)<=rules.coreRadius){double[] q=geometry.warp(x,z);p=nearest(q[0],q[1]).profile;}
        else p=nearestOuter(x,z,neighbourhood(x,z)).profile;
        return rules.ecotone.landBiome(seed, p, x, z);
    }
    public WorldPlanEcology.Climate climate(double x,double z) { return climate(x,z,height(x,z)); }
    private WorldPlanEcology.Climate climate(double x,double z,double height) {
        WorldPlanEcology e=Objects.requireNonNull(rules.ecology,"V1 does not use blended climate");
        double transition=smooth((StrictMath.hypot(x,z)-(rules.coreRadius-rules.coreBlend))/(2*rules.coreBlend));
        WorldPlanEcology.Climate c;
        if(transition<=0)c=coreClimate(x,z);
        else if(transition>=1)c=outerClimate(x,z);
        else c=coreClimate(x,z).mix(outerClimate(x,z),transition);
        double temperature=c.temperature()+noise(seed^0x45434F54454D50L,x/e.noiseScale,z/e.noiseScale)*e.temperatureVariation
            -Math.max(0,height-e.coolingStartY)*e.coolingPerBlock;
        double moisture=c.moisture()+noise(seed^0x45434F4D4F4953L,x/e.noiseScale,z/e.noiseScale)*e.moistureVariation;
        return new WorldPlanEcology.Climate(Math.clamp(temperature,0,1),Math.clamp(moisture,0,1));
    }
    private WorldPlanEcology.Climate coreClimate(double x,double z) {
        double[] q=geometry.warp(x,z);Region closest=nearest(q[0],q[1]);
        double min=StrictMath.hypot(q[0]-closest.x,q[1]-closest.z),sum=0,t=0,m=0;
        for(Region r:regions){double w=1-(StrictMath.hypot(q[0]-r.x,q[1]-r.z)-min)/rules.ecology.blend;
            if(w<=0)continue;w=smooth(w);var c=rules.ecology.profile(r.id());sum+=w;t+=w*c.temperature();m+=w*c.moisture();}
        return new WorldPlanEcology.Climate(t/sum,m/sum);
    }
    private WorldPlanEcology.Climate outerClimate(double x,double z) {
        List<Outer> cells=neighbourhood(x,z);Outer closest=nearestOuter(x,z,cells);
        double min=StrictMath.hypot(x-closest.x,z-closest.z),sum=0,t=0,m=0;
        for(Outer r:cells){double w=1-(StrictMath.hypot(x-r.x,z-r.z)-min)/rules.ecology.blend;
            if(w<=0)continue;w=smooth(w);var c=rules.ecology.profile(r.profile.id());sum+=w;t+=w*c.temperature();m+=w*c.moisture();}
        return new WorldPlanEcology.Climate(t/sum,m/sum);
    }
    public JsonObject manifest(){return manifest(true);}
    private JsonObject manifest(boolean includeFingerprint) {
        JsonObject root=new JsonObject();root.addProperty("schema",1);root.addProperty("algorithm",rules.algorithm);
        root.addProperty("seed",seed);root.addProperty("rules_sha256",rules.fingerprint());
        if(includeFingerprint)root.addProperty("plan_sha256",fingerprint);
        root.add("rules",JsonParser.parseString(rules.json()));root.add("graph",JsonParser.parseString(graph.toCanonicalJson()));
        root.add("borders",WorldPlanRules.JSON.toJsonTree(borders));
        if(rules.capitals==null)root.add("city",WorldPlanRules.JSON.toJsonTree(city));
        else {JsonArray list=new JsonArray();for(var c:cities)list.add(c.manifest());root.add("cities",list);}
        root.add("spawn",WorldPlanRules.JSON.toJsonTree(spawn));
        root.add("sect_sites",WorldPlanRules.JSON.toJsonTree(sectSites));
        if(heavenStair!=null)root.add("heaven_stair",heavenStair.manifest());
        if(rules.settlements!=null)root.add("settlements",WorldPlanRules.JSON.toJsonTree(settlements));
        if(rules.qianzhen!=null){root.add("qianzhen",WorldPlanRules.JSON.toJsonTree(qianzhen));root.add("qianzhen_buildings",WorldPlanRules.JSON.toJsonTree(qianzhenBuildings()));}
        root.addProperty("height_semantics","first air above sealed terrain, before buildings/trees; sea surface=max(terrain,sea_level)");
        root.addProperty("outer_rule","bounded 5x5 lattice halo, stable cell IDs; no distance-based difficulty escalation or world pre-generation");return root;
    }
    public static double segmentDistance(double x,double z,Point a,Point b) {
        double dx=b.x-a.x,dz=b.z-a.z,den=dx*dx+dz*dz,t=den==0?0:Math.max(0,Math.min(1,((x-a.x)*dx+(z-a.z)*dz)/den));
        return StrictMath.hypot(x-a.x-t*dx,z-a.z-t*dz);
    }
    private static double distance(Point a,Point b){return StrictMath.hypot(a.x-b.x,a.z-b.z);}
    private static double lerp(double a,double b,double t){return a+(b-a)*t;}
}
