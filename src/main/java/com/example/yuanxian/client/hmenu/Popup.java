package com.example.yuanxian.client.hmenu;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** 就地弹出的选单。点中一项执行并收起，点外面只收起。 */
final class Popup {
    /** 有 tech 就画功法徽记，否则画图标。 */
    record Entry(String icon, Skin.Tech tech, String name, String note, boolean enabled, boolean chosen, Supplier<Tip> tip, Runnable click) {
        Entry(String icon, String name, String note, boolean enabled, Supplier<Tip> tip, Runnable click) {
            this(icon, null, name, note, enabled, false, tip, click);
        }
        Entry(Skin.Tech tech, String name, boolean chosen, Supplier<Tip> tip, Runnable click) {
            this(null, tech, name, "", true, chosen, tip, click);
        }
        Entry chosen(boolean yes) { return new Entry(icon, tech, name, note, enabled, yes, tip, click); }
    }

    private static final double ROW = 66, CELL = 66, PAD = 16, HEAD = 54;
    private final String title;
    private final List<Entry> entries;
    private final int columns;
    private final double w, h, x, y;

    /** columns 大于一时只排图标，名字在悬停里看。 */
    Popup(String title, double nearX, double nearY, int columns, List<Entry> entries) {
        this.title = title;
        this.entries = new ArrayList<>(entries);
        this.columns = columns;
        w = columns > 1 ? columns * CELL + 2 * PAD : 440;
        int rows = (entries.size() + columns - 1) / columns;
        h = HEAD + rows * (columns > 1 ? CELL : ROW) + PAD;
        x = Math.clamp(nearX, 12, Layers.WIDTH - w - 12);
        y = Math.clamp(nearY, 12, Layers.HEIGHT - h - 12);
    }

    boolean inside(double px, double py) { return px >= x && py >= y && px < x + w && py < y + h; }

    private double[] cell(int i) {
        return columns > 1 ? new double[]{x + PAD + i % columns * CELL, y + HEAD + i / columns * CELL, CELL, CELL}
                : new double[]{x + PAD, y + HEAD + i * ROW, w - 2 * PAD, ROW};
    }

    int at(double px, double py) {
        for (int i = 0; i < entries.size(); i++) {
            double[] c = cell(i);
            if (px >= c[0] && py >= c[1] && px < c[0] + c[2] && py < c[1] + c[3]) return i;
        }
        return -1;
    }

    Entry entry(int index) { return index < 0 ? null : entries.get(index); }

    void draw(Ui ui, Skin skin, double px, double py) {
        Tip.frame(ui, skin, x, y, w, h);
        ui.text(title, x + PAD + 6, Ui.baseline(y + HEAD / 2 + 3, 27, true), 27, true, Board.ACCENT);
        int over = at(px, py);
        for (int i = 0; i < entries.size(); i++) {
            var e = entries.get(i);
            double[] c = cell(i);
            if (e.chosen) ui.round(c[0] + 2, c[1] + 3, c[2] - 4, c[3] - 6, 6, 1.6, Tip.argb(skin.accent));
            if (i == over && e.enabled && e.click != null) ui.round(c[0] + 2, c[1] + 3, c[2] - 4, c[3] - 6, 6, 0x1cffffff);
            double fade = e.enabled ? 1 : .32;
            if (columns > 1) {
                if (e.tech != null) Tip.badge(ui, skin, e.tech, c[0] + CELL / 2, c[1] + CELL / 2, 50);
                else ui.icon(e.icon, c[0] + CELL / 2, c[1] + CELL / 2, 46, 0, fade);
                continue;
            }
            if (e.icon != null) ui.icon(e.icon, c[0] + 32, c[1] + ROW / 2, 44, 0, fade);
            boolean lone = e.note.isEmpty();
            double tx = c[0] + (e.icon == null ? 12 : 66), room = c[2] - (tx - c[0]) - 8;
            ui.text(ui.fit(e.name, 25, false, room), tx, Ui.baseline(c[1] + ROW / 2 - (lone ? 0 : 12), 25, false), 25, false,
                    e.enabled ? 0xfff0ebe2 : Board.OFF);
            if (!lone) ui.text(ui.fit(e.note, 19, false, room), tx, Ui.baseline(c[1] + ROW / 2 + 16, 19, false), 19, false,
                    e.enabled ? Tip.argb(skin.dim) : Board.OFF);
        }
    }
}
