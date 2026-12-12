package com.example.yuanxian.tide;

import com.example.yuanxian.worldplan.WorldPlanRules;
import com.example.yuanxian.worldplan.capital.CapitalCity;
import com.example.yuanxian.worldplan.capital.CapitalGameBundle;
import com.google.gson.Gson;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TideFrontTest {
    @Test void spawnRowsMatchDoorAndRoadIncludingAfterReload() {
        var raw = CapitalGameBundle.readResource("yuanxian:worldplan/frozen_v11.json", 4 * 1024 * 1024);
        var bundles = new WorldPlanRules(new String(raw, StandardCharsets.UTF_8)).capitals.bundles;
        var expected = Map.of("donghuang", 9, "lingyue", 18, "beiyuan", 54, "donghai", 35,
                "ximo", 31, "nanjiang", 24, "moyu", 47);
        var settings = TideRules.get().approach();
        assertEquals(expected.keySet(), settings.fronts().keySet());
        int bosses = 0;
        for (var bundle : bundles) {
            var city = new CapitalCity(bundle, -160, 67, 2480, 0);
            var battle = new TideSavedData.Battle();
            battle.city = city.cityId();
            TideFront.locate(battle, city);
            if (bundle.regionId.equals("zhongzhou")) {
                assertNull(battle.assault);
                continue;
            }
            var spec = settings.fronts().get(bundle.regionId);
            var door = bundle.gates.get(spec.gate()).door();
            var center = new BlockPos(city.x() + door.x(), city.originY() + door.y(), city.z() + door.z());
            var out = TideFront.outward(battle);
            assertEquals(bundle.regionId.equals("ximo") ? Direction.NORTH : Direction.SOUTH, out);
            assertEquals(center, BlockPos.of(battle.gate));
            assertEquals(center.relative(out, settings.musterDistance()), TideReports.muster(battle));
            var road = new TideRoutes(city, spec, center, out);
            assertEquals(expected.get(bundle.regionId).intValue(), road.starts(false).size());
            assertTrue(road.starts(false).containsAll(road.starts(true)));
            bosses += road.starts(true).size();
            for (var p : road.starts(false)) {
                assertEquals(city.surface(p.getX(), p.getZ()), p.getY());
                assertTrue(p.getY() <= center.getY(), p.toString());
                assertTrue((p.getZ() - city.entrance().z()) * out.getStepZ() > 0);
            }
            if (bundle.regionId.equals("nanjiang"))
                assertFalse(road.starts(true).contains(center.south(15).west(4)));
            var json = new Gson();
            var restored = json.fromJson(json.toJson(battle), TideSavedData.Battle.class);
            assertNull(restored.assault);
            TideFront.locate(restored, city);
            assertEquals(battle.gate, restored.gate);
            assertEquals(battle.assault.controller, restored.assault.controller);
        }
        assertEquals(50, bosses);
    }

    @Test void rejectOverlappingRowsAndOutOfBoundsLeaderCells() {
        var band = new TideRules.Band(17, 19, -1, 1);
        assertThrows(IllegalArgumentException.class, () -> new TideRules.Front("gate", List.of(band, band), List.of(band)));
        assertThrows(IllegalArgumentException.class, () -> new TideRules.Front("gate", List.of(band),
                List.of(new TideRules.Band(17, 19, 0, 2))));
    }
}
