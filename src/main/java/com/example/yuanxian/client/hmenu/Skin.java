package com.example.yuanxian.client.hmenu;

import static com.example.yuanxian.client.hmenu.Draw.circle;
import static com.example.yuanxian.client.hmenu.Draw.gauge;

import com.example.yuanxian.client.hmenu.Layers.Icon;
import com.example.yuanxian.client.hmenu.Layers.Plane;
import java.awt.Shape;

/** 一套材质。页面只说画什么，怎么铸、怎么嵌由这里决定。只含画稿，不碰游戏状态。 */
abstract sealed class Skin permits LacquerSkin, BronzeSkin {
    static final Skin LACQUER = new LacquerSkin(), BRONZE = new BronzeSkin();
    static final String GREY = "#9aa0a6";

    /** 圆形徽记的状态。fill 小于零表示不带进度圈。 */
    record Node(double fill, String tint, String rim, String solid, boolean on, boolean dim, boolean mark, boolean now, boolean big, double zoom) {
        static final Node PLAIN = new Node(-1, "#eef0ee", null, null, false, false, false, false, false, 1.36);
        Node gauge(double share, String color) { return new Node(share, color, rim, solid, on, dim, mark, now, big, zoom); }
        Node rim(String color) { return new Node(fill, tint, color, solid, on, dim, mark, now, big, zoom); }
        Node solid(String color) { return new Node(fill, tint, rim, color, on, dim, mark, now, big, zoom); }
        Node on(boolean yes) { return new Node(fill, tint, rim, solid, yes, dim, mark, now, big, zoom); }
        Node dim(boolean yes) { return new Node(fill, tint, rim, solid, on, yes, mark, now, big, zoom); }
        Node marked() { return new Node(fill, tint, rim, solid, on, dim, true, now, big, zoom); }
        Node now(boolean yes) { return new Node(fill, tint, rim, solid, on, dim, mark, yes, big, zoom); }
        Node large() { return new Node(fill, tint, rim, solid, on, dim, mark, now, true, zoom); }
        Node zoom(double by) { return new Node(fill, tint, rim, solid, on, dim, mark, now, big, by); }
    }

    enum Tile { PLAIN, ON, HALF, FLAT, FLAT_ON }

    /** 一门功法在界面上的样子：图标、灵根漆色、品阶边。grade 从零起，三是地阶及以上。 */
    record Tech(String icon, String element, int grade) { }

    final String id, name;
    /** 内容区左边、强调色、自己的位置、道路。 */
    final double left;
    final String accent, me, road, dim;
    /** 地图能放标记的范围：左、上、右、下。 */
    final double[] map;
    final double mapX, mapY;
    final double navX, navY, navStep, navRadius, swapX, swapY;

    Skin(String id, String name, double left, String accent, String me, String road, String dim, double[] map, double mapX, double mapY,
         double navX, double navY, double navStep, double navRadius, double swapX, double swapY) {
        this.id = id;
        this.name = name;
        this.left = left;
        this.accent = accent;
        this.me = me;
        this.road = road;
        this.dim = dim;
        this.map = map;
        this.mapX = mapX;
        this.mapY = mapY;
        this.navX = navX;
        this.navY = navY;
        this.navStep = navStep;
        this.navRadius = navRadius;
        this.swapX = swapX;
        this.swapY = swapY;
    }

    final boolean lacquer() { return this == LACQUER; }
    final Skin other() { return lacquer() ? BRONZE : LACQUER; }

    static Skin of(String id) { return BRONZE.id.equals(id) ? BRONZE : LACQUER; }

    static final String[] NAV = {"self", "art", "world", "map", "trail", "book"};
    static final String[] LACQUERS = {"#34364a", "#1d6b45", "#8a2a12", "#1f4f96", "#6b4a22", "#7a7f8c"};

    static String lacquer(String element) {
        return switch (element) {
            case "wood" -> LACQUERS[1];
            case "fire" -> LACQUERS[2];
            case "water" -> LACQUERS[3];
            case "earth" -> LACQUERS[4];
            case "metal" -> LACQUERS[5];
            default -> LACQUERS[0];
        };
    }

    abstract void backdrop(Layers g, int page);
    abstract void panel(Layers g, double x, double y, double w, double h);
    abstract void tile(Layers g, double x, double y, double w, double h, Tile state);
    abstract void button(Layers g, double x, double y, double w, double h, boolean on);
    abstract void line(Layers g, double x, double y, double toX, double toY);
    abstract void bar(Layers g, double x, double y, double w, double h, double share, String color);
    abstract void link(Layers g, Shape path, String color);
    abstract void web(Layers g, double x, double y, double radius);
    abstract void select(Layers g, Shape around);
    abstract void node(Layers g, double x, double y, double r, String icon, Node look);
    /** 功法徽记：漆皮是方格，铜镜是圆纽。size 是边长或直径。 */
    abstract void tech(Layers g, double x, double y, double size, Tech art, boolean faded);
    abstract Shape around(double x, double y, double size);

    /** 连续进度条上的一串节点，前 at 个填满。 */
    final void beads(Layers g, double x, double y, double step, int count, double at, int current, double small, double large) {
        g.add(Plane.WIRE, .35, b -> {
            b.setStroke(new java.awt.BasicStroke(2));
            b.draw(Draw.line(x, y, x + step * (count - 1), y));
        });
        if (at > 0) g.shell(Draw.line(x, y, x + step * Math.min(count - 1, at), y), accent, 4);
        for (int i = 0; i < count; i++) {
            var bead = circle(x + i * step, y, i == current ? large : small);
            g.cut(circle(x + i * step, y, i == current ? large + 5 : small + 4), 0);
            if (i <= current) g.shell(bead, accent);
            else g.wire(bead, 1.5, .6);
        }
    }

    static void fillGauge(Layers g, double x, double y, double r, double share, String color, double width) {
        if (share > 0) g.shell(gauge(x, y, r, share), color, width);
    }

    static Icon icon(double height, boolean dim, double faint, String solid) {
        var look = Icon.PLAIN.raised(height);
        if (dim) return look.faded(faint).in(GREY);
        return solid == null ? look : look.in(solid);
    }
}
