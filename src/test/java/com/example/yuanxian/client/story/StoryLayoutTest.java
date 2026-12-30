package com.example.yuanxian.client.story;

import static org.junit.jupiter.api.Assertions.*;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class StoryLayoutTest {
    @Test void techniqueReadingWrapsChineseWithoutSplittingTimersAndUnits() {
        var rows = StoryLayout.readingLines("受击后 0.5 秒内可以补闪，解除击退。", 10, String::length);
        assertEquals("受击后 0.5 秒内", rows.getFirst());
        assertTrue(rows.stream().allMatch(line -> line.length() <= 10 && !line.startsWith("，")));
        var bonus = StoryLayout.readingLines("自然回灵 +0.75 点/秒", 12, String::length);
        assertEquals(java.util.List.of("自然回灵", "+0.75 点/秒"), bonus);
        var requirement = StoryLayout.readingLines("剑术资质 ≥ 100", 8, String::length);
        assertEquals(java.util.List.of("剑术资质", "≥ 100"), requirement);
        var damage = StoryLayout.readingLines("两段各 1.25 倍。", 9, String::length);
        assertEquals(java.util.List.of("两段各", "1.25 倍。"), damage);
    }

    @Test void techniqueListAndReadingPaneStaySeparateAndReadableAtEveryGuiScale() {
        for (int[] size : new int[][]{{320, 240}, {427, 240}, {480, 270}, {640, 360}, {960, 540}}) {
            var layout = StoryLayout.dossier(size[0], size[1], 8);
            assertTrue(layout.sheet().right() <= size[0] && layout.sheet().bottom() <= size[1]);
            assertTrue(layout.list().width() >= 108 && layout.description().width() >= 150);
            assertTrue(layout.list().right() < layout.description().x());
            assertTrue(layout.body().height() >= 4 * 34);
            assertTrue(layout.identity().right() < layout.body().x() || layout.identity().bottom() < layout.body().y());
            assertTrue(layout.description().right() <= layout.sheet().right());
        }
        assertFalse(StoryLayout.dossier(320, 240, 8).sidebar());
        assertTrue(StoryLayout.dossier(640, 360, 8).sidebar());
    }

    @Test void mentorshipTabsWrapAboveBothPanesAndKeepActionsBelowTheReadingViewport() {
        for (int[] size : new int[][]{{320, 240}, {427, 240}, {480, 270}, {640, 360}, {960, 540}}) {
            var base = StoryLayout.dossier(size[0], size[1], 9);
            var labels = new ArrayList<>(List.of(53, 20, 20, 20, 20, 20, 20, 20, 20, 20));
            if (!base.sidebar()) labels.add(20);
            var tabs = StoryLayout.tabs(base, labels);
            var layout = tabs.dossier();
            assertEquals(labels.size(), tabs.buttons().size());
            var strip = new ArrayList<>(tabs.buttons());
            strip.add(tabs.back());
            for (var button : strip) {
                assertTrue(button.x() >= layout.body().x() && button.right() <= layout.body().right());
                assertTrue(button.bottom() < layout.body().y());
                if (!layout.sidebar()) assertTrue(button.y() >= layout.identity().bottom());
            }
            assertDisjoint(strip);
            assertEquals(layout.body().y(), layout.list().y());
            assertEquals(layout.body().y(), layout.description().y());
            assertTrue(layout.list().height() >= 3 * 34);
            var area = layout.description();
            assertEquals(area, StoryLayout.actions(area, 0).reading());
            for (int count = 1; count <= 4; count++) {
                var actions = StoryLayout.actions(area, count);
                assertEquals(count, actions.buttons().size());
                assertEquals(area.right(), actions.buttons().getLast().right());
                assertEquals(area.bottom(), actions.buttons().getLast().bottom());
                assertTrue(actions.reading().height() >= 60);
                for (var button : actions.buttons()) {
                    assertTrue(button.x() >= area.x() && button.right() <= area.right());
                    assertTrue(button.y() > actions.reading().bottom() && button.bottom() <= area.bottom());
                    assertTrue(button.width() >= 65);
                }
                assertDisjoint(actions.buttons());
            }
        }
    }

    @Test void mentorFocusStaysVisibleAfterServerSelectionOrChangingScale() {
        assertEquals(9, StoryLayout.focusedFirst(0, 12, 13, 4));
        assertEquals(6, StoryLayout.focusedFirst(9, 12, 13, 7));
        assertEquals(6, StoryLayout.focusedFirst(6, 8, 13, 4));
        assertEquals(1, StoryLayout.focusedFirst(6, 1, 13, 4));
        assertEquals(0, StoryLayout.focusedFirst(4, 0, 0, 4));
    }

    @Test void fiveRepliesFitEvenWithTwoFourCharacterLabelsAtMinimumScale() {
        var speech = new StoryLayout.Rect(80, 163, 219, 36);
        var widths = List.of(20, 40, 20, 40, 20);
        var replies = StoryLayout.replies(speech, widths, true);
        assertEquals(speech.right(), replies.getLast().right());
        for (int i = 0; i < replies.size(); i++) {
            assertTrue(replies.get(i).width() >= widths.get(i) + 8);
            assertTrue(replies.get(i).y() > speech.bottom() && replies.get(i).bottom() <= 230);
        }
        assertDisjoint(replies);
    }

    private static void assertDisjoint(List<StoryLayout.Rect> buttons) {
        for (int i = 0; i < buttons.size(); i++) {
            var a = buttons.get(i);
            for (int j = i + 1; j < buttons.size(); j++) {
                var b = buttons.get(j);
                assertTrue(a.right() <= b.x() || b.right() <= a.x() || a.bottom() <= b.y() || b.bottom() <= a.y());
            }
        }
    }

    @Test void allFourOptionsRemainVisibleAtSmallestMinecraftGuiAndWideScreens() {
        for (int[] viewport : new int[][]{{320, 240}, {427, 240}, {640, 360}, {960, 540}}) {
            for (int count = 0; count <= 4; count++) {
                var layout = StoryLayout.paper(viewport[0], viewport[1], count);
                var panel = layout.panel();
                assertTrue(panel.x() >= 0 && panel.y() >= 0);
                assertTrue(panel.right() <= viewport[0] && panel.bottom() <= viewport[1]);
                assertTrue(layout.body().height() >= 50, "a usable scrolling body remains at 320x240");
                for (int i = 0; i < count; i++) {
                    var option = layout.option(i);
                    assertTrue(option.x() >= panel.x() && option.right() <= panel.right());
                    assertTrue(option.y() >= layout.body().bottom() + 8);
                    assertTrue(option.bottom() <= panel.bottom() - 20);
                    for (int j = 0; j < i; j++) {
                        var other = layout.option(j);
                        assertTrue(option.x() >= other.right() || other.x() >= option.right()
                                || option.y() >= other.bottom() || other.y() >= option.bottom());
                    }
                }
            }
        }
    }
    @Test void trackerCannotCoverTheCrosshair() {
        for (int[] viewport : new int[][]{{320, 240}, {640, 360}, {960, 540}}) {
            var tracker = StoryLayout.tracker(viewport[0], viewport[1]);
            assertTrue(tracker.x() > viewport[0] / 2 + 8);
            assertTrue(tracker.right() < viewport[0]);
            assertFalse(tracker.contains(viewport[0] / 2.0, viewport[1] / 2.0));
        }
    }
    @Test void scrollCanReachLastLongJournalRowAndNeverOverruns() {
        assertEquals(0, StoryLayout.scroll(-30, 1200, 60));
        assertEquals(1140, StoryLayout.scroll(Integer.MAX_VALUE, 1200, 60));
        assertEquals(0, StoryLayout.scroll(9, 30, 60));
        assertEquals(77, StoryLayout.scroll(77, 1200, 60));
    }
    @Test void pCyclesThreePresentationStatesWithoutTouchingStoryState() {
        var mode = StoryLayout.TrackerMode.COMPACT;
        assertEquals(StoryLayout.TrackerMode.EXPANDED, mode.next());
        assertEquals(StoryLayout.TrackerMode.HIDDEN, mode.next().next());
        assertEquals(mode, mode.next().next().next());
    }
}
