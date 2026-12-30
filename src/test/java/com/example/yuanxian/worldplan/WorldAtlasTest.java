package com.example.yuanxian.worldplan;

import com.example.yuanxian.worldplan.atlas.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import java.nio.charset.StandardCharsets;
import static org.junit.jupiter.api.Assertions.*;

class WorldAtlasTest {
    @Test void currentAtlasMatchesPlannerWithoutChangingThePlan() throws Exception {
        String path=WorldPlanRules.RESOURCE;
        try(var in=getClass().getResourceAsStream(path)){
            assertNotNull(in);var plan=new WorldPlan(20261017,new WorldPlanRules(new String(in.readAllBytes(),StandardCharsets.UTF_8)));
            String before=plan.manifest().toString();var atlas=WorldAtlasSampler.capture(plan);byte[] cells=atlas.cells();
            assertEquals(plan.fingerprint(),atlas.fingerprint());assertEquals(before,plan.manifest().toString());
            assertEquals(plan.regions().size(),atlas.regions().size());
            for(int z=0;z<256;z+=17)for(int x=0;x<256;x+=17){
                int wx=(int)Math.round(-atlas.radius()+x*2.0*atlas.radius()/255),wz=(int)Math.round(-atlas.radius()+z*2.0*atlas.radius()/255);
                var c=plan.sample(wx,wz);int cell=cells[z*256+x]&255;
                assertEquals(c.surfaceY()<plan.rules().seaLevel,(cell&128)!=0);
                assertEquals(c.core(),(cell&127)!=0);
                if(c.core())assertEquals(c.regionId(),atlas.regions().get((cell&127)-1).id());
            }
        }
    }
    @Test void malformedAndOversizedSnapshotsFailClosed() {
        var region=new WorldAtlas.Region("test","中州",0,0);String grid=Base64.getEncoder().encodeToString(new byte[65536]);
        assertThrows(IllegalArgumentException.class,()->new WorldAtlas(WorldAtlas.Status.READY,"a".repeat(64),1024,4640,4000,List.of(region),grid));
        assertThrows(IllegalArgumentException.class,()->new WorldAtlas(WorldAtlas.Status.READY,"a".repeat(64),256,4640,4000,List.of(region),"x"));
        byte[] unknown=new byte[65536];unknown[0]=2;
        assertThrows(IllegalArgumentException.class,()->new WorldAtlas(WorldAtlas.Status.READY,"a".repeat(64),256,4640,4000,List.of(region),Base64.getEncoder().encodeToString(unknown)));
        assertThrows(IllegalArgumentException.class,()->new WorldAtlas.Region("x","x",Double.NaN,0));
        assertEquals(WorldAtlas.Status.UNAVAILABLE,WorldAtlas.state(WorldAtlas.Status.UNAVAILABLE).status());
    }
    @Test void reliefSeparatesLandFromSeaAndTracesTheCoast() throws Exception {
        try(var in=getClass().getResourceAsStream(WorldPlanRules.RESOURCE)){
            var plan=new WorldPlan(20261017,new WorldPlanRules(new String(in.readAllBytes(),StandardCharsets.UTF_8)));
            var relief=new AtlasRelief(WorldAtlasSampler.capture(plan));
            assertEquals(AtlasRelief.SIZE*AtlasRelief.SIZE,relief.pixels.length);
            int land=0,sea=0;var heights=new HashSet<Integer>();
            for(int i=0;i<relief.pixels.length;i+=97){
                int ground=relief.pixels[i]>>8&255;
                if(ground==255){land++;heights.add(relief.pixels[i]&255);}else if(ground<40)sea++;
            }
            assertTrue(land>500,"land "+land);assertTrue(sea>200,"sea "+sea);assertTrue(heights.size()>40,"heights "+heights.size());
            assertFalse(relief.coast.isEmpty());
            assertFalse(relief.borders.isEmpty());
        }
    }

    @Test void threeBordersMeetAtOnePointAndCrossWaterWithoutTracingTheOuterRim() {
        int n = WorldAtlas.RESOLUTION;
        byte[] cells = new byte[n * n];
        for (int z = 0; z < n; z++) for (int x = 0; x < n; x++) {
            if (Math.hypot(x - 127.5, z - 127.5) > 100) continue;
            int region = x < 128 ? 1 : z < 128 ? 2 : 3;
            cells[z * n + x] = (byte) (region | (z < 100 ? 128 : 0));
        }
        var regions = List.of(new WorldAtlas.Region("a", "甲", -500, 0),
                new WorldAtlas.Region("b", "乙", 500, -500), new WorldAtlas.Region("c", "丙", 500, 500));
        var atlas = new WorldAtlas(WorldAtlas.Status.READY, "b".repeat(64), n, 1275, 1000,
                regions, Base64.getEncoder().encodeToString(cells));
        var lines = new AtlasRelief(atlas).borders;
        assertEquals(3, lines.size());
        var tips = new HashSet<String>();
        for (float[] line : lines) {
            int last = line.length - 2;
            int inner = Math.hypot(line[0], line[1]) < .01 ? 0 : last;
            assertEquals(0, Math.hypot(line[inner], line[inner + 1]), .01);
            int outer = last - inner;
            tips.add(Math.round(line[outer]) + "," + Math.round(line[outer + 1]));
        }
        assertEquals(Set.of("0,-7200", "0,7200", "7200,0"), tips);
    }
}
