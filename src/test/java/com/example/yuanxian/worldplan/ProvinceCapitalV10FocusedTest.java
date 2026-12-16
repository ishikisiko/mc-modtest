package com.example.yuanxian.worldplan;

import com.example.yuanxian.worldplan.capital.CapitalGameBundle;
import com.google.gson.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ProvinceCapitalV10FocusedTest {
    private static JsonObject json(String path) throws Exception {
        try(var in=ProvinceCapitalV10FocusedTest.class.getResourceAsStream(path)) {
            assertNotNull(in,path);return JsonParser.parseString(new String(in.readAllBytes(),StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
    @Test void capitalBundlesUseCurrentResourcesAndBoundedLifeSites() throws Exception {
        var current=json(WorldPlanRules.RESOURCE);
        var rules=new WorldPlanRules(current.toString());assertEquals(8,rules.capitals.bundles.size());assertEquals(192,rules.capitals.lifePlaceLimit);
        assertEquals(Set.of("v4"),Set.copyOf(rules.capitals.bundles.stream().map(b->b.resourceVersion).toList()));
        for(var b:rules.capitals.bundles){
            assertTrue(b.layoutFamily.startsWith("province_capitals/"+b.regionId+"_"));
            assertEquals(b.lifeLayout, b.life().get("layout_id").getAsString());
            assertTrue(b.life().getAsJsonArray("places").size()<=192);
        }
    }
    @Test void currentWorldHasStableSaveRoundTripAndEightCities() throws Exception {
        var rules=new WorldPlanRules(json(WorldPlanRules.RESOURCE).toString());
        var plan=new WorldPlan(20261029L,rules);
        var restored=new WorldPlan(20261029L,new WorldPlanRules(FrozenRulesEncoding.decode(FrozenRulesEncoding.encode(rules.json()))));
        assertEquals(plan.fingerprint(),restored.fingerprint());assertEquals(plan.manifest(),restored.manifest());assertEquals(8,plan.cities().size());
        for(var c:plan.cities()){assertTrue(c.originY()>=rules.capitals.minY);assertTrue(c.originY()+c.bundle().height<=rules.capitals.maxY);}
    }
    @Test void currentAlgorithmRejectsMixedResourceVersions() throws Exception {
        var current=json(WorldPlanRules.RESOURCE);current.getAsJsonObject("capitals").getAsJsonObject("assets").getAsJsonArray("accepted_versions").set(0,new JsonPrimitive("v2"));
        assertThrows(IllegalArgumentException.class,()->new WorldPlanRules(current.toString()));
    }
    @Test void everyCurrentTileMatchesItsHash() throws Exception {
        for(var b:new WorldPlanRules(json(WorldPlanRules.RESOURCE).toString()).capitals.bundles){
            CapitalGameBundle.requireHash(CapitalGameBundle.readResource(b.terrainResource,16*1024*1024),b.terrainHash,b.terrainResource);
            for(var t:b.tiles)CapitalGameBundle.requireHash(CapitalGameBundle.readResource(CapitalGameBundle.templateFile(t.template()),8*1024*1024),t.sha256(),t.template());
        }
    }
}
