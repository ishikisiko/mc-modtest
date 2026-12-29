package com.example.yuanxian.client.cultivation;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class AwakeningLayoutTest {
    private static final int[][] SIZES = {{640, 360}, {480, 270}, {427, 240}, {320, 240}};

    @Test void entireBundledCatalogueFitsOnOneScreenAtEveryGuiSize() throws Exception {
        int[] counts = new int[AwakeningLayout.TIERS];
        try (var files = Files.list(Path.of("src/main/resources/data/yuanxian/yuanxian/innate_fate"))) {
            for (var file : files.filter(p -> p.toString().endsWith(".json")).toList()) {
                var entry = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
                if (!entry.has("enabled") || entry.get("enabled").getAsBoolean()) counts[entry.get("tier").getAsInt()]++;
            }
        }
        int rows = Arrays.stream(counts).max().orElseThrow();
        for (int[] size : SIZES) {
            var layout = AwakeningLayout.at(size[0], size[1]);
            var frame = layout.frame();
            assertTrue(frame.x() >= 8 && frame.y() >= 8);
            assertTrue(frame.right() <= size[0] - 8 && frame.bottom() <= size[1] - 8);
            assertTrue(rows <= layout.capacity());
            var targets = new ArrayList<AwakeningLayout.Rect>();
            for (int i = 0; i < counts.length; i++) for (int row = 0; row < counts[i]; row++) {
                var card = layout.card(i, row, rows);
                assertTrue(card.width() >= 45 && card.height() >= 12);
                assertTrue(card.y() >= layout.roots().bottom() + 14 && card.bottom() <= layout.grid().bottom());
                targets.add(card);
            }
            assertEquals(44, targets.size());
            targets.addAll(List.of(layout.roots(), layout.summary(), layout.back(), layout.confirm(), layout.close()));
            assertDisjoint(frame, targets);
        }
    }

    @Test void secondaryChoicesStayInsideTheGridAndDoNotReuseATarget() {
        for (var size : SIZES) for (int count : List.of(2, 6, 9, 10)) {
            var layout = AwakeningLayout.forOptions(size[0], size[1], count);
            var targets = new ArrayList<AwakeningLayout.Rect>();
            for (int i = 0; i < count; i++) targets.add(layout.option(i, count));
            assertDisjoint(layout.grid(), targets);
            assertDisjoint(layout.frame(), List.of(layout.grid(), layout.roots(), layout.summary(), layout.back(),
                    layout.confirm(), layout.close()));
        }
    }

    @Test void hitBoundsAreExclusiveAtTheSharedFarEdges() {
        var layout = AwakeningLayout.at(320, 240);
        var rect = layout.card(0, 0, 9);
        assertTrue(rect.contains(rect.x(), rect.y()));
        assertFalse(rect.contains(rect.right(), rect.y()));
        assertFalse(rect.contains(rect.x(), rect.bottom()));
        assertThrows(IllegalArgumentException.class, () -> layout.card(6, 0, 9));
        assertThrows(IllegalArgumentException.class, () -> layout.card(0, 9, 9));
    }

    private static void assertDisjoint(AwakeningLayout.Rect bounds, List<AwakeningLayout.Rect> targets) {
        for (int i = 0; i < targets.size(); i++) {
            var a = targets.get(i);
            assertTrue(a.x() >= bounds.x() && a.y() >= bounds.y());
            assertTrue(a.right() <= bounds.right() && a.bottom() <= bounds.bottom());
            for (int j = 0; j < i; j++) {
                var b = targets.get(j);
                assertFalse(a.x() < b.right() && b.x() < a.right() && a.y() < b.bottom() && b.y() < a.bottom());
            }
        }
    }
}
