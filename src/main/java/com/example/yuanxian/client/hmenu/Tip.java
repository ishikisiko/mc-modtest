package com.example.yuanxian.client.hmenu;

import com.example.yuanxian.client.combat.TechniqueDemo;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.Item;

/** 悬停说明：标题、一行附注、正文，功法再加一段演示。两套皮肤共用版面，只换底色和边。 */
final class Tip {
    private enum Kind { TEXT, PAIR, HEAD, RULE, TOTAL }
    private record Row(Kind kind, String left, String right, int color) { }
    private record Line(Kind kind, String left, String right, int color, double height) { }

    private static final double SIZE = 21, WIDTH = 470, PAD = 24;
    private static final int TEXT = 0xffdcd7cf;

    final String title, note;
    final int noteColor;
    private final List<Row> rows = new ArrayList<>();
    private String icon;
    private Skin.Tech tech;
    private ItemStack item = ItemStack.EMPTY;
    private Supplier<TechniqueDemo> source;
    private TechniqueDemo demo;
    /** 演示从何时开始放。同一门功法停留期间不重来。 */
    private long start;
    int scroll;

    private Tip(String title, String note, int noteColor) {
        this.title = title;
        this.note = note;
        this.noteColor = noteColor;
    }

    static int argb(String color) { return 0xff000000 | Integer.parseInt(color.substring(1), 16); }

    static Tip of(String title) { return new Tip(title, "", 0); }
    static Tip of(String title, String note) { return new Tip(title, note, 0); }
    static Tip of(String title, String note, int color) { return new Tip(title, note, color); }

    /** 物品说明沿用物品自己的文字。 */
    static Tip of(ItemStack stack) {
        var mc = Minecraft.getInstance();
        var lines = stack.getTooltipLines(Item.TooltipContext.of(mc.level), mc.player, TooltipFlag.NORMAL);
        var tip = of(stack.getHoverName().getString() + (stack.getCount() > 1 ? " ×" + stack.getCount() : ""));
        tip.item = stack;
        for (int i = 1; i < lines.size(); i++) {
            String text = lines.get(i).getString();
            if (text.isBlank()) {
                if (i + 1 < lines.size()) tip.rule();
            } else tip.text(text);
        }
        return tip;
    }

    Tip icon(String name) { icon = name; return this; }
    Tip tech(Skin.Tech art) { tech = art; return this; }
    Tip text(String text) { return text(text, TEXT); }
    Tip text(String text, int color) {
        if (!text.isBlank()) rows.add(new Row(Kind.TEXT, text, "", color));
        return this;
    }
    Tip dim(String text) { return text(text, 0xff9d979b); }
    Tip pair(String name, String value) { return pair(name, value, TEXT); }
    Tip pair(String name, String value, int color) { rows.add(new Row(Kind.PAIR, name, value, color)); return this; }
    Tip head(String text) { rows.add(new Row(Kind.HEAD, text, "", Board.ACCENT)); return this; }
    Tip total(String name, String value) { rows.add(new Row(Kind.TOTAL, name, value, Board.ACCENT)); return this; }
    Tip rule() {
        if (!rows.isEmpty() && rows.getLast().kind != Kind.RULE) rows.add(new Row(Kind.RULE, "", "", 0));
        return this;
    }
    /** 演示第一次要画的时候才备好。没有演示的功法给 null。 */
    Tip demo(Supplier<TechniqueDemo> source) { this.source = source; return this; }

    /** 接着上一份同名说明，不从头来。 */
    void follow(Tip old) {
        if (!old.title.equals(title)) return;
        scroll = old.scroll;
        if (source != null && old.demo != null) {
            demo = old.demo;
            start = old.start;
            source = null;
        }
    }
    boolean plain() { return rows.isEmpty() && note.isEmpty() && demo == null && item.isEmpty(); }

    private List<Line> layout(Ui ui, double width) {
        var out = new ArrayList<Line>();
        for (var row : rows) switch (row.kind) {
            case RULE -> out.add(new Line(Kind.RULE, "", "", 0, 18));
            case HEAD -> out.add(new Line(Kind.HEAD, row.left, "", row.color, SIZE * 1.9));
            case PAIR, TOTAL -> {
                double room = width - ui.measure(row.right, SIZE, false) - 24;
                var left = ui.wrap(row.left, SIZE, false, Math.max(120, room));
                for (int i = 0; i < left.size(); i++)
                    out.add(new Line(row.kind, left.get(i), i == 0 ? row.right : "", row.color, SIZE * 1.5));
            }
            case TEXT -> {
                for (String line : ui.wrap(row.left, SIZE, false, width)) out.add(new Line(Kind.TEXT, line, "", row.color, SIZE * 1.5));
                out.add(new Line(Kind.TEXT, "", "", 0, 5));
            }
        }
        while (!out.isEmpty() && (out.getLast().kind == Kind.RULE || out.getLast().left.isEmpty())) out.removeLast();
        return out;
    }

    /** x、y 是鼠标位置。 */
    void draw(Ui ui, Skin skin, double x, double y) {
        if (source != null) {
            demo = source.get();
            start = Util.getMillis();
            source = null;
        }
        double screenLeft = -ui.left / ui.scale, screenTop = -ui.top / ui.scale,
                screenRight = screenLeft + ui.screenWidth / ui.scale, screenBottom = screenTop + ui.screenHeight / ui.scale;
        if (plain()) {
            double w = ui.measure(title, SIZE, false) + 28, h = 42;
            double left = Math.clamp(x - w / 2, screenLeft + 6, Math.max(screenLeft + 6, screenRight - w - 6)), top = y - h - 18;
            if (top < screenTop + 6) top = y + 30;
            frame(ui, skin, left, top, w, h);
            ui.text(title, left + 14, Ui.baseline(top + h / 2, SIZE, false), SIZE, false, 0xfff0ebe2);
            return;
        }
        double head = 30, icon = this.icon != null || tech != null || !item.isEmpty() ? 64 : 0;
        double inner = Math.max(demo != null ? 520 : 0, Math.min(WIDTH, Math.max(300, ui.measure(title, head, true) + icon + 10)));
        for (var row : rows) {
            double wide = row.kind == Kind.PAIR || row.kind == Kind.TOTAL ? ui.measure(row.left, SIZE, false) + ui.measure(row.right, SIZE, false) + 40
                    : row.kind == Kind.TEXT ? ui.measure(row.left, SIZE, false) : 0;
            inner = Math.max(inner, Math.min(demo != null ? 520 : WIDTH, wide));
        }
        var lines = layout(ui, inner);
        double body = lines.stream().mapToDouble(Line::height).sum();
        double top = (note.isEmpty() ? head * 1.3 : head * 1.3 + SIZE * 1.4) + 6;
        top = Math.max(top, icon);
        double stage = demo == null ? 0 : 250;
        double fixed = 2 * PAD + top + (stage > 0 ? stage + 16 : 0) + (lines.isEmpty() ? 0 : 10);
        double room = screenBottom - screenTop - 24 - fixed;
        int from = 0;
        String hint = "";
        if (body > room) {
            // 放不下的部分按住 Shift 滚轮翻看。
            room -= SIZE * 1.7;
            double skipped = 0;
            int most = lines.size() - 1;
            double tail = 0;
            while (most > 0 && tail + lines.get(most).height <= room) tail += lines.get(most--).height;
            from = scroll = Math.clamp(scroll, 0, most + 1);
            hint = "Shift 加滚轮翻看";
            double used = 0;
            int to = from;
            while (to < lines.size() && used + lines.get(to).height <= room) used += lines.get(to++).height;
            lines = new ArrayList<>(lines.subList(from, to));
            body = used + SIZE * 1.7;
        } else scroll = 0;
        double w = inner + 2 * PAD, h = fixed + body;
        double left = x + 26 + w <= screenRight - 8 ? x + 26 : x - 26 - w;
        left = Math.clamp(left, screenLeft + 8, Math.max(screenLeft + 8, screenRight - w - 8));
        double at = Math.clamp(y - 40, screenTop + 8, Math.max(screenTop + 8, screenBottom - h - 8));
        frame(ui, skin, left, at, w, h);
        double cx = left + PAD, cy = at + PAD;
        if (tech != null) badge(ui, skin, tech, cx + 28, cy + 28, 56);
        else if (!item.isEmpty()) ui.item(item, cx, cy, 54);
        else if (this.icon != null) ui.icon(this.icon, cx + 27, cy + 28, 54, 0, 1);
        double tx = cx + (icon > 0 ? 72 : 0);
        ui.text(ui.fit(title, head, true, inner - (icon > 0 ? 72 : 0)), tx, Ui.baseline(cy + head * .65, head, true), head, true, 0xfff4eee3);
        if (!note.isEmpty()) ui.text(ui.fit(note, SIZE, false, inner - (icon > 0 ? 72 : 0)), tx, Ui.baseline(cy + head * 1.3 + SIZE * .7, SIZE, false), SIZE, false,
                noteColor == 0 ? argb(skin.dim) : noteColor);
        cy += top;
        if (stage > 0) {
            cy += 4;
            demo(ui, skin, cx, cy, inner, stage);
            cy += stage + 12;
        }
        if (!lines.isEmpty()) cy += 10;
        for (var line : lines) {
            double base = Ui.baseline(cy + line.height / 2, SIZE, false);
            switch (line.kind) {
                case RULE -> ui.fill(cx, cy + line.height / 2, inner, 1.2, skin.lacquer() ? 0x55b9c6cc : 0x558f7a52);
                case HEAD -> ui.text(line.left, cx, Ui.baseline(cy + line.height * .58, SIZE * 1.1, true), SIZE * 1.1, true, line.color);
                case PAIR, TOTAL -> {
                    ui.text(line.left, cx, base, SIZE, false, line.kind == Kind.TOTAL ? line.color : argb(skin.dim));
                    ui.text(line.right, cx + inner - ui.measure(line.right, SIZE, false), base, SIZE, false, line.color);
                }
                default -> ui.text(line.left, cx, base, SIZE, false, line.color);
            }
            cy += line.height;
        }
        if (!hint.isEmpty()) ui.text(hint, cx + inner - ui.measure(hint, 18, false), Ui.baseline(cy + SIZE, 18, false), 18, false, argb(skin.dim));
    }

    static void frame(Ui ui, Skin skin, double x, double y, double w, double h) {
        ui.round(x + 2, y + 8, w, h, 12, 0x66000000);
        if (skin.lacquer()) {
            ui.round(x, y, w, h, 8, 0xfa130c10);
            ui.round(x, y, w, h, 8, 1.4, 0xffb4a37c);
            if (h > 60) ui.round(x + 6, y + 6, w - 12, h - 12, 5, 1, 0x4c9fd6cf);
        } else {
            ui.round(x, y, w, h, 7, 0xff8a6d3f);
            ui.round(x + 3, y + 3, w - 6, h - 6, 5, 0xff17150f);
            ui.round(x + 5, y + 5, w - 10, h - 10, 4, 0xfa1c1a16);
            if (h > 60) ui.round(x + 9, y + 9, w - 18, h - 18, 3, 1, 0x66b99a62);
        }
    }

    /** 贴在界面上层的功法小徽记，不经过底稿。 */
    static void badge(Ui ui, Skin skin, Skin.Tech art, double x, double y, double size) {
        int edge = argb(new String[]{"#8f8c86", "#edc777", "#b494ec", "#f4f4f2"}[Math.min(3, art.grade())]);
        int face = argb(Skin.lacquer(art.element()));
        if (skin.lacquer()) {
            ui.round(x - size / 2, y - size / 2, size, size, 6, face);
            ui.round(x - size / 2, y - size / 2, size, size, 6, 2, edge);
        } else {
            ui.circle(x, y, size / 2, face);
            ui.ring(x, y, size / 2, 2.4, edge);
        }
        ui.icon(art.icon(), x, y, size * .7, 0, 1);
    }

    private void demo(Ui ui, Skin skin, double x, double y, double w, double h) {
        ui.flush();
        // 演示用原来的界面坐标，先对齐到整格再画边。
        int gx = (int) Math.round(ui.px(x) / ui.gui), gy = (int) Math.round(ui.py(y) / ui.gui),
                gw = Math.max(8, (int) Math.floor(w * ui.scale / ui.gui)), gh = Math.max(8, (int) Math.floor(h * ui.scale / ui.gui));
        var pose = ui.g.pose();
        pose.pushPose();
        pose.scale((float) ui.gui, (float) ui.gui, 1);
        if (skin.lacquer()) demo.draw(ui.g, gx, gy, gw, gh, (Util.getMillis() - start) / 50.0, 0xff0c0a0e, 0xff1f3438, 0x2a8fd0c8);
        else demo.draw(ui.g, gx, gy, gw, gh, (Util.getMillis() - start) / 50.0, 0xff14120e, 0xff3a3222, 0x2ad9b776);
        ui.g.flush();
        pose.popPose();
        double s = ui.gui / ui.scale;
        ui.round((gx * ui.gui - ui.left) / ui.scale - 1, (gy * ui.gui - ui.top) / ui.scale - 1, gw * s + 2, gh * s + 2, 3, 1.4,
                skin.lacquer() ? 0xff8fa9a8 : 0xffa88a55);
    }
}
