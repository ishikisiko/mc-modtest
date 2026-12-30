package com.example.yuanxian.client.hmenu;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.LinearGradientPaint;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * 界面的底稿：高度、贝片、金属丝、自发光各一张灰度，外加一张着色，交给着色器打光。
 * 坐标是 1920×1080 的设计稿，scale 是一个设计稿像素对应的贴图像素。只在画稿线程上使用。
 */
final class Layers {
    static final int WIDTH = 1920, HEIGHT = 1080;
    static final int FLAT_HEIGHT = 128;
    enum Plane { SHELL, WIRE, GLOW }

    /** 图标的画法。height 为正凸起，为负凹下；alpha 只减弱材质，不影响着色。 */
    record Icon(double height, double alpha, Color solid, Plane plane) {
        static final Icon PLAIN = new Icon(0, 1, null, Plane.SHELL), RAISED = new Icon(.22, 1, null, Plane.SHELL);
        Icon faded(double by) { return new Icon(height, by, solid, plane); }
        Icon in(String color) { return new Icon(height, alpha, Color.decode(color), plane); }
        Icon raised(double by) { return new Icon(by, alpha, solid, plane); }
    }

    private record Stamp(String name, int size, Color solid, int kind) { }

    final double scale;
    final int width, height;
    private final BufferedImage[] images = new BufferedImage[5];
    private final Graphics2D[] brushes = new Graphics2D[5];
    private final Graphics2D relief, tint;
    private final Map<Stamp, BufferedImage> stamps = new LinkedHashMap<>(128, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<Stamp, BufferedImage> eldest) { return size() > 420; }
    };

    Layers(double scale) {
        this.scale = scale;
        width = (int) Math.round(WIDTH * scale);
        height = (int) Math.round(HEIGHT * scale);
        for (int i = 0; i < 5; i++) {
            images[i] = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
            brushes[i] = images[i].createGraphics();
            brushes[i].setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            brushes[i].setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            brushes[i].setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            brushes[i].scale(scale, scale);
        }
        relief = brushes[3];
        tint = brushes[4];
        clear();
    }

    void clear() {
        for (int i = 0; i < 5; i++) {
            brushes[i].setComposite(AlphaComposite.Src);
            brushes[i].setColor(i == 3 ? grey(FLAT_HEIGHT) : Color.BLACK);
            brushes[i].fillRect(-1, -1, WIDTH + 2, HEIGHT + 2);
            brushes[i].setComposite(AlphaComposite.SrcOver);
        }
    }

    void close() { for (var g : brushes) g.dispose(); }

    private int[] pixels(int i) { return ((DataBufferInt) images[i].getRaster().getDataBuffer()).getData(); }

    /** 合成两张贴图：第一张是高度、贝片、金属丝、自发光，第二张是颜色。字节序按 NativeImage 的 ABGR。 */
    void pack(int[] material, int[] colour) {
        int[] shell = pixels(0), wire = pixels(1), glow = pixels(2), relief = pixels(3), tint = pixels(4);
        for (int i = 0; i < material.length; i++) {
            material[i] = relief[i] & 255 | (shell[i] & 255) << 8 | (wire[i] & 255) << 16 | (glow[i] & 255) << 24;
            int c = tint[i];
            colour[i] = 0xff000000 | c & 0xff00 | c >> 16 & 255 | (c & 255) << 16;
        }
    }

    private static BasicStroke pen(double width) { return new BasicStroke((float) width, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND); }
    private static AlphaComposite over(double alpha) { return AlphaComposite.SrcOver.derive((float) Math.clamp(alpha, 0, 1)); }
    private static Color grey(double value) { int v = (int) Math.clamp(Math.round(value), 0, 255); return new Color(v, v, v); }

    private static final double[] BEVEL = {2.4, 1.7, 1, .4};

    /** 凸起或凹下的一块。amount 为正是凸，bevel 是倒角宽。 */
    void relief(Shape shape, double amount, double bevel) {
        relief.setColor(grey(FLAT_HEIGHT + amount));
        relief.setComposite(over(.30));
        for (double k : BEVEL) {
            relief.setStroke(pen(bevel * k));
            relief.draw(shape);
        }
        relief.setComposite(AlphaComposite.SrcOver);
        relief.fill(shape);
    }

    void groove(Shape shape, double width, double amount, double bevel) {
        relief.setColor(grey(FLAT_HEIGHT + amount));
        relief.setComposite(over(.30));
        for (double k : BEVEL) {
            relief.setStroke(pen(width + bevel * (k + .1)));
            relief.draw(shape);
        }
        relief.setComposite(AlphaComposite.SrcOver);
        relief.setStroke(pen(width));
        relief.draw(shape);
    }

    void add(Plane plane, double alpha, Consumer<Graphics2D> paint) {
        var g = brushes[plane.ordinal()];
        g.setColor(Color.WHITE);
        g.setComposite(over(alpha));
        paint.accept(g);
        g.setComposite(AlphaComposite.SrcOver);
    }

    void tint(Color color, double alpha, Consumer<Graphics2D> paint) {
        tint.setColor(color);
        tint.setComposite(over(alpha));
        paint.accept(tint);
        tint.setComposite(AlphaComposite.SrcOver);
    }

    /** 贝片：width 为零时填满，否则沿线嵌。 */
    void shell(Shape shape, String color, double width) {
        add(Plane.SHELL, 1, g -> {
            if (width > 0) {
                g.setStroke(pen(width));
                g.draw(shape);
            } else g.fill(shape);
        });
        tint(Color.decode(color), 1, g -> {
            if (width <= 0) g.fill(shape);
            g.setStroke(pen(width > 0 ? width + 3 : 2));
            g.draw(shape);
        });
    }

    void shell(Shape shape, String color) { shell(shape, color, 0); }

    void wire(Shape shape, double width, double alpha) {
        add(Plane.WIRE, alpha, g -> {
            g.setStroke(pen(width));
            g.draw(shape);
        });
    }

    void dots(Shape shape, double width, double gap, double alpha) {
        add(Plane.WIRE, alpha, g -> {
            g.setStroke(new BasicStroke((float) width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1, new float[]{.1f, (float) gap}, 0));
            g.draw(shape);
        });
    }

    /** 自发光。blur 大于零时向两侧散开。 */
    void glow(Shape shape, String color, double alpha, double blur, double width) {
        var c = Color.decode(color);
        if (blur <= 0) {
            Consumer<Graphics2D> paint = g -> {
                if (width > 0) {
                    g.setStroke(pen(width));
                    g.draw(shape);
                } else g.fill(shape);
            };
            add(Plane.GLOW, alpha, paint);
            tint(c, 1, paint);
            return;
        }
        int steps = 7;
        for (int i = 0; i < steps; i++) {
            double spread = width + blur * 2.6 * (1 - i / (double) steps);
            Consumer<Graphics2D> paint = g -> {
                g.setStroke(pen(spread));
                g.draw(shape);
            };
            add(Plane.GLOW, alpha / steps, paint);
            tint(c, .22, paint);
        }
    }

    /** 从中心往外淡去的底光，用来衬灵根颜色。 */
    void wash(Shape shape, double x, double y, double radius, String color, double strength) {
        var g = brushes[Plane.GLOW.ordinal()];
        g.setPaint(new RadialGradientPaint((float) x, (float) y, (float) radius, new float[]{0, 1}, new Color[]{grey(255 * strength), Color.BLACK}));
        g.fill(shape);
        tint(Color.decode(color), 1, t -> t.fill(shape));
    }

    /** 清掉已经画上的材质，免得后面的图案和前面的叠在一起。 */
    void cut(Shape shape, double margin) {
        for (int i = 0; i < 3; i++) {
            brushes[i].setColor(Color.BLACK);
            brushes[i].fill(shape);
            if (margin > 0) {
                brushes[i].setStroke(pen(margin));
                brushes[i].draw(shape);
            }
        }
    }

    void clip(Shape shape) { for (var g : brushes) g.setClip(shape); }

    private BufferedImage stamp(String name, int size, Color solid, int kind) {
        return stamps.computeIfAbsent(new Stamp(name, size, solid, kind), key -> {
            if (kind == 0) return Glyphs.mask(name, size);
            if (kind == 1) {
                var black = Glyphs.mask(name, size);
                for (int y = 0; y < size; y++) for (int x = 0; x < size; x++) black.setRGB(x, y, black.getRGB(x, y) & 0xff000000);
                return black;
            }
            var out = Glyphs.tones(name, size, solid);
            if (solid == null) {
                var g = out.createGraphics();
                g.setComposite(AlphaComposite.SrcAtop);
                g.setPaint(new LinearGradientPaint(size * .2f, 0, size * .7f, size, new float[]{0, .42f, 1},
                        new Color[]{new Color(255, 255, 255, 87), new Color(255, 255, 255, 0), new Color(20, 8, 40, 107)}));
                g.fillRect(0, 0, size, size);
                g.dispose();
            }
            return out;
        });
    }

    private void place(Graphics2D g, BufferedImage image, double x, double y, double size) {
        var before = g.getTransform();
        g.translate(x - size / 2, y - size / 2);
        g.scale(size / image.getWidth(), size / image.getHeight());
        g.drawImage(image, 0, 0, null);
        g.setTransform(before);
    }

    void icon(String name, double x, double y, double size, Icon look) {
        if (!Glyphs.has(name)) return;
        int px = Math.max(2, (int) Math.ceil(size * scale));
        var mask = stamp(name, px, null, 0);
        add(look.plane, look.alpha, g -> place(g, mask, x, y, size));
        place(tint, stamp(name, px, look.solid, 2), x, y, size);
        if (look.height == 0) return;
        var shape = look.height > 0 ? mask : stamp(name, px, null, 1);
        relief.setComposite(over(1 - Math.pow(1 - Math.abs(look.height), .25)));
        for (double[] d : new double[][]{{-.8, 0}, {.8, 0}, {0, -.8}, {0, .8}}) place(relief, shape, x + d[0], y + d[1], size);
        relief.setComposite(AlphaComposite.SrcOver);
    }
}
