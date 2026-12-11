package com.example.yuanxian.arrival;

import com.example.yuanxian.worldplan.WorldPlan;
import com.example.yuanxian.worldplan.WorldPlanRules;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ArrivalPlacesTest {
    private static WorldPlan plan;
    @BeforeAll static void plan() throws Exception {
        try (var in = ArrivalPlacesTest.class.getResourceAsStream(WorldPlanRules.V11_RESOURCE)) {
            assertNotNull(in);
            plan = new WorldPlan(20261029L, new WorldPlanRules(new String(in.readAllBytes(), StandardCharsets.UTF_8)));
        }
    }

    @Test void everyCapitalUsesItsActualNameRegionAndFootprint() {
        assertEquals(8, plan.cities().size());
        for (var city : plan.cities()) {
            var p = city.entrance();
            var arrival = ArrivalPlaces.at(plan.graph(), plan, p.x(), p.z());
            assertEquals(city.cityId(), arrival.townId()); assertEquals(city.regionId(), arrival.regionId());
            assertFalse(arrival.townName().isBlank());
            var outside = ArrivalPlaces.at(plan.graph(), plan, city.x() - 1, city.z() - 1);
            assertNotEquals(city.cityId(), outside.townId());
        }
    }

    @Test void bayTerracesUsePlacedSitesAndPrivateQianzhenIsNotInventedInOverworld() {
        assertNull(plan.qianzhen(), "current rules place Qianzhen in private realms");
        assertFalse(plan.settlements().isEmpty());
        for (var town : plan.settlements()) {
            int half = plan.rules().settlements.size / 2;
            var arrival = ArrivalPlaces.at(plan.graph(), plan, town.x() + half, town.z() + half);
            assertEquals(town.id(), arrival.townId()); assertEquals("湾口台地集", arrival.townName());
        }
        assertEquals(ArrivalLocation.EMPTY, ArrivalPlaces.at(plan.graph(), plan, 100000, 100000));
    }

    @Test void townFootprintsIncludeLastBlockButNotTheTerrainBlendOrStructureBuffer() {
        for (var city : plan.cities()) {
            int x = city.x(), z = city.z();
            int endX = x + city.bundle().width, endZ = z + city.bundle().depth;
            assertSame(city, plan.capitalAt(x, z).orElseThrow());
            assertSame(city, plan.capitalAt(endX - 1, endZ - 1).orElseThrow());
            assertTrue(plan.capitalAt(x - 1, z).isEmpty());
            assertTrue(plan.capitalAt(x, z - 1).isEmpty());
            assertTrue(plan.capitalAt(endX, z).isEmpty());
            assertTrue(plan.capitalAt(x, endZ).isEmpty());
        }
        for (var town : plan.settlements()) {
            int x = town.x(), z = town.z(), size = plan.rules().settlements.size;
            assertSame(town, plan.settlementAt(x, z).orElseThrow());
            assertSame(town, plan.settlementAt(x + size - 1, z + size - 1).orElseThrow());
            assertTrue(plan.settlementAt(x - 1, z).isEmpty());
            assertTrue(plan.settlementAt(x, z - 1).isEmpty());
            assertTrue(plan.settlementAt(x + size, z).isEmpty());
            assertTrue(plan.settlementAt(x, z + size).isEmpty());
        }
    }
}
