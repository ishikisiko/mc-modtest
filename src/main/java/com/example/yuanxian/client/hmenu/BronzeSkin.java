package com.example.yuanxian.client.hmenu;

import static com.example.yuanxian.client.hmenu.Draw.around;
import static com.example.yuanxian.client.hmenu.Draw.circle;
import static com.example.yuanxian.client.hmenu.Draw.comb;
import static com.example.yuanxian.client.hmenu.Draw.oval;
import static com.example.yuanxian.client.hmenu.Draw.round;
import static com.example.yuanxian.client.hmenu.Draw.saw;

import com.example.yuanxian.client.hmenu.Layers.Icon;
import java.awt.Shape;
import java.awt.geom.Path2D;

/** 铜镜：铸在青铜上的弦纹、栉齿和乳钉，图标错金银。 */
final class BronzeSkin extends Skin {
    static final int MAP_RELIEF = -20;
    private static final Icon IDLE = Icon.PLAIN.faded(.5).in("#b3ada2");

    BronzeSkin() {
        super("bronze", "铜镜", 82, "#ffd890", "#a4f6ff", "#ffe0a0", "#b9b4aa", new double[]{74, 74, 1204, 1006}, 639, 540,
                1846, 250, 116, 42, 1846, 970);
    }

    private int page;

    /** 镜子外面没有铜可铸，线条只能嵌丝。 */
    private boolean glass(double x, double y) {
        return page == 0 ? Math.hypot(x - 960, y - 548) > 556 : page == 1 && Math.hypot(x - 480, y - 540) > 556;
    }

    @Override void backdrop(Layers g, int page) {
        this.page = page;
        if (page == 0) rings(g, 960, 548);
        else if (page == 1) rings(g, 480, 540);
        else plate(g);
        g.icon("swap", swapX, swapY, 36, IDLE);
        for (int i = 0; i < NAV.length; i++) {
            double y = navY + i * navStep;
            if (i == page) {
                g.shell(circle(navX, y, 40), "#ffe2a0", 2.5);
                g.icon(NAV[i], navX, y, 50, Icon.PLAIN.raised(.2));
            } else g.icon(NAV[i], navX, y, 46, IDLE);
        }
        if (page == 3) g.relief(round(66, 66, 1146, 948, 10), MAP_RELIEF, 2);
    }

    private static void plate(Layers g) {
        g.groove(round(43, 39, 1738, 1002, 17), 9, 44, 1.2);
        g.groove(round(62, 58, 1700, 964, 9), 2.6, 28, .8);
        var teeth = new Path2D.Double();
        double u = 1696 / 106.0, v = 960 / 60.0;
        teeth(teeth, 64, 55.5, u, 0, 0, -7, 106);
        teeth(teeth, 64, 1024.5, u, 0, 0, 7, 106);
        teeth(teeth, 59.5, 60, 0, v, -9, 0, 60);
        teeth(teeth, 1764.5, 60, 0, v, 9, 0, 60);
        g.relief(teeth, 32, .6);
    }

    private static void teeth(Path2D path, double x, double y, double dx, double dy, double outX, double outY, int count) {
        for (int i = 0; i < count; i++) {
            path.moveTo(x + dx * i, y + dy * i);
            path.lineTo(x + dx * (i + .5) + outX, y + dy * (i + .5) + outY);
            path.lineTo(x + dx * (i + 1), y + dy * (i + 1));
            path.closePath();
        }
    }

    static void ring(Layers g, double x, double y, double r, double width, double amount) { g.groove(circle(x, y, r), width, amount, 1); }

    private static void rings(Layers g, double x, double y) {
        ring(g, x, y, 549, 12, 44);
        ring(g, x, y, 536, 2, -26);
        g.relief(saw(x, y, 120, 517, 532), 34, .6);
        ring(g, x, y, 513, 3, 30);
    }

    @Override void panel(Layers g, double x, double y, double w, double h) {
        var frame = round(x, y, w, h, 9);
        g.relief(frame, -17, 2);
        g.groove(frame, 3, 30, 1);
    }

    @Override void tile(Layers g, double x, double y, double w, double h, Tile state) {
        boolean on = state == Tile.ON || state == Tile.FLAT_ON, flat = state == Tile.FLAT || state == Tile.FLAT_ON;
        var frame = round(x, y, w, h, 8);
        g.cut(frame, 2);
        g.relief(frame, on ? -30 : -24, 1.8);
        g.groove(frame, flat ? 1.6 : 2.4, on ? 30 : flat ? 8 : 18, .8);
        if (on) g.shell(frame, accent, 2.8);
        else if (state == Tile.HALF) g.wire(frame, 1.8, .9);
    }

    @Override void button(Layers g, double x, double y, double w, double h, boolean on) {
        var frame = round(x, y, w, h, 8);
        if (!glass(x, y)) {
            g.relief(frame, -34, 1.6);
            g.groove(frame, 3, 30, 1);
        } else if (!on) g.wire(frame, 1.6, .75);
        if (on) g.shell(frame, accent, 3);
    }

    @Override void line(Layers g, double x, double y, double toX, double toY) {
        if (glass(x, y)) g.wire(Draw.line(x, y, toX, toY), 1.4, .55);
        else g.groove(Draw.line(x, y, toX, toY), 2, 22, .5);
    }

    @Override void bar(Layers g, double x, double y, double w, double h, double share, String color) {
        g.relief(round(x, y, w, h, h / 2), -42, 1.4);
        if (share > 0) g.shell(round(x + 1, y + 1.5, Math.max(h, (w - 2) * Math.min(1, share)), h - 3, (h - 3) / 2), color);
    }

    @Override void link(Layers g, Shape path, String color) {
        g.groove(path, 7, 26, 1);
        g.shell(path, color, 3);
    }

    @Override void web(Layers g, double x, double y, double radius) {
        g.relief(oval(x, y, radius * 1.16 * 1.3, radius * 1.3), -12, 2);
        for (double[] r : new double[][]{{1.3, 3, 30}, {1.275, 1.4, 20}, {1, 2, 20}, {.72, 1.6, 16}})
            g.groove(oval(x, y, radius * 1.16 * r[0], radius * r[0]), r[1], r[2], .8);
        var teeth = new Path2D.Double();
        for (int i = 0; i < 220; i++) {
            double a = i / 220.0 * Math.PI * 2, c = Math.cos(a) * 1.16, s = Math.sin(a);
            teeth.moveTo(x + c * radius * 1.235, y + s * radius * 1.235);
            teeth.lineTo(x + c * radius * 1.262, y + s * radius * 1.262);
        }
        g.groove(teeth, 1.6, 20, .4);
    }

    @Override void select(Layers g, Shape around) {
        g.glow(around, "#ffcf7a", .4, 7, 9);
        g.glow(around, "#ffeec4", .9, 0, 2.5);
    }

    @Override void node(Layers g, double x, double y, double r, String icon, Node look) {
        double s = Math.min(1, r / 26);
        g.cut(circle(x, y, r + 5 * s), 0);
        g.groove(circle(x, y, r + 3 * s), 5.5 * s + 1, look.dim() ? 20 : 34, 1.2);
        g.relief(circle(x, y, r), -42, 1.6);
        if (look.big()) {
            g.groove(circle(x, y, r + 15), 2.4, 26, .8);
            g.groove(comb(x, y, (int) Math.round(r * 1.1), r + 8, r + 13), 1.5, 20, .4);
        }
        if (look.rim() != null) g.shell(circle(x, y, r + 3 * s), look.rim(), 3);
        else if (look.fill() >= 0 && !look.dim()) fillGauge(g, x, y, r + 4, look.fill(), look.tint(), 4.5);
        else if (look.on()) g.shell(circle(x, y, r + 3 * s), accent, 3 * s + .6);
        if (look.now()) g.glow(circle(x, y, r + 5), "#ffcf7a", .4, 9, 8);
        if (icon != null) g.icon(icon, x, y, r * look.zoom(), icon(r > 16 ? .25 : 0, look.dim(), .24, look.solid()));
    }

    @Override void tech(Layers g, double x, double y, double size, Tech art, boolean faded) {
        double r = size / 2;
        var face = circle(x, y, r);
        if (art == null) {
            if (glass(x, y)) {
                g.wire(circle(x, y, r - 1), 1.5, .6);
                return;
            }
            g.relief(face, -34, 1.6);
            g.groove(circle(x, y, r + 3), 4, 22, 1.2);
            return;
        }
        g.cut(circle(x, y, r + 5), 0);
        g.groove(circle(x, y, r + 3), 6, faded ? 20 : 30, 1.4);
        g.relief(face, -40, 1.6);
        if (faded) {
            g.icon(art.icon(), x, y, r * 1.3, Icon.PLAIN.faded(.15).in("#a8a49c"));
            return;
        }
        g.wash(face, x, y, r, lacquer(art.element()), .34);
        g.shell(circle(x, y, r + 2.5), new String[]{"#8f8c86", "#e2b45a", "#a184e6", "#f4f0e6"}[Math.min(3, art.grade())], art.grade() >= 3 ? 6 : 4);
        if (art.grade() >= 3) g.shell(circle(x, y, r + 9), "#d8d2c4", 1.4);
        g.icon(art.icon(), x, y, r * 1.3, Icon.PLAIN.raised(.25));
    }

    @Override Shape around(double x, double y, double size) { return circle(x, y, size / 2 + 16); }

    /** 镜背一圈的小乳钉。 */
    static void studs(Layers g, double x, double y, double r, double angle) {
        for (int j = -1; j < 2; j++) {
            double[] p = Draw.around(x, y, r, angle + j * .085);
            g.relief(circle(p[0], p[1], j == 0 ? 9 : 6), 46, 2);
            g.groove(circle(p[0], p[1], j == 0 ? 15 : 11), 1.6, 24, .6);
        }
    }
}
