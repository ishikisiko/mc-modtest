package com.example.yuanxian.client.story;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class StoryMarkerProjectionTest {
    @Test void coincidentTaskAndBuildingRemainDistinctInWorldAndAtBothEdges() {
        var text = new StoryLayout.Rect(172, 40, 136, 96);
        for (double x : new double[]{-3, 0, .8, 3}) {
            var raw = StoryMarkerProjection.project(x, 0, 1, 320, 240);
            var task = StoryMarkerProjection.layout(raw, 320, text, null, 0);
            var building = StoryMarkerProjection.layout(raw, 320, text, task, 12);
            assertTrue(Math.abs(task.x() - building.x()) >= 26);
            assertTrue(building.x() >= 24 && building.x() < text.x() - 12);
            if (raw.edge()) assertEquals(raw.directionX(), building.directionX());
        }
    }

    @Test void workshopKeepsItsExactPositionAndDoesNotMaskAnEntrance() {
        var text = new StoryLayout.Rect(172, 40, 136, 0);
        var target = StoryMarkerProjection.project(0, 0, 1, 320, 240);
        var building = StoryMarkerProjection.layout(target, 320, text, target, 42);
        assertEquals(160, target.x());
        assertTrue(Math.abs(target.x() - building.x()) > 42);
        assertSame(target, StoryMarkerProjection.layout(target, 320, text, null, 0));
        assertNull(StoryMarkerProjection.layout(null, 320, text, target, 42));
    }

    @Test void actualClipCoordinatesRespectAspectRatioAndGuiScale() {
        for (int[] size : new int[][]{{320, 240}, {427, 240}, {640, 360}, {960, 540}, {344, 180}}) {
            var point = StoryMarkerProjection.project(.2, .3, 1, size[0], size[1]);
            assertNotNull(point);
            assertFalse(point.edge());
            assertEquals(size[0] * .6, point.x(), 1e-8);
            assertEquals(size[1] * .35, point.y(), 1e-8);
        }
    }
    @Test void rearBearingNeverMirrorsLeftAndRightAndExactRearStaysStable() {
        var right = StoryMarkerProjection.project(1, 0, -1, 320, 240);
        var left = StoryMarkerProjection.project(-1, 0, -1, 320, 240);
        var rear = StoryMarkerProjection.project(0, 0, -1, 320, 240);
        assertTrue(right.edge()); assertTrue(right.x() > 160);
        assertTrue(left.edge()); assertTrue(left.x() < 160);
        assertEquals(160, rear.x(), 1e-8); assertEquals(176, rear.y(), 1e-8);
        assertEquals(1, rear.directionY(), 1e-8);
    }
    @Test void offscreenNearPlaneAndRearAreAlwaysBoundedAwayFromHotbar() {
        for (int[] size : new int[][]{{320, 240}, {427, 240}, {640, 360}, {960, 540}}) {
            for (double w : new double[]{-100, -1, -1e-7, 0, 1e-7, 1, 100}) {
                for (double x : new double[]{-10000, -1, 0, 1, 10000}) {
                    for (double y : new double[]{-10000, -1, 0, 1, 10000}) {
                        var point = StoryMarkerProjection.project(x, y, w, size[0], size[1]);
                        assertNotNull(point);
                        assertTrue(point.x() >= 24 - 1e-6 && point.x() <= size[0] - 24 + 1e-6);
                        assertTrue(point.y() >= 24 - 1e-6 && point.y() <= size[1] - 64 + 1e-6);
                        if (point.edge()) assertEquals(1, Math.hypot(point.directionX(), point.directionY()), 1e-8);
                    }
                }
            }
        }
    }
    @Test void invalidViewportAndNonFiniteMatrixCannotCreateHudArtifacts() {
        assertNull(StoryMarkerProjection.project(1, 1, 1, 100, 240));
        assertNull(StoryMarkerProjection.project(1, 1, 1, 320, 100));
        assertNull(StoryMarkerProjection.project(Double.NaN, 0, 1, 320, 240));
        assertNull(StoryMarkerProjection.project(0, Double.POSITIVE_INFINITY, 1, 320, 240));
        assertNull(StoryMarkerProjection.project(0, 0, Double.NaN, 320, 240));
    }
}
