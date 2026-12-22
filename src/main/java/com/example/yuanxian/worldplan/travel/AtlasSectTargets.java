package com.example.yuanxian.worldplan.travel;

import com.example.yuanxian.sim.WorldSim;
import com.example.yuanxian.worldplan.WorldPlan;
import com.example.yuanxian.worldplan.atlas.AtlasDetail;
import com.example.yuanxian.worldplan.atlas.WorldAtlas;
import com.example.yuanxian.worldplan.atlas.WorldAtlasSampler;
import com.example.yuanxian.worldplan.runtime.PlannedChunkGenerator;
import java.util.ArrayList;
import java.util.Optional;

/** 宗门标记与传送都从同一命簿及冻结地块解析，不接受客户端坐标。 */
public final class AtlasSectTargets {
    private AtlasSectTargets(){}
    public static Optional<WorldAtlas.Sect> resolve(WorldPlan plan,WorldSim sim,int sectId,String fingerprint){
        if(sim==null || sectId<0 || !plan.fingerprint().equals(fingerprint))return Optional.empty();
        return sim.sect(sectId).filter(s->s.state().equals("active")).flatMap(sect->
            plan.sectAtGate(sect.gateX(),sect.gateZ()).filter(site->site.regionId().equals(sect.regionId()))
                .map(site->new WorldAtlas.Sect(sect.id(),sect.name(),sect.regionId(),site.gateX(),site.gateY(),site.gateZ())));
    }
    /** 宗门会新建和覆灭，占地与创宗接路随当前命簿叠加。 */
    public static WorldAtlas overlay(PlannedChunkGenerator generator,WorldSim sim,WorldAtlas base){
        if(sim==null || base.status()!=WorldAtlas.Status.READY)return base;
        var plan=generator.plan();
        var sects=sim.sects(false).stream()
            .flatMap(s->resolve(plan,sim,s.id(),base.fingerprint()).stream()).toList();
        var detail=base.detail();
        var areas=new ArrayList<>(detail.areas());
        var roads=new ArrayList<>(detail.roads());
        var founded=generator.roads().snapshot().map(r->r.provisions()).orElse(java.util.List.of());
        for(var sect:sects)plan.sectAtGate(sect.x(),sect.z()).ifPresent(site->{
            areas.add(new AtlasDetail.Area(true,site.x(),site.z(),site.width(),site.depth()));
            founded.stream().map(p->p.route()).filter(r->r.sectSite.equals(site.id()))
                .forEach(r->roads.add(WorldAtlasSampler.road(false,r)));
        });
        return base.with(sects,new AtlasDetail(detail.seaLevel(),detail.heights(),roads,detail.places(),areas));
    }
}
