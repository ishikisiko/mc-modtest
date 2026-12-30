package com.example.yuanxian.client.hmenu;

import com.example.yuanxian.client.cultivation.panel.PanelContext;
import com.example.yuanxian.client.hmenu.Skin.Tile;
import guideme.PageAnchor;
import java.util.ArrayDeque;
import java.util.Deque;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.glfw.GLFW;

/** 手册：左边挑类别和篇目，右边读正文。文字和《修行入门录》同一份。 */
final class BookPage extends MenuPage {
    private static final double TOP = 272, HEIGHT = 716, WIDTH = 920;
    private record Place(ResourceLocation id, double scroll) { }

    /** 关掉面板再打开，还停在上次读到的地方。 */
    private static ResourceLocation article = Manual.page("index");
    private static double scroll;
    private static final Deque<Place> BACK = new ArrayDeque<>();

    private Manual.Sheet sheet;
    /** 等排完版才知道锚点在哪儿。 */
    private String anchor;
    private double shown = -1;
    private long drawnAt;
    private Board.Spot hot;
    private boolean pulling;

    BookPage(HMenuScreen menu) { super(menu); }

    void read(ResourceLocation id, String anchor) {
        if (!id.equals(article)) {
            BACK.push(new Place(article, scroll));
            while (BACK.size() > 40) BACK.removeLast();
        }
        show(id, 0);
        this.anchor = anchor;
    }

    private void show(ResourceLocation id, double at) {
        article = id;
        scroll = at;
        shown = -1;
        sheet = null;
        anchor = null;
        menu.refresh();
    }

    private void back() {
        if (BACK.isEmpty()) return;
        var place = BACK.pop();
        show(place.id, place.scroll);
    }

    private double left() { return menu.skin().left + 672; }
    private double most() { return sheet == null ? 0 : Math.max(0, sheet.height - HEIGHT); }

    @Override void build(Board b, PanelContext c) {
        double left = b.skin.left;
        var topics = Manual.topics();
        Manual.Topic open = null;
        Manual.Article current = null;
        for (var topic : topics) for (var each : topic.articles()) if (each.id().equals(article)) {
            open = topic;
            current = each;
        }
        if (open == null && !topics.isEmpty()) {
            open = topics.getFirst();
            current = open.articles().getFirst();
            article = current.id();
        }
        for (int i = 0; i < topics.size(); i++) {
            var topic = topics.get(i);
            double y = 64 + i * 138.5;
            boolean on = topic == open;
            b.tile(left, y, 150, 121, on ? Tile.ON : Tile.PLAIN);
            b.icon(topic.icon(), left + 75, y + 50, 58, Layers.Icon.PLAIN.raised(.22).faded(on ? 1 : .8));
            b.text(left + 75, y + 88, topic.name(), 22).centre().color(on ? Board.ACCENT : Tip.argb(b.skin.dim));
            if (!on) b.spot(left, y, 150, 121).click(() -> read(topic.articles().getFirst().id(), null));
        }
        b.panel(left + 622, 64, 1038, 952);
        if (open == null) {
            b.dim(left + 672, 112, "手册还没载入", 30);
            return;
        }
        int count = open.articles().size();
        double step = Math.min(80, 952.0 / count), tall = step - 10;
        for (int i = 0; i < count; i++) {
            var each = open.articles().get(i);
            double y = 64 + i * step, icon = Math.min(52, tall - 12);
            boolean on = each == current;
            b.tile(left + 182, y, 408, tall, on ? Tile.FLAT_ON : Tile.FLAT);
            b.item(each.icon(), left + 196, y + (tall - icon) / 2, icon);
            b.text(left + 264, y + tall / 2, each.title(), 25).middle().shrink(312).color(on ? Board.ACCENT : 0xffe8e4dd);
            if (!on) b.spot(left + 182, y, 408, tall).click(() -> read(each.id(), null));
        }
        var reading = current;
        b.text(left + 672, 104, reading.title().equals("总览") ? open.name() : reading.title(), 54).title().shrink(BACK.isEmpty() ? 780 : 720);
        b.dim(left + 674, 190, open.name(), 23);
        if (!BACK.isEmpty()) {
            b.node(left + 1440, 164, 26, "back", Skin.Node.PLAIN);
            b.circle(left + 1440, 164, 32).tip("回上一篇").click(this::back);
        }
        b.tile(left + 1488, 104, 120, 120, Tile.PLAIN);
        b.item(reading.icon(), left + 1500, 116, 96);
        b.spot(left + 1488, 104, 120, 120).tip("在原书里翻开").click(() -> Manual.open(reading.id()));
        b.line(left + 672, 254, left + 1608, 254);
        b.live.add(this::draw);
    }

    private void draw(Ui ui) {
        if (sheet == null || !sheet.id.equals(article) || sheet.scale != ui.scale) {
            sheet = Manual.read(ui, article, WIDTH, to -> read(to.pageId(), to.anchor()));
            if (anchor != null) scroll = sheet.anchor(anchor);
            anchor = null;
        }
        scroll = Math.clamp(scroll, 0, most());
        long now = System.nanoTime();
        double dt = Math.min(.1, (now - drawnAt) / 1e9);
        drawnAt = now;
        if (shown < 0) shown = scroll;
        shown += (scroll - shown) * (1 - Math.exp(-dt * 18));
        if (Math.abs(scroll - shown) < .4) shown = scroll;
        double x = left();
        ui.clip(x - 8, TOP, WIDTH + 24, HEIGHT);
        sheet.draw(ui, menu.skin(), x, TOP - shown, shown, shown + HEIGHT);
        ui.unclip();
        if (most() <= 0) return;
        double tall = Math.max(60, HEIGHT * HEIGHT / sheet.height), y = TOP + (HEIGHT - tall) * shown / most();
        ui.round(x + 938, TOP, 4, HEIGHT, 2, 0x30ffffff);
        ui.round(x + 936, y, 8, tall, 4, pulling ? 0xffe8dcc0 : 0xffa79a80);
    }

    private boolean inside(double x, double y) { return x >= left() - 8 && x < left() + WIDTH + 8 && y >= TOP && y < TOP + HEIGHT; }

    @Override Board.Spot over(double x, double y) {
        if (sheet == null || !inside(x, y)) return null;
        var next = sheet.spot(x, y, left(), TOP - shown);
        // 同一处要给同一个对象，悬停说明才不会闪。
        if (next == null || hot == null || next.x != hot.x || next.y != hot.y || next.w != hot.w) hot = next;
        return hot;
    }

    private void pull(double y) {
        if (sheet == null) return;
        double tall = Math.max(60, HEIGHT * HEIGHT / sheet.height);
        scroll = Math.clamp((y - TOP - tall / 2) / Math.max(1, HEIGHT - tall), 0, 1) * most();
        shown = scroll;
    }

    @Override boolean press(double x, double y, int button) {
        if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT || button == GLFW.GLFW_MOUSE_BUTTON_4) {
            back();
            return true;
        }
        if (button == 0 && x >= left() + 928 && x < left() + 954 && y >= TOP && y < TOP + HEIGHT && most() > 0) {
            pulling = true;
            pull(y);
            return true;
        }
        var spot = button == 0 ? over(x, y) : null;
        if (spot == null || spot.click == null) return false;
        spot.click.run();
        return true;
    }

    @Override boolean drag(double x, double y, double dx, double dy) {
        if (pulling) pull(y);
        return pulling;
    }

    @Override void release(double x, double y, int button) { pulling = false; }

    @Override boolean wheel(double x, double y, double amount) {
        scroll = Math.clamp(scroll - amount * 120, 0, most());
        return false;
    }

    @Override boolean key(int key, int scan, int modifiers) {
        double by = switch (key) {
            case GLFW.GLFW_KEY_DOWN -> 82;
            case GLFW.GLFW_KEY_UP -> -82;
            case GLFW.GLFW_KEY_PAGE_DOWN, GLFW.GLFW_KEY_SPACE -> HEIGHT - 80;
            case GLFW.GLFW_KEY_PAGE_UP -> 80 - HEIGHT;
            case GLFW.GLFW_KEY_HOME -> -1e9;
            case GLFW.GLFW_KEY_END -> 1e9;
            default -> 0;
        };
        if (key == GLFW.GLFW_KEY_BACKSPACE) back();
        else if (by == 0) return false;
        scroll = Math.clamp(scroll + by, 0, most());
        return true;
    }
}
