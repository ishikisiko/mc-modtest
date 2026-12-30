package com.example.yuanxian.worldplan.atlas;

import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 从舆图栅格取出的世界坐标轮廓。放大时按矢量重画，线条不会变糊。 */
public final class AtlasGeometry {
    /** rank 越高，越早在小倍率下出现。 */
    public record Peak(double x, double z, double height, int rank) { }

    private static final int[] RELIEF = {78, 92, 108, 126, 146, 168, 192, 218};
    private static final int[] DEEP = {50, 38};

    public final double radius, core;
    final Path2D coast, borders, trunk, spurs;
    final List<Path2D> deep = new ArrayList<>(), relief = new ArrayList<>();
    final List<AtlasDetail.Area> areas;
    final List<Peak> peaks = new ArrayList<>();
    private final int n;
    private final float[] height;

    public AtlasGeometry(WorldAtlas atlas) {
        n = atlas.resolution();
        radius = atlas.radius();
        core = atlas.coreRadius();
        areas = atlas.detail().areas();
        byte[] cells = atlas.cells();
        float[] raw = new float[n * n];
        if (atlas.detail().heights().isEmpty()) {
            for (int i = 0; i < raw.length; i++) raw[i] = (cells[i] & 128) != 0 ? 50 : 70;
        } else {
            byte[] stored = atlas.detail().heightCells();
            for (int i = 0; i < raw.length; i++) raw[i] = stored[i] & 255;
        }
        height = blur(raw, 1);
        float[] smooth = blur(raw, 3);
        double cell = 2 * radius / (n - 1), unit = cell * cell;
        coast = closed(loops(height, atlas.detail().seaLevel() - .5, unit * 8));
        float[] depth = new float[smooth.length];
        for (int i = 0; i < depth.length; i++) depth[i] = -smooth[i];
        for (int level : DEEP) deep.add(closed(loops(depth, -level, unit * 48)));
        for (int level : RELIEF) relief.add(closed(loops(smooth, level, unit * 18)));
        borders = borders(cells);
        trunk = roads(atlas.detail(), true);
        spurs = roads(atlas.detail(), false);
        findPeaks();
    }

    public double heightAt(double x, double z) {
        int cx = (int) Math.round(Math.clamp((x + radius) / (2 * radius), 0, 1) * (n - 1));
        int cz = (int) Math.round(Math.clamp((z + radius) / (2 * radius), 0, 1) * (n - 1));
        return height[cz * n + cx];
    }

    private double world(double cell) { return -radius + cell * 2 * radius / (n - 1); }

    private float[] blur(float[] from, int times) {
        float[] now = from;
        for (int t = 0; t < times; t++) {
            float[] next = new float[now.length];
            for (int z = 0; z < n; z++) for (int x = 0; x < n; x++) {
                float up = now[Math.max(0, z - 1) * n + x], down = now[Math.min(n - 1, z + 1) * n + x];
                float left = now[z * n + Math.max(0, x - 1)], right = now[z * n + Math.min(n - 1, x + 1)];
                next[z * n + x] = (up + down + left + right + 4 * now[z * n + x]) / 8;
            }
            now = next;
        }
        return now;
    }

    /** 等值线追踪。四周补一圈低值，所以每条线都闭合；返回世界坐标 x、z 交替的数组。 */
    private List<double[]> loops(float[] field, double level, double minimumArea) {
        int m = n + 2;
        float low = Float.MAX_VALUE;
        for (float v : field) low = Math.min(low, v);
        low = (float) Math.min(low, level) - 50;
        float[] f = new float[m * m];
        Arrays.fill(f, low);
        for (int z = 0; z < n; z++) System.arraycopy(field, z * n, f, (z + 1) * m + 1, n);
        // 边编号：格点向右的边为 2i，向下的边为 2i+1。
        int[] next = new int[2 * m * m];
        Arrays.fill(next, -1);
        int[] edges = new int[4];
        boolean[] high = new boolean[4];
        for (int z = 0; z < m - 1; z++) for (int x = 0; x < m - 1; x++) {
            int at = z * m + x;
            high[0] = f[at] > level;
            high[1] = f[at + 1] > level;
            high[2] = f[at + m + 1] > level;
            high[3] = f[at + m] > level;
            if (high[0] == high[1] && high[1] == high[2] && high[2] == high[3]) continue;
            edges[0] = 2 * at;
            edges[1] = 2 * (at + 1) + 1;
            edges[2] = 2 * (at + m);
            edges[3] = 2 * at + 1;
            for (int i = 0; i < 4; i++) {
                if (!high[i] || high[(i + 1) & 3]) continue;
                int j = (i + 1) & 3;
                while (high[j] || !high[(j + 1) & 3]) j = (j + 1) & 3;
                next[edges[i]] = edges[j];
            }
        }
        var result = new ArrayList<double[]>();
        for (int start = 0; start < next.length; start++) {
            if (next[start] < 0) continue;
            var line = new ArrayList<double[]>();
            int edge = start;
            while (next[edge] >= 0) {
                int at = edge / 2, other = (edge & 1) == 0 ? at + 1 : at + m;
                double t = (level - f[at]) / (f[other] - f[at]);
                double x = at % m - 1 + ((edge & 1) == 0 ? t : 0), z = at / m - 1 + ((edge & 1) == 0 ? 0 : t);
                line.add(new double[]{world(x), world(z)});
                int following = next[edge];
                next[edge] = -1;
                edge = following;
            }
            double area = 0;
            for (int i = 0; i < line.size(); i++) {
                double[] a = line.get(i), b = line.get((i + 1) % line.size());
                area += a[0] * b[1] - b[0] * a[1];
            }
            if (line.size() < 4 || Math.abs(area) / 2 < minimumArea) continue;
            result.add(line.stream().flatMapToDouble(Arrays::stream).toArray());
        }
        return result;
    }

    private static Path2D closed(List<double[]> loops) {
        var path = new Path2D.Double(Path2D.WIND_EVEN_ODD);
        for (double[] p : loops) {
            int size = p.length / 2;
            path.moveTo((p[2 * size - 2] + p[0]) / 2, (p[2 * size - 1] + p[1]) / 2);
            for (int i = 0; i < size; i++) {
                int j = (i + 1) % size;
                path.quadTo(p[2 * i], p[2 * i + 1], (p[2 * i] + p[2 * j]) / 2, (p[2 * i + 1] + p[2 * j + 1]) / 2);
            }
            path.closePath();
        }
        return path;
    }

    private static void open(Path2D path, List<double[]> points) {
        if (points.size() < 2) return;
        path.moveTo(points.getFirst()[0], points.getFirst()[1]);
        for (int i = 1; i < points.size() - 1; i++) {
            double[] a = points.get(i), b = points.get(i + 1);
            path.quadTo(a[0], a[1], (a[0] + b[0]) / 2, (a[1] + b[1]) / 2);
        }
        path.lineTo(points.getLast()[0], points.getLast()[1]);
    }

    private static Path2D roads(AtlasDetail detail, boolean trunk) {
        var path = new Path2D.Double();
        for (var road : detail.roads()) {
            if (road.trunk() != trunk) continue;
            var points = new ArrayList<double[]>();
            for (int i = 0; i < road.path().size(); i += 2) points.add(new double[]{road.path().get(i), road.path().get(i + 1)});
            open(path, points);
        }
        return path;
    }

    /** 每条公共边只取一次。用格角连接线段，让三州交界处的各条线共用同一个端点。 */
    private Path2D borders(byte[] cells) {
        var edges = new LinkedHashMap<Integer, List<Integer>>();
        int stride = n + 1;
        for (int z = 0; z < n; z++) for (int x = 0; x < n; x++) {
            int at = z * n + x, id = cells[at] & 127;
            if (id == 0) continue;
            int corner = (z + 1) * stride + x + 1;
            if (x + 1 < n) borderEdge(edges, id, cells[at + 1] & 127, corner - stride, corner);
            if (z + 1 < n) borderEdge(edges, id, cells[at + n] & 127, corner - 1, corner);
        }

        var path = new Path2D.Double();
        // 先从端点和岔口出发，再走完没有端点的闭环。线段用完就从两端删除。
        int[] degree = new int[stride * stride];
        edges.forEach((vertex, adjacent) -> degree[vertex] = adjacent.size());
        for (int start : edges.keySet()) if (degree[start] != 2) traceBorder(path, edges, start, degree);
        for (int start : edges.keySet()) traceBorder(path, edges, start, degree);
        return path;
    }

    private static void borderEdge(Map<Integer, List<Integer>> edges, int id, int other, int a, int b) {
        if (other == 0 || id == other) return;
        edges.computeIfAbsent(a, k -> new ArrayList<>(2)).add(b);
        edges.computeIfAbsent(b, k -> new ArrayList<>(2)).add(a);
    }

    private void traceBorder(Path2D path, Map<Integer, List<Integer>> edges, int start, int[] degree) {
        while (!edges.get(start).isEmpty()) {
            var points = new ArrayList<double[]>();
            int vertex = start;
            points.add(borderPoint(vertex, degree[vertex]));
            do {
                int next = edges.get(vertex).removeLast();
                edges.get(next).remove(Integer.valueOf(vertex));
                vertex = next;
                points.add(borderPoint(vertex, degree[vertex]));
            } while (vertex != start && degree[vertex] == 2);
            // 只平滑折线中段，三岔口与最外侧端点始终固定。
            double[] previous = points.getFirst();
            for (int i = 1; i + 1 < points.size(); i++) {
                double[] here = points.get(i), next = points.get(i + 1);
                points.set(i, new double[]{(previous[0] + 2 * here[0] + next[0]) / 4,
                        (previous[1] + 2 * here[1] + next[1]) / 4});
                previous = here;
            }
            open(path, points);
        }
    }

    private double[] borderPoint(int vertex, int degree) {
        double x = world(vertex % (n + 1) - .5), z = world(vertex / (n + 1) - .5);
        double distance = Math.hypot(x, z);
        if (degree == 1 && distance > 0 && Math.abs(distance - core) <= 2 * radius / (n - 1)) {
            return new double[]{x * core / distance, z * core / distance};
        }
        return new double[]{x, z};
    }

    private void findPeaks() {
        var tops = new ArrayList<double[]>();
        for (int z = 1; z < n - 1; z++) for (int x = 1; x < n - 1; x++) {
            float h = height[z * n + x];
            double wx = world(x), wz = world(z);
            if (h < 96 || Math.hypot(wx, wz) > core + 400 || built(wx, wz)) continue;
            boolean top = true;
            for (int dz = -1; dz <= 1 && top; dz++) for (int dx = -1; dx <= 1; dx++)
                if (height[(z + dz) * n + x + dx] > h) { top = false; break; }
            if (top) tops.add(new double[]{wx, wz, h});
        }
        tops.sort(Comparator.comparingDouble((double[] p) -> p[2]).reversed());
        double unit = core / 6000;
        var kept = spaced(tops, 150 * unit);
        var middle = spaced(kept, 320 * unit);
        var major = spaced(kept, 620 * unit);
        for (double[] p : kept) peaks.add(new Peak(p[0], p[1], p[2], major.contains(p) ? 2 : middle.contains(p) ? 1 : 0));
    }

    private static List<double[]> spaced(List<double[]> from, double gap) {
        var kept = new ArrayList<double[]>();
        for (double[] p : from)
            if (kept.stream().noneMatch(q -> Math.hypot(p[0] - q[0], p[1] - q[1]) < gap)) kept.add(p);
        return kept;
    }

    private boolean built(double x, double z) {
        for (var a : areas) if (x > a.x() - 20 && x < a.x() + a.width() + 20 && z > a.z() - 20 && z < a.z() + a.depth() + 20) return true;
        return false;
    }
}
