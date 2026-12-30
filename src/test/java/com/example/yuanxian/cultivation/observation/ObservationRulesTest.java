package com.example.yuanxian.cultivation.observation;

import static org.junit.jupiter.api.Assertions.*;

import com.example.yuanxian.stats.RealmKey;
import com.example.yuanxian.stats.StatsRules;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class ObservationRulesTest {
    private final StatsRules stats = StatsRules.bundled();
    private final ObservationRules rules = ObservationRules.bundled();
    private RealmKey qi(int layer) { return stats.realmKey("qi_refining", layer - 1); }

    @Test void cultivationAutomaticallyGrantsObservationButMortalsCannotRead() {
        var mortal = stats.realmKey("mortal", 0);
        assertFalse(rules.unlocked(mortal));
        assertTrue(rules.unlocked(qi(1)));
        assertTrue(rules.unlocked(stats.realmKey("golden_core", 0)));
        assertThrows(IllegalArgumentException.class, () -> rules.read(mortal, qi(1)));
        assertFalse(rules.unlocked((com.example.yuanxian.cultivation.CultivationProfile) null));
    }

    @Test void higherMajorRealmsAreHiddenAndLowerStagesAlwaysReadExactly() {
        for (int layer = 1; layer <= 7; layer++) {
            var reading = rules.read(qi(5), qi(layer)).orElseThrow();
            assertTrue(reading.exact());
            assertEquals(qi(layer), reading.minimum());
            assertEquals(reading.minimum(), reading.maximum());
        }
        var foundation = stats.realmKey("foundation_establishment", 0);
        assertTrue(rules.read(qi(9), foundation).isEmpty());
        assertTrue(rules.read(foundation, qi(9)).orElseThrow().exact());
        assertTrue(rules.read(qi(1), qi(3)).orElseThrow().exact());
        assertFalse(rules.read(qi(5), qi(8)).orElseThrow().exact());
    }

    @Test void distantReadingsUseFixedIntervalsRatherThanRevealTheMiddleLayer() {
        var expected = new ObservationRules.Reading(false, qi(4), qi(6));
        for (int layer = 4; layer <= 6; layer++) assertEquals(expected, rules.read(qi(1), qi(layer)).orElseThrow());
        var high = stats.realmKey("golden_core", 2);
        assertEquals(new ObservationRules.Reading(true, qi(1), qi(1)), rules.read(high, qi(1)).orElseThrow());
        var mortal = stats.realmKey("mortal", 0);
        assertEquals(mortal, rules.read(high, mortal).orElseThrow().minimum());
        for (var realm : stats.realms()) for (int stage = 0; stage < realm.stages(); stage++) {
            var target = stats.realmKey(realm.id(), stage);
            var result = rules.read(qi(1), target);
            if (realm.order() > 0) {
                assertTrue(result.isEmpty());
                continue;
            }
            var reading = result.orElseThrow();
            assertEquals(target.realmId(), reading.minimum().realmId());
            assertTrue(reading.minimum().stage() <= stage);
            assertTrue(reading.maximum().stage() >= stage);
            assertTrue(reading.maximum().stage() < realm.stages());
        }
    }

    @Test void crouchScanCoversBothSidesButStopsAtRangeAndAngle() {
        var look = new Vec3(0, 0, 1);
        assertTrue(rules.inView(look, new Vec3(-2, 0, 10)));
        assertTrue(rules.inView(look, new Vec3(2, 0, 10)));
        assertTrue(rules.inView(look, look.scale(rules.range())));
        assertFalse(rules.inView(look, look.scale(rules.range() + .01)));
        assertFalse(rules.inView(look, new Vec3(3, 0, 10)));
        assertFalse(rules.inView(look, new Vec3(0, -3, 10)));
        assertFalse(rules.inView(look, look.scale(-1)));
    }

    private void rejects(Consumer<JsonObject> mutate) throws Exception {
        try (var input = getClass().getResourceAsStream("/" + ObservationRules.PATH)) {
            assertNotNull(input);
            var root = JsonParser.parseString(new String(input.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
            mutate.accept(root);
            assertThrows(IllegalArgumentException.class, () -> ObservationRules.parse(root.toString(), stats));
        }
    }
    @Test void invalidDataCannotEnableUnlimitedOrUncultivatedObservation() throws Exception {
        rejects(root -> root.addProperty("range", 65));
        rejects(root -> root.addProperty("range", "16"));
        rejects(root -> root.addProperty("half_angle_degrees", 0));
        rejects(root -> root.addProperty("refresh_ticks", 21));
        rejects(root -> root.addProperty("exact_stage_distance", 1.5));
        rejects(root -> root.addProperty("coarse_stage_count", 1));
        rejects(root -> root.addProperty("unknown", true));
        rejects(root -> root.getAsJsonObject("unlock").addProperty("realm", "mortal"));
        rejects(root -> root.getAsJsonObject("unlock").addProperty("stage", 99));
    }
}
