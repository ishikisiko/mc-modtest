package com.example.yuanxian.client.entity.beast;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** 世界坐标的双面着色面片；不写深度，保留地形遮挡和火焰内芯。 */
final class FoxArt {
    private static final ResourceLocation LIGHT = ResourceLocation.parse("yuanxian:textures/entity/nine_tailed_fox/light.png");
    // 原版 position_tex_color 会丢弃 alpha 低于 0.1 的片元，细丝和柔光边缘会被整片切掉。
    private static final RenderType EFFECT = RenderType.create("yuanxian_fox_art",
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 131072, false, true,
            RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE).createCompositeState(false));
    private static final RenderType RADIANCE = RenderType.create("yuanxian_fox_radiance",
            DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 32768, false, false,
            RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.RENDERTYPE_EYES_SHADER)
                    .setTextureState(new RenderStateShard.TextureStateShard(LIGHT, true, false))
                    .setTransparencyState(RenderStateShard.LIGHTNING_TRANSPARENCY)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE).createCompositeState(false));

    private record Halo(Vec3 at, Vec3 x, Vec3 y, int tint) {}
    private final List<Halo> lights = new ArrayList<>();

    private final PoseStack.Pose pose;
    private final Vec3 origin;
    private final Vec3 right;
    private final Vec3 up;
    private final Vec3 view;
    private final VertexConsumer vertices;

    FoxArt(PoseStack poses, MultiBufferSource buffers, Vec3 origin, Camera camera) {
        this.pose = poses.last();
        this.origin = origin;
        this.vertices = buffers.getBuffer(EFFECT);
        this.view = direction(camera.getLookVector());
        this.up = direction(camera.getUpVector());
        this.right = view.cross(up).normalize();
    }

    private static Vec3 direction(Vector3f v) { return new Vec3(v.x(), v.y(), v.z()); }

    Vec3 right() { return right; }
    Vec3 up() { return up; }
    Vec3 view() { return view; }

    static double clamp(double v) { return Math.clamp(v, 0, 1); }
    static double smooth(double t, double a, double b) {
        double u = clamp((t - a) / (b - a));
        return u * u * (3 - 2 * u);
    }

    private static int color(int rgb, double opacity) {
        return (int) Math.round(255 * clamp(opacity)) << 24 | (rgb & 0xffffff);
    }

    private void vertex(Vec3 p, int rgba) {
        vertices.addVertex(pose.pose(), (float) (p.x - origin.x), (float) (p.y - origin.y), (float) (p.z - origin.z))
                .setColor(rgba);
    }

    void gradient(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int start, int end, double alphaStart, double alphaEnd) {
        if (alphaStart < .002 && alphaEnd < .002) return;
        int from = color(start, alphaStart), to = color(end, alphaEnd);
        vertex(a, from);
        vertex(b, from);
        vertex(c, to);
        vertex(d, to);
    }

    void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int rgb, double alpha) {
        gradient(a, b, c, d, rgb, rgb, alpha, alpha);
    }

    void tri(Vec3 a, Vec3 b, Vec3 c, int rgb, double alpha) {
        quad(a, b, c, c, rgb, alpha);
    }

    private Vec3 edge(Vec3 direction, double width) {
        Vec3 axis = direction.cross(view);
        if (axis.lengthSqr() < 1.e-10) axis = right;
        return axis.normalize().scale(width * .5);
    }

    void line(Vec3 a, Vec3 b, int rgb, double width, double alpha) {
        if (alpha < .002 || width < .0001 || a.distanceToSqr(b) < 1.e-12) return;
        Vec3 n = edge(b.subtract(a), width);
        quad(a.add(n), a.subtract(n), b.subtract(n), b.add(n), rgb, alpha);
    }

    void line(List<Vec3> points, int rgb, double width, double alpha, double glow) {
        if (points.size() < 2 || alpha < .002 || width <= 0) return;
        if (glow > 0) {
            ribbon(points, rgb, width + glow * 1.55, alpha * .089);
            ribbon(points, rgb, width + glow * .65, alpha * .173);
        }
        ribbon(points, rgb, width, alpha);
    }

    private void ribbon(List<Vec3> points, int rgb, double width, double alpha) {
        Vec3 prev = points.getFirst();
        Vec3 last = edge(points.get(1).subtract(prev), width);
        for (int i = 1; i < points.size(); i++) {
            Vec3 at = points.get(i);
            Vec3 next = edge(points.get(Math.min(i + 1, points.size() - 1)).subtract(prev), width);
            if (last.dot(next) < 0) next = next.scale(-1);
            quad(prev.add(last), prev.subtract(last), at.subtract(next), at.add(next), rgb, alpha);
            prev = at;
            last = next;
        }
    }

    void ring(Vec3 center, double radius, int rgb, double width, double alpha, double glow) {
        if (radius <= 0 || alpha < .002) return;
        var points = new ArrayList<Vec3>(65);
        for (int i = 0; i <= 64; i++) {
            double a = Math.PI * i / 32;
            points.add(center.add(radius * Math.cos(a), 0, radius * Math.sin(a)));
        }
        line(points, rgb, width, alpha, glow);
    }

    private void halo(Vec3 at, Vec3 x, Vec3 y, int rgb, double alpha) {
        lights.add(new Halo(at, x, y, color(rgb, alpha)));
    }

    /** 在所有三维面片之后一次性提交叠加光，切换图层时不拆散火舌和半透明光带。 */
    void drawLights(MultiBufferSource buffers) {
        if (lights.isEmpty()) return;
        VertexConsumer out = buffers.getBuffer(RADIANCE);
        for (var halo : lights) {
            Vec3 left = halo.at.subtract(halo.x), right = halo.at.add(halo.x);
            litVertex(out, left.subtract(halo.y), 0, 0, halo.tint);
            litVertex(out, right.subtract(halo.y), 1, 0, halo.tint);
            litVertex(out, right.add(halo.y), 1, 1, halo.tint);
            litVertex(out, left.add(halo.y), 0, 1, halo.tint);
        }
    }

    private void litVertex(VertexConsumer out, Vec3 point, float u, float v, int tint) {
        Vec3 p = point.subtract(origin);
        out.addVertex(pose.pose(), (float) p.x, (float) p.y, (float) p.z)
                .setColor(tint).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
    }

    void glow(Vec3 at, double radius, int rgb, double alpha) {
        if (radius > 0 && alpha >= .002) halo(at, right.scale(radius), up.scale(radius), rgb, alpha);
    }

    void pool(Vec3 at, double radius, int rgb, double alpha) {
        halo(at.add(0, .028, 0), new Vec3(radius, 0, 0), new Vec3(0, 0, radius), rgb, alpha);
    }

    void flash(Vec3 at, double age, double radius, int rgb) {
        if (age < 0 || age >= 1) return;
        double gain = (1 - age) * (1 - age);
        glow(at, radius * .82, rgb, gain * .68);
        glow(at, radius * .41, 0xfff5e1, gain);
        for (int i = 0; i < 17; i++) {
            double angle = i * 2.399963;
            double y = 1 - (2 * i + 1) / 17.0;
            double r = Math.sqrt(1 - y * y);
            Vec3 d = new Vec3(r * Math.cos(angle), y, r * Math.sin(angle));
            Vec3 p = at.add(d.scale(radius * (.65 + .46 * Math.sin(i * 7.21)) * (1.08 - gain)));
            line(p, p.add(d.scale(radius * (.045 + .24 * gain))), i % 3 == 0 ? 0xfff1db : rgb,
                    radius * (i % 3 == 0 ? .023 : .013), 1 - age);
        }
    }
}
