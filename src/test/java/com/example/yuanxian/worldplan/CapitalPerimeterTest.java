package com.example.yuanxian.worldplan;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CapitalPerimeterTest {
    @Test void authoredEastCliffContinuesPastTheBlueprintAndTapersIntoNaturalGround() throws Exception {
        var world = new WorldPlan(42, WorldPlanTest.rules());
        var city = world.capitalOf("donghuang").orElseThrow();
        var cliff = city.bundle().perimeterCliff;
        assertNotNull(cliff);
        boolean continuous=false;
        for (int dz=0;dz<city.bundle().depth;dz++) {
            int wx=city.x()-1, wz=city.z()+dz;
            if (cliff.edges().get(2).charAt(dz)=='1') {
                assertEquals(cliff.depth(), city.perimeterCliffDepth(wx,wz,world.seed()));
                continuous=true;
            }
            assertEquals(0,city.perimeterCliffDepth(city.x()-city.bundle().blendMargin,wz,world.seed()));
        }
        assertTrue(continuous,"东荒西侧成品山坡须有可以接续的陶瓦层");
    }

    @Test void preservedCapitalGradeAndOuterVegetationReservation() throws Exception {
        var world = new WorldPlan(42, WorldPlanTest.rules());
        for (var city : world.cities()) {
            int x=city.x(), z=city.z()+city.bundle().depth/2;
            assertEquals(city.surface(x,z),world.surfaceY(x,z));
            int protectedY = Math.min(world.rules().capitals.maxY - 1, world.surfaceY(x,z) + 1);
            assertTrue(world.reserved(x,protectedY,z));
            assertFalse(world.reserved(x-1,world.surfaceY(x-1,z)+1,z));
            assertTrue(world.intersectsCity(x-1,z,x-1,z),"large structures still avoid the skirt");
        }
    }

    @Test void decorationCanReachOpenLandInsideTheExportRectangle() throws Exception {
        var world=new WorldPlan(42,WorldPlanTest.rules());
        for(var city:world.cities()) {
            var bundle=city.bundle();
            int open=0,occupied=0;
            for(int dz=0;dz<bundle.depth;dz+=5)for(int dx=0;dx<bundle.width;dx+=5){
                int x=city.x()+dx,z=city.z()+dz;
                int y=city.surface(x,z)+1;
                if(y>=world.rules().capitals.maxY)continue;
                assertTrue(world.reserved(x,y,z));
                if(bundle.decorationColumns.contains(dx,dz)) {
                    assertTrue(world.decorationReserved(x,y,z));
                    occupied++;
                } else {
                    assertFalse(world.decorationReserved(x,y,z));
                    assertTrue(world.decorationReserved(x,y-3,z));
                    open++;
                }
            }
            assertTrue(open>0&&occupied>0,city.regionId());
        }
    }

    @Test void bayAllowsNaturalDecorationInUnbuiltColumnsAfterRotation() throws Exception {
        var world=new WorldPlan(42,WorldPlanTest.rules());
        var rules=world.rules().settlements;
        var layout=com.example.yuanxian.regiongen.BayTerracesLayout.current();
        assertFalse(world.settlements().isEmpty());
        for(var site:world.settlements()) {
            int open=0,occupied=0;
            for(int z=rules.inset;z<rules.size-rules.inset;z+=5)for(int x=rules.inset;x<rules.size-rules.inset;x+=5){
                var rotated=layout.rotate(x,z,site.rotation());
                int wx=site.x()+rotated.x(),wz=site.z()+rotated.z();
                int y=site.offsetY()+layout.sourceHeight(x,z)+2;
                assertTrue(world.reserved(wx,y,wz));
                boolean authored=layout.decorationColumns.contains(x,z);
                assertEquals(authored,world.decorationReserved(wx,y,wz),site.id()+" "+x+","+z);
                if(authored)occupied++;else open++;
            }
            assertTrue(open>0&&occupied>0);
        }
    }

    @Test void constructionEdgesInheritTheUnchangedRegionalBiomeSelection() throws Exception {
        var rules=WorldPlanTest.rules();
        assertNotNull(rules.ecotone);
        assertNull(rules.ecology);
        var world=new WorldPlan(42,rules);
        assertFalse(world.cities().isEmpty());
        assertFalse(world.builtSectSites().isEmpty());
        boolean variedCity=false, variedSect=false;
        for (var city : world.cities()) {
            variedCity |= inspectLandBand(world,city.regionId(),city.x(),city.z(),city.bundle().depth,city.bundle().blendMargin);
        }
        for (var site : world.builtSectSites()) {
            variedSect |= inspectLandBand(world,site.regionId(),site.x(),site.z(),site.depth(),site.margin());
        }
        for (var site : world.settlements()) {
            inspectLandBand(world,site.host(),site.x(),site.z(),rules.settlements.size,rules.settlements.margin);
        }
        assertTrue(variedCity,"test seed must sample a city edge that differed under the old fixed-biome band");
        assertTrue(variedSect,"test seed must sample a sect edge that differed under the old fixed-biome band");
    }

    private static boolean inspectLandBand(WorldPlan world, String region, int west, int north, int depth, int margin) {
        var rules=world.rules();
        String former=rules.profile(region).biomes().get(1);
        boolean varied=false;
        for(int dz=0;dz<depth;dz+=11) for(int dx:new int[]{-margin-1,-margin,-(margin/2),-1,0,1}) {
            int x=west+dx,z=north+dz;
            if (world.surfaceY(x,z)<=rules.seaLevel+2) continue;
            String expected=rules.ecotone.apply(x,z,world.originalBiomeAt(x,z),world::originalBiomeAt);
            assertEquals(expected,world.sample(x,z).biome(),region+" @ "+x+","+z);
            varied |= !former.equals(expected);
        }
        return varied;
    }
}
