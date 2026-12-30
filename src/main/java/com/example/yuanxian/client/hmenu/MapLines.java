package com.example.yuanxian.client.hmenu;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.worldplan.atlas.AtlasRelief;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.slf4j.LoggerFactory;

/** 舆图上的海岸、州界和官道。线形存在显存里，缩放时只改线宽。 */
final class MapLines implements AutoCloseable {
    private static final double[] BORDER = {12, 5, 3, 5}, SOLID = {0, 0, 0, 0};
    private static ShaderInstance shader;
    private static MapLines current;

    static void load(RegisterShadersEvent event) {
        shader = null;
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(), ResourceLocation.fromNamespaceAndPath(YuanxianMod.MOD_ID, "hmenu_line"),
                    DefaultVertexFormat.POSITION_TEX), loaded -> shader = loaded);
        } catch (java.io.IOException failure) {
            LoggerFactory.getLogger(MapLines.class).error("舆图线条的着色器没有装上", failure);
        }
    }

    static void use(AtlasRelief relief) {
        if (current != null) current.close();
        current = relief == null ? null : new MapLines(relief);
    }

    private final VertexBuffer coast, borders, trunk, spurs, ring;

    private MapLines(AtlasRelief relief) {
        coast = upload(relief.coast);
        borders = upload(relief.borders);
        trunk = upload(relief.trunk);
        spurs = upload(relief.spurs);
        ring = upload(ring());
    }

    /** 天圆的边和刻度。 */
    private static List<float[]> ring() {
        var out = new ArrayList<float[]>();
        float[] circle = new float[2 * 361];
        for (int i = 0; i <= 360; i++) {
            circle[2 * i] = (float) (Math.cos(Math.toRadians(i)) * 7230);
            circle[2 * i + 1] = (float) (Math.sin(Math.toRadians(i)) * 7230);
        }
        out.add(circle);
        for (int i = 0; i < 120; i++) {
            double a = i * Math.PI / 60, c = Math.cos(a), s = Math.sin(a), far = i % 5 == 0 ? 7450 : 7330;
            out.add(new float[]{(float) (c * 7260), (float) (s * 7260), (float) (c * far), (float) (s * far)});
        }
        return out;
    }

    private static VertexBuffer upload(List<float[]> lines) {
        int segments = lines.stream().mapToInt(line -> line.length / 2 - 1).sum();
        if (segments == 0) return null;
        try (var bytes = new ByteBufferBuilder(segments * 80)) {
            var b = new BufferBuilder(bytes, VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
            for (float[] p : lines) {
                float along = 0;
                for (int i = 0; i + 3 < p.length; i += 2) {
                    float dx = p[i + 2] - p[i], dz = p[i + 3] - p[i + 1], length = (float) Math.hypot(dx, dz);
                    if (length < 1e-3f) dx = length = 1e-3f;
                    float nx = -dz / length, nz = dx / length;
                    b.addVertex(p[i], p[i + 1], along).setUv(nx, nz);
                    b.addVertex(p[i], p[i + 1], along).setUv(-nx, -nz);
                    along += length;
                    b.addVertex(p[i + 2], p[i + 3], along).setUv(-nx, -nz);
                    b.addVertex(p[i + 2], p[i + 3], along).setUv(nx, nz);
                }
            }
            var buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
            buffer.bind();
            buffer.upload(b.buildOrThrow());
            VertexBuffer.unbind();
            return buffer;
        }
    }

    /** 画在打好光的底图上。x0、y0、w、h 是窗口在设计稿里的范围。 */
    static void draw(Skin skin, Stage.View view, double x0, double y0, double w, double h, int material, double lightX, double lightY) {
        if (shader == null || current == null) return;
        // 两种底板的浮雕高度不同，遮挡判断以各自的底板为基准。
        double surface = Layers.FLAT_HEIGHT + (skin.lacquer() ? 0 : BronzeSkin.MAP_RELIEF);
        set("View", view.x(), view.z(), view.k(), surface / 255);
        set("Frame", x0, y0, w, h);
        shader.safeGetUniform("Centre").set((float) skin.mapX, (float) skin.mapY);
        shader.safeGetUniform("Light").set((float) lightX, (float) lightY);
        set("Clip", skin.map[0], skin.map[1], skin.map[2], skin.map[3]);
        shader.safeGetUniform("Fade").set(skin.lacquer() ? 85f : .01f);
        RenderSystem.setShaderTexture(0, material);
        RenderSystem.enableBlend();
        double wide = Math.min(1.7, Math.sqrt(view.k() / MapPage.K0));
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        line(current.borders, 5 * Math.clamp(wide, 1, 1.3), skin.lacquer() ? "#a3e4e2" : "#b9f5e1",
                .96, AtlasRelief.CORE, BORDER);
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        line(current.coast, 1.7, "#f0cf8c", .75, 7180, SOLID);
        line(current.ring, 1.5, "#f0cf8c", .7, 1e9, SOLID);
        if (view.roads()) {
            line(current.trunk, 2.6 * wide, skin.road, .95, 7180, SOLID);
            line(current.spurs, 1.5 * wide, skin.road, .7, 7180, SOLID);
        }
        VertexBuffer.unbind();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    private static void line(VertexBuffer buffer, double width, String color, double alpha, double reach, double[] dash) {
        if (buffer == null) return;
        int c = Integer.parseInt(color.substring(1), 16);
        set("Colour", (c >> 16 & 255) / 255.0, (c >> 8 & 255) / 255.0, (c & 255) / 255.0, alpha);
        set("Dash", dash[0], dash[1], dash[2], dash[3]);
        shader.safeGetUniform("Width").set((float) width);
        shader.safeGetUniform("Reach").set((float) reach);
        buffer.bind();
        buffer.drawWithShader(RenderSystem.getModelViewMatrix(), RenderSystem.getProjectionMatrix(), shader);
    }

    private static void set(String name, double a, double b, double c, double d) {
        shader.safeGetUniform(name).set((float) a, (float) b, (float) c, (float) d);
    }

    @Override public void close() {
        for (var each : new VertexBuffer[]{coast, borders, trunk, spurs, ring}) if (each != null) each.close();
    }
}
