package com.example.myvillage.client.commerce;

import static com.example.myvillage.sim.runtime.economy.TianhengAuctions.LIVE;
import static com.example.myvillage.sim.runtime.economy.TianhengAuctions.PASSED;
import static com.example.myvillage.sim.runtime.economy.TianhengAuctions.PREVIEW;
import static com.example.myvillage.sim.runtime.economy.TianhengAuctions.QUEUED;
import static com.example.myvillage.sim.runtime.economy.TianhengAuctions.SOLD;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

final class TianhengAuctionScreenTest {
    @Test
    void skippingShowsTheNextUnfinishedLot() {
        int[] states = {LIVE, SOLD, PASSED, QUEUED, QUEUED};
        assertEquals(3, TianhengAuctionScreen.nextUnfinishedLot(0, states.length, i -> states[i]));
    }

    @Test
    void skippingAnOutOfOrderLotCanReturnToEarlierPendingLots() {
        int[] states = {SOLD, QUEUED, QUEUED, PREVIEW};
        assertEquals(1, TianhengAuctionScreen.nextUnfinishedLot(3, states.length, i -> states[i]));
    }

    @Test
    void skippingTheLastUnfinishedLotLeavesTheCatalogueOpenWithoutSelectingTheCurrentLotAgain() {
        int[] states = {SOLD, LIVE, PASSED};
        assertEquals(-1, TianhengAuctionScreen.nextUnfinishedLot(1, states.length, i -> states[i]));
    }
}
