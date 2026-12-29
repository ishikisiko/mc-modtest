package com.example.yuanxian.client.immortal;

import static com.example.yuanxian.equipment.immortal.ImmortalMeshData.STRIDE;

import com.example.yuanxian.client.combat.ImmortalArmPoseBridge;
import com.example.yuanxian.client.cultivation.motion.MeditationSurface;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.SortedSet;
import java.util.TreeSet;

/** 把原有的四边形沿水平线切开，供弯折变形取样。切线共用同一组高度，相邻面之间不会裂开。 */
final class ImmortalArmTessellation {
    private static final List<Float> CUTS = cuts();
    private static List<Float> cuts() {
        SortedSet<Float> cuts = new TreeSet<>();
        // 只在肩、肘、腕之间的弯折段加密，间隔半个皮肤像素。
        for (float y = ImmortalArmPoseBridge.SHOULDER_Y; y <= ImmortalArmPoseBridge.WRIST_Y + 1; y += .5f) cuts.add(y);
        for (float y : new float[]{ImmortalArmPoseBridge.ELBOW_Y - 1, ImmortalArmPoseBridge.ELBOW_Y + 1,
                ImmortalArmPoseBridge.WRIST_Y - 1, ImmortalArmPoseBridge.WRIST_Y, ImmortalArmPoseBridge.WRIST_Y + 1}) cuts.add(y);
        return List.copyOf(cuts);
    }

    static float[] split(float[] quads) {
        var out = new FloatArrayList(quads.length * 4);
        for (int at = 0; at < quads.length; at += STRIDE) {
            List<float[]> rest = new ArrayList<>(4);
            for (int k = 3; k < STRIDE; k += 5) rest.add(Arrays.copyOfRange(quads, at + k, at + k + 5));
            for (float y : CUTS) {
                float low = Float.POSITIVE_INFINITY, high = Float.NEGATIVE_INFINITY;
                for (float[] corner : rest) { low = Math.min(low, corner[1]); high = Math.max(high, corner[1]); }
                if (low < y && high > y) {
                    emit(clip(rest, y, true), quads, at, out);
                    rest = clip(rest, y, false);
                }
            }
            emit(rest, quads, at, out);
        }
        return out.toFloatArray();
    }

    /** 打坐时四肢用另一套切线，沿用皮肤那边的细分。 */
    static List<MeditationSurface.Vertex> meditation(float[] quads) {
        List<MeditationSurface.Vertex> triangles = new ArrayList<>();
        for (int at = 0; at < quads.length; at += STRIDE) {
            for (int corner : new int[]{0, 1, 2, 0, 2, 3}) {
                int k = at + 3 + corner * 5;
                triangles.add(new MeditationSurface.Vertex(quads[k], quads[k + 1], quads[k + 2], quads[k + 3], quads[k + 4],
                        quads[at], quads[at + 1], quads[at + 2]));
            }
        }
        return MeditationSurface.tessellate(triangles);
    }

    /** 凸多边形拆成四边形；剩下单个三角形时重复最后一个角。 */
    private static void emit(List<float[]> polygon, float[] source, int normal, FloatArrayList out) {
        for (int i = 1; i < polygon.size() - 1; i += 2) {
            float[] a = polygon.getFirst(), b = polygon.get(i), c = polygon.get(i + 1), d = polygon.get(Math.min(i + 2, polygon.size() - 1));
            if (flat(a, b, c) && flat(a, c, d)) continue;
            out.addElements(out.size(), source, normal, 3);
            for (float[] corner : new float[][]{a, b, c, d}) out.addElements(out.size(), corner);
        }
    }
    private static boolean flat(float[] a, float[] b, float[] c) {
        double ux = b[0] - a[0], uy = b[1] - a[1], uz = b[2] - a[2], vx = c[0] - a[0], vy = c[1] - a[1], vz = c[2] - a[2];
        double x = uy * vz - uz * vy, y = uz * vx - ux * vz, z = ux * vy - uy * vx;
        return x * x + y * y + z * z < 1e-16;
    }
    private static List<float[]> clip(List<float[]> polygon, float y, boolean below) {
        List<float[]> out = new ArrayList<>();
        float[] previous = polygon.getLast();
        boolean before = below ? previous[1] <= y : previous[1] >= y;
        for (float[] current : polygon) {
            boolean inside = below ? current[1] <= y : current[1] >= y;
            if (inside != before) {
                float[] cut = intersection(previous, current, y);
                if (out.isEmpty() || !Arrays.equals(out.getLast(), cut)) out.add(cut);
            }
            if (inside && (out.isEmpty() || !Arrays.equals(out.getLast(), current))) out.add(current);
            previous = current;
            before = inside;
        }
        if (out.size() > 1 && Arrays.equals(out.getFirst(), out.getLast())) out.removeLast();
        return out;
    }
    private static float[] intersection(float[] a, float[] b, float y) {
        // 端点固定从低到高取，相邻面在共用边上得到完全相同的坐标。
        if (a[1] > b[1]) { float[] swap = a; a = b; b = swap; }
        if (y == a[1]) return a;
        if (y == b[1]) return b;
        float t = (y - a[1]) / (b[1] - a[1]);
        float[] cut = new float[5];
        for (int k = 0; k < 5; k++) cut[k] = a[k] + (b[k] - a[k]) * t;
        cut[1] = y;
        return cut;
    }
    private ImmortalArmTessellation() { }
}
