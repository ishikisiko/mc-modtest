package com.example.yuanxian.worldplan.atlas;

import java.awt.Color;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.awt.geom.PathIterator;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;

/**
 * 舆图的立体底图：山体浮雕、近岸和法线，外加海岸、州界和官道的折线。
 *
 * <p>坐标统一换算成图上单位：核心圆半径固定为 {@link #CORE}，一单位等于 {@link #unit} 格。
 */
public final class AtlasRelief {
    public static final int SIZE = 1024;
    /** 贴图边到图心的距离、核心圆半径，图上单位。 */
    public static final double EXTENT = 7400, CORE = 7200;
    private static final int[] LEVELS = {78, 92, 108, 126, 146, 168, 192, 218};

    public final double unit;
    /** 按 ABGR 排：R 高度，G 陆地、近岸与深水，B 和 A 是法线的横纵分量。 */
    public final int[] pixels = new int[SIZE * SIZE];
    public final List<float[]> coast, borders, trunk, spurs;
    private final AtlasGeometry geometry;

    public AtlasRelief(WorldAtlas atlas) {
        geometry = new AtlasGeometry(atlas);
        unit = geometry.core / CORE;
        var shore = withoutBuildings(geometry.coast);
        paint(shore);
        coast = lines(shore);
        borders = lines(geometry.borders);
        trunk = lines(geometry.trunk);
        spurs = lines(geometry.spurs);
    }

    /** 世界坐标处的地面高度。 */
    public double heightAt(double x, double z) { return geometry.heightAt(x, z); }

    /** 城墙和楼台也会在高程图上围出闭合的线，落在城里的不算海岸。 */
    private Path2D withoutBuildings(Path2D from) {
        var out = new Path2D.Double(Path2D.WIND_EVEN_ODD);
        for (var loop : loops(from)) {
            var box = loop.getBounds2D();
            boolean built = geometry.areas.stream().anyMatch(a -> !a.sect() && box.getMinX() > a.x() - 30 && box.getMaxX() < a.x() + a.width() + 30
                    && box.getMinY() > a.z() - 30 && box.getMaxY() < a.z() + a.depth() + 30);
            if (!built) out.append(loop, false);
        }
        return out;
    }

    private static List<Path2D> loops(Path2D from) {
        var out = new ArrayList<Path2D>();
        double[] c = new double[6];
        Path2D now = null;
        for (var it = from.getPathIterator(null); !it.isDone(); it.next()) switch (it.currentSegment(c)) {
            case PathIterator.SEG_MOVETO -> {
                now = new Path2D.Double();
                now.moveTo(c[0], c[1]);
                out.add(now);
            }
            case PathIterator.SEG_LINETO -> now.lineTo(c[0], c[1]);
            case PathIterator.SEG_QUADTO -> now.quadTo(c[0], c[1], c[2], c[3]);
            case PathIterator.SEG_CUBICTO -> now.curveTo(c[0], c[1], c[2], c[3], c[4], c[5]);
            default -> now.closePath();
        }
        return out;
    }

    private List<float[]> lines(Path2D from) {
        var out = new ArrayList<float[]>();
        double[] c = new double[6];
        var points = new ArrayList<float[]>();
        for (var it = from.getPathIterator(AffineTransform.getScaleInstance(1 / unit, 1 / unit), 2.2); !it.isDone(); it.next()) {
            int kind = it.currentSegment(c);
            if (kind == PathIterator.SEG_MOVETO) flush(points, out);
            if (kind == PathIterator.SEG_CLOSE) {
                if (!points.isEmpty()) points.add(points.getFirst());
            } else points.add(new float[]{(float) c[0], (float) c[1]});
        }
        flush(points, out);
        return List.copyOf(out);
    }

    private static void flush(List<float[]> points, List<float[]> out) {
        if (points.size() > 1) {
            float[] line = new float[points.size() * 2];
            for (int i = 0; i < points.size(); i++) System.arraycopy(points.get(i), 0, line, i * 2, 2);
            out.add(line);
        }
        points.clear();
    }

    // 浮雕

    private double grid(double world) { return (world / unit + EXTENT) / (2 * EXTENT) * SIZE; }

    private float[] fill(Path2D shape) {
        var image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_BYTE_GRAY);
        var g = image.createGraphics();
        g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
        double s = SIZE / (2 * EXTENT * unit);
        g.setTransform(new AffineTransform(s, 0, 0, s, SIZE / 2.0, SIZE / 2.0));
        g.setColor(Color.WHITE);
        g.fill(shape);
        g.dispose();
        byte[] data = ((DataBufferByte) image.getRaster().getDataBuffer()).getData();
        float[] out = new float[data.length];
        for (int i = 0; i < out.length; i++) out[i] = (data[i] & 255) / 255f;
        return out;
    }

    /** 三遍方框模糊，接近标准差为 sigma 的高斯。 */
    private static float[] blur(float[] from, double sigma) {
        int r = Math.max(1, (int) Math.round((Math.sqrt(4 * sigma * sigma + 1) - 1) / 2));
        float[] a = from.clone(), b = new float[from.length];
        for (int pass = 0; pass < 3; pass++) {
            float[] in = a, out = b;
            IntStream.range(0, SIZE).parallel().forEach(y -> box(in, out, y * SIZE, 1, r));
            IntStream.range(0, SIZE).parallel().forEach(x -> box(out, in, x, SIZE, r));
        }
        return a;
    }

    private static void box(float[] in, float[] out, int start, int step, int r) {
        double sum = 0;
        for (int i = -r; i <= r; i++) sum += in[start + Math.clamp(i, 0, SIZE - 1) * step];
        for (int i = 0; i < SIZE; i++) {
            out[start + i * step] = (float) (sum / (2 * r + 1));
            sum += in[start + Math.min(SIZE - 1, i + r + 1) * step] - in[start + Math.max(0, i - r) * step];
        }
    }

    private void paint(Path2D shore) {
        float[] land = fill(shore), lift = new float[SIZE * SIZE];
        int below = 63;
        for (int i = 0; i < LEVELS.length; i++) {
            float[] step = blur(fill(geometry.relief.get(i)), 9);
            float rise = (LEVELS[i] - below) / 155f;
            for (int at = 0; at < lift.length; at++) lift[at] += rise * step[at];
            below = LEVELS[i];
        }
        float[] warpX = new float[SIZE * SIZE], warpY = new float[SIZE * SIZE];
        var noise = new Noise[24];
        for (int i = 0; i < noise.length; i++) noise[i] = new Noise(1201 + i * 97L);
        each((x, y, at) -> {
            warpX[at] = (float) (x + 26 * billow(noise, 0, x, y, 70, 3));
            warpY[at] = (float) (y + 26 * billow(noise, 3, x, y, 70, 3));
        });
        float[] peaks = peaks(warpX, warpY), high = new float[SIZE * SIZE];
        each((x, y, at) -> {
            double ridge = ridges(noise, warpX[at], warpY[at]), h = lift[at], p = peaks[at], m = Math.clamp(h * 1.2 + p * 1.5 - .05, 0, 1);
            high[at] = (float) (.07 + .20 * h + .55 * p * (.35 + ridge) + .40 * m * ridge * (.4 + h) + .05 * (billow(noise, 14, x, y, 34, 4) + .3));
        });
        float[] soft = blur(land, 2), near = blur(land, 5);
        double top = top(high);
        for (int at = 0; at < high.length; at++) high[at] = (float) Math.clamp(high[at] * (.20 + .80 * soft[at]) / top, 0, 1);
        each((x, y, at) -> {
            int l = at - (x > 0 ? 1 : 0), r = at + (x < SIZE - 1 ? 1 : 0), u = at - (y > 0 ? SIZE : 0), d = at + (y < SIZE - 1 ? SIZE : 0);
            // 近岸逐渐变浅，着色器按这一档画浅水和海岸。
            double ground = land[at] > .5 ? 1 : .2 * Math.min(1, near[at] / .06) + .48 * Math.min(1, near[at] * 1.6);
            pixels[at] = pack((high[r] - high[l]) * SLOPE) << 16 | pack((high[d] - high[u]) * SLOPE) << 24 | (int) Math.round(ground * 255) << 8 | Math.round(high[at] * 255);
        });
    }

    private static final double SLOPE = 4.1;

    private static int pack(double slope) { return (int) Math.round(Math.clamp(slope * .5 + .5, 0, 1) * 255); }

    private interface Cell { void at(int x, int y, int at); }

    private static void each(Cell cell) {
        IntStream.range(0, SIZE).parallel().forEach(y -> {
            for (int x = 0; x < SIZE; x++) cell.at(x, y, y * SIZE + x);
        });
    }

    /** 圆内最高的千分之一不计，免得一座孤峰压平其余的山。 */
    private static double top(float[] high) {
        int[] count = new int[4096];
        int total = 0;
        for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) if (Math.hypot(x - SIZE / 2.0, y - SIZE / 2.0) < SIZE * .48) {
            count[(int) Math.clamp(high[y * SIZE + x] * 1024, 0, 4095)]++;
            total++;
        }
        int left = total / 1000;
        for (int i = 4095; i > 0; i--) if ((left -= count[i]) < 0) return i / 1024.0;
        return 1;
    }

    private float[] peaks(float[] warpX, float[] warpY) {
        float[] out = new float[SIZE * SIZE];
        for (var peak : geometry.peaks) {
            double r = new double[]{15, 20, 28}[peak.rank()] * (.75 + peak.height() / 420), px = grid(peak.x()), pz = grid(peak.z());
            int reach = (int) (r * 3.4), centre = Math.clamp((int) pz, 0, SIZE - 1) * SIZE + Math.clamp((int) px, 0, SIZE - 1);
            double fall = (peak.height() - 70) / 180 * new double[]{.6, .85, 1.1}[peak.rank()];
            for (int y = Math.max(0, (int) pz - reach); y < Math.min(SIZE, pz + reach); y++) for (int x = Math.max(0, (int) px - reach); x < Math.min(SIZE, px + reach); x++) {
                int at = y * SIZE + x;
                double q = Math.hypot(warpX[at] - warpX[centre], warpY[at] - warpY[centre]) / r;
                double c = Math.exp(-q * 1.55) * fall * Math.clamp((3 - Math.hypot(x - px, y - pz) / r) / .8, 0, 1);
                out[at] = (float) Math.sqrt(out[at] * out[at] + c * c);
            }
        }
        return out;
    }

    // 噪声

    private static double billow(Noise[] noise, int first, double x, double y, double scale, int octaves) {
        double sum = 0, a = .5;
        for (int k = 0; k < octaves; k++) {
            double angle = .7 * k + .4, c = Math.cos(angle), s = Math.sin(angle), u = x / scale, v = y / scale;
            sum += a * noise[first + k].at(u * c - v * s + 50, u * s + v * c + 50);
            scale /= 2.03;
            a *= .5;
        }
        return sum;
    }

    private static double ridges(Noise[] noise, double x, double y) {
        double sum = 0, a = .55, weight = 1, scale = 58;
        for (int k = 0; k < 6; k++) {
            double angle = .9 * k + .3, c = Math.cos(angle), s = Math.sin(angle), u = x / scale, v = y / scale;
            double n = Math.clamp(1 - Math.abs(noise[6 + k].at(u * c - v * s + 90, u * s + v * c + 90)) * 1.9, 0, 1);
            n = n * n * weight;
            weight = Math.clamp(n * 1.7, 0, 1);
            sum += a * n;
            a *= .5;
            scale /= 2.1;
        }
        return sum;
    }

    /** 平滑梯度噪声，值域约在正负一之间。 */
    private static final class Noise {
        private final float[] cos = new float[65536], sin = new float[65536];

        Noise(long seed) {
            var random = new Random(seed);
            for (int i = 0; i < cos.length; i++) {
                double a = random.nextDouble() * Math.PI * 2;
                cos[i] = (float) Math.cos(a);
                sin[i] = (float) Math.sin(a);
            }
        }

        private double corner(int x, int y, double u, double v) {
            int i = (y & 255) << 8 | x & 255;
            return cos[i] * u + sin[i] * v;
        }

        double at(double x, double y) {
            int x0 = (int) Math.floor(x), y0 = (int) Math.floor(y);
            double u = x - x0, v = y - y0, fu = u * u * u * (u * (u * 6 - 15) + 10), fv = v * v * v * (v * (v * 6 - 15) + 10);
            double top = corner(x0, y0, u, v) * (1 - fu) + corner(x0 + 1, y0, u - 1, v) * fu;
            double low = corner(x0, y0 + 1, u, v - 1) * (1 - fu) + corner(x0 + 1, y0 + 1, u - 1, v - 1) * fu;
            return (top * (1 - fv) + low * fv) * 1.4;
        }
    }
}
