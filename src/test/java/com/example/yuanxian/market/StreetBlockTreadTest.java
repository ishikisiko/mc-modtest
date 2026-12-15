package com.example.yuanxian.market;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class StreetBlockTreadTest {
    @Test
    void completeHorizontalLayerProvidesSupportAtAnyHeight() {
        for (int y = 0; y < 4; y++) {
            assertTrue(StreetBlock.TreadMask.isSolid(horizontalLayer(y)), "layer " + y);
        }
        assertTrue(StreetBlock.TreadMask.isSolid(-1L));
    }

    @Test
    void oneMissingQuarterPerLayerLeavesNoCompleteTread() {
        long occupied = -1L;
        for (int y = 0; y < 4; y++) occupied &= ~quarter(y, y, 3 - y);
        assertFalse(StreetBlock.TreadMask.isSolid(occupied));
        assertTrue(StreetBlock.TreadMask.isSolid(occupied | quarter(3, 3, 0)));
    }

    @Test
    void emptyCellAndVerticalWallsAreNotTreads() {
        long xWall = 0, zWall = 0;
        for (int a = 0; a < 4; a++) {
            for (int y = 0; y < 4; y++) {
                xWall |= quarter(3, y, a);
                zWall |= quarter(a, y, 3);
            }
        }
        assertFalse(StreetBlock.TreadMask.isSolid(0L));
        assertFalse(StreetBlock.TreadMask.isSolid(xWall | zWall));
    }

    private static long horizontalLayer(int y) {
        long mask = 0;
        for (int x = 0; x < 4; x++) {
            for (int z = 0; z < 4; z++) mask |= quarter(x, y, z);
        }
        return mask;
    }

    private static long quarter(int x, int y, int z) {
        return 1L << (x * 16 + y * 4 + z);
    }
}
