package com.example.yuanxian.client.entity.beast;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.phys.Vec3;

/** Small hard-edged strokes in world space. Subtract the entity position before converting to floats. */
final class ArtVoxels {
    static final Vec3 UP = new Vec3(0, 1, 0);
    static final Vec3 X = new Vec3(1, 0, 0);
    static final Vec3 Z = new Vec3(0, 0, 1);
    static final double TURN = 2 * Math.PI;

    record Tint(int deep, int mid, int core) {}
    static final Tint ICE = new Tint(0x1974ab, 0x52d7f4, 0xecffff);
    static final Tint COPPER = new Tint(0xbd4918, 0xffa02e, 0xfff6b1);
    static final Tint FIRE = new Tint(0xb32419, 0xfc5012, 0xffe46e);
    static final Tint JADE = new Tint(0x187c73, 0x52d8b3, 0xd2ffe1);

    private final PoseStack.Pose pose;
    private final VertexConsumer vertices;
    private final Vec3 origin;

    ArtVoxels(PoseStack.Pose pose, VertexConsumer vertices, Vec3 origin) {
        this.pose = pose;
        this.vertices = vertices;
        this.origin = origin;
    }

    private void vertex(Vec3 p, int color, float u, float v) {
        // The emissive entity shader still applies directional lighting. Faces have their
        // own tint below, so use a common lit normal to keep the signal bright from the side.
        vertices.addVertex(pose, (float) p.x, (float) p.y, (float) p.z)
                .setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
    }

    private void face(Vec3 a, Vec3 b, Vec3 c, Vec3 d, Vec3 normal, int rgb, double alpha) {
        double shade = Math.min(1, .85 + normal.y * .15 - normal.x * .05);
        int color = ((int) Math.clamp(alpha * 255, 0, 255) << 24)
                | ((int) (((rgb >> 16) & 255) * shade) << 16)
                | ((int) (((rgb >> 8) & 255) * shade) << 8)
                | (int) ((rgb & 255) * shade);
        vertex(a, color, 0, 0);
        vertex(b, color, 1, 0);
        vertex(c, color, 1, 1);
        vertex(d, color, 0, 1);
    }

    void beam(Vec3 a, Vec3 b, double width, int color, double alpha) {
        if (width <= .0005 || alpha <= .005 || a.distanceToSqr(b) < 1e-9) return;
        Vec3 forward = b.subtract(a).normalize();
        Vec3 side = forward.cross(Math.abs(forward.y) > .98 ? Z : UP).normalize();
        Vec3 up = forward.cross(side);
        Vec3 u = side.scale(width / 2), v = up.scale(width / 2);
        Vec3 p = a.subtract(origin), q = b.subtract(origin);
        Vec3 p0 = p.subtract(u).subtract(v), p1 = p.add(u).subtract(v);
        Vec3 p2 = p.add(u).add(v), p3 = p.subtract(u).add(v);
        Vec3 q0 = q.subtract(u).subtract(v), q1 = q.add(u).subtract(v);
        Vec3 q2 = q.add(u).add(v), q3 = q.subtract(u).add(v);
        face(p0, p3, p2, p1, forward.reverse(), color, alpha);
        face(q0, q1, q2, q3, forward, color, alpha);
        face(p0, p1, q1, q0, up.reverse(), color, alpha);
        face(p2, p3, q3, q2, up, color, alpha);
        face(p1, p2, q2, q1, side, color, alpha);
        face(p3, p0, q0, q3, side.reverse(), color, alpha);
    }

    void cube(Vec3 at, double size, int color, double opacity) {
        beam(at.add(0, -size / 2, 0), at.add(0, size / 2, 0), size, color, opacity);
    }

    void glint(Vec3 at, double scale, Tint c) {
        cube(at, scale, c.mid, 1);
        Vec3[] axes = {X, UP, Z};
        for (var axis : axes) {
            var ray = axis.scale(scale * 1.3);
            beam(at.subtract(ray), at.add(ray), scale * .23, c.core, 1);
        }
        cube(at, scale * 1.65, c.mid, .16);
    }

    void edge(Vec3 from, Vec3 to, double width, Tint c) {
        beam(from, to, width * 1.25, c.mid, .24);
        beam(from, to, width * .48, c.core, 1);
        double lift = width * .37;
        beam(from.add(0, -lift, 0), to.add(0, -lift, 0), width * .28, c.deep, .58);
    }

    static Vec3 radial(Vec3 center, Vec3 u, Vec3 v, double radius, double angle) {
        return center.add(u.scale(Math.cos(angle) * radius)).add(v.scale(Math.sin(angle) * radius));
    }

    void arc(Vec3 center, Vec3 u, Vec3 v, double radius, double start, double angle, double width, Tint c) {
        int count = Math.max(6, (int) Math.ceil(36 * Math.abs(angle) / TURN));
        Vec3 previous = radial(center, u, v, radius, start);
        for (int i = 1; i <= count; i++) {
            Vec3 next = radial(center, u, v, radius, start + i * angle / count);
            double taper = Math.abs(angle) < TURN ? Math.sin(Math.PI * (i - .5) / count) : 1;
            edge(previous, next, width * (.12 + .88 * taper), c);
            previous = next;
        }
    }

    void burst(Vec3 origin, double progress, double length, Tint c) {
        if (progress < 0 || progress >= 1) return;
        for (int i = 0; i < 15; i++) {
            Vec3 direction = new Vec3(Math.cos(i * 2.4), .82 * Math.sin(i * 1.74), Math.sin(i * 2.4)).normalize();
            Vec3 a = origin.add(direction.scale(length * progress));
            beam(a, a.add(direction.scale((1 - progress) * length * .31)), .065 * (1 - progress),
                    i % 3 == 0 ? c.core : c.mid, 1 - progress);
        }
    }
}
