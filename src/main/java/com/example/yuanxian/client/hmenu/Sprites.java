package com.example.yuanxian.client.hmenu;

import com.example.yuanxian.resources.BuiltinResources;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;
import java.awt.font.LineMetrics;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.client.renderer.texture.DynamicTexture;

/** 文字、图标和圆角都按屏幕像素现画现存，任何窗口大小下都清楚。只在渲染线程使用。 */
final class Sprites {
    record Sprite(int texture, float u0, float v0, float u1, float v1, int width, int height) { }
    /** 一个字形。x、y 是从笔位到图块左上角的偏移。 */
    record Glyph(Sprite sprite, int x, int y, float advance) { }

    private record GlyphKey(boolean title, int size, int code) { }
    private record IconKey(String name, int size, int color) { }
    private record RoundKey(int radius, int line) { }

    private static final int SIDE = 2048, GAP = 2;

    private static final class Page {
        final DynamicTexture texture = new DynamicTexture(SIDE, SIDE, true);
        int x = GAP, y = GAP, row;

        Page() { texture.setFilter(true, false); }
    }

    private static final FontRenderContext CONTEXT = new FontRenderContext(null, true, true);
    private static final java.awt.Font[] FONTS = {load("menu_text.ttf"), load("menu_title.ttf")};
    private static final java.awt.Font SPARE = new java.awt.Font(java.awt.Font.SANS_SERIF, java.awt.Font.PLAIN, 1);
    private static final Map<Integer, LineMetrics> METRICS = new HashMap<>();
    private static final Map<Object, Sprite> SPRITES = new HashMap<>();
    private static final Map<GlyphKey, Glyph> GLYPHS = new HashMap<>();
    private static final List<Page> PAGES = new ArrayList<>();
    private static Sprite white;

    private Sprites() { }

    private static java.awt.Font load(String name) {
        try (var in = BuiltinResources.open("assets/yuanxian/font/" + name)) {
            if (in == null) throw new IOException("缺少 " + name);
            return java.awt.Font.createFont(java.awt.Font.TRUETYPE_FONT, in);
        } catch (IOException | java.awt.FontFormatException failure) {
            throw new IllegalStateException("菜单字体读取失败", failure);
        }
    }

    /** 每帧开始时调用。窗口反复缩放会攒下许多尺寸，满了就重来。 */
    static void trim() { if (PAGES.size() > 3) clear(); }

    static void clear() {
        for (var page : PAGES) page.texture.close();
        PAGES.clear();
        SPRITES.clear();
        GLYPHS.clear();
        white = null;
    }

    static Sprite white() {
        if (white == null) {
            var image = new BufferedImage(4, 4, BufferedImage.TYPE_INT_ARGB);
            for (int i = 0; i < 16; i++) image.setRGB(i & 3, i >> 2, -1);
            var s = put(image);
            float inset = 1f / SIDE;
            white = new Sprite(s.texture, s.u0 + inset, s.v0 + inset, s.u1 - inset, s.v1 - inset, 1, 1);
        }
        return white;
    }

    static Sprite get(Object key, Supplier<BufferedImage> paint) {
        var found = SPRITES.get(key);
        if (found == null) SPRITES.put(key, found = put(paint.get()));
        return found;
    }

    /** color 为零时用图标自己的颜色。 */
    static Sprite icon(String name, int size, int color) {
        return get(new IconKey(name, size, color), () -> Glyphs.flat(name, size, color == 0 ? null : new Color(color)));
    }

    /** 圆角用的整圆。line 为零是实心，否则是线宽。 */
    static Sprite round(int radius, int line) {
        return get(new RoundKey(radius, line), () -> {
            var image = new BufferedImage(radius * 2, radius * 2, BufferedImage.TYPE_INT_ARGB);
            var g = brush(image);
            g.setColor(Color.WHITE);
            if (line == 0) g.fill(Draw.circle(radius, radius, radius));
            else {
                g.setStroke(new BasicStroke(line));
                g.draw(Draw.circle(radius, radius, radius - line / 2.0));
            }
            g.dispose();
            return image;
        });
    }

    static Graphics2D brush(BufferedImage image) {
        var g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        return g;
    }

    private static java.awt.Font font(boolean title, int code) {
        var font = FONTS[title ? 1 : 0];
        if (font.canDisplay(code)) return font;
        return FONTS[title ? 0 : 1].canDisplay(code) ? FONTS[title ? 0 : 1] : SPARE;
    }

    /** 上升、下降与字号之比。 */
    static float ascent(boolean title) { return metrics(title).getAscent() / 100; }
    static float descent(boolean title) { return metrics(title).getDescent() / 100; }

    private static LineMetrics metrics(boolean title) {
        return METRICS.computeIfAbsent(title ? 1 : 0, i -> FONTS[i].deriveFont(100f).getLineMetrics("国", CONTEXT));
    }

    static Glyph glyph(boolean title, int size, int code) {
        var key = new GlyphKey(title, size, code);
        var found = GLYPHS.get(key);
        if (found != null) return found;
        var vector = font(title, code).deriveFont((float) size).createGlyphVector(CONTEXT, Character.toChars(code));
        float advance = (float) vector.getGlyphPosition(vector.getNumGlyphs()).getX();
        var box = vector.getPixelBounds(CONTEXT, 0, 0);
        Glyph glyph;
        if (box.width <= 0 || box.height <= 0) glyph = new Glyph(null, 0, 0, advance);
        else {
            var image = new BufferedImage(box.width + 2, box.height + 2, BufferedImage.TYPE_INT_ARGB);
            var g = brush(image);
            g.setColor(Color.WHITE);
            g.drawGlyphVector(vector, 1 - box.x, 1 - box.y);
            g.dispose();
            glyph = new Glyph(put(image), box.x - 1, box.y - 1, advance);
        }
        GLYPHS.put(key, glyph);
        return glyph;
    }

    private static Sprite put(BufferedImage image) {
        int w = image.getWidth(), h = image.getHeight();
        var page = PAGES.isEmpty() ? null : PAGES.getLast();
        if (page != null && page.x + w + GAP > SIDE) {
            page.x = GAP;
            page.y += page.row + GAP;
            page.row = 0;
        }
        if (page == null || page.y + h + GAP > SIDE) {
            page = new Page();
            PAGES.add(page);
        }
        copy(image, page.texture.getPixels(), page.x, page.y);
        page.texture.bind();
        page.texture.getPixels().upload(0, page.x, page.y, page.x, page.y, w, h, false, false);
        var out = new Sprite(page.texture.getId(), page.x / (float) SIDE, page.y / (float) SIDE,
                (page.x + w) / (float) SIDE, (page.y + h) / (float) SIDE, w, h);
        page.x += w + GAP;
        page.row = Math.max(page.row, h);
        return out;
    }

    static void copy(BufferedImage from, NativeImage to, int left, int top) {
        int w = from.getWidth(), h = from.getHeight();
        int[] pixels = from.getType() == BufferedImage.TYPE_INT_ARGB ? ((DataBufferInt) from.getRaster().getDataBuffer()).getData()
                : from.getRGB(0, 0, w, h, null, 0, w);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int c = pixels[y * w + x];
            to.setPixelRGBA(left + x, top + y, c & 0xff00ff00 | c >> 16 & 255 | (c & 255) << 16);
        }
    }

    static void bind(int texture) { RenderSystem.setShaderTexture(0, texture); }
}
