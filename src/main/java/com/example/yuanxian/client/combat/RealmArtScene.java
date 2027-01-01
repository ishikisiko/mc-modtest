package com.example.yuanxian.client.combat;

import com.example.yuanxian.combat.art.RealmArtTimeline;
import com.example.yuanxian.resources.AppearanceResources;
import com.google.gson.Gson;
import com.mojang.logging.LogUtils;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.zip.GZIPInputStream;
import net.minecraft.resources.ResourceLocation;

/**
 * 一招的贴图模型、逐拍动作、铺地纹样和声响，由 tools/realm_arts_runtime/scenes 生成。
 * 模型只存一份，每拍只给变换，播放时在两拍之间过渡。
 */
record RealmArtScene(ResourceLocation texture, Shape[] shapes, Part[][] models, Clip[] clips, Actor[] actors,
                     Drape[] drapes, Cues cues) {
    private static final int MAGIC = 0x59584131;
    private static final Map<ResourceLocation, Optional<RealmArtScene>> CACHE = new LinkedHashMap<>();
    /** 贴片四边各外扩一点，盖住相邻面之间的缝。 */
    private static final double SEAM = .0015;
    private static final float INSET = .004F;

    /** LIT 按朝向受光，SOFT 只随世界明暗，BRIGHT 满亮度，GLOW 叠加发光。 */
    enum Kind { LIT, BRIGHT, GLOW, SOFT }

    /** 每个四边形依次存四个顶点、四组贴图坐标和朝外的法线。双面的件不剔除背面。 */
    record Shape(Kind kind, boolean doubled, int quads, float[] points, float[] uvs, float[] normals, float[] bounds) {}
    record Part(int shape, double[] matrix) {}
    record Clip(int first, int count, boolean blend) {}

    record Actor(int phase, int clip, int from, int samples, boolean snap, double snapX, double snapZ, float[][] rows) {
        /** 取某一刻的矩阵、不透明度和片段帧，没有出场时返回 false。 */
        boolean sample(double tick, double[] out) {
            double at = tick - from;
            if (at < 0 || at > samples - 1) return false;
            if (rows.length == 1) {
                for (int i = 0; i < 14; i++) out[i] = rows[0][i];
                out[14] = out[13];
                return true;
            }
            int low = (int) at;
            float[] a = rows[low], b = rows[Math.min(low + 1, samples - 1)];
            double blend = at - low;
            for (int i = 0; i < 13; i++) out[i] = a[i] + (b[i] - a[i]) * blend;
            // 循环的火苗帧号会绕回零，按当前拍取整；可过渡的片段在播放处再细分
            out[13] = a[13];
            out[14] = Math.abs(b[13] - a[13]) < 3 ? a[13] + (b[13] - a[13]) * blend : a[13];
            return true;
        }
    }

    /** 图的右侧朝施法者右手，上边朝前方。mask 按八像素一格记哪里有内容。 */
    record Drape(int phase, Kind kind, int from, float[] u, float[] v, double x, double z, double width, double depth,
                 double yaw, float[] alpha, int columns, int rows, byte[] mask) {
        double alpha(double tick) {
            double at = tick - from;
            if (at < 0 || at > alpha.length - 1) return 0;
            int low = (int) at;
            return alpha[low] + (alpha[Math.min(low + 1, alpha.length - 1)] - alpha[low]) * (at - low);
        }
        boolean covers(double u0, double v0, double u1, double v1) {
            int left = Math.max(0, (int) (u0 * columns)), right = Math.min(columns - 1, (int) (u1 * columns));
            int top = Math.max(0, (int) (v0 * rows)), bottom = Math.min(rows - 1, (int) (v1 * rows));
            for (int y = top; y <= bottom; y++) for (int x = left; x <= right; x++) {
                int bit = y * columns + x;
                if ((mask[bit >> 3] >> (bit & 7) & 1) != 0) return true;
            }
            return false;
        }
    }

    static final class Burst {
        int count;
        int life;
        double speed;
        double up;
        double size;
        double gravity;
        String[] colors;
        boolean glow;
    }
    static final class Cue {
        int tick;
        int until;
        int every;
        int phase;
        String kind;
        double[][] points;
        double[] at;
        int pick;
        int count;
        int life;
        double speed;
        double up;
        double size;
        double gravity;
        double power;
        double reach;
        String[] colors;
        boolean glow;
        boolean snap;
        Object[][] layers;

        Burst burst() {
            var out = new Burst();
            out.count = count;
            out.life = life;
            out.speed = speed;
            out.up = up;
            out.size = size;
            out.gravity = gravity;
            out.colors = colors;
            out.glow = glow;
            return out;
        }
    }
    static final class Hit {
        Burst bits;
        Object[][] layers;
    }
    record Cues(Hit hit, List<Cue> cues) {}

    static void clear() {
        CACHE.clear();
    }

    /** 没有专门场景的招式返回空，仍走原来的几何特效。 */
    static Optional<RealmArtScene> get(RealmArtTimeline art) {
        return CACHE.computeIfAbsent(art.id(), id -> {
            try (var source = AppearanceResources.open("assets/yuanxian/realm_art_fx/" + id.getPath() + ".scene")) {
                if (source == null) return Optional.empty();
                try (var in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(source)))) {
                    return Optional.of(read(in, ResourceLocation.fromNamespaceAndPath("yuanxian",
                            "textures/effect/realm_art/" + id.getPath() + ".png"), art.phases().size()));
                }
            } catch (IOException | RuntimeException failure) {
                LogUtils.getLogger().error("无法读取绝技场景 {}", id, failure);
                return Optional.empty();
            }
        });
    }

    private static RealmArtScene read(DataInputStream in, ResourceLocation texture, int phases) throws IOException {
        if (in.readInt() != MAGIC) throw new IOException("场景文件头不符");
        float width = in.readUnsignedShort(), height = in.readUnsignedShort();
        var shapes = new Shape[in.readUnsignedShort()];
        for (int i = 0; i < shapes.length; i++) shapes[i] = shape(in, width, height);
        var models = new Part[in.readUnsignedShort()][];
        for (int i = 0; i < models.length; i++) {
            models[i] = new Part[in.readUnsignedShort()];
            for (int j = 0; j < models[i].length; j++) {
                int shape = index(in.readUnsignedShort(), shapes.length);
                var matrix = new double[12];
                for (int k = 0; k < 12; k++) matrix[k] = in.readFloat();
                models[i][j] = new Part(shape, matrix);
            }
        }
        var clips = new Clip[in.readUnsignedShort()];
        for (int i = 0; i < clips.length; i++) {
            var clip = clips[i] = new Clip(in.readUnsignedShort(), in.readUnsignedByte(), in.readUnsignedByte() != 0);
            index(clip.first + clip.count - 1, models.length);
            for (int k = 1; clip.blend && k < clip.count; k++)
                if (models[clip.first + k].length != models[clip.first].length) throw new IOException("片段部件数不一致");
        }
        var actors = new Actor[in.readUnsignedShort()];
        for (int i = 0; i < actors.length; i++) {
            int phase = phase(in.readByte(), phases), clip = index(in.readUnsignedShort(), clips.length);
            int from = in.readUnsignedShort(), samples = in.readUnsignedShort(), flags = in.readUnsignedByte();
            double x = in.readFloat(), z = in.readFloat();
            var rows = new float[(flags & 2) != 0 ? 1 : samples][];
            for (int j = 0; j < rows.length; j++) rows[j] = floats(in, 14);
            actors[i] = new Actor(phase, clip, from, samples, (flags & 1) != 0, x, z, rows);
        }
        var drapes = new Drape[in.readUnsignedByte()];
        for (int i = 0; i < drapes.length; i++) {
            int phase = phase(in.readByte(), phases);
            Kind kind = Kind.values()[index(in.readUnsignedByte(), 4)];
            int from = in.readUnsignedShort(), samples = in.readUnsignedShort();
            int u = in.readUnsignedShort(), v = in.readUnsignedShort(), w = in.readUnsignedShort(), h = in.readUnsignedShort();
            float[] place = floats(in, 5), alpha = floats(in, samples);
            int columns = (w + 7) / 8, rows = (h + 7) / 8;
            byte[] mask = in.readNBytes((columns * rows + 7) / 8);
            if (mask.length != (columns * rows + 7) / 8) throw new IOException("铺地纹样不完整");
            drapes[i] = new Drape(phase, kind, from, new float[]{(u + INSET) / width, (u + w - INSET) / width},
                    new float[]{(v + INSET) / height, (v + h - INSET) / height}, place[0], place[1], place[2], place[3], place[4],
                    alpha, columns, rows, mask);
        }
        byte[] text = in.readNBytes(in.readInt());
        if (in.read() != -1) throw new IOException("场景文件末尾有多余数据");
        var cues = new Gson().fromJson(new String(text, StandardCharsets.UTF_8), Cues.class);
        for (var cue : cues.cues) phase(cue.phase, phases);
        return new RealmArtScene(texture, shapes, models, clips, actors, drapes, cues);
    }

    private static Shape shape(DataInputStream in, float width, float height) throws IOException {
        Kind kind = Kind.values()[index(in.readUnsignedByte(), 4)];
        int form = in.readUnsignedByte();
        float[] points, uvs, normals;
        int count;
        if (form == 0) {
            double unit = in.readFloat();
            float[] origin = floats(in, 3);
            int pixels = in.readUnsignedByte();
            count = in.readUnsignedShort();
            points = new float[count * 12];
            uvs = new float[count * 8];
            normals = new float[count * 3];
            int[] r = new int[4];
            for (int q = 0; q < count; q++) {
                int face = in.readUnsignedByte(), n = face >> 1, a = (n + 1) % 3, b = (n + 2) % 3, depth = in.readShort();
                for (int k = 0; k < 4; k++) r[k] = in.readShort();
                float u0 = in.readUnsignedShort(), v0 = in.readUnsignedShort();
                float u1 = u0 + (r[2] - r[0]) * pixels, v1 = v0 + (r[3] - r[1]) * pixels;
                for (int k = 0; k < 4; k++) {
                    boolean far = k == 1 || k == 2, high = k > 1;
                    int at = (q * 4 + k) * 3, uv = (q * 4 + k) * 2;
                    points[at + n] = (float) (origin[n] + depth * unit);
                    points[at + a] = (float) (origin[a] + r[far ? 2 : 0] * unit + (far ? SEAM : -SEAM));
                    points[at + b] = (float) (origin[b] + r[high ? 3 : 1] * unit + (high ? SEAM : -SEAM));
                    uvs[uv] = (far ? u1 - INSET : u0 + INSET) / width;
                    uvs[uv + 1] = (high ? v1 - INSET : v0 + INSET) / height;
                }
                normals[q * 3 + n] = (face & 1) == 0 ? 1 : -1;
            }
        } else {
            count = in.readUnsignedShort();
            points = new float[count * 12];
            uvs = new float[count * 8];
            normals = new float[count * 3];
            for (int q = 0; q < count; q++) {
                for (int k = 0; k < 12; k++) points[q * 12 + k] = in.readFloat();
                for (int k = 0; k < 8; k++) uvs[q * 8 + k] = in.readFloat() / (k % 2 == 0 ? width : height);
                int p = q * 12;
                double ax = points[p + 6] - points[p], ay = points[p + 7] - points[p + 1], az = points[p + 8] - points[p + 2];
                double bx = points[p + 9] - points[p + 3], by = points[p + 10] - points[p + 4], bz = points[p + 11] - points[p + 5];
                double x = ay * bz - az * by, y = az * bx - ax * bz, z = ax * by - ay * bx, size = Math.sqrt(x * x + y * y + z * z);
                if (size < 1e-9) size = 1;
                normals[q * 3] = (float) (x / size);
                normals[q * 3 + 1] = (float) (y / size);
                normals[q * 3 + 2] = (float) (z / size);
            }
        }
        float[] low = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE}, high = {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
        for (int i = 0; i < points.length; i++) {
            low[i % 3] = Math.min(low[i % 3], points[i]);
            high[i % 3] = Math.max(high[i % 3], points[i]);
        }
        return new Shape(kind, form == 2, count, points, uvs, normals, new float[]{low[0], low[1], low[2], high[0], high[1], high[2]});
    }

    private static float[] floats(DataInputStream in, int count) throws IOException {
        var out = new float[count];
        for (int i = 0; i < count; i++) out[i] = in.readFloat();
        return out;
    }

    private static int index(int value, int size) throws IOException {
        if (value < 0 || value >= size) throw new IOException("场景文件引用越界：" + value);
        return value;
    }

    private static int phase(int value, int count) throws IOException {
        if (value < -1 || value >= count) throw new IOException("场景阶段越界：" + value);
        return value;
    }
}
