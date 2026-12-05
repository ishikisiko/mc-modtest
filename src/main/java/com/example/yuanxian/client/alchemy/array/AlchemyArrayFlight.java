package com.example.yuanxian.client.alchemy.array;

import com.example.yuanxian.client.alchemy.array.AlchemyArrayMesh.Face;
import com.example.yuanxian.client.alchemy.array.AlchemyArrayMesh.Flight;
import com.example.yuanxian.client.alchemy.array.AlchemyArrayMesh.Orbit;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.List;
import net.minecraft.client.renderer.LightTexture;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

final class AlchemyArrayFlight {
    private static final double CIRCLE = Math.PI * 2;
    private static final int SEGMENTS = 38;
    private static final int SIDES = 8;
    private static final int[][] PALETTES = {{0xc65319, 0xed973a, 0xffe09c}, {0x5c4c9a, 0x9587db, 0xe2d9ff}};
    private static final Vector3f UP = new Vector3f(0, 1, 0);

    private record FlightPose(Vector3f center, Vector3f side, Vector3f up, Vector3f forward) {
        Vector3f radial(int i) {
            double a = i * CIRCLE / SIDES;
            return new Vector3f(up).mul((float) (.86 * Math.cos(a))).fma((float) Math.sin(a), side);
        }
    }

    private AlchemyArrayFlight() { }

    static void draw(PoseStack pose, VertexConsumer out, Orbit orbit, Flight model, double seconds, int overlay) {
        int[] palette = PALETTES[orbit.palette()];
        var last = along(orbit, 0, seconds);
        for (int i = 0; i < SEGMENTS; i++) {
            var next = along(orbit, (i + 1.0) / SEGMENTS, seconds);
            for (int j = 0; j < SIDES; j++) {
                ringVertex(pose.last(), out, last, orbit, i, j, 0, palette, overlay);
                ringVertex(pose.last(), out, last, orbit, i, (j + 1) % SIDES, 1, palette, overlay);
                ringVertex(pose.last(), out, next, orbit, i + 1, (j + 1) % SIDES, 2, palette, overlay);
                ringVertex(pose.last(), out, next, orbit, i + 1, j, 3, palette, overlay);
            }
            last = next;
        }
        place(pose, out, model.head(), along(orbit, 0, seconds), (float) orbit.scale(), 0, palette, -1, overlay);
        place(pose, out, model.limbs(), along(orbit, .128, seconds), (float) orbit.scale(), 0, palette, -1, overlay);
        for (int j = 0; j < 13; j++) {
            double u = .047 + j * .049;
            place(pose, out, model.fin(), along(orbit, u, seconds), (float) (orbit.scale() * (1 - .65 * u)),
                    (float) (orbit.scale() * (.149 - .108 * u)), palette, j % 3 == 0 ? 2 : 1, overlay);
        }
    }

    private static Vector3f scan(Orbit orbit, double s, double t) {
        double a = orbit.phase() + orbit.direction() * (t * CIRCLE / orbit.period() - s * orbit.sweep());
        double radius = orbit.radius() + .115 * Math.sin(a * 2.0 + t * .55) + .12 * Math.sin(s * 3.5 + a * .73);
        double y = orbit.height() + .31 * Math.sin(a * 1.55 + t * .60) + orbit.wave() * Math.sin(s * 10.6 - a * 1.4)
                - .22 * s + .13 * Math.sin(s * 18.0 + t * .77);
        return new Vector3f((float) (Math.sin(a) * radius), (float) y, (float) (Math.cos(a) * radius));
    }

    private static FlightPose along(Orbit orbit, double s, double t) {
        var forward = scan(orbit, s - .008, t).sub(scan(orbit, s + .008, t)).normalize();
        var side = new Vector3f(UP).cross(forward).normalize();
        return new FlightPose(scan(orbit, s, t), side, new Vector3f(forward).cross(side).normalize(), forward);
    }

    private static void ringVertex(PoseStack.Pose pose, VertexConsumer out, FlightPose flight, Orbit orbit,
                                   int ring, int side, int corner, int[] palette, int overlay) {
        double f = ring / (double) SEGMENTS;
        float width = (float) ((.026 + .201 * Math.pow(1 - f, .73)) * (1 + .081 * Math.sin(ring * 1.39)) * orbit.scale());
        var normal = flight.radial(side);
        var vertex = new Vector3f(flight.center()).fma(width, normal);
        int shade = side == 0 || side == 1 || side == 7 ? 2 : side < 3 || side > 5 ? 1 : 0;
        if ((ring + side * 2) % 5 == 0 && shade < 2 && side != 4) shade++;
        int color = (204 - (int) (f * f * 111)) << 24 | palette[shade];
        AlchemyArrayRenderer.vertex(pose, out, vertex.x, vertex.y, vertex.z, normal.x, normal.y, normal.z,
                corner, AlchemyArrayRenderer.WHITE_TILE, color, LightTexture.FULL_BRIGHT, overlay);
    }

    private static void place(PoseStack pose, VertexConsumer out, List<Face> faces, FlightPose flight,
                              float scale, float rise, int[] palette, int shade, int overlay) {
        var center = flight.center();
        pose.pushPose();
        pose.translate(center.x + flight.up().x * rise, center.y + flight.up().y * rise, center.z + flight.up().z * rise);
        var basis = new Matrix3f().setColumn(0, flight.side()).setColumn(1, flight.up()).setColumn(2, flight.forward());
        pose.mulPose(new Quaternionf().setFromNormalized(basis));
        pose.scale(scale, scale, scale);
        for (var face : faces) {
            int color = 0xe8000000 | palette[shade < 0 ? face.material() : shade];
            AlchemyArrayRenderer.drawFace(pose.last(), out, face, AlchemyArrayRenderer.WHITE_TILE, color,
                    LightTexture.FULL_BRIGHT, overlay);
        }
        pose.popPose();
    }
}
