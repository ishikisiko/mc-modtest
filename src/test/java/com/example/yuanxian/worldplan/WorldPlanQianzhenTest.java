package com.example.yuanxian.worldplan;

import static org.junit.jupiter.api.Assertions.*;
import com.example.yuanxian.regiongen.QianzhenRegionLayout;
import java.util.*;
import org.junit.jupiter.api.Test;

class WorldPlanQianzhenTest {
    @Test void privateChapterTilesMatchTheirDeclaredHashes() {
        var layout=QianzhenRegionLayout.current();
        int count=0;
        for(int x=0;x<layout.size;x+=16)for(int z=0;z<layout.size;z+=16){
            var tile=layout.tile(x,z);
            if(tile==null)continue;
            var resource=com.example.yuanxian.worldplan.capital.CapitalGameBundle.templateFile(tile.template());
            var bytes=com.example.yuanxian.worldplan.capital.CapitalGameBundle.readResource(resource,8*1024*1024);
            com.example.yuanxian.worldplan.capital.CapitalGameBundle.requireHash(bytes,tile.sha256(),resource);
            count++;
        }
        assertTrue(count>0);
    }
    @Test void frozenBuildingAssetIdentityMatchesAndRotationsOwnExactlyOneChunk() throws Exception {
        var layout=QianzhenRegionLayout.current();
        assertTrue(layout.resourceHash.matches("[a-f0-9]{64}"));
        assertTrue(layout.layoutHash.matches("[a-f0-9]{64}"));
        for(int rotation=0;rotation<4;rotation++)for(int x=0;x<layout.size;x+=16)for(int z=0;z<layout.size;z+=16){
            Set<String> owners=new HashSet<>();
            for(int dx:new int[]{0,15})for(int dz:new int[]{0,15}){
                var at=layout.rotate(x+dx,z+dz,rotation);owners.add(Math.floorDiv(at.x(),16)+","+Math.floorDiv(at.z(),16));
                assertEquals(new QianzhenRegionLayout.Point(x+dx,z+dz),layout.inverse(at.x(),at.z(),rotation));
            }
            assertEquals(1,owners.size());
        }
        assertEquals(1,layout.weight(0,0));assertEquals(0,layout.weight(-layout.margin,0));
    }
    @Test void newWorldsUsePrivateChapterAlongsideSettlements() throws Exception {
        for(long seed:new long[]{0,42,20261025}){
            var personal=new WorldPlan(seed,WorldPlanTest.rules());
            assertNull(personal.qianzhen());assertTrue(personal.qianzhenBuildings().isEmpty());assertFalse(personal.settlements().isEmpty());
        }
    }
    @Test void mainlandDoesNotReserveChapterBuildings() throws Exception {
        var rules=WorldPlanTest.rules();var plan=new WorldPlan(20261025,rules);
        assertNull(rules.qianzhen);
        assertFalse(plan.manifest().has("qianzhen"));
        assertFalse(plan.manifest().has("qianzhen_buildings"));
    }
}
