package com.example.yuanxian.worldplan;

import com.google.gson.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WorldPlanEcologyTest {
    static WorldPlanRules rules(String resource) throws Exception {
        try(var in=WorldPlanEcologyTest.class.getResourceAsStream(resource)) {
            assertNotNull(in);return new WorldPlanRules(new String(in.readAllBytes(),StandardCharsets.UTF_8));
        }
    }
    @Test void outerBiomesAreStableForExtremeSeeds() throws Exception {
        var r=rules(WorldPlanRules.RESOURCE);
        for(long seed:new long[]{Long.MIN_VALUE, Long.MAX_VALUE}){
            var p=new WorldPlan(seed,r);
            var before=p.sample(-29990000,29990000);
            assertFalse(before.core());
            assertTrue(before.regionId().startsWith("outer/"));
            assertTrue(before.biome().startsWith("minecraft:"));
            p.sample(0,0);
            assertEquals(before,p.sample(-29990000,29990000));
        }
    }
    @Test void profileLookupMatchesTheFullSampleInsideAndOutsideTheCore() throws Exception {
        var r=rules(WorldPlanRules.RESOURCE);
        for(long seed:new long[]{20261017,0,Long.MIN_VALUE}) {
            var p=new WorldPlan(seed,r);var random=new Random(seed);var core=new HashSet<String>();int outer=0;
            for(int i=0;i<4000;i++) {
                int reach=i%2==0?r.coreRadius:r.coreRadius+3*r.outerCellSize;
                int x=random.nextInt(-reach,reach+1),z=random.nextInt(-reach,reach+1);var c=p.sample(x,z);
                assertEquals(c.profileId(),p.profileAt(x,z),seed+" @ "+x+","+z);
                if(c.core())core.add(c.profileId());else outer++;
            }
            assertEquals(8,core.size());assertTrue(outer>100);
        }
    }
    @Test void changingTheTransitionRadiusPreservesGeography() throws Exception {
        var current=rules(WorldPlanRules.RESOURCE);
        var changed=JsonParser.parseString(current.json()).getAsJsonObject();
        changed.getAsJsonObject("ecotone").addProperty("radius",current.ecotone.radius==4?8:4);
        var oldRules=new WorldPlanRules(changed.toString());
        for(long seed:new long[]{20261017,0,Long.MIN_VALUE}) {
            var a=new WorldPlan(seed,oldRules);var b=new WorldPlan(seed,current);
            assertEquals(a.spawn(),b.spawn());assertEquals(a.manifest().get("cities"),b.manifest().get("cities"));
            for(int x=-4600;x<=4600;x+=230)for(int z=-4600;z<=4600;z+=230) {
                var old=a.sample(x,z);var now=b.sample(x,z);
                assertEquals(old.surfaceY(),now.surfaceY());assertEquals(old.regionId(),now.regionId());
                assertEquals(old.qi(),now.qi());assertEquals(old.danger(),now.danger());assertEquals(old.tier(),now.tier());
            }
        }
    }
    @Test void heightChoosesDeepOceanOceanAndBeachBeforeLandTransitions() throws Exception {
        var rules=rules(WorldPlanRules.RESOURCE);
        var p=new WorldPlan(20261017,rules);
        var profile=rules.profile("beiyuan");
        assertEquals("minecraft:deep_ocean", p.biomeAtSurface(profile,0,0,rules.seaLevel-9));
        assertEquals("minecraft:ocean", p.biomeAtSurface(profile,0,0,rules.seaLevel-1));
        assertEquals("minecraft:beach", p.biomeAtSurface(profile,0,0,rules.seaLevel+2));
    }
    @Test void outerCellBoundariesHaveStableSourceBiomes() throws Exception {
        var r=rules(WorldPlanRules.RESOURCE);
        var p=new WorldPlan(20261017,r);
        for(int x:new int[]{-29990000,-r.outerCellSize,-r.coreRadius,0,r.coreRadius,r.outerCellSize,29990000})
            for(int z:new int[]{-r.coreRadius,0,r.coreRadius,999999}) {
                var c=p.sample(x,z);
                var raw=p.originalBiomeAt(x,z);
                String expected=c.surfaceY()<=r.seaLevel+2?raw:r.ecotone.apply(x,z,raw,p::originalBiomeAt);
                assertEquals(expected,c.biome());
            }
    }
    @Test void missingOrMalformedEcotoneCannotSilentlyChangeTheWorld() throws Exception {
        var base=JsonParser.parseString(rules(WorldPlanRules.RESOURCE).json()).getAsJsonObject();
        var wide=base.deepCopy();wide.getAsJsonObject("ecotone").addProperty("radius",100000);
        assertThrows(IllegalArgumentException.class,()->new WorldPlanRules(wide.toString()));
        var missing=base.deepCopy();missing.remove("ecotone");
        assertThrows(IllegalArgumentException.class,()->new WorldPlanRules(missing.toString()));
        var reversed=base.deepCopy();reversed.getAsJsonObject("ecotone").addProperty("clear_spawn_canopy","true");
        assertThrows(IllegalArgumentException.class,()->new WorldPlanRules(reversed.toString()));
    }
    @Test void cityAuditOnlyClassifiesCoveredGrassDecayAsNatural() {
        assertTrue(CityAuditPolicy.naturalChange("minecraft:grass_block","minecraft:dirt",true));
        assertFalse(CityAuditPolicy.naturalChange("minecraft:grass_block","minecraft:dirt",false),"uncovered player excavation remains a difference");
        for(String changed:List.of("minecraft:air","minecraft:gravel","minecraft:gold_block","minecraft:coarse_dirt"))
            assertFalse(CityAuditPolicy.naturalChange("minecraft:grass_block",changed,true));
        assertFalse(CityAuditPolicy.naturalChange("minecraft:stone_bricks","minecraft:air",true));
        assertFalse(CityAuditPolicy.naturalChange("minecraft:stone_bricks","minecraft:dirt",true));
    }
    @Test void spawnIsOnTheReservedDonghuangStreet() throws Exception {
        var p=new WorldPlan(20261017,rules(WorldPlanRules.RESOURCE));var s=p.spawn();
        assertEquals("donghuang",s.regionId());
        assertEquals(s.regionId(),p.capitalAt(s.x(),s.z()).orElseThrow().regionId());
        assertTrue(p.reserved(s.x(),s.y(),s.z()));
        assertEquals(s.y(),p.surfaceY(s.x(),s.z()));
    }
}
