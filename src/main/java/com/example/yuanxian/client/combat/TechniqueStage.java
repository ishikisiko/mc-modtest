package com.example.yuanxian.client.combat;

import com.example.yuanxian.combat.art.RealmArtTimeline;
import com.example.yuanxian.cultivation.growth.TechniqueCombatGrowth;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.model.pipeline.VertexConsumerWrapper;
import org.joml.Matrix4f;

/** 预览采用固定斜视角，按整招的覆盖范围取景，镜头不随每次命中改变。 */
final class TechniqueStage {
    private static final float YAW = 70, PITCH = 21;
    private static final double Y = Math.toRadians(YAW), P = Math.toRadians(PITCH);
    private static final Vec3 RIGHT = new Vec3(Math.cos(Y), 0, Math.sin(Y));
    private static final Vec3 UP = new Vec3(Math.sin(Y) * Math.sin(P), Math.cos(P), -Math.cos(Y) * Math.sin(P));
    private static final Vec3 EYE = RIGHT.cross(UP).scale(180);
    private double left = -1.5, right = 1.5, low = -.55, high = 2.5;
    private float actorScale = 1;

    void include(Vec3 point) {
        double x = point.dot(RIGHT), y = point.dot(UP);
        left = Math.min(left, x);
        right = Math.max(right, x);
        low = Math.min(low, y);
        high = Math.max(high, y);
    }

    void area(double z, double radius, double height) {
        include(new Vec3(0, 0, z));
        left = Math.min(left, z * RIGHT.z - radius);
        right = Math.max(right, z * RIGHT.z + radius);
        low = Math.min(low, z * UP.z - Math.sin(P) * radius);
        high = Math.max(high, z * UP.z + Math.sin(P) * radius + Math.cos(P) * height);
    }

    void frame(RealmArtTimeline art, TechniqueCombatGrowth growth) {
        for (var phase : art.phases()) {
            var area = growth.footprint(phase.area());
            for (int i = 0; i <= 24; i++) {
                double t = i / 24.0;
                Vec3 point;
                if (area.form() == RealmArtTimeline.Form.LINE) {
                    double side = (i % 2 == 0 ? -.5 : .5) * area.b();
                    point = area.at(area.a() * t, side);
                } else {
                    double sweep = area.form() == RealmArtTimeline.Form.FAN ? area.b() : 360;
                    double angle = Math.toRadians((t - .5) * sweep);
                    point = area.at(Math.cos(angle) * area.a(), Math.sin(angle) * area.a());
                }
                include(point);
                include(point.add(0, phase.height(), 0));
            }
        }
        for (var position : art.movement()) {
            include(position);
            include(position.add(0, 2, 0));
        }
    }

    void begin(GuiGraphics g, int x, int y, int width, int height, int sky, int ground, int grid) {
        g.enableScissor(x, y, x + width, y + height);
        g.fillGradient(x, y, x + width, y + height, sky, ground);
        g.flush();
        // 长射程招式也要能看清起手。放大人物后，把头顶和剑尖的空间计入取景。
        double actorUnit = Math.min(16, height * .19);
        double available = height - 10;
        float scale = (float) Math.min((width - 20) / (right - left), available / (high - low));
        scale = (float) Math.min(scale, (available - 2.35 * actorUnit) / -low);
        actorScale = Math.clamp((float) (actorUnit / scale), 1, 6);
        double ceiling = Math.max(high, 2.35 * actorScale);
        var poses = g.pose();
        poses.pushPose();
        poses.translate(x + width * .5 - (left + right) * .5 * scale,
                y + height * .5 + (low + ceiling) * .5 * scale, 100);
        poses.scale(scale, -scale, scale);
        poses.mulPose(Axis.XP.rotationDegrees(PITCH));
        poses.mulPose(Axis.YP.rotationDegrees(YAW));
        double step = Math.max(1, Math.ceil(16 / scale));
        double end = Math.max(Math.abs(left), Math.abs(right)) + Math.max(width, height / Math.sin(P)) / scale;
        double line = .26 / scale;
        for (double i = 0; i <= end; i += step) {
            groundLine(g, i, end, line, grid);
            if (i != 0) groundLine(g, -i, end, line, grid);
        }
    }

    private static void groundLine(GuiGraphics g, double i, double end, double line, int color) {
        stroke(g, new Vec3(i, -.05, -end), new Vec3(i, -.05, end), line, color);
        stroke(g, new Vec3(-end, -.05, i), new Vec3(end, -.05, i), line, color);
    }

    void end(GuiGraphics g) {
        g.flush();
        g.pose().popPose();
        g.disableScissor();
    }

    float actorScale() { return actorScale; }

    static void realm(GuiGraphics g, RealmArtTimeline art, double tick, TechniqueCombatGrowth growth) {
        var scene = RealmArtScene.get(art);
        if (scene.isPresent()) {
            RealmArtScenePlayer.preview(g, scene.get(), art, tick, growth, EYE);
            return;
        }
        var mesh = RealmArtMeshes.get(art);
        if (mesh.phases().isEmpty()) return;
        var matrix = g.pose().last().pose();
        realmLayer(g, matrix, art, mesh, tick, growth, true);
        realmLayer(g, matrix, art, mesh, tick, growth, false);
    }

    private static void realmLayer(GuiGraphics g, Matrix4f matrix, RealmArtTimeline art, RealmArtMeshes.Mesh mesh,
                                   double tick, TechniqueCombatGrowth growth, boolean solid) {
        var layer = solid ? CombatRenderTypes.REALM_ART_SOLID : CombatRenderTypes.REALM_ART_GLOW;
        var transformed = new VertexConsumerWrapper(g.bufferSource().getBuffer(layer)) {
            @Override public VertexConsumer addVertex(float x, float y, float z) {
                parent.addVertex(matrix, (float) (x + EYE.x), (float) (y + EYE.y), (float) (z + EYE.z));
                return this;
            }
        };
        int budget = 36000;
        var tracks = art.tracks();
        for (int i = 0; i < tracks.size() && budget > 0; i++) {
            var phase = art.phases().get(tracks.get(i).phase());
            double progress = art.visualProgress(phase, tick);
            if (progress < 0 || progress > 1) continue;
            var area = tracks.get(i).area();
            budget -= ClientRealmArtFx.renderLocalMotion(transformed, mesh.phases().get(i), progress, EYE,
                    RIGHT, UP, 1, budget, solid, area, growth.footprint(area));
        }
        g.bufferSource().endBatch(layer);
    }

    static void ribbons(GuiGraphics g, List<ArtRibbonShape.Quad> mesh, int rgb, double alpha) {
        var vertices = g.bufferSource().getBuffer(CombatRenderTypes.WEAPON_TRAIL_TRANSLUCENT);
        var matrix = g.pose().last().pose();
        int edge = tint(rgb, alpha * .83), core = tint(rgb | 0xb0b0b0, alpha);
        for (var q : mesh) {
            vertex(vertices, matrix, q.a(), edge);
            vertex(vertices, matrix, q.b(), edge);
            vertex(vertices, matrix, q.c(), core);
            vertex(vertices, matrix, q.d(), core);
        }
    }

    private static void vertex(VertexConsumer out, Matrix4f matrix, ArtRibbonShape.Point p, int color) {
        out.addVertex(matrix, (float) p.x(), (float) p.y(), (float) p.z()).setColor(color);
    }

    static void wave(GuiGraphics g, List<SwordQiWaveShape.Quad> mesh) {
        var vertices = g.bufferSource().getBuffer(CombatRenderTypes.WEAPON_TRAIL_TRANSLUCENT);
        var matrix = g.pose().last().pose();
        for (var q : mesh) {
            waveVertex(vertices, matrix, q.a());
            waveVertex(vertices, matrix, q.b());
            waveVertex(vertices, matrix, q.c());
            waveVertex(vertices, matrix, q.d());
        }
    }

    private static void waveVertex(VertexConsumer out, Matrix4f matrix, SwordQiWaveShape.Vertex p) {
        out.addVertex(matrix, (float) p.x(), (float) p.y(), (float) p.z()).setColor(p.red(), p.green(), p.blue(), p.alpha());
    }

    static int tint(int rgb, double opacity) {
        return (int) Math.round(255 * Math.clamp(opacity, 0, 1)) << 24 | rgb & 0xffffff;
    }

    static void ring(GuiGraphics g, double z, double height, double radius, double width, int color) {
        Vec3 from = new Vec3(0, height, z + radius);
        for (int i = 1; i <= 32; i++) {
            double angle = Math.PI * i / 16;
            Vec3 to = new Vec3(Math.sin(angle) * radius, height, z + Math.cos(angle) * radius);
            stroke(g, from, to, width, color);
            from = to;
        }
    }

    static void stroke(GuiGraphics g, Vec3 from, Vec3 to, double width, int color) {
        Vec3 side = to.subtract(from).cross(EYE).normalize().scale(width);
        var out = g.bufferSource().getBuffer(CombatRenderTypes.WEAPON_TRAIL_TRANSLUCENT);
        var matrix = g.pose().last().pose();
        point(out, matrix, from.add(side), color);
        point(out, matrix, to.add(side), color);
        point(out, matrix, to.subtract(side), color);
        point(out, matrix, from.subtract(side), color);
    }

    private static void point(VertexConsumer out, Matrix4f matrix, Vec3 point, int color) {
        out.addVertex(matrix, (float) point.x, (float) point.y, (float) point.z).setColor(color);
    }
}
