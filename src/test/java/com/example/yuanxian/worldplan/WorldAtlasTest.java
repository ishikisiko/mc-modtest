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
    @Test void zoomKeepsThePointerInPlaceAndStaysInsideTheMap() {
        var v=new AtlasViewport();v.resize(1004,668,4000);
        assertEquals(1,v.zoom());
        double x=v.worldX(300),z=v.worldZ(200);
        v.zoomAt(4,300,200);
        assertEquals(4,v.zoom(),1e-9);assertEquals(300,v.screenX(x),1e-6);assertEquals(200,v.screenY(z),1e-6);
        v.zoomAt(1000,300,200);assertEquals(AtlasViewport.MAX_ZOOM,v.zoom());
        v.look(0,0,.01);assertEquals(1,v.zoom());
    }
    @Test void paperIconsAndTerrainRenderHeadlessly() throws Exception {
        try(var in=getClass().getResourceAsStream(WorldPlanRules.RESOURCE)){
            var plan=new WorldPlan(20261017,new WorldPlanRules(new String(in.readAllBytes(),StandardCharsets.UTF_8)));
            var geometry=new AtlasGeometry(WorldAtlasSampler.capture(plan));
            var painter=new AtlasInkPainter();
            assertEquals(AtlasInkPainter.WIDTH,painter.paper(1).getWidth());
            assertEquals(AtlasIcon.CELL*AtlasIcon.values().length,AtlasIcon.sheet().getWidth());
            var map=painter.map(geometry,new AtlasInkPainter.View(0,0,.1,1,1,1004,668,true,true,true,List.of(),List.of()));
            assertEquals(1004,map.getWidth());
            var colors=new HashSet<Integer>();
            for(int y=0;y<668;y+=8)for(int px=0;px<1004;px+=8)colors.add(map.getRGB(px,y));
            assertTrue(colors.size()>20);
        }
    }
}
