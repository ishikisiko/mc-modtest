package com.example.yuanxian.combat.foundation;

import org.junit.jupiter.api.Test;
import java.util.UUID;

import static com.example.yuanxian.combat.foundation.ControlState.Kind.*;
import static org.junit.jupiter.api.Assertions.*;

class ControlStateTest {
    @Test void affinityAndVanillaSlownessResolveToTheStrongerTotal() {
        double additional=ControlState.additionalSlow(.2,.15);
        assertEquals(.8,(1-.15)*(1-additional),1e-12);
        assertEquals(0,ControlState.additionalSlow(.2,.3));
        assertEquals(.7,(1-.3)*(1-ControlState.additionalSlow(.2,.3)),1e-12);
        assertEquals(.2,ControlState.additionalSlow(.2,0),1e-12);
        assertEquals(0,ControlState.additionalSlow(.2,1.05));
        assertThrows(IllegalArgumentException.class,()->ControlState.additionalSlow(Double.NaN,0));
    }
    private static final UUID FIRST = new UUID(0, 1);
    private static final UUID SECOND = new UUID(0, 2);

    @Test void chillCountsOnlyLiveApplicationsOfTheSameSource() {
        var state = new ControlState();
        String chill = "yuanxian:elemental_water_chill";
        for (int i=0;i<3;i++) state.put(SLOW,FIRST,chill,100+i,40,.25,8);
        state.put(SLOW,SECOND,chill,102,40,.25,8);
        state.shortenMovement(103,2);
        assertEquals(3,state.snapshot(103).stream().filter(s->s.caster().equals(FIRST)).findFirst().orElseThrow().applications());
        state.revoke(FIRST,chill);
        assertEquals(1,state.snapshot(103).getFirst().applications());
        state.put(SLOW,SECOND,chill,140,40,.25,8);
        assertEquals(1,state.snapshot(140).getFirst().applications());
    }

    @Test
    void sameEffectFromDifferentCastersExpiresIndependently() {
        ControlState state = new ControlState();
        assertTrue(state.put(ROOT, FIRST, "yuanxian:root", 100, 60, 1, 8));
        assertTrue(state.put(ROOT, SECOND, "yuanxian:root", 110, 20, 1, 8));
        assertEquals(2, state.snapshot(110).size());
        state.expire(130);
        assertEquals(1, state.size());
        assertEquals(30, state.remaining(ROOT, 130));
        assertTrue(state.has(ROOT, 159));
        assertFalse(state.has(ROOT, 160), "截止 tick 精确到期，不额外多控制一 tick");
        assertTrue(state.idle(160, 40));
    }

    @Test
    void strongestSlowDoesNotMultiplyAndShorterSourceDoesNotEraseLongerSource() {
        ControlState state = new ControlState();
        state.put(SLOW, FIRST, "yuanxian:ice", 0, 80, .3, 8);
        state.put(SLOW, SECOND, "yuanxian:wood", 0, 20, .6, 8);
        assertEquals(.6, state.strongestSlow(10));
        assertEquals(.3, state.strongestSlow(20));
        assertEquals(0, state.strongestSlow(80));
    }

    @Test
    void cleanseKeepsPoiseAndRepeatHistory() {
        ControlState state = new ControlState();
        state.put(ROOT, FIRST, "yuanxian:root", 100, 60, 1, 8);
        state.put(SLOW, SECOND, "yuanxian:slow", 100, 80, .2, 8);
        state.put(POISE, FIRST, "yuanxian:poise", 100, 100, 0, 8);
        state.recordRoot(100, 40);
        assertEquals(2, state.cleanse());
        assertFalse(state.has(ROOT, 100));
        assertFalse(state.has(SLOW, 100));
        assertTrue(state.has(POISE, 100));
        assertEquals(1, state.rootStacks(120, 40));
        assertEquals(0, state.rootStacks(141, 40));
    }

    @Test
    void sourceRevocationLeavesOtherEffectsAndCasters() {
        ControlState state = new ControlState();
        state.put(ROOT, FIRST, "yuanxian:root", 0, 60, 1, 8);
        state.put(ROOT, SECOND, "yuanxian:root", 0, 60, 1, 8);
        state.put(SLOW, FIRST, "yuanxian:slow", 0, 60, .3, 8);
        assertEquals(1, state.revoke(FIRST, "yuanxian:root"));
        assertTrue(state.has(ROOT, 0));
        assertTrue(state.has(SLOW, 0));
        assertEquals(1, state.forgetCaster(FIRST));
        assertTrue(state.has(ROOT, 0));
        assertFalse(state.has(SLOW, 0));
    }

    @Test
    void offlineOrNowFriendlyCastersArePrunedWithoutErasingPoise() {
        ControlState state = new ControlState();
        state.put(ROOT, FIRST, "yuanxian:root", 0, 60, 1, 8);
        state.put(ROOT, SECOND, "yuanxian:root", 0, 60, 1, 8);
        state.put(POISE, FIRST, "yuanxian:poise", 0, 60, 0, 8);
        state.pruneHostileSources(SECOND::equals);
        assertEquals(2, state.size());
        assertTrue(state.has(POISE, 0));
        assertTrue(state.has(ROOT, 0));
    }

    @Test
    void capacityAndOverflowRejectWithoutDroppingExistingSources() {
        ControlState state = new ControlState();
        assertTrue(state.put(ROOT, FIRST, "yuanxian:root", 0, 10, 1, 1));
        assertFalse(state.put(ROOT, SECOND, "yuanxian:root", 0, 20, 1, 1));
        assertTrue(state.put(ROOT, FIRST, "yuanxian:root", 0, 20, 1, 1));
        assertEquals(1, state.size());
        assertEquals(20, state.remaining(ROOT, 0));
        assertTrue(state.put(ROOT, SECOND, "yuanxian:root", 20, 20, 1, 1), "过期来源应释放容量");
        assertFalse(state.put(ROOT, FIRST, "yuanxian:bad", 20, -1, 1, 2));
        assertFalse(state.put(SLOW, FIRST, "yuanxian:bad", 20, 20, Double.NaN, 2));
        assertFalse(state.put(ROOT, FIRST, "yuanxian:overflow", Long.MAX_VALUE - 2, 10, 1, 2));
    }

    @Test
    void repeatWindowExpiresAfterBoundaryAndCannotBeResetByReadback() {
        ControlState state = new ControlState();
        state.recordRoot(100, 40);
        state.recordRoot(110, 40);
        assertEquals(2, state.rootStacks(150, 40));
        state.snapshot(150);
        assertEquals(0, state.rootStacks(151, 40));
        state.recordRoot(151, 40);
        assertEquals(1, state.rootStacks(151, 40));
    }

    @Test
    void readOnlySnapshotDoesNotExposeMutableStateOrRefreshDuration() {
        ControlState state = new ControlState();
        state.put(ROOT, FIRST, "yuanxian:root", 10, 60, 1, 8);
        var snapshot = state.snapshot(30);
        assertEquals(40, snapshot.getFirst().remainingTicks());
        assertThrows(UnsupportedOperationException.class, snapshot::clear);
        assertEquals(1, state.size());
        assertEquals(0, state.remaining(ROOT, 70));
        assertTrue(state.snapshot(70).isEmpty());
    }
}
