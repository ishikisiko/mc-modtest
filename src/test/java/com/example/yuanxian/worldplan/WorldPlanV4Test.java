package com.example.yuanxian.worldplan;

import static org.junit.jupiter.api.Assertions.*;
import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.jupiter.api.Test;

class WorldPlanV4Test {
    static WorldPlanRules load(String resource) throws IOException {
        try(var in=WorldPlanV4Test.class.getResourceAsStream(resource)) {
            assertNotNull(in,resource);return new WorldPlanRules(new String(in.readAllBytes(),StandardCharsets.UTF_8));
        }
    }
    @Test void currentDefaultContainsTheWholeDistrictAndCorrectLifeAdapter() throws Exception {
        var r=load(WorldPlanRules.RESOURCE);
        assertEquals(WorldPlanRules.V11_ALGORITHM,r.algorithm);
        assertEquals(Set.copyOf(r.progressionOrder),r.capitals.bundles.stream()
                .map(b->b.regionId).collect(java.util.stream.Collectors.toSet()));
        for(var b:r.capitals.bundles){
            assertFalse(b.tiles.isEmpty());
            assertEquals(b.lifeLayout,b.life().get("layout_id").getAsString());
            assertTrue(b.tiles.stream().allMatch(t->t.template().contains("/"+b.cityId+"/")));
        }
    }
    @Test void frozenRulesFitModifiedUtfAndDecodeWithoutChangingThePlan() throws Exception {
        var r=load(WorldPlanRules.RESOURCE);String encoded=FrozenRulesEncoding.encode(r.json());
        assertTrue(encoded.length()<65000);var bytes=new ByteArrayOutputStream();new DataOutputStream(bytes).writeUTF(encoded);
        assertEquals(encoded,new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())).readUTF());
        var restored=new WorldPlanRules(FrozenRulesEncoding.decode(encoded));assertEquals(r.json(),restored.json());
        assertEquals(new WorldPlan(-20261018,r).manifest(),new WorldPlan(-20261018,restored).manifest());
        assertThrows(IllegalArgumentException.class,()->FrozenRulesEncoding.decode(r.json()));
        assertThrows(IllegalArgumentException.class,()->FrozenRulesEncoding.decode("gzip:broken"));
        assertThrows(IllegalArgumentException.class,()->FrozenRulesEncoding.encode("x".repeat(4*1024*1024+1)));
    }
    @Test void currentTerrainDataCoversTheEntireCity() throws Exception {
        for(var b:WorldPlanTest.rules().capitals.bundles){
            var packed=com.example.yuanxian.worldplan.capital.CapitalGameBundle.readResource(b.terrainResource,16*1024*1024);
            int size=b.width*b.depth*Short.BYTES;
            byte[] bytes;
            try(var stream=new java.util.zip.GZIPInputStream(new ByteArrayInputStream(packed))){
                bytes=stream.readNBytes(size+1);
            }
            assertEquals(size,bytes.length);
            var heights=java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN);
            for(int z=0;z<b.depth;z++)for(int x=0;x<b.width;x++)
                assertEquals(heights.getShort(), b.topSolid(x,z));
        }
    }
    @Test void everyColumnUsesTheApprovedTwoDimensionalSurface() throws Exception {
        var p=new WorldPlan(20261017,WorldPlanTest.rules());
        for(var city:p.cities()){
            var b=city.bundle();
            for(int z=0;z<b.depth;z++)for(int x=0;x<b.width;x++)
                assertEquals(city.originY()+b.topSolid(x,z)+1,p.surfaceY(city.x()+x,city.z()+z));
        }
    }
    @Test void missingBundlesAndOverflowingHeightAreRejected() throws Exception {
        var json=JsonParser.parseString(WorldPlanTest.rules().json()).getAsJsonObject();
        var missing=json.deepCopy();
        missing.getAsJsonObject("capitals").getAsJsonArray("bundles").remove(0);
        assertThrows(IllegalArgumentException.class,()->new WorldPlanRules(missing.toString()));
        json.getAsJsonObject("capitals").addProperty("maximum_y_exclusive",Integer.MAX_VALUE);
        assertThrows(IllegalArgumentException.class,()->new WorldPlanRules(json.toString()));
    }
}
