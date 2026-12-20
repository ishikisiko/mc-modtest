package com.example.yuanxian.worldplan;

import com.google.gson.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WorldPlanEcotoneTest {
    static WorldPlanRules rules(String resource)throws Exception{return WorldPlanEcologyTest.rules(resource);}
    @Test void earlierRuleWinsEvenWhenItsNeighbourIsProbedLast() throws Exception {
        var e = rules(WorldPlanRules.RESOURCE).ecotone;
        assertEquals("minecraft:forest", e.apply(0, 0, "minecraft:jungle",
                (x, z) -> x < 0 && z < 0 ? "minecraft:grove" : "minecraft:taiga"));
        assertEquals("minecraft:sparse_jungle", e.apply(0, 0, "minecraft:jungle", (x, z) -> "minecraft:taiga"));
    }
    @Test void ecotoneSurvivesFrozenRulesRoundTrip() throws Exception {
        var r=rules(WorldPlanRules.RESOURCE);
        var copy=new WorldPlanRules(FrozenRulesEncoding.decode(FrozenRulesEncoding.encode(r.json())));
        assertEquals(r.ecotone.radius,copy.ecotone.radius);
        assertEquals(r.clearSpawnCanopy(),copy.clearSpawnCanopy());
        assertEquals(r.fingerprint(),copy.fingerprint());
    }
    @Test void halfPlaneTransitionCannotConsumeEitherInterior()throws Exception{
        var e=rules(WorldPlanRules.RESOURCE).ecotone;
        for(int x=-128;x<=128;x++){
            int at=x;String original=x<0?"minecraft:bamboo_jungle":"minecraft:grove";
            String result=e.apply(x,0,original,(px,pz)->{
                assertTrue(StrictMath.hypot(px-at,pz)<=e.radius);return px<0?"minecraft:bamboo_jungle":"minecraft:grove";
            });
            if(x < -e.radius || x>=e.radius)assertEquals(original,result);
            else assertEquals(x<0?"minecraft:forest":"minecraft:taiga",result);
        }
        assertEquals("minecraft:grove",e.apply(0,0,"minecraft:grove",(x,z)->"minecraft:snowy_plains"),"same-climate original variants must stay intact");
    }
    @Test void jungleAndSnowKeepTheirInteriorsAtANorthSouthBoundary() throws Exception {
        var e=rules(WorldPlanRules.RESOURCE).ecotone;
        java.util.function.BiFunction<Integer,Integer,String> source=(x,z)->z<0?"minecraft:bamboo_jungle":"minecraft:grove";
        assertEquals("minecraft:bamboo_jungle",e.apply(0,-e.radius-1,source.apply(0,-e.radius-1),source));
        assertEquals("minecraft:forest",e.apply(0,-1,source.apply(0,-1),source));
        assertEquals("minecraft:taiga",e.apply(0,0,source.apply(0,0),source));
        assertEquals("minecraft:grove",e.apply(0,e.radius,source.apply(0,e.radius),source));
    }
    @Test void snowLossIsBoundedByTheDeclaredTransitionWidth() throws Exception {
        var e=rules(WorldPlanRules.RESOURCE).ecotone;
        int retained=0;
        for(int z=0;z<10*e.radius;z++){
            String result=e.apply(0,z,"minecraft:grove",(x,y)->y<0?"minecraft:bamboo_jungle":"minecraft:grove");
            if(result.equals("minecraft:grove"))retained++;
        }
        assertTrue(retained>=9*e.radius);
    }
    @Test void sourceGeographyAndSpawnSafetyStayStableAcrossSeeds()throws Exception{
        var current=rules(WorldPlanRules.RESOURCE);
        var old=new WorldPlanRules(FrozenRulesEncoding.decode(FrozenRulesEncoding.encode(current.json())));
        for(long seed:new long[]{20261017,0,-42,Long.MIN_VALUE,Long.MAX_VALUE}){
            var a=new WorldPlan(seed,old);var b=new WorldPlan(seed,current);assertEquals(a.spawn(),b.spawn());
            for(int x:new int[]{-29990000,-4320,-4000,-2400,0,2400,4000,4320,29990000})for(int z:new int[]{-4000,0,4000,100000}){
                var before=a.sample(x,z);var after=b.sample(x,z);
                assertEquals(a.originalBiomeAt(x,z),b.originalBiomeAt(x,z));
                assertEquals(before,after);
            }
            var s=b.spawn();assertTrue(current.clearSpawnCanopy());assertTrue(b.reserved(s.x(),s.y(),s.z()));
        }
    }
    @Test void invalidBandCannotSilentlyExpandAcrossTheRegion()throws Exception{
        var r=JsonParser.parseString(rules(WorldPlanRules.RESOURCE).json()).getAsJsonObject();
        for(double value:new double[]{0,65,720,32.5}){
            var bad=r.deepCopy();bad.getAsJsonObject("ecotone").addProperty("radius",value);assertThrows(IllegalArgumentException.class,()->new WorldPlanRules(bad.toString()));
        }
        var missing=r.deepCopy();missing.getAsJsonObject("ecotone").getAsJsonObject("groups").remove("cold");assertThrows(IllegalArgumentException.class,()->new WorldPlanRules(missing.toString()));
    }
}
