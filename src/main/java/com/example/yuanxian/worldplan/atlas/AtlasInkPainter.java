package com.example.yuanxian.worldplan.atlas;

import com.example.yuanxian.resources.AppearanceResources;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.CubicCurve2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.List;
import java.util.Random;

/** 用 Java2D 画纸面和地形，在渲染线程之外运行。图标和地名由界面另画。 */
public final class AtlasInkPainter {
    /** 界面设计稿尺寸。 */
    public static final int WIDTH = 1280, HEIGHT = 720;
    public static final int MAP_X = 33, MAP_Y = 27, MAP_WIDTH = 1004, MAP_HEIGHT = 668;
    public static final int PAPER = 0xffeeeadd;
    private static final Color INK = new Color(0x343e37);

    public record Dot(int x, int z) { }

    /**
     * 一次绘制的范围。scale 是每格方块占多少贴图像素，unit 是设计稿的一个像素在贴图里的长度。
     * avoid 处已有图标，附近不画山形；rings 是到过的古迹。
     */
    public record View(double x, double z, double scale, double unit, double zoom, int width, int height,
                       boolean cities, boolean sects, boolean roads, List<Dot> avoid, List<Dot> rings) {
        public View {
            avoid = List.copyOf(avoid);
            rings = List.copyOf(rings);
        }
    }

    private static Font brush() {
        try (InputStream in = AppearanceResources.open("/assets/yuanxian/font/brush.ttf")) {
            if (in == null) throw new IllegalStateException("缺少舆图题字字体");
            return Font.createFont(Font.TRUETYPE_FONT, in);
        } catch (Exception error) {
            throw new IllegalStateException("无法读取舆图题字字体", error);
        }
    }

    private static Graphics2D graphics(BufferedImage image) {
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        return g;
    }

    /** density 是设计稿一个像素对应的屏幕像素。 */
    public BufferedImage paper(double density) {
        var image = new BufferedImage((int) Math.ceil(WIDTH * density), (int) Math.ceil(HEIGHT * density), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = graphics(image);
        g.scale(density, density);
        Path2D sheet = new Path2D.Double();
        double w = WIDTH, h = HEIGHT;
        sheet.moveTo(w * .012, h * .02);
        sheet.quadTo(w * .3, h * .013, w * .5, h * .017);
        sheet.quadTo(w * .8, h * .012, w * .988, h * .019);
        sheet.quadTo(w * .991, h * .4, w * .987, h * .72);
        sheet.quadTo(w * .991, h * .9, w * .988, h * .981);
        sheet.quadTo(w * .6, h * .988, w * .4, h * .982);
        sheet.quadTo(w * .15, h * .987, w * .011, h * .98);
        sheet.quadTo(w * .008, h * .6, w * .011, h * .3);
        sheet.closePath();
        for (int i = 6; i > 0; i--) {
            g.setColor(new Color(0, 0, 0, 16));
            g.setStroke(new BasicStroke(i * 3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(sheet);
        }
        g.setPaint(new GradientPaint(0, 0, new Color(0xf7f3e8), WIDTH, HEIGHT, new Color(0xe6e2d2)));
        g.fill(sheet);
        var random = new Random(17);
        for (int y = 0; y < HEIGHT; y += 3) for (int x = 0; x < WIDTH; x += 3) {
            if (!sheet.contains(x, y, 4, 1)) continue;
            g.setColor(new Color(92, 82, 58, random.nextInt(8)));
            g.fillRect(x, y, 1 + random.nextInt(3), 1);
        }
        String title = "山海舆图";
        Font font = brush().deriveFont(43f);
        if (font.canDisplayUpTo(title) >= 0) font = new Font(Font.SERIF, Font.PLAIN, 40);
        g.setFont(font);
        g.setColor(INK);
        g.drawString(title, 1052, 79);
        g.dispose();
        return image;
    }

    private static double fade(double zoom, double from, double to) { return Math.clamp((zoom - from) / (to - from), 0, 1); }

    private static Color color(int rgb, double alpha) { return new Color(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, (int) Math.round(alpha * 255)); }

    private static BasicStroke stroke(double width) { return new BasicStroke((float) width, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND); }

    private static BasicStroke dashed(double width, double... dash) {
        float[] pattern = new float[dash.length];
        for (int i = 0; i < dash.length; i++) pattern[i] = (float) dash[i];
        return new BasicStroke((float) width, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 10, pattern, 0);
    }

    public BufferedImage map(AtlasGeometry map, View view) {
        int w = view.width(), h = view.height();
        double k = view.scale(), u = view.unit(), zoom = view.zoom();
        var image = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = graphics(image);
        AffineTransform screen = g.getTransform();
        var world = new AffineTransform(k, 0, 0, k, w / 2.0 - view.x() * k, h / 2.0 - view.z() * k);
        g.setPaint(new GradientPaint(0, 0, new Color(0xd2ddd1), w, h, new Color(0xb3c8be)));
        g.fillRect(0, 0, w, h);

        g.setTransform(world);
        g.setColor(color(0x789e96, .2));
        map.deep.forEach(g::fill);
        g.setTransform(screen);
        waves(g, view, map.core);
        g.setTransform(world);
        for (double[] halo : new double[][]{{13, .13}, {7.5, .2}, {3.2, .3}}) {
            g.setStroke(stroke(halo[0] * u * (1 + .25 * log2(zoom)) / k));
            g.setColor(color(0x628a7e, halo[1]));
            g.draw(map.coast);
        }
        g.setColor(new Color(0xe8e7d8));
        g.fill(map.coast);
        double near = fade(zoom, 4.5, 7.5);
        for (int i = 0; i < map.relief.size(); i++) {
            g.setColor(color(0x60745e, .052 + .012 * i));
            g.fill(map.relief.get(i));
            if (near > 0) {
                g.setStroke(stroke((.75 * u + .2) / k));
                g.setColor(color(0x62705e, .42 * near));
                g.draw(map.relief.get(i));
            }
        }
        g.setColor(new Color(0x708579));
        g.setStroke(stroke((u + .2) / k));
        g.draw(map.coast);
        g.setColor(color(0x785c48, .6));
        g.setStroke(dashed(1.3 * u / k, 9 * u / k, 4 * u / k, 1.5 * u / k, 4 * u / k));
        g.draw(map.borders);
        g.setColor(color(0x7c8274, .4));
        g.setStroke(dashed(1.3 * u / k, 3 * u / k, 10 * u / k));
        g.draw(new Ellipse2D.Double(-map.core, -map.core, 2 * map.core, 2 * map.core));
        if (view.roads()) roads(g, map, u, k, zoom);
        double area = fade(zoom, 4, 6);
        if (area > 0) {
            g.setStroke(stroke(1.3 * u / k));
            for (var a : map.areas) {
                if (!(a.sect() ? view.sects() : view.cities())) continue;
                int tone = a.sect() ? 0x405e70 : 0x9f4e38;
                g.setColor(color(tone, .12 * area));
                g.fillRect(a.x(), a.z(), a.width(), a.depth());
                g.setColor(color(tone, .72 * area));
                g.drawRect(a.x(), a.z(), a.width(), a.depth());
            }
            for (Dot ring : view.rings()) {
                var circle = new Ellipse2D.Double(ring.x() - 64, ring.z() - 64, 128, 128);
                g.setColor(color(0x343e37, .1 * area));
                g.fill(circle);
                g.setColor(color(0x343e37, .55 * area));
                g.draw(circle);
            }
        }
        g.setTransform(screen);
        peaks(g, map, view, near);

        float outer = (float) ((map.core + 950) * k);
        float inner = (float) ((map.core - 150) / (map.core + 950));
        g.setPaint(new RadialGradientPaint((float) (w / 2.0 - view.x() * k), (float) (h / 2.0 - view.z() * k), outer,
                new float[]{inner, inner + (1 - inner) * .75f, 1},
                new Color[]{color(PAPER, 0), color(PAPER, .86), color(PAPER, 1)}));
        g.setComposite(AlphaComposite.SrcOver);
        g.fillRect(0, 0, w, h);
        g.dispose();
        return image;
    }

    private static double log2(double value) { return Math.log(value) / Math.log(2); }

    private static void waves(Graphics2D g, View view, double core) {
        double u = view.unit(), k = view.scale(), reach = core + 1000, gap = core / 6000;
        var random = new Random(5);
        g.setColor(color(0x78a094, .75));
        g.setStroke(stroke(.8 * u + .2));
        for (double z = -reach; z < reach; z += 560 * gap) for (double x = -reach; x < reach; x += 720 * gap) {
            double px = (x + random.nextDouble() * 420 * gap - view.x()) * k + view.width() / 2.0;
            double py = (z + random.nextDouble() * 300 * gap - view.z()) * k + view.height() / 2.0;
            if (px < -40 * u || px > view.width() + 40 * u || py < -20 * u || py > view.height() + 20 * u) continue;
            g.draw(new CubicCurve2D.Double(px - 14 * u, py, px - 7 * u, py - 6 * u, px - u, py + 6 * u, px + 14 * u, py - u));
        }
    }

    private static void roads(Graphics2D g, AtlasGeometry map, double u, double k, double zoom) {
        double width = Math.clamp(1.5 * u * Math.sqrt(zoom), 1, 6.5 * u), spur = fade(zoom, 1.7, 2.6);
        if (spur > 0) {
            g.setColor(color(0x8a6a3c, spur));
            g.setStroke(zoom < 5 ? dashed(width * .62 / k, 5 * u / k, 4 * u / k) : stroke(width * .62 / k));
            g.draw(map.spurs);
            if (zoom >= 5) {
                g.setColor(color(0xe6d9b8, spur));
                g.setStroke(stroke(Math.max(.4, width * .62 - 1.5 * u) / k));
                g.draw(map.spurs);
            }
        }
        g.setColor(new Color(0x8a6a3c));
        g.setStroke(new BasicStroke((float) (width / k), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(map.trunk);
        if (zoom > 2.6) {
            g.setColor(new Color(0xefe3c4));
            g.setStroke(new BasicStroke((float) (Math.max(.4, width - 1.7 * u) / k), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(map.trunk);
        }
    }

    private static void peaks(Graphics2D g, AtlasGeometry map, View view, double near) {
        double u = view.unit(), k = view.scale(), zoom = view.zoom(), grow = 1 + .17 * log2(zoom);
        for (var peak : map.peaks) {
            if (peak.rank() == 1 && zoom < 2.1 || peak.rank() == 0 && zoom < 4.2) continue;
            double x = (peak.x() - view.x()) * k + view.width() / 2.0, y = (peak.z() - view.z()) * k + view.height() / 2.0;
            if (x < -30 * u || x > view.width() + 30 * u || y < -30 * u || y > view.height() + 30 * u) continue;
            double tall = Math.clamp((peak.height() - 90) / 130, 0, 1), s = (5.2 + 8.5 * tall) * u * grow * (peak.rank() == 2 ? 1 : .8);
            if (view.avoid().stream().anyMatch(dot -> Math.abs(dot.x() - peak.x()) * k < s + 8 * u
                    && Math.abs(dot.z() - peak.z()) * k < s + 7 * u)) continue;
            double alpha = 1 - .35 * near;
            var outline = new Path2D.Double();
            outline.moveTo(x - s * 1.05, y + s * .55);
            outline.quadTo(x - s * .5, y + s * .2, x - s * .12, y - s * .72);
            outline.quadTo(x + s * .05, y - s * .98, x + s * .2, y - s * .66);
            outline.quadTo(x + s * .5, y + s * .05, x + s * 1.12, y + s * .55);
            g.setColor(color(0xe8e7d8, .88 * alpha));
            g.fill(outline);
            g.setColor(color(0x48564c, .8 * alpha));
            g.setStroke(stroke(Math.max(.8, s * .085)));
            g.draw(outline);
            var shade = new Path2D.Double();
            shade.moveTo(x + s * .08, y - s * .8);
            shade.quadTo(x + s * .02, y - s * .2, x + s * .22, y + s * .4);
            shade.quadTo(x + s * .6, y + s * .42, x + s * .95, y + s * .5);
            shade.quadTo(x + s * .45, y, x + s * .2, y - s * .66);
            shade.closePath();
            g.setColor(color(0x54665a, (.2 + .25 * tall) * alpha));
            g.fill(shade);
        }
    }
}
