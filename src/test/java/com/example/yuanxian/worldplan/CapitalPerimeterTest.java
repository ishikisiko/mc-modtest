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

    @Test void foothillBiomeCoversBothSidesOfPlannedCapitalAndSectEdges() throws Exception {
        var world = new WorldPlan(42, WorldPlanTest.rules());
        for (var city : world.cities()) {
            int x=city.x(), z=city.z()+city.bundle().depth/2;
            String foothill = world.rules().profile(city.regionId()).biomes().get(1);
            assertEquals(foothill, world.settledBiome(x,z));
            assertEquals(foothill, world.settledBiome(x-city.bundle().blendMargin,z));
            assertEquals(city.surface(x,z),world.surfaceY(x,z));
            assertFalse(world.reserved(x-1,world.surfaceY(x-1,z)+1,z));
            assertTrue(world.intersectsCity(x-1,z,x-1,z));
        }
        for (var site : world.builtSectSites()) {
            String foothill = world.rules().profile(site.regionId()).biomes().get(1);
            assertEquals(foothill,world.settledBiome(site.x()-site.margin()-1,site.z()+site.depth()/2));
        }
    }
}
