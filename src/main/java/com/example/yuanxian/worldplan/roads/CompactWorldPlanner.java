package com.example.yuanxian.worldplan.roads;

import com.example.yuanxian.region.runtime.SectSite;
import com.example.yuanxian.worldplan.WorldPlan;
import com.example.yuanxian.worldplan.WorldPlan.RejectedSectSite;
import com.example.yuanxian.worldplan.WorldPlanRules;
import com.example.yuanxian.worldplan.mine.StarterMinePlanner;
import com.example.yuanxian.worldplan.wonder.HeavenStair;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** 在生成区块前用实际支路检查宗门落点，重选时重新校验全网。 */
public final class CompactWorldPlanner {
    private static final Logger LOGGER=LoggerFactory.getLogger(CompactWorldPlanner.class);

    public record Selection(WorldPlan world,RoadLayout roads,List<RejectedSectSite> rejectedSites) {
        public Selection {rejectedSites=List.copyOf(rejectedSites);}
    }

    private CompactWorldPlanner(){}

    public static Selection plan(long seed,WorldPlanRules rules,RoadRules roads,Consumer<RoadNetworkPlanner.Progress> progress){
        // 通天之阶挡住全部走法时换一处再排，最后一次不放山。
        List<RejectedSectSite> stairs=new ArrayList<>();
        while(true){
            try{return plan(seed,rules,roads,progress,stairs);}
            catch(java.util.concurrent.CancellationException cancelled){throw cancelled;}
            catch(IllegalArgumentException|IllegalStateException failure){
                if(rules.heavenStair==null||stairs.size()>=rules.heavenStair.alternates())throw failure;
                var stair=new WorldPlan(seed,rules,stairs).heavenStair().orElse(null);
                if(stair==null)throw failure;
                stairs.add(new RejectedSectSite(HeavenStair.ID,stair.x(),stair.z()));
                LOGGER.info("通天之阶换址重排，seed={}，已排除 {} 处：{}",seed,stairs.size(),failure.getMessage());
            }
        }
    }

    private static Selection plan(long seed,WorldPlanRules rules,RoadRules roads,Consumer<RoadNetworkPlanner.Progress> progress,
                                  List<RejectedSectSite> stairs){
        var policy=rules.sectPlacement;
        if(policy==null)throw new IllegalArgumentException("缺少宗门选址规则");
        if(!roads.automatic){
            var world=new WorldPlan(seed,rules,stairs);
            return new Selection(world,RoadLayout.empty(world,roads),stairs);
        }

        List<RejectedSectSite> rejected=new ArrayList<>(stairs);
        Selection best=null;
        double bestLength=Double.POSITIVE_INFINITY;
        boolean bestHasMine=false;
        RuntimeException lastFailure=null;
        for(int attempt=0;attempt<=policy.siteRelocations();attempt++){
            SectSite retrySite;
            try{
                var world=new WorldPlan(seed,rules,rejected);
                var network=RoadNetworkPlanner.plan(world,roads,List.of(),List.of(),progress);
                var layout=RoadLayout.from(world,roads,network);
                layout.requireIdentity(world,roads);

                RoadPlan longest=null;
                double length=0;
                for(var route:java.util.stream.Stream.concat(network.routes().stream(),network.foundingRoutes().stream()).toList()){
                    if(world.sectSite(route.from()).isEmpty())continue;
                    double actual=route.horizontalLength();
                    if(actual>length){length=actual;longest=route;}
                }
                boolean hasMine=StarterMinePlanner.search(world,layout,rules.starterMine).layout().isPresent();
                if(best==null||(hasMine&&!bestHasMine)||(hasMine==bestHasMine&&length<bestLength)){
                    best=new Selection(world,layout,rejected);
                    bestLength=length;
                    bestHasMine=hasMine;
                }
                if(longest==null||length<=policy.preferredSpurLength())break;
                retrySite=world.sectSite(longest.from()).orElseThrow();
                LOGGER.info("宗门支路 {} 长 {} 格，目标 {} 格",retrySite.id(),Math.round(length),policy.preferredSpurLength());
            }catch(SectRoadPlanner.UnroutableSect failure){
                lastFailure=failure;
                retrySite=failure.site;
                LOGGER.info("宗门接路失败，seed={}，{}",seed,failure.getMessage());
            }catch(WorldPlan.SectPlacementExhausted|RoadNetworkPlanner.UnconnectedCities|RoadJunctionPlanner.Failure failure){
                if(best==null)throw failure;
                LOGGER.info("宗门改选未通过全网校验，seed={}，{}",seed,failure.getMessage());
                break;
            }
            if(attempt==policy.siteRelocations())break;
            rejected.add(new RejectedSectSite(retrySite));
            LOGGER.info("重选宗门位置，seed={}，地块={}，原点=({}, {})",seed,retrySite.id(),retrySite.x(),retrySite.z());
        }
        if(best==null)throw new IllegalStateException("宗门选址用尽，无法生成完整路网",lastFailure);
        LOGGER.info("选址完成，seed={}，重选记录={}，最长宗门支路={} 格，开局矿场={}",
            seed,best.rejectedSites().size(),Math.round(bestLength),bestHasMine);
        return best;
    }
}
