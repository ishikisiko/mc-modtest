package com.example.yuanxian.client.hmenu;

import com.example.yuanxian.client.hmenu.Sprites.Sprite;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;

/** 设计稿坐标上的即时绘制。文字和图形落在整像素上，物品和立绘照原样放大。 */
final class Ui {
    private static final ByteBufferBuilder BUFFER = new ByteBufferBuilder(1 << 18);

    final GuiGraphics g;
    /** 一个设计稿像素对应的屏幕像素，以及设计稿左上角在屏幕上的位置。 */
    final double scale, left, top;
    final int screenWidth, screenHeight;
    final double gui;
    final Matrix4f matrix;
    private BufferBuilder batch;
    private int texture;
    private int clip;

    Ui(GuiGraphics g, int screenWidth, int screenHeight) {
        this.g = g;
        this.screenWidth = screenWidth;
        this.screenHeight = screenHeight;
        gui = Minecraft.getInstance().getWindow().getGuiScale();
        scale = scale(screenWidth, screenHeight);
        left = (screenWidth - Layers.WIDTH * scale) / 2;
        top = (screenHeight - Layers.HEIGHT * scale) / 2;
        g.pose().pushPose();
        g.pose().scale((float) (1 / gui), (float) (1 / gui), 1);
        matrix = new Matrix4f(g.pose().last().pose());
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
    }

    static double scale(int width, int height) { return Math.min(width / (double) Layers.WIDTH, height / (double) Layers.HEIGHT); }

    void end() {
        flush();
        g.pose().popPose();
        RenderSystem.enableDepthTest();
    }

    double px(double x) { return left + x * scale; }
    double py(double y) { return top + y * scale; }
    int pixels(double size) { return Math.max(1, (int) Math.round(size * scale)); }

    void flush() {
        if (batch == null) return;
        var mesh = batch.build();
        batch = null;
        if (mesh == null) return;
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        Sprites.bind(texture);
        BufferUploader.drawWithShader(mesh);
    }

    private BufferBuilder on(int id) {
        if (batch == null || texture != id) {
            flush();
            texture = id;
            batch = new BufferBuilder(BUFFER, VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        }
        return batch;
    }

    /** 屏幕像素坐标的一块贴图。 */
    void quad(int id, double x0, double y0, double x1, double y1, float u0, float v0, float u1, float v1, int argb) {
        var b = on(id);
        b.addVertex(matrix, (float) x0, (float) y0, 0).setUv(u0, v0).setColor(argb);
        b.addVertex(matrix, (float) x0, (float) y1, 0).setUv(u0, v1).setColor(argb);
        b.addVertex(matrix, (float) x1, (float) y1, 0).setUv(u1, v1).setColor(argb);
        b.addVertex(matrix, (float) x1, (float) y0, 0).setUv(u1, v0).setColor(argb);
    }

    private void rect(double x0, double y0, double x1, double y1, int argb) {
        var w = Sprites.white();
        if (x1 > x0 && y1 > y0) quad(w.texture(), x0, y0, x1, y1, w.u0(), w.v0(), w.u1(), w.v1(), argb);
    }

    void fill(double x, double y, double w, double h, int argb) {
        rect(Math.round(px(x)), Math.round(py(y)), Math.round(px(x + w)), Math.round(py(y + h)), argb);
    }

    void round(double x, double y, double w, double h, double r, int argb) { round(x, y, w, h, r, 0, argb); }

    /** line 为零是实心圆角块，否则是圆角框。 */
    void round(double x, double y, double w, double h, double r, double line, int argb) {
        int x0 = (int) Math.round(px(x)), y0 = (int) Math.round(py(y)), x1 = (int) Math.round(px(x + w)), y1 = (int) Math.round(py(y + h));
        int q = Math.min(pixels(r), Math.min(x1 - x0, y1 - y0) / 2), t = line == 0 ? 0 : pixels(line);
        if (q < 1) return;
        var s = Sprites.round(q, t);
        float um = (s.u0() + s.u1()) / 2, vm = (s.v0() + s.v1()) / 2;
        quad(s.texture(), x0, y0, x0 + q, y0 + q, s.u0(), s.v0(), um, vm, argb);
        quad(s.texture(), x1 - q, y0, x1, y0 + q, um, s.v0(), s.u1(), vm, argb);
        quad(s.texture(), x0, y1 - q, x0 + q, y1, s.u0(), vm, um, s.v1(), argb);
        quad(s.texture(), x1 - q, y1 - q, x1, y1, um, vm, s.u1(), s.v1(), argb);
        if (t == 0) {
            rect(x0 + q, y0, x1 - q, y1, argb);
            rect(x0, y0 + q, x0 + q, y1 - q, argb);
            rect(x1 - q, y0 + q, x1, y1 - q, argb);
        } else {
            rect(x0 + q, y0, x1 - q, y0 + t, argb);
            rect(x0 + q, y1 - t, x1 - q, y1, argb);
            rect(x0, y0 + q, x0 + t, y1 - q, argb);
            rect(x1 - t, y0 + q, x1, y1 - q, argb);
        }
    }

    void circle(double x, double y, double r, int argb) { round(x - r, y - r, 2 * r, 2 * r, r, argb); }
    void ring(double x, double y, double r, double line, int argb) { round(x - r, y - r, 2 * r, 2 * r, r, line, argb); }

    void sprite(Sprite s, double x, double y, int argb) {
        double x0 = Math.round(px(x) - s.width() / 2.0), y0 = Math.round(py(y) - s.height() / 2.0);
        quad(s.texture(), x0, y0, x0 + s.width(), y0 + s.height(), s.u0(), s.v0(), s.u1(), s.v1(), argb);
    }

    /** color 为零时用图标自己的颜色。 */
    void icon(String name, double x, double y, double size, int color, double alpha) {
        if (Glyphs.has(name)) sprite(Sprites.icon(name, pixels(size), color), x, y, (int) Math.round(alpha * 255) << 24 | 0xffffff);
    }

    // 文字

    private int size(double z) { return Math.max(8, (int) Math.round(z * scale)); }

    double measure(String text, double z, boolean title) {
        int size = size(z);
        double w = 0;
        for (int i = 0; i < text.length(); ) {
            int code = text.codePointAt(i);
            w += Sprites.glyph(title, size, code).advance();
            i += Character.charCount(code);
        }
        return w / scale;
    }

    /** x 是左边，baseline 是基线，都用设计稿坐标。 */
    void text(String text, double x, double baseline, double z, boolean title, int argb) { textAt(text, px(x), py(baseline), z, title, argb); }

    private void textAt(String text, double x, double y, double z, boolean title, int argb) {
        int size = size(z);
        double pen = x;
        long base = Math.round(y);
        for (int i = 0; i < text.length(); ) {
            int code = text.codePointAt(i);
            var glyph = Sprites.glyph(title, size, code);
            var s = glyph.sprite();
            if (s != null) {
                double x0 = Math.round(pen) + glyph.x(), y0 = base + glyph.y();
                quad(s.texture(), x0, y0, x0 + s.width(), y0 + s.height(), s.u0(), s.v0(), s.u1(), s.v1(), argb);
            }
            pen += glyph.advance();
            i += Character.charCount(code);
        }
    }

    /** 深色描边，压在花底上也看得清。 */
    void halo(String text, double x, double baseline, double z, boolean title, int argb) {
        double r = Math.max(1, scale * 2);
        for (int i = 0; i < 12; i++) {
            double a = i / 12.0 * Math.PI * 2;
            textAt(text, px(x) + Math.cos(a) * r, py(baseline) + Math.sin(a) * r, z, title, 0x70000000);
        }
        text(text, x, baseline, z, title, argb);
    }

    static double baseline(double middle, double z, boolean title) {
        return middle + (Sprites.ascent(title) - Sprites.descent(title)) / 2 * z;
    }

    private static final String NO_START = "，。、；：！？）》」』】·…%", NO_END = "（《「『【";

    /** 按宽度折行，西文和数字不拆开，标点不放在行首。 */
    /** 从 i 起不能拆开的一段到哪儿为止：西文整词，标点跟着前后的字。 */
    static int word(String text, int i) {
        int end = i + Character.charCount(text.codePointAt(i));
        if (text.charAt(i) < 128 && text.charAt(i) != ' ')
            while (end < text.length() && text.charAt(end) < 128 && text.charAt(end) != ' ' && end - i < 24) end++;
        while (end < text.length() && NO_START.indexOf(text.charAt(end)) >= 0) end++;
        while (end < text.length() && NO_END.indexOf(text.charAt(end - 1)) >= 0) end++;
        return end;
    }

    static boolean trailing(String text) { return !text.isEmpty() && NO_START.indexOf(text.charAt(0)) >= 0; }

    List<String> wrap(String text, double z, boolean title, double width) {
        var out = new ArrayList<String>();
        for (String part : text.split("\n", -1)) {
            var line = new StringBuilder();
            double used = 0;
            int i = 0;
            while (i < part.length()) {
                int end = word(part, i);
                String word = part.substring(i, end);
                double w = measure(word, z, title);
                if (used + w > width && !line.isEmpty()) {
                    out.add(line.toString().stripTrailing());
                    line.setLength(0);
                    used = 0;
                    if (word.isBlank()) {
                        i = end;
                        continue;
                    }
                }
                line.append(word);
                used += w;
                i = end;
            }
            out.add(line.toString());
        }
        return out;
    }

    String fit(String text, double z, boolean title, double width) {
        if (measure(text, z, title) <= width) return text;
        int end = text.length();
        while (end > 1 && measure(text.substring(0, end) + "…", z, title) > width) end = text.offsetByCodePoints(end, -1);
        return text.substring(0, end) + "…";
    }

    // 物品和图片

    void item(ItemStack stack, double x, double y, double size) {
        if (stack.isEmpty()) return;
        flush();
        var pose = g.pose();
        pose.pushPose();
        pose.translate(px(x), py(y), 0);
        float s = (float) (size * scale / 16);
        pose.scale(s, s, s);
        RenderSystem.enableDepthTest();
        g.renderItem(stack, 0, 0);
        g.flush();
        RenderSystem.disableDepthTest();
        pose.popPose();
    }

    int texture(ResourceLocation id) { return Minecraft.getInstance().getTextureManager().getTexture(id).getId(); }

    /** 整张贴图里的一块。 */
    void image(ResourceLocation id, double x, double y, double w, double h, double u0, double v0, double u1, double v1, int argb) {
        quad(texture(id), px(x), py(y), px(x + w), py(y + h), (float) u0, (float) v0, (float) u1, (float) v1, argb);
    }

    /** 裁成圆形的一块贴图。 */
    void disc(int id, double x, double y, double r, double u0, double v0, double u1, double v1) {
        int n = 48;
        double cx = px(x), cy = py(y), q = r * scale, um = (u0 + u1) / 2, vm = (v0 + v1) / 2, uh = (u1 - u0) / 2, vh = (v1 - v0) / 2;
        var b = on(id);
        for (int i = 0; i < n; i++) {
            double a = i * Math.PI * 2 / n, c = (i + 1) * Math.PI * 2 / n;
            double[][] p = {{0, 0}, {Math.cos(c), Math.sin(c)}, {Math.cos(a), Math.sin(a)}, {0, 0}};
            for (double[] d : p) b.addVertex(matrix, (float) (cx + d[0] * q), (float) (cy + d[1] * q), 0)
                    .setUv((float) (um + d[0] * uh), (float) (vm + d[1] * vh)).setColor(-1);
        }
    }

    // 裁切

    void clip(double x, double y, double w, double h) {
        flush();
        int x0 = (int) Math.round(px(x)), y0 = (int) Math.round(py(y)), x1 = (int) Math.round(px(x + w)), y1 = (int) Math.round(py(y + h));
        RenderSystem.enableScissor(x0, screenHeight - y1, Math.max(0, x1 - x0), Math.max(0, y1 - y0));
        clip++;
    }

    void unclip() {
        flush();
        if (--clip == 0) RenderSystem.disableScissor();
    }
}
