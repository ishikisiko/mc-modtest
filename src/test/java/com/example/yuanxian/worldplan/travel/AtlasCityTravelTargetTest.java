package com.example.yuanxian.worldplan.travel;

import com.example.yuanxian.worldplan.WorldPlan;
import com.example.yuanxian.worldplan.WorldPlanRules;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AtlasCityTravelTargetTest {
    private WorldPlan plan(long seed) throws Exception {
        String path=WorldPlanRules.RESOURCE;
        try (var in=getClass().getResourceAsStream(path)) {
            assertNotNull(in,"必须先经正常资源生成提供 "+path);
            return new WorldPlan(seed,new WorldPlanRules(new String(in.readAllBytes(),StandardCharsets.UTF_8)));
        }
    }
    @Test void currentPlansResolveEveryServerOwnedEntry() throws Exception {
        for (long seed : new long[]{20261029, -42}) {
            var plan=plan(seed);String before=plan.manifest().toString();
            assertEquals(8,plan.cities().size());
            for (var city : plan.cities()) {
                var selected=AtlasCityTravelTarget.resolve(plan,city.cityId(),plan.fingerprint()).orElseThrow();
                assertSame(city,selected);
                assertEquals(city.entrance(),selected.entrance());
            }
            assertEquals(before,plan.manifest().toString());
        }
    }
    @Test void staleMapsRegionAliasesAndUnknownCitiesAreRejected() throws Exception {
        var plan=plan(8);
        var city=plan.cities().getFirst();
        String stale=plan.fingerprint().charAt(0)=='a' ? "b".repeat(64) : "a".repeat(64);
        assertTrue(AtlasCityTravelTarget.resolve(plan,city.cityId(),stale).isEmpty());
        assertTrue(AtlasCityTravelTarget.resolve(plan,city.regionId(),plan.fingerprint()).isEmpty());
        assertTrue(AtlasCityTravelTarget.resolve(plan,"capital_unknown",plan.fingerprint()).isEmpty());
    }
    @Test void aDifferentWorldCannotSupplyTheMapFingerprint() throws Exception {
        var plan=plan(7);var other=plan(8);
        assertNotEquals(plan.fingerprint(),other.fingerprint());
        assertTrue(AtlasCityTravelTarget.resolve(plan,"capital_zhongzhou",other.fingerprint()).isEmpty());
    }
}
