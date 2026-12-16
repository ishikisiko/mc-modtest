package com.example.yuanxian.client.market;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class StreetModelPolygonTest {
    @Test
    void fanCoversEveryEdgeAndRepeatsTheLastPointForOddLeftovers() {
        assertEquals(0, StreetModel.fan(2).length);
        assertArrayEquals(new int[][] {{0, 1, 2, 2}}, StreetModel.fan(3));
        assertArrayEquals(new int[][] {{0, 1, 2, 3}}, StreetModel.fan(4));
        assertArrayEquals(new int[][] {{0, 1, 2, 3}, {0, 3, 4, 4}}, StreetModel.fan(5));
        assertArrayEquals(new int[][] {{0, 1, 2, 3}, {0, 3, 4, 5}}, StreetModel.fan(6));
        assertEquals(4, StreetModel.fan(10).length);
    }

    @Test
    void counterClockwiseFromOutsidePointsOutward() {
        // 与直角面 UP 同一顺序：(0,1,1) → (1,1,1) → (1,1,0)。
        float[] top = {0, 1, 1, 1, 1, 1, 1, 1, 0};
        float[] n = StreetModel.newell(top);
        assertTrue(n[1] > 0);
        assertEquals(3, StreetModel.nearest(n));
        // 朝西北斜的竖面，西分量略大。
        float[] slanted = {.2f, 0, 0, 0, 0, .9f, 0, 1, .9f, .2f, 1, 0};
        float[] m = StreetModel.newell(slanted);
        assertTrue(m[0] < 0 && m[2] < 0, "normal " + m[0] + "," + m[2]);
        assertEquals(0, StreetModel.nearest(m));
    }
}
