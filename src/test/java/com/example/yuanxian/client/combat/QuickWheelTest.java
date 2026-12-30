package com.example.yuanxian.client.combat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class QuickWheelTest {
    @Test void tapReusesOnceAndHoldCanBeCancelled() {
        var wheel = new QuickWheel();
        wheel.press(100);
        assertFalse(wheel.open(299));
        assertEquals(7, wheel.release(299, 7));
        assertEquals(-1, wheel.release(299, 7));
        wheel.press(500);
        wheel.press(600);
        assertTrue(wheel.open(700));
        wheel.move(0, -20);
        assertEquals(0, wheel.selected());
        wheel.move(0, 17);
        assertEquals(-1, wheel.release(800, 7));
        wheel.press(1000);
        wheel.cancel();
        assertEquals(-1, wheel.release(1010, 7));
    }

    @Test void everySectorStartsAtNorthAndWrapsClockwise() {
        var wheel = new QuickWheel();
        for (int i = 0; i < 8; i++) {
            wheel.press(0);
            wheel.move(Math.sin(i * Math.PI / 4) * 350, -Math.cos(i * Math.PI / 4) * 350);
            assertEquals(QuickWheel.RADIUS, Math.hypot(wheel.x(), wheel.y()), .001);
            assertEquals(i, wheel.release(200, 0));
        }
    }

    @Test void wheelClearsAllSevenSkillsOnNarrowAndWideHud() {
        for (int width : new int[]{320, 354, 410, 466, 480, 854}) {
            var wheel = ArtHotbarLayout.wheel(width, 240, true, true);
            assertTrue(wheel.x() > 0 && wheel.y() > 0);
            assertTrue(wheel.x() + wheel.size() < width / 2 - 120);
            for (int i = 0; i < 10; i++) {
                var other = ArtHotbarLayout.slot(width, 240, i);
                assertTrue(Math.abs(wheel.x() - other.x()) > wheel.size()
                        || Math.abs(wheel.y() - other.y()) > wheel.size());
            }
        }
    }
}
