package com.example.yuanxian.worldplan.atlas;

import com.example.yuanxian.wilderness.arena.ArenaLayout;
import com.example.yuanxian.worldplan.WorldPlan;
import com.example.yuanxian.worldplan.mine.StarterMineGeneration;
import com.example.yuanxian.worldplan.roads.RoadLayout;
import com.example.yuanxian.worldplan.wonder.HeavenStair;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Base64;
import java.util.BitSet;
import java.util.List;

/** Pure sampling of the saved plan, deliberately skipping ecology and chunk access. */
public final class WorldAtlasSampler {
    private WorldAtlasSampler() {}
    public static WorldAtlas capture(WorldPlan plan) { return capture(plan,null,null); }
    public static WorldAtlas capture(WorldPlan plan,RoadLayout roads,StarterMineGeneration mines) {
        return capture(plan,roads,mines,ArenaLayout.empty());
    }
    public static WorldAtlas capture(WorldPlan plan,RoadLayout roads,StarterMineGeneration mines,ArenaLayout arenas) {
        int n=WorldAtlas.RESOLUTION, radius=plan.rules().coreRadius+2*plan.rules().coreBlend;
        var regions=new ArrayList<WorldAtlas.Region>();
        for (var r:plan.regions()) {
            double[] p=plan.geometry().unwarp(r.x(),r.z());
            regions.add(new WorldAtlas.Region(r.id(),r.profile().name(),p[0],p[1]));
        }
        byte[] cells=new byte[n*n], heights=new byte[n*n];
        for (int z=0;z<n;z++) {
            if (Thread.currentThread().isInterrupted()) throw new java.util.concurrent.CancellationException();
            int wz=(int)Math.round(-radius+z*2.0*radius/(n-1));
            for (int x=0;x<n;x++) {
                int wx=(int)Math.round(-radius+x*2.0*radius/(n-1)), index=0;
                if (StrictMath.hypot(wx,wz)<=plan.rules().coreRadius) {
                    double[] p=plan.geometry().warp(wx,wz); double best=Double.POSITIVE_INFINITY;
                    for (int i=0;i<plan.regions().size();i++) {
                        var r=plan.regions().get(i); double distance=StrictMath.hypot(p[0]-r.x(),p[1]-r.z());
                        if (distance<best) { best=distance; index=i+1; }
                    }
                }
                int surface=plan.surfaceY(wx,wz);
                cells[z*n+x]=(byte)(index | (surface<plan.rules().seaLevel?128:0));
                heights[z*n+x]=(byte)Math.clamp(surface,0,255);
            }
        }
        var cities=new ArrayList<WorldAtlas.City>();
        for(var city:plan.cities()) {
            var entry=city.entrance();
            cities.add(new WorldAtlas.City(city.cityId(),city.bundle().displayName,city.regionId(),entry.x(),entry.y(),entry.z()));
        }
        return new WorldAtlas(WorldAtlas.Status.READY,plan.fingerprint(),n,radius,plan.rules().coreRadius,
                regions,cities,List.of(),Base64.getEncoder().encodeToString(cells),
                detail(plan,roads,mines,arenas,Base64.getEncoder().encodeToString(heights)));
    }

    private static AtlasDetail detail(WorldPlan plan,RoadLayout roads,StarterMineGeneration mines,ArenaLayout arenas,String heights) {
        var lines=new ArrayList<AtlasDetail.Road>();
        if (roads!=null) for (var route:roads.routes()) lines.add(road(route.sectSite.isEmpty(),route));
        var areas=new ArrayList<AtlasDetail.Area>();
        for (var city:plan.cities())
            areas.add(new AtlasDetail.Area(false,city.x(),city.z(),city.bundle().width,city.bundle().depth));
        var places=new ArrayList<AtlasDetail.Place>();
        for (var village:plan.settlements())
            places.add(new AtlasDetail.Place(AtlasDetail.PlaceKind.VILLAGE,"湾口台地集",village.host(),
                    village.x(),plan.surfaceY(village.x(),village.z())+1,village.z()));
        plan.heavenStair().ifPresent(stair->{
            var gate=stair.gate();
            places.add(new AtlasDetail.Place(AtlasDetail.PlaceKind.WONDER,HeavenStair.NAME,plan.rules().heavenStair.region(),gate.x(),gate.y(),gate.z()));
        });
        for (var site : arenas.sites()) {
            var p = site.entrance();
            places.add(new AtlasDetail.Place(AtlasDetail.PlaceKind.ARENA,site.form().title(),site.form().region(),
                    p.getX(),p.getY(),p.getZ(),site.id()));
        }
        if (mines!=null) {
            var def=mines.definition();
            mines.cavern().ifPresent(site->{
                var at=site.shaftHead().orElseGet(site::arrival);
                places.add(new AtlasDetail.Place(AtlasDetail.PlaceKind.CAVERN,"东荒大矿洞",def.cavern.region,at.getX(),at.getY(),at.getZ()));
            });
            mines.layout().ifPresent(site->{
                var at=def.shaftHead(site);
                places.add(new AtlasDetail.Place(AtlasDetail.PlaceKind.MINE,"城郊矿场",site.region,at.getX(),at.getY(),at.getZ()));
            });
            for (var site:mines.regional()) {
                var at=def.shaftHead(site.surface());
                String region=plan.rules().profile(site.surface().region).name();
                places.add(new AtlasDetail.Place(AtlasDetail.PlaceKind.MINE,region+"矿口",site.surface().region,at.getX(),at.getY(),at.getZ()));
            }
        }
        return new AtlasDetail(plan.rules().seaLevel,heights,lines,places,areas);
    }

    /** 逐格路径只保留偏离连线超过 5 格的拐点。 */
    public static AtlasDetail.Road road(boolean trunk,RoadLayout.Route route) {
        var points=route.points();
        int last=points.size()-1;
        var keep=new BitSet();
        keep.set(0); keep.set(last);
        var spans=new ArrayDeque<int[]>();
        spans.push(new int[]{0,last});
        while (!spans.isEmpty()) {
            int[] span=spans.pop();
            var a=points.get(span[0]); var b=points.get(span[1]);
            double dx=b.x()-a.x(),dz=b.z()-a.z(),length=Math.hypot(dx,dz),far=5; int at=-1;
            for (int i=span[0]+1;i<span[1];i++) {
                double px=points.get(i).x()-a.x(),pz=points.get(i).z()-a.z();
                double d=length==0?Math.hypot(px,pz):Math.abs(dx*pz-dz*px)/length;
                if (d>far) { far=d; at=i; }
            }
            if (at<0) continue;
            keep.set(at);
            spans.push(new int[]{span[0],at});
            spans.push(new int[]{at,span[1]});
        }
        var path=new ArrayList<Integer>();
        keep.stream().forEach(i->{path.add(points.get(i).x());path.add(points.get(i).z());});
        return new AtlasDetail.Road(trunk,path);
    }
}
