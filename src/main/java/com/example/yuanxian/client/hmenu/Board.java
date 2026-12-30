package com.example.yuanxian.client.hmenu;

import com.example.yuanxian.client.hmenu.Layers.Icon;
import com.example.yuanxian.client.hmenu.Skin.Node;
import com.example.yuanxian.client.hmenu.Skin.Tech;
import com.example.yuanxian.client.hmenu.Skin.Tile;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.world.item.ItemStack;

/** 一页的全部内容：要铸在底上的、浮在上面的、能点能看的。前一类按值比较，没变就不重画底稿。 */
final class Board {
    interface Paint { void on(Layers g, Skin skin); }

    private record Panel(double x, double y, double w, double h) implements Paint {
        @Override public void on(Layers g, Skin skin) { skin.panel(g, x, y, w, h); }
    }
    private record Slab(double x, double y, double w, double h, Tile state) implements Paint {
        @Override public void on(Layers g, Skin skin) { skin.tile(g, x, y, w, h, state); }
    }
    private record Key(double x, double y, double w, double h, boolean on) implements Paint {
        @Override public void on(Layers g, Skin skin) { skin.button(g, x, y, w, h, on); }
    }
    private record Rule(double x, double y, double toX, double toY) implements Paint {
        @Override public void on(Layers g, Skin skin) { skin.line(g, x, y, toX, toY); }
    }
    private record Bar(double x, double y, double w, double h, double share, String color) implements Paint {
        @Override public void on(Layers g, Skin skin) { skin.bar(g, x, y, w, h, share, color); }
    }
    private record Knob(double x, double y, double r, String icon, Node look) implements Paint {
        @Override public void on(Layers g, Skin skin) { skin.node(g, x, y, r, icon, look); }
    }
    private record Art(double x, double y, double size, Tech tech, boolean faded) implements Paint {
        @Override public void on(Layers g, Skin skin) { skin.tech(g, x, y, size, tech, faded); }
    }
    private record Glyph(String icon, double x, double y, double size, Icon look) implements Paint {
        @Override public void on(Layers g, Skin skin) { g.icon(icon, x, y, size, look); }
    }
    private record Beads(double x, double y, double step, int count, double at, int current, double small, double large) implements Paint {
        @Override public void on(Layers g, Skin skin) { skin.beads(g, x, y, step, count, at, current, small, large); }
    }
    /** 只在这一页出现的画法。key 相同即视为没变。 */
    private record Custom(Object key, BiConsumer<Layers, Skin> paint) implements Paint {
        @Override public void on(Layers g, Skin skin) { paint.accept(g, skin); }
        @Override public boolean equals(Object other) { return other instanceof Custom c && c.key.equals(key); }
        @Override public int hashCode() { return key.hashCode(); }
    }

    /** 一行或一段字。默认左上角对齐，行高一点二倍字号。 */
    static final class Label {
        final double x, y, size;
        final String text;
        int color = 0xffe8e4dd;
        boolean title, halo, plate;
        double middle, align, width, leading = 1.55, tailSize;
        int lines = Integer.MAX_VALUE;
        boolean shrink;
        String tail = "";
        int tailColor;

        Label(double x, double y, String text, double size) {
            this.x = x;
            this.y = y;
            this.text = text;
            this.size = size;
        }
        Label title() { title = true; return this; }
        Label color(int argb) { color = argb; return this; }
        Label halo() { halo = true; return this; }
        /** 底下垫一块半透明的深色。 */
        Label plate() { plate = true; return this; }
        Label middle() { middle = .5; return this; }
        Label centre() { align = .5; return this; }
        Label right() { align = 1; return this; }
        /** 折行或截断的宽度。 */
        Label within(double width) { this.width = width; return this; }
        Label lines(int most) { lines = most; return this; }
        /** 太宽就缩小字号，最多缩到六成，再放不下才截断。 */
        Label shrink(double width) {
            this.width = width;
            lines = 1;
            shrink = true;
            return this;
        }
        /** 紧跟在后面的小一号的字，比如“/ 7200”。 */
        Label tail(String text, double size, int argb) {
            tail = text;
            tailSize = size;
            tailColor = argb;
            return this;
        }
    }

    record Item(ItemStack stack, double x, double y, double size, double alpha) { }

    /** 能停留看说明、能点的地方。 */
    static final class Spot {
        final double x, y, w, h;
        final boolean round;
        Supplier<Tip> tip;
        Runnable click;

        Spot(double x, double y, double w, double h, boolean round) {
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
            this.round = round;
        }
        Spot tip(Supplier<Tip> tip) { this.tip = tip; return this; }
        Spot tip(String name) { return tip(() -> Tip.of(name)); }
        Spot click(Runnable click) { this.click = click; return this; }

        boolean contains(double px, double py) {
            if (px < x || py < y || px >= x + w || py >= y + h) return false;
            if (!round) return true;
            double dx = (px - x) / w * 2 - 1, dy = (py - y) / h * 2 - 1;
            return dx * dx + dy * dy <= 1;
        }
    }

    final Skin skin;
    final int page;
    final List<Paint> paints = new ArrayList<>();
    final List<Label> labels = new ArrayList<>();
    final List<Item> items = new ArrayList<>();
    final List<Spot> spots = new ArrayList<>();
    /** 每帧都要画的：立绘、头像、地图标记。先于文字。 */
    final List<Consumer<Ui>> live = new ArrayList<>();
    /** 给着色器的两个状态：金丹是否显现，行迹走到第几重山。 */
    boolean orb;
    int reached = -1;

    Board(Skin skin, int page) {
        this.skin = skin;
        this.page = page;
    }

    void panel(double x, double y, double w, double h) { paints.add(new Panel(x, y, w, h)); }
    void tile(double x, double y, double w, double h, Tile state) { paints.add(new Slab(x, y, w, h, state)); }
    void button(double x, double y, double w, double h, boolean on) { paints.add(new Key(x, y, w, h, on)); }
    void line(double x, double y, double toX, double toY) { paints.add(new Rule(x, y, toX, toY)); }
    void bar(double x, double y, double w, double h, double share, String color) { paints.add(new Bar(x, y, w, h, Math.round(share * 400) / 400.0, color)); }
    void node(double x, double y, double r, String icon, Node look) { paints.add(new Knob(x, y, r, icon, look)); }
    void tech(double x, double y, double size, Tech tech, boolean faded) { paints.add(new Art(x, y, size, tech, faded)); }
    void icon(String icon, double x, double y, double size) { icon(icon, x, y, size, Icon.PLAIN.raised(.2)); }
    void icon(String icon, double x, double y, double size, Icon look) { paints.add(new Glyph(icon, x, y, size, look)); }
    void beads(double x, double y, double step, int count, double at, int current, double small, double large) {
        paints.add(new Beads(x, y, step, count, Math.round(at * 200) / 200.0, current, small, large));
    }
    void custom(Object key, BiConsumer<Layers, Skin> paint) { paints.add(new Custom(key, paint)); }

    Label text(double x, double y, Object text, double size) {
        var label = new Label(x, y, String.valueOf(text), size);
        labels.add(label);
        return label;
    }
    Label dim(double x, double y, Object text, double size) { return text(x, y, text, size).color(Tip.argb(skin.dim)); }
    Label accent(double x, double y, Object text, double size) { return text(x, y, text, size).title().color(ACCENT); }

    static final int ACCENT = 0xfff0dcae, OFF = 0xff6d686e, BAD = 0xfff58a76, SOFT = 0xffcfcac4;

    void item(ItemStack stack, double x, double y, double size) { item(stack, x, y, size, 1); }
    void item(ItemStack stack, double x, double y, double size, double alpha) { items.add(new Item(stack, x, y, size, alpha)); }

    Spot spot(double x, double y, double w, double h) {
        var spot = new Spot(x, y, w, h, false);
        spots.add(spot);
        return spot;
    }
    Spot circle(double x, double y, double r) {
        var spot = new Spot(x - r, y - r, 2 * r, 2 * r, true);
        spots.add(spot);
        return spot;
    }

    /** 后加的在上面。 */
    Spot at(double x, double y) {
        for (int i = spots.size() - 1; i >= 0; i--) if (spots.get(i).contains(x, y)) return spots.get(i);
        return null;
    }

    boolean samePaint(Board other) { return other != null && other.skin == skin && other.page == page && other.paints.equals(paints); }

    void draw(Ui ui) {
        for (var each : live) each.accept(ui);
        for (var item : items) {
            ui.item(item.stack, item.x, item.y, item.size);
            if (item.alpha < 1) ui.round(item.x - 4, item.y - 4, item.size + 8, item.size + 8, 8, (int) ((1 - item.alpha) * 255) << 24 | 0x120d10);
        }
        for (var label : labels) draw(ui, label);
    }

    static void draw(Ui ui, Label l) {
        double size = l.shrink ? l.size * Math.clamp(l.width / Math.max(1, ui.measure(l.text, l.size, l.title)), .6, 1) : l.size;
        var rows = l.width > 0 && l.lines > 1 ? ui.wrap(l.text, size, l.title, l.width)
                : List.of(l.width > 0 ? ui.fit(l.text, size, l.title, l.width) : l.text);
        double step = l.width > 0 && l.lines > 1 ? size * l.leading : l.size * 1.2;
        int count = Math.min(rows.size(), l.lines);
        double y = l.y - (l.middle > 0 ? step * count / 2 : 0) + step / 2;
        for (int i = 0; i < count; i++, y += step) {
            String row = i == count - 1 && rows.size() > count ? ui.fit(rows.get(i) + "……", size, l.title, l.width) : rows.get(i);
            double tail = l.tail.isEmpty() ? 0 : ui.measure(l.tail, l.tailSize, false) + size * .22;
            double w = l.align > 0 || l.plate || tail > 0 ? ui.measure(row, size, l.title) : 0, x = l.x - (w + tail) * l.align;
            if (l.plate) ui.round(x - 9, y - size * .68, w + 18, size * 1.36, 5, 0xbc0d090b);
            double base = Ui.baseline(y, size, l.title);
            if (l.halo) ui.halo(row, x, base, size, l.title, l.color);
            else ui.text(row, x, base, size, l.title, l.color);
            if (tail > 0) ui.text(l.tail, x + w + size * .22, base, l.tailSize, false, l.tailColor);
        }
    }

    /** 小键帽，写按键或数量。 */
    void cap(double x, double y, String text, double size) {
        live.add(ui -> {
            double w = Math.max(size * 1.35, ui.measure(text, size, false) + size * .5), h = size * 1.35;
            ui.round(x - w / 2, y - h / 2 + 2, w, h, 4, 0x90000000);
            ui.round(x - w / 2, y - h / 2, w, h, 4, 0xffe9e2d2);
            ui.text(text, x - ui.measure(text, size, false) / 2, Ui.baseline(y, size, false), size, false, 0xff1a1216);
        });
    }
}
