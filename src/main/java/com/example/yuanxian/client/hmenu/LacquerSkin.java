package com.example.yuanxian.client.hmenu;

import static com.example.yuanxian.client.hmenu.Draw.arc;
import static com.example.yuanxian.client.hmenu.Draw.circle;
import static com.example.yuanxian.client.hmenu.Draw.line;
import static com.example.yuanxian.client.hmenu.Draw.oval;
import static com.example.yuanxian.client.hmenu.Draw.round;

import com.example.yuanxian.client.hmenu.Layers.Icon;
import com.example.yuanxian.client.hmenu.Layers.Plane;
import java.awt.BasicStroke;
import java.awt.Shape;

/** 螺钿漆：黑漆地，贝片和银丝嵌在上面。 */
final class LacquerSkin extends Skin {
    private static final Icon IDLE = Icon.PLAIN.faded(.42).in("#aab0ba");

    LacquerSkin() {
        super("lacquer", "螺钿漆", 176, "#f2dfa8", "#9df3ff", "#d9b06a", "#a39fa3", new double[]{176, 6, 1322, 1074}, 736, 540,
                78, 226, 108, 46, 78, 988);
    }

    @Override void backdrop(Layers g, int page) {
        g.icon("swap", swapX, swapY, 38, IDLE);
        for (int i = 0; i < NAV.length; i++) {
            double y = navY + i * navStep;
            if (i == page) {
                g.shell(round(26, y - 38, 5, 76, 2.5), "#f4f2ea");
                g.icon(NAV[i], navX, y, 64, Icon.PLAIN);
            } else g.icon(NAV[i], navX, y, 52, IDLE);
        }
    }

    @Override void panel(Layers g, double x, double y, double w, double h) {
        var frame = round(x, y, w, h, 10);
        g.cut(frame, 6);
        g.relief(frame, 14, 3);
        g.wire(round(x + 12, y + 12, w - 24, h - 24, 6), 1.2, .75);
    }

    @Override void tile(Layers g, double x, double y, double w, double h, Tile state) {
        boolean on = state == Tile.ON || state == Tile.FLAT_ON;
        var frame = round(x, y, w, h, 8);
        g.cut(frame, 2);
        g.relief(frame, on ? -24 : -17, 2);
        if (on) g.shell(round(x + 1.5, y + 1.5, w - 3, h - 3, 7), accent, 2.8);
        else g.wire(frame, 1.1, state == Tile.HALF ? .95 : state == Tile.FLAT ? .16 : .34);
    }

    @Override void button(Layers g, double x, double y, double w, double h, boolean on) {
        g.relief(round(x, y, w, h, 8), on ? -18 : 32, 2.5);
        if (on) g.shell(round(x + 3, y + 3, w - 6, h - 6, 6), accent, 3);
        else g.wire(round(x + 4, y + 4, w - 8, h - 8, 5), 1.2, .65);
    }

    @Override void line(Layers g, double x, double y, double toX, double toY) { g.wire(Draw.line(x, y, toX, toY), 1.1, .42); }

    @Override void bar(Layers g, double x, double y, double w, double h, double share, String color) {
        g.relief(round(x, y, w, h, h / 2), -26, 1.4);
        g.wire(round(x - 1, y - 1, w + 2, h + 2, h / 2 + 1), 1.1, .5);
        if (share > 0) g.shell(round(x + 1, y + 1.5, Math.max(h, (w - 2) * Math.min(1, share)), h - 3, (h - 3) / 2), color);
    }

    @Override void link(Layers g, Shape path, String color) { g.shell(path, color, 2.6); }

    @Override void web(Layers g, double x, double y, double radius) {
        g.wire(oval(x, y, radius * 1.16 * .72, radius * .72), 1.1, .16);
        g.wire(oval(x, y, radius * 1.16, radius), 1.1, .34);
        g.wire(oval(x, y, radius * 1.16 * 1.3, radius * 1.3), 1.1, .12);
    }

    @Override void select(Layers g, Shape around) {
        g.glow(around, "#e8dfc4", .32, 8, 9);
        g.glow(around, "#f6f1e2", .9, 0, 2.5);
    }

    @Override void node(Layers g, double x, double y, double r, String icon, Node look) {
        g.cut(circle(x, y, r + 2), 2);
        g.relief(circle(x, y, r), -28, Math.min(2.2, r / 9));
        g.groove(circle(x, y, r + 2), 2.4, 18, 1);
        if (look.rim() != null) g.shell(circle(x, y, r + 3), look.rim(), 3);
        else if (look.fill() >= 0 && !look.dim()) {
            g.add(Plane.WIRE, .3, b -> {
                b.setStroke(new BasicStroke(1.5f));
                b.draw(circle(x, y, r + 7));
            });
            fillGauge(g, x, y, r + 7, look.fill(), look.tint(), 4);
        } else if (look.on()) g.shell(circle(x, y, r + 2.5), accent, look.mark() ? 2.6 : 3.4);
        else g.wire(circle(x, y, r + 1), 1.3, look.dim() ? .30 : .8);
        if (look.big()) {
            g.wire(circle(x, y, r + 12), 1.1, .5);
            g.wire(circle(x, y, r + 17), 1, .22);
        }
        if (look.now()) g.glow(circle(x, y, r + 4), "#f4dfa0", .35, 9, 8);
        else if (look.on() && look.mark() && r < 40) g.glow(circle(x, y, r + 3), "#f4dfa0", .18, 6, 6);
        if (icon != null) g.icon(icon, x, y, r * look.zoom(), icon(r > 16 ? .22 : 0, look.dim(), .22, look.solid()));
    }

    @Override void tech(Layers g, double x, double y, double s, Tech art, boolean faded) {
        double left = x - s / 2, top = y - s / 2;
        var cell = round(left, top, s, s, s * .09);
        if (art == null) {
            g.relief(cell, -24, 2.2);
            g.wire(cell, 1.1, .3);
            return;
        }
        if (faded) {
            g.relief(cell, -14, 2);
            g.wire(cell, 1.1, .2);
            g.icon(art.icon(), x, y, s * .64, Icon.PLAIN.faded(.13).in(GREY));
            return;
        }
        g.cut(cell, 0);
        g.relief(cell, -24, 2.2);
        g.wash(cell, x, top + s * .55, s * .75, lacquer(art.element()), .30);
        double w = Math.max(2, s * .028);
        var edge = round(left + w / 2, top + w / 2, s - w, s - w, s * .08);
        if (art.grade() == 0) g.wire(edge, 1.6, .55);
        else g.shell(edge, new String[]{"", "#edc777", "#b494ec", "#f4f4f2"}[Math.min(3, art.grade())], art.grade() >= 3 ? w * 1.7 : w);
        g.icon(art.icon(), x, y, s * .64, Icon.PLAIN.raised(.25));
    }

    @Override Shape around(double x, double y, double s) { return round(x - s / 2 - 7, y - s / 2 - 7, s + 14, s + 14, 14); }

    /** 右侧大圆盘的外圈。 */
    void dial(Layers g, double x, double y, double share, String color) {
        g.relief(circle(x, y, 150), -20, 3);
        g.groove(circle(x, y, 152), 3, 18, 1.2);
        g.add(Plane.WIRE, .25, b -> {
            b.setStroke(new BasicStroke(2));
            b.draw(circle(x, y, 134));
        });
        fillGauge(g, x, y, 134, share, color, 13);
        for (int i = 0; i < 72; i++) {
            double a = i / 72.0 * Math.PI * 2;
            boolean long_ = i % 6 == 0;
            g.wire(Draw.line(x + Math.cos(a) * (long_ ? 108 : 112), y + Math.sin(a) * (long_ ? 108 : 112), x + Math.cos(a) * 118, y + Math.sin(a) * 118),
                    1.3, long_ ? .85 : .35);
        }
    }

    void disc(Layers g, double x, double y, String icon) {
        g.wire(circle(x, y, 205), 1.6, .9);
        g.wire(circle(x, y, 216), 1, .4);
        g.icon(icon, x, y, 290, Icon.PLAIN.raised(.3));
    }
}
