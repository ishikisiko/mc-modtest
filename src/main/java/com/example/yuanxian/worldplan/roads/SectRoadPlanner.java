package com.example.yuanxian.worldplan.roads;

import com.example.yuanxian.region.runtime.SectSite;
import com.example.yuanxian.worldplan.WorldPlan;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.*;
import static com.example.yuanxian.worldplan.roads.RoadAStar.Point;
import static com.example.yuanxian.worldplan.roads.RoadPlan.Cell;

/** 官道只到山门外：宗门内部没有道路写权限；支路加入同一个锁高和路口合并过程。 */
public final class SectRoadPlanner {
    /** 同一山门的接点改选和全路幅绕行共用寻路预算。 */
    static final class Search {
        private final RoadReplanner.Budget budget;
        private final Map<Point, String> rejected = new LinkedHashMap<>();

        Search(RoadRules rules) {
            budget = new RoadReplanner.Budget(rules.sectSpurs.maxExpansions(), rules.gradeReplans);
        }

        boolean rejectJunction(Point end, String reason) {
            if (rejected.containsKey(end) || !budget.tryReplan()) return false;
            rejected.put(end, reason);
            return true;
        }

        void prefixChanged() {
            // 上游改线后，同一接点的交汇形状可能改变。重新考虑它，已消耗的预算仍然保留。
            rejected.clear();
        }
    }

    static final class UnroutableSect extends IllegalStateException {
        final SectSite site;

        private UnroutableSect(SectSite site,String reason){
            super("宗门支路无法安全接入官道："+site.id()+"；"+reason);
            this.site=site;
        }
    }

    private SectRoadPlanner(){}
    public static WorldRoadPlanner.Exit exit(WorldPlan world,RoadRules rules,SectSite site){
        var layout=world.rules().sects.layout(site.blueprintId());
        int x=site.x()+layout.portX,z=site.z()+layout.portZ;
        var frame=new RoadPortGeometry.Frame(x,z,x+layout.portDx,z+layout.portDz,layout.portDx,layout.portDz,1,
            site.margin()+world.rules().sects.buffer+rules.gridStep*2);
        List<Cell> existing=new ArrayList<>();
        for(int i=-rules.sectSpurs.width()/2;i<=rules.sectSpurs.width()/2;i++)
            existing.add(new Cell(x+frame.tx()*i,z+frame.tz()*i,(site.baseY()+layout.portY)*2,true));
        return new WorldRoadPlanner.Exit(site.id(),frame,(site.baseY()+layout.portY)*2,existing);
    }
    public static boolean columnAllowed(WorldPlan world,RoadRules rules,SectSite site,int x,int z){
        if(!world.coreRegionAt(x,z).map(WorldPlan.Region::id).orElse("").equals(site.regionId()))return false;
        if(world.intersectsSettlements(x,z,x,z))return false;
        boolean collar=false;
        for(var other:world.sectSites())if(other.intersects(x,z,x,z,world.rules().sects.buffer)){
            if(!other.id().equals(site.id()))return false;
            if(x>=site.x()&&x<site.x()+site.width()&&z>=site.z()&&z<site.z()+site.depth())return false;
            var p=world.rules().sects.layout(site.blueprintId());
            int dx=x-(site.x()+p.portX+p.portDx),dz=z-(site.z()+p.portZ+p.portDz);
            int along=dx*p.portDx+dz*p.portDz,across=dx*p.portDz-dz*p.portDx;
            if(along<0||Math.abs(across)>rules.sectSpurs.approachHalfWidth())return false;
            collar=true;
        }
        for(var c:world.cities())if(c.contains(x,z,c.margin()))return false;
        var spawn=world.spawn();int pad=world.rules().spawnPadRadius;
        if(Math.abs((long)x-spawn.x())<=pad&&Math.abs((long)z-spawn.z())<=pad)return false;
        return collar || (world.cities().isEmpty() ? !world.reserved(x,world.surfaceY(x,z),z)
                : !world.graph().geometry().reserved(x,z,0));
    }
    public static RoadPlan plan(WorldPlan world,RoadRules rules,SectSite site,List<RoadPlan> routes,List<Cell> locked){
        return plan(world, rules, site, routes, locked, new Search(rules));
    }
    static RoadPlan plan(WorldPlan world, RoadRules rules, SectSite site, List<RoadPlan> routes, List<Cell> locked, Search search) {
        var sp=rules.sectSpurs;var exit=exit(world,rules,site);var start=exit.frame().outside(sp.width()/2);
        var fixed=new Long2ObjectOpenHashMap<Cell>();for(var c:locked)if(c.existing()||c.band()<2)fixed.put(c.key(),c);
        for(var c:exit.existing()){var old=fixed.putIfAbsent(c.key(),c);if(old!=null&&old.feet2()!=c.feet2())throw new UnroutableSect(site,"宗门出口与既有道路标高不一致");}
        var possible=new LinkedHashMap<Long,Point>();
        for(var route:routes)for(int i=0;i<route.centerline().size();i+=sp.targetSpacing()){
            var p=route.centerline().get(i);var c=fixed.get(Cell.key(p.x(),p.z()));
            if(c!=null&&!c.existing()&&Math.hypot(p.x()-start.x(),p.z()-start.z())<=sp.maxDistance()
                &&columnAllowed(world,rules,site,p.x(),p.z()))possible.putIfAbsent(c.key(),p);
        }
        var sorted=possible.values().stream().sorted(Comparator.comparingDouble((Point p)->Math.hypot(p.x()-start.x(),p.z()-start.z())).thenComparingInt(Point::x).thenComparingInt(Point::z)).toList();
        List<Point> targets=new ArrayList<>();
        for(var p:sorted)if(targets.stream().noneMatch(q->Math.hypot(p.x()-q.x(),p.z()-q.z())<sp.targetSpacing())){targets.add(p);if(targets.size()==sp.candidates())break;}
        var compact=world.rules().sectPlacement;
        if(compact!=null){
            // 最近的接点可能集中在被城墙或地形挡住的一侧，补查其他方向的最近接点。
            Set<Integer> headings=new HashSet<>();
            targets.forEach(point->headings.add(heading(start,point)));
            int remaining=sp.candidates();
            for(var point:sorted){
                if(targets.stream().anyMatch(p->Math.hypot(p.x()-point.x(),p.z()-point.z())<sp.targetSpacing()))continue;
                if(headings.add(heading(start,point))){
                    targets.add(point);
                    if(--remaining==0)break;
                }
            }
        }
        RoadPlan shortest=null;
        double shortestLength=Double.POSITIVE_INFINITY;
        for(var end:targets){
            // 在既定候选中改选，保留原有的间距、方向与候选数量限制。
            if (search.rejected.containsKey(end)) continue;
            try{
                RoadPlan road=connect(world,rules,site,exit,start,end,fixed,locked,search.budget);
                if(compact==null)return road;
                double length=road.horizontalLength();
                if(length<=compact.preferredSpurLength())return road;
                if(length<shortestLength){shortest=road;shortestLength=length;}
            }
            catch(java.util.concurrent.CancellationException e){throw e;}
            catch(IllegalArgumentException|IllegalStateException e){
                search.rejected.put(end, e.getMessage());
                if (search.budget.remainingExpansions() == 0) break;
            }
        }
        if(shortest!=null)return shortest;
        var failures = new StringJoiner("；").setEmptyValue("州内找不到可接入的道路");
        search.rejected.forEach((point, reason) -> failures.add(point + "：" + reason));
        throw new UnroutableSect(site, failures.toString());
    }
    private static int heading(Point start,Point target){
        double octant=StrictMath.atan2(target.z()-start.z(),target.x()-start.x())/(StrictMath.PI/4);
        return Math.floorMod((int)Math.round(octant),8);
    }
    private static RoadPlan connect(WorldPlan world,RoadRules rules,SectSite site,WorldRoadPlanner.Exit exit,Point start,Point end,
                                    Map<Long,Cell> fixed,List<Cell> locked,RoadReplanner.Budget budget){
        var sp=rules.sectSpurs;int radius=sp.width()/2;
        int startFeet=exit.feet2(),endFeet=fixed.get(Cell.key(end.x(),end.z())).feet2();
        int loX=Math.min(start.x(),end.x())-sp.searchMargin(),hiX=Math.max(start.x(),end.x())+sp.searchMargin();
        int loZ=Math.min(start.z(),end.z())-sp.searchMargin(),hiZ=Math.max(start.z(),end.z())+sp.searchMargin();
        // 城市仍完全只读；搜索窗口必须容纳其外围，不能把大城当作横跨整个窗口的墙。
        int ring=rules.gridStep*2+radius;
        for(var city:world.cities())if(city.intersects(loX,loZ,hiX,hiZ,city.margin())){
            loX=Math.min(loX,city.x()-city.margin()-ring);hiX=Math.max(hiX,city.x()+city.bundle().width+city.margin()+ring);
            loZ=Math.min(loZ,city.z()-city.margin()-ring);hiZ=Math.max(hiZ,city.z()+city.bundle().depth+city.margin()+ring);
        }
        final int minX=loX,maxX=hiX,minZ=loZ,maxZ=hiZ;
        var field=new RoadTerrainField(world,rules,sp.width(),fixed,Map.of(Cell.key(start.x(),start.z()),startFeet,Cell.key(end.x(),end.z()),endFeet)) {
            protected boolean permitsColumn(int x,int z,int ground){return columnAllowed(world,rules,site,x,z);}
            protected boolean inSearchArea(int x,int z){return x>=minX&&x<=maxX&&z>=minZ&&z<=maxZ;}
        };
        var joins=new ArrayList<>(exit.existing());joins.add(new Cell(end.x(),end.z(),endFeet,false));
        return RoadReplanner.findVia(site.id(),List.of(start,end),field,rules.gridStep,budget,rules.cost,raw->{
            var geometry=RoadGeometry.build(raw,sp.width(),rules.smoothRadius,startFeet,endFeet,field::height,field::column,rules.maxEarthwork,rules.maxColumns,joins,rules.style.carriageLift2());
            var fitted=RoadNetworkGeometry.fit(geometry.cells(),locked,joins,field::height,rules.maxEarthwork);
            var styled=RoadOfficialStyle.apply(fitted,rules,world.rules().seaLevel,field::ground,field::column);
            var cells=new ArrayList<>(RoadGuardrailPlanner.apply(styled,geometry.centerline(),rules.guard,rules.style.curbRise2(),world.rules().seaLevel,field::ground));
            cells.addAll(exit.existing());
            var result=new RoadPlan(site.id(),site.regionId(),world.fingerprint(),rules.fingerprint,sp.width(),Map.of(site.id(),sp.width(),site.regionId(),rules.width),List.of(),geometry.centerline(),cells);
            if(result.chunks().size()>rules.maxChunks)throw new IllegalStateException("宗门支路超过区块预算");
            return result;
        });
    }
}
