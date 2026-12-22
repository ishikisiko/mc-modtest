package com.example.yuanxian.client.atlas;

import com.example.yuanxian.worldplan.atlas.AtlasGeometry;
import com.example.yuanxian.worldplan.atlas.AtlasIcon;
import com.example.yuanxian.worldplan.atlas.AtlasInkPainter;
import com.example.yuanxian.worldplan.atlas.AtlasInkPainter.View;
import com.example.yuanxian.worldplan.atlas.WorldAtlas;
import com.mojang.blaze3d.platform.NativeImage;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.LoggerFactory;

/** 后台画好一张就换上一张。整幅底图常驻，放大后的当前视野另画一张清晰的。 */
public final class AtlasTextures {
    record Sheet(ResourceLocation id, View view) { }
    private record Painted(NativeImage image, View view, boolean detail) { }

    /** 单张贴图的像素上限，4K 窗口按此降低清晰度。 */
    private static final double MAX_PIXELS = 2_600_000;
    private static final double MARGIN = 1.36;

    private static WorldAtlas source;
    private static CompletableFuture<AtlasGeometry> geometry;
    private static CompletableFuture<Painted> painting;
    private static CompletableFuture<NativeImage> paperPainting;
    private static Sheet base, detail;
    private static ResourceLocation icons, paper;
    private static double paperDensity;
    private static int serial;
    private static boolean failed;

    private AtlasTextures() { }

    static boolean failed() { return failed; }
    static Sheet base() { return base; }
    static Sheet detail() { return detail; }
    static ResourceLocation paper() { return paper; }
    static ResourceLocation icons() { return icons; }
    static AtlasGeometry geometry() {
        return geometry != null && geometry.isDone() && !geometry.isCompletedExceptionally() ? geometry.join() : null;
    }

    /** density 是设计稿一个像素对应的屏幕像素；wanted 的 scale、unit 和宽高由这里填写。 */
    static void update(WorldAtlas atlas, View wanted, double worldScale, double baseScale, double density) {
        if (failed) return;
        try {
            if (icons == null) icons = upload("icons", convert(AtlasIcon.sheet()), false);
            preparePaper(density);
            if (!atlas.equals(source)) {
                source = atlas;
                geometry = CompletableFuture.supplyAsync(() -> new AtlasGeometry(atlas));
                discard();
            }
            if (painting != null && painting.isDone()) {
                var done = painting.join();
                painting = null;
                var sheet = new Sheet(upload("map_" + serial++, done.image(), true), done.view());
                if (done.detail()) {
                    release(detail);
                    detail = sheet;
                } else {
                    release(base);
                    base = sheet;
                }
            }
            if (!geometry.isDone() || painting != null) return;
            var map = geometry.join();
            double side = 2 * (map.core + 1100) * baseScale;
            var whole = view(wanted, 0, 0, baseScale, 1, side, side, density);
            if (base == null || !same(base.view(), whole)) {
                paint(map, whole, false);
                return;
            }
            if (wanted.zoom() < 1.02) return;
            var next = view(wanted, wanted.x(), wanted.z(), worldScale, wanted.zoom(),
                    AtlasInkPainter.MAP_WIDTH * MARGIN, AtlasInkPainter.MAP_HEIGHT * MARGIN, density);
            if (detail == null || !same(detail.view(), next) || !covers(detail.view(), next)) paint(map, next, true);
        } catch (RuntimeException error) {
            failed = true;
            LoggerFactory.getLogger(AtlasTextures.class).error("舆图绘制失败", error);
        }
    }

    private static View view(View wanted, double x, double z, double scale, double zoom, double width, double height, double density) {
        double sharp = density * Math.min(1, Math.sqrt(MAX_PIXELS / (width * height * density * density)));
        return new View(x, z, scale * sharp, sharp, zoom, (int) Math.ceil(width * sharp), (int) Math.ceil(height * sharp),
                wanted.cities(), wanted.sects(), wanted.roads(), wanted.avoid(), wanted.rings());
    }

    private static boolean same(View a, View b) {
        return Math.abs(a.scale() / b.scale() - 1) < .002 && a.width() == b.width() && a.height() == b.height()
                && a.cities() == b.cities() && a.sects() == b.sects() && a.roads() == b.roads()
                && a.avoid().equals(b.avoid()) && a.rings().equals(b.rings());
    }

    /** 平移没有越过多画的边缘时，沿用现有贴图。 */
    private static boolean covers(View drawn, View wanted) {
        double spare = (1 - 1 / MARGIN) / 2;
        return Math.abs(drawn.x() - wanted.x()) * drawn.scale() <= drawn.width() * spare
                && Math.abs(drawn.z() - wanted.z()) * drawn.scale() <= drawn.height() * spare;
    }

    private static void paint(AtlasGeometry map, View view, boolean detailed) {
        painting = CompletableFuture.supplyAsync(() -> new Painted(convert(new AtlasInkPainter().map(map, view)), view, detailed));
    }

    private static void preparePaper(double density) {
        if (paperPainting == null && (paper == null || Math.abs(paperDensity - density) > .001)) {
            paperDensity = density;
            paperPainting = CompletableFuture.supplyAsync(() -> convert(new AtlasInkPainter().paper(density)));
        }
        if (paperPainting == null || !paperPainting.isDone()) return;
        var image = paperPainting.join();
        paperPainting = null;
        if (paper != null) Minecraft.getInstance().getTextureManager().release(paper);
        paper = upload("paper_" + serial++, image, true);
    }

    private static NativeImage convert(BufferedImage source) {
        int width = source.getWidth(), height = source.getHeight();
        int[] pixels = source.getRGB(0, 0, width, height, null, 0, width);
        var image = new NativeImage(width, height, false);
        for (int i = 0; i < pixels.length; i++) {
            int c = pixels[i];
            image.setPixelRGBA(i % width, i / width, c & 0xff00ff00 | c >>> 16 & 255 | (c & 255) << 16);
        }
        return image;
    }

    private static ResourceLocation upload(String name, NativeImage image, boolean smooth) {
        var id = ResourceLocation.fromNamespaceAndPath("yuanxian", "atlas/dynamic/" + name);
        var texture = new DynamicTexture(image);
        texture.setFilter(smooth, false);
        Minecraft.getInstance().getTextureManager().register(id, texture);
        return id;
    }

    private static void release(Sheet sheet) {
        if (sheet != null) Minecraft.getInstance().getTextureManager().release(sheet.id());
    }

    private static void discard() {
        if (painting != null) painting.thenAccept(done -> done.image().close());
        painting = null;
        release(base);
        release(detail);
        base = detail = null;
    }

    public static void clear() {
        discard();
        if (paperPainting != null) paperPainting.thenAccept(NativeImage::close);
        paperPainting = null;
        var manager = Minecraft.getInstance().getTextureManager();
        for (var id : new ResourceLocation[]{icons, paper}) if (id != null) manager.release(id);
        icons = paper = null;
        source = null;
        geometry = null;
        failed = false;
    }

    /** 关闭舆图后释放放大的那张，底图留给下次打开。 */
    static void closed() {
        release(detail);
        detail = null;
    }
}
