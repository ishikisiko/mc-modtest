package com.example.yuanxian.boss.lair;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LairProgressTest {
    @Test void boundOrUnloadedBossNeverCreatesAnotherSlot() {
        var progress = new LairProgress("READY", null, LairProgress.NEVER);
        UUID boss = UUID.randomUUID();
        assertTrue(progress.bind(boss));
        assertFalse(progress.bind(UUID.randomUUID()));
        var reloaded = new LairProgress(progress.state().name(), progress.boss(), progress.clearedMonth());
        assertEquals(boss, reloaded.boss());
        assertEquals(LairProgress.State.ACTIVE, reloaded.state());
        assertFalse(reloaded.bind(UUID.randomUUID()));
        assertFalse(reloaded.died(UUID.randomUUID(), 3));
        assertFalse(reloaded.retry(UUID.randomUUID()));
    }
    @Test void peacefulReceiptCanRetryOnlyTheCurrentLiveIdentity() {
        UUID first = UUID.randomUUID(), replacement = UUID.randomUUID();
        var progress = new LairProgress("ACTIVE", first, LairProgress.NEVER);
        assertTrue(progress.retry(first));
        assertFalse(progress.retry(first));
        assertTrue(progress.bind(replacement));
        assertFalse(progress.died(first, 3));
        assertTrue(progress.died(replacement, 3));
        assertFalse(progress.retry(replacement));
        assertFalse(progress.bind(UUID.randomUUID()));
    }
    @Test void deathLastsUntilTheMonthChanges() {
        UUID boss = UUID.randomUUID();
        var progress = new LairProgress("ACTIVE", boss, LairProgress.NEVER);
        assertTrue(progress.died(boss, 3));
        var reloaded = new LairProgress(progress.state().name(), progress.boss(), progress.clearedMonth());
        assertEquals(LairProgress.State.CLEARED, reloaded.state());
        assertEquals(boss, reloaded.boss());
        assertFalse(reloaded.bind(UUID.randomUUID()));
        assertFalse(reloaded.retry(boss));
        assertFalse(reloaded.died(boss, 3));
        assertFalse(reloaded.renew(3));
        assertTrue(reloaded.renew(4));
        assertNull(reloaded.boss());
        assertTrue(reloaded.bind(UUID.randomUUID()));
    }
    @Test void malformedOrHandPlacedAnchorsFailClosed() {
        for (var progress : new LairProgress[] {new LairProgress("", null, LairProgress.NEVER),
                new LairProgress("ACTIVE", null, LairProgress.NEVER), new LairProgress("CLEARED", null, LairProgress.NEVER),
                new LairProgress("READY", UUID.randomUUID(), LairProgress.NEVER), new LairProgress("DORMANT", UUID.randomUUID(), LairProgress.NEVER)}) {
            assertEquals(LairProgress.State.DORMANT, progress.state());
            assertNull(progress.boss());
            assertFalse(progress.bind(UUID.randomUUID()));
        }
    }
}
