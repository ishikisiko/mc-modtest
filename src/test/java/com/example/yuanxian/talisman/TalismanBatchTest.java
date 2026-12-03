package com.example.yuanxian.talisman;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TalismanBatchTest {
    @Test void frozenQualityAndPaidProgressSurviveSerializationAndResume() {
        var batch = new TalismanBatch(UUID.randomUUID(), 2, 91, 4, 4, 17, 40, 1);
        var restored = TalismanBatch.load(batch.save()); assertEquals(batch, restored);
        assertEquals(18, restored.advance().pulses()); assertEquals(4, restored.advance().quality());
        assertEquals(batch.owner(), restored.advance().owner()); assertEquals(40, restored.advance().required());
    }
    @Test void qualityCannotExceedFrozenCeilingAndACompletedDraftCannotAdvanceTwice() {
        assertThrows(IllegalArgumentException.class, () -> new TalismanBatch(UUID.randomUUID(), 0, 0, 1, 4, 0, 40, 1));
        assertThrows(IllegalArgumentException.class, () -> new TalismanBatch(UUID.randomUUID(), TalismanForm.RECIPE_COUNT, 90, 4, 4, 0, 40, 1));
        var finalPulse = new TalismanBatch(UUID.randomUUID(), 0, 70, 3, 3, 39, 40, 1).advance();
        assertEquals(40, finalPulse.pulses()); assertThrows(IllegalStateException.class, finalPulse::advance);
    }
    @Test void travelAndAscendantFormulasKeepTheirIdentityAcrossPauseAndReload() {
        for (int formula : new int[]{3, 4, TalismanForm.RECIPE_COUNT - 1}) {
            var batch = new TalismanBatch(UUID.randomUUID(), formula, 70, 3, 3, 39, 40, 1);
            var completed = TalismanBatch.load(batch.save()).advance();
            assertEquals(formula, completed.recipe());
            assertEquals(40, completed.pulses());
            assertEquals(batch.owner(), completed.owner());
            assertEquals(3, completed.quality());
        }
    }
}
