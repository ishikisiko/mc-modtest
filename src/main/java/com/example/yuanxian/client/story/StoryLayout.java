package com.example.yuanxian.client.story;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;
import java.util.regex.Pattern;

/** Pure geometry shared by rendering and focused tests. All values are GUI coordinates. */
public final class StoryLayout {
    // Minecraft prefers breaking at spaces, even the space between a quantity and its unit.
    private static final Pattern READING_UNIT = Pattern.compile(
            "(?:(?:≥ ?|[+−-])?\\d+(?:\\.\\d+)?(?: ?(?:点/秒|秒|点|格|刻|层|段|个|次|倍|张|%))?|.)[，。、！？；：）】》]*");
    private StoryLayout() { }
    public record Rect(int x, int y, int width, int height) {
        public int right() { return x + width; }
        public int bottom() { return y + height; }
        public boolean contains(double px, double py) { return px >= x && px < right() && py >= y && py < bottom(); }
    }
    public record Paper(Rect panel, Rect body, int optionCount) {
        public Rect option(int index) {
            if (index < 0 || index >= optionCount) throw new IllegalArgumentException("option index");
            int columns = optionCount > 1 ? 2 : 1;
            int rows = (optionCount + columns - 1) / columns;
            int buttonWidth = (panel.width() - 24 - (columns - 1) * 4) / columns;
            int top = panel.bottom() - 20 - rows * 36 - (rows - 1) * 4;
            return new Rect(panel.x() + 12 + index % columns * (buttonWidth + 4),
                    top + index / columns * 40, buttonWidth, 36);
        }
    }
    public static Paper paper(int width, int height, int options) {
        if (width < 160 || height < 160 || options < 0 || options > 4) throw new IllegalArgumentException("story viewport");
        int w = Math.min(520, width - 16), h = Math.min(420, height - 16);
        Rect panel = new Rect((width - w) / 2, (height - h) / 2, w, h);
        int rows = (options + 1) / 2;
        int optionHeight = rows == 0 ? 0 : rows * 36 + (rows - 1) * 4 + 8;
        Rect body = new Rect(panel.x() + 12, panel.y() + 68, w - 28,
                Math.max(1, h - 68 - 20 - optionHeight));
        return new Paper(panel, body, options);
    }
    /** Always right of the crosshair, including at 320x240. No HUD background is drawn. */
    public static Rect tracker(int width, int height) {
        int w = Math.max(1, Math.min(230, width / 2 - 24));
        return new Rect(width - w - 12, Math.min(48, Math.max(8, height / 6)), w, Math.max(1, height - 76));
    }
    public static int scroll(int requested, int contentHeight, int viewportHeight) {
        return Math.max(0, Math.min(requested, Math.max(0, contentHeight - viewportHeight)));
    }

    /** Spend spare space on the longer labels before wrapping a crowded row of replies. */
    static List<Rect> replies(Rect speech, List<Integer> labelWidths, boolean closeLast) {
        int count = labelWidths.size();
        if (count == 0) return List.of();
        int available = speech.width() - (count - 1) * 3;
        int spare = available - labelWidths.stream().mapToInt(w -> w + 8).sum();
        int x = speech.x();
        var buttons = new ArrayList<Rect>();
        for (int i = 0; i < count; i++) {
            int width = spare >= 0 ? labelWidths.get(i) + 8 + spare / count : available / count;
            width = Math.min(101, width);
            if (closeLast && i == count - 1) x = speech.right() - width;
            buttons.add(new Rect(x, speech.bottom() + 3, width, 24));
            x += width + 3;
        }
        return List.copyOf(buttons);
    }

    public static List<String> readingLines(String text, int width, ToIntFunction<String> measure) {
        var lines = new ArrayList<String>();
        for (String paragraph : text.lines().toList()) {
            if (measure.applyAsInt(paragraph) <= width) {
                lines.add(paragraph);
                continue;
            }
            int start = 0;
            var units = READING_UNIT.matcher(paragraph);
            while (units.find()) {
                if (units.start() > start && measure.applyAsInt(paragraph.substring(start, units.end())) > width) {
                    lines.add(paragraph.substring(start, units.start()).strip());
                    start = units.start();
                }
            }
            if (start < paragraph.length()) lines.add(paragraph.substring(start).strip());
        }
        return lines;
    }

    /** A full-height character sheet. Short GUI viewports put attributes on their own tab. */
    public record Dossier(Rect sheet, Rect identity, Rect body, Rect list, Rect description, boolean sidebar) {}

    static int statPitch(int height) { return height < 288 ? 13 : 16; }

    public static Dossier dossier(int width, int height, int statCount) {
        int w = Math.min(594, width - 16), h = Math.min(312, height - 16);
        Rect sheet = new Rect((width - w) / 2, (height - h) / 2, w, h);
        boolean sidebar = w >= 410 && h >= 104 + statCount * statPitch(height);
        int rail = sidebar ? Math.min(142, w / 4) : 0;
        Rect identity = new Rect(sheet.x() + 6, sheet.y() + 6, sidebar ? rail : w - 12, sidebar ? h - 12 : 38);
        int top = sheet.y() + (sidebar ? 41 : 73);
        Rect body = new Rect(sheet.x() + rail + 15, top, w - rail - 30, sheet.bottom() - top - 13);
        int listWidth = Math.min(165, body.width() * 2 / 5);
        Rect list = new Rect(body.x(), body.y(), listWidth, body.height());
        Rect description = new Rect(list.right() + 10, top, body.right() - list.right() - 10, body.height());
        return new Dossier(sheet, identity, body, list, description, sidebar);
    }

    record Tabs(Dossier dossier, List<Rect> buttons, Rect back) {}

    /** Keep the return button on the first line; wrap longer tab strips above both panes. */
    static Tabs tabs(Dossier base, List<Integer> labelWidths) {
        Rect body = base.body();
        Rect back = new Rect(body.right() - 58, body.y() - 27, 58, 19);
        int x = body.x(), y = back.y();
        List<Rect> buttons = new ArrayList<>();
        for (int labelWidth : labelWidths) {
            int width = Math.clamp(labelWidth + 12, body.width() < 350 ? 32 : 38, 78);
            int limit = y == back.y() ? back.x() - 3 : body.right();
            if (x + width > limit) {
                x = body.x();
                y += 22;
            }
            buttons.add(new Rect(x, y, width, 19));
            x += width + 3;
        }
        int extra = y - back.y();
        var layout = new Dossier(base.sheet(), base.identity(), insetTop(body, extra),
                insetTop(base.list(), extra), insetTop(base.description(), extra), base.sidebar());
        return new Tabs(layout, List.copyOf(buttons), back);
    }

    private static Rect insetTop(Rect area, int extra) {
        return new Rect(area.x(), area.y() + extra, area.width(), area.height() - extra);
    }

    record Actions(Rect reading, List<Rect> buttons) {}

    static int focusedFirst(int first, int index, int count, int visible) {
        return Math.clamp(first, Math.max(0, index - visible + 1), Math.min(index, Math.max(0, count - visible)));
    }

    static Actions actions(Rect area, int count) {
        if (count == 0) return new Actions(area, List.of());
        int columns = Math.min(count, Math.max(1, (area.width() + 5) / 70));
        int rows = (count + columns - 1) / columns;
        int width = Math.min(86, (area.width() + 5) / columns - 5);
        var buttons = new ArrayList<Rect>();
        for (int i = count - 1; i >= 0; i--) {
            int x = area.right() - width - i % columns * (width + 5);
            int y = area.bottom() - 22 - i / columns * 25;
            buttons.add(new Rect(x, y, width, 22));
        }
        return new Actions(new Rect(area.x(), area.y(), area.width(), area.height() - 25 * rows - 2),
                List.copyOf(buttons));
    }
    public enum TrackerMode {
        COMPACT, EXPANDED, HIDDEN;
        public TrackerMode next() { return values()[(ordinal() + 1) % values().length]; }
    }
}
