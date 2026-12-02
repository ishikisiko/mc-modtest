package com.example.yuanxian.qiankun;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class QiankunShapeTest {
    @Test
    void eachPairOfDimensionsIsSelectableFromTheCore() {
        for (int width = 1; width <= 7; width++) {
            for (int depth = 1; depth <= 7; depth++) {
                long selected = QiankunShape.rectangle(width, depth, QiankunShape.CORE);
                assertTrue(QiankunShape.valid(selected));
                assertEquals(width * depth, Long.bitCount(selected));
                assertEquals(width, QiankunShape.bounds(selected).width());
                assertEquals(depth, QiankunShape.bounds(selected).depth());
            }
        }
        assertEquals(QiankunShape.CORE, QiankunShape.rectangle(1, 1, QiankunShape.CORE));
        assertEquals(QiankunShape.FULL, QiankunShape.rectangle(7, 7, QiankunShape.CORE));
    }

    @Test
    void expansionKeepsExistingParcelsIncludingAnOffsetEdge() {
        long built = QiankunShape.rectangle(3, 3, QiankunShape.CORE)
                | QiankunShape.bit(-2, 0) | QiankunShape.bit(-3, 0);
        long larger = QiankunShape.rectangle(6, 4, built);
        assertTrue(QiankunShape.valid(larger));
        assertEquals(built, larger & built);
        assertEquals(6, QiankunShape.bounds(larger).width());
        assertEquals(0, QiankunShape.rectangle(4, 4, built));
        assertEquals(0, QiankunShape.rectangle(8, 7, built));
    }

    @Test
    void arbitraryShapeMustStayConnectedAndNeverWrapsAcrossRows() {
        long stem = QiankunShape.CORE | QiankunShape.bit(1, 0);
        assertTrue(QiankunShape.valid(stem | QiankunShape.bit(1, 1)));
        assertFalse(QiankunShape.valid(QiankunShape.CORE | QiankunShape.bit(1, 1)));
        assertEquals(0, QiankunShape.adjacent(QiankunShape.bit(3, 0)) & QiankunShape.bit(-3, 1));
        assertFalse(QiankunShape.valid(QiankunShape.CORE | 1L << 49));
        assertEquals(0, QiankunShape.bit(4, 0));
    }

    @Test
    void completeExpansionCanAdvanceInFortyEightConnectedSteps() {
        long built = QiankunShape.CORE;
        for (int i = 2; i <= 49; i++) {
            long next = QiankunShape.next(built, QiankunShape.FULL);
            assertTrue(QiankunShape.valid(next));
            assertEquals(built, built & next);
            assertEquals(i, Long.bitCount(next));
            built = next;
        }
        assertEquals(QiankunShape.FULL, built);
    }
}
