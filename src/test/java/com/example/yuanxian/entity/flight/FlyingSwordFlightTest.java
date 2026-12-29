package com.example.yuanxian.entity.flight;

import static org.junit.jupiter.api.Assertions.*;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class FlyingSwordFlightTest {
    private static final FlyingSwordRules COMMON = FlyingSwordRules.get();
    private FlyingSwordRules.Flight rules() { return COMMON.flight(SwordTier.XUANTIE, SwordRefinement.NONE, 0); }
    @Test void diagonalNeverExceedsCruiseOrBoost() {
        var r=rules();
        for (var phase : new FlyingSwordFlight.Phase[]{FlyingSwordFlight.Phase.CRUISE,FlyingSwordFlight.Phase.BOOST}) {
            var v=new FlyingSwordFlight.Motion(0,0,0);
            double cap=phase==FlyingSwordFlight.Phase.BOOST?r.boost():r.cruise();
            for(int i=0;i<200;i++) {
                v=FlyingSwordFlight.step(v,(byte)5,43,phase,0,r);
                assertTrue(Math.hypot(v.x(),v.z())<=cap+1e-9);
            }
            assertEquals(cap,Math.hypot(v.x(),v.z()),1e-6);
        }
    }
    @Test void roadBonusChangesOnlyHorizontalCruiseAndBoost() {
        var r = rules();
        for (var phase : FlyingSwordFlight.Phase.values()) {
            var ordinary = new FlyingSwordFlight.Motion(0, 0, 0);
            var road = ordinary;
            for (int i = 0; i < 100; i++) {
                byte keys = 1 | 4 | 16 | 64;
                ordinary = FlyingSwordFlight.step(ordinary, keys, 43, phase, i, r);
                road = FlyingSwordFlight.step(road, keys, 43, phase, i, r, 2);
                assertEquals(ordinary.y(), road.y(), 1e-9);
            }
            double multiplier = switch (phase) {
                case CRUISE, BOOST -> 1.4;
                default -> 1;
            };
            assertEquals(ordinary.x() * multiplier, road.x(), 1e-9);
            assertEquals(ordinary.z() * multiplier, road.z(), 1e-9);
        }
    }
    @Test void everyTierIsFasterAndRoadBonusStopsAtTheCap() {
        double previous = 0;
        for (var tier : SwordTier.values()) {
            var plain = COMMON.flight(tier, SwordRefinement.NONE, 0);
            var refined = COMMON.flight(tier, new SwordRefinement(5, 5, 5), 0);
            assertTrue(plain.cruise() > previous);
            previous = plain.cruise();
            assertEquals(plain.cruise() * 1.15, refined.cruise(), 1e-9);
            assertEquals(plain.vertical() * 1.4, refined.vertical(), 1e-9);
            assertEquals(plain.boostCost() * .75, refined.boostCost(), 1e-9);
            var v = new FlyingSwordFlight.Motion(0, 0, 0);
            for (int i = 0; i < 200; i++) {
                v = FlyingSwordFlight.step(v, (byte) (1 | 64), 0, FlyingSwordFlight.Phase.BOOST, 0, refined, 2);
                assertTrue(Math.hypot(v.x(), v.z()) <= COMMON.speedCap() + 1e-9);
            }
        }
    }
    @Test void lowPowerDisablesSprintAndEmptyCannotRiseOrGlideForever() {
        var r=rules();byte keys=(byte)(1|16|64);
        assertEquals(FlyingSwordFlight.Phase.CRUISE,FlyingSwordFlight.phase(false,r.lowQi(),false,keys,100,r));
        assertEquals(FlyingSwordFlight.Phase.EMPTY_DESCENT,FlyingSwordFlight.phase(false,0,false,keys,100,r));
        var v=FlyingSwordFlight.step(new FlyingSwordFlight.Motion(1,.3,1),keys,0,FlyingSwordFlight.Phase.EMPTY_DESCENT,1,r);
        assertTrue(v.y()<=-COMMON.landingSpeed());assertTrue(Math.hypot(v.x(),v.z())<=COMMON.emptyHorizontalSpeed()+1e-9);
        v=FlyingSwordFlight.step(v,keys,0,FlyingSwordFlight.Phase.EMPTY_DESCENT,COMMON.emptySteeringTicks()+1,r);
        assertEquals(0,Math.hypot(v.x(),v.z()));assertTrue(v.y()<0);
        assertEquals(0,FlyingSwordFlight.cost(FlyingSwordFlight.Phase.EMPTY_DESCENT,r));
        assertTrue(FlyingSwordFlight.cost(FlyingSwordFlight.Phase.BOOST,r)>FlyingSwordFlight.cost(FlyingSwordFlight.Phase.HOVER,r));
    }
    @Test void recallAlwaysDescendsAndInputExpires() {
        var r=rules();
        var phase=FlyingSwordFlight.phase(true,100,false,(byte)16,100,r);
        assertEquals(FlyingSwordFlight.Phase.LANDING,phase);
        assertTrue(FlyingSwordFlight.step(new FlyingSwordFlight.Motion(0,.4,0),(byte)16,0,phase,0,r).y()<0);
        assertFalse(FlyingSwordFlight.fresh(20,Long.MIN_VALUE,COMMON.inputTimeoutTicks()));
        assertFalse(FlyingSwordFlight.fresh(20,21,COMMON.inputTimeoutTicks()));
        assertFalse(FlyingSwordFlight.fresh(20,20-COMMON.inputTimeoutTicks()-1,COMMON.inputTimeoutTicks()));
        assertTrue(FlyingSwordFlight.fresh(20,20,COMMON.inputTimeoutTicks()));
    }
    @Test void ownerPassengerAndLifecycleAreAllRequired() {
        UUID owner=UUID.randomUUID(),other=UUID.randomUUID();
        assertTrue(FlyingSwordAuthority.controls(owner,owner,true,true,true));
        assertFalse(FlyingSwordAuthority.controls(owner,other,true,true,true));
        assertFalse(FlyingSwordAuthority.controls(owner,owner,false,true,true));
        assertFalse(FlyingSwordAuthority.controls(owner,owner,true,false,true));
        assertFalse(FlyingSwordAuthority.controls(owner,owner,true,true,false));
        assertFalse(FlyingSwordAuthority.controls(null,owner,true,true,true));
        assertFalse(FlyingSwordAuthority.currentBinding(other,owner));
        assertTrue(FlyingSwordAuthority.currentBinding(owner,owner));
    }
    @Test void deathLogoutAndLoginCanOnlyReturnOneSavedReceipt() {
        var saved = new java.util.concurrent.atomic.AtomicReference<>("original-stack-with-components");
        var granted = new java.util.ArrayList<String>();
        for (String event : new String[]{"death", "logout", "login", "duplicate-removal"}) {
            String receipt = FlyingSwordEscrow.claim(saved::get, () -> saved.set(null));
            if (receipt != null) granted.add(receipt);
        }
        assertEquals(java.util.List.of("original-stack-with-components"), granted);
        assertNull(saved.get());
    }
    @Test void recoveryHasNoHorizontalSteeringEvenWhenPlayerPressesAllKeys() {
        var r=rules();
        var v=FlyingSwordFlight.step(new FlyingSwordFlight.Motion(1,.4,1),(byte)127,20,
                FlyingSwordFlight.Phase.EMPTY_DESCENT,COMMON.emptySteeringTicks()+1,r);
        assertEquals(0,Math.hypot(v.x(),v.z()));assertTrue(v.y()<0);
    }
    @Test void noLaunchInTribulationWaterAirOrWithoutQualification() {
        assertTrue(FlyingSwordAuthority.mayLaunch(true,false,false,false,true,false,false,true));
        assertFalse(FlyingSwordAuthority.mayLaunch(true,false,false,false,true,false,true,true));
        assertFalse(FlyingSwordAuthority.mayLaunch(true,false,false,false,true,true,false,true));
        assertFalse(FlyingSwordAuthority.mayLaunch(true,false,false,false,false,false,false,true));
        assertFalse(FlyingSwordAuthority.mayLaunch(true,false,false,false,true,false,false,false));
    }
}
