package com.example.yuanxian.worldplan.wonder;

import com.example.yuanxian.region.runtime.RegionGeometry;
import com.google.gson.JsonObject;

import static com.example.yuanxian.region.runtime.RegionGeometry.noise;
import static com.example.yuanxian.region.runtime.RegionGeometry.smooth;

/**
 * 中州通天之阶的落点。山体、接坡和两圈群系都写进世界规划的地表，后面的地形、官道、矿场和古迹读到的是同一块地。
 */
public final class HeavenStair {
    public static final String ID = "heaven_stair";
    public static final String NAME = "通天之阶";
    public static final String PEAK_BIOME = "yuanxian:heaven_stair";
    public static final String FOOTHILL_BIOME = "yuanxian:heaven_stair_foothills";
    /** 山脚线外的接坡宽度，与施工数据外扩的宽度相同。 */
    public static final int SLOPE = 64;
    /** 山脚线以内这么宽的一圈允许外面的树冠和花草伸进来。 */
    private static final int SOFT_RIM = 8;
    /** 山脚线的地面大多比模型底面高这么多。 */
    private static final int FOOT = 18;
    private static final long ROUGH = 0x5354414952303031L, BROAD = 0x5354414952303032L, FINE = 0x5354414952303033L;

    public record Rules(String region, int siteRadius, int attempts, int clearance, int relief, int alternates,
                        int spacing, String sha256) {
        public Rules {
            if (!sha256.matches("[0-9a-f]{64}")) throw new IllegalArgumentException("通天之阶施工摘要无效");
        }
    }

    public record Position(int x, int y, int z) {}
    public record Arena(String name, Position center, double radius) {}

    private final long seed;
    private final int x, z, baseY, rotation;
    private final HeavenStairModel model;
    private final int minX, minZ, maxX, maxZ;

    HeavenStair(long seed, int x, int z, int baseY, int rotation, HeavenStairModel model) {
        this.seed = seed;
        this.x = x;
        this.z = z;
        this.baseY = baseY;
        this.rotation = rotation;
        this.model = model;
        int[] box = box(model, x, z, rotation);
        minX = box[0];
        minZ = box[1];
        maxX = box[2];
        maxZ = box[3];
    }

    /** 以自然地面中位高定底，山脚线正好落在地面附近。 */
    static HeavenStair at(long seed, int x, int z, int surface, int rotation, HeavenStairModel model) {
        return new HeavenStair(seed, x, z, surface - FOOT, rotation, model);
    }

    static int[] box(HeavenStairModel model, int x, int z, int rotation) {
        int[] a = turn(model.minX, model.minZ, rotation);
        int[] b = turn(model.minX + model.width - 1, model.minZ + model.depth - 1, rotation);
        return new int[]{x + Math.min(a[0], b[0]), z + Math.min(a[1], b[1]), x + Math.max(a[0], b[0]), z + Math.max(a[1], b[1])};
    }

    /** 顺时针转若干个直角，与原版方块旋转的方向一致。 */
    private static int[] turn(int x, int z, int rotation) {
        return switch (rotation & 3) {
            case 1 -> new int[]{-z, x};
            case 2 -> new int[]{-x, -z};
            case 3 -> new int[]{z, -x};
            default -> new int[]{x, z};
        };
    }

    public int x() { return x; }
    public int z() { return z; }
    public int baseY() { return baseY; }
    public int rotation() { return rotation; }
    public int minX() { return minX; }
    public int minZ() { return minZ; }
    public int maxX() { return maxX; }
    public int maxZ() { return maxZ; }
    HeavenStairModel model() { return model; }

    private Position world(int[] local) {
        int[] at = turn(local[0], local[2], rotation);
        return new Position(x + at[0], baseY + local[1], z + at[1]);
    }

    /** 镇口最外一排街面，脚底坐标。 */
    public Position gate() { return world(model.gate); }
    public Position summit() { return world(model.summit); }
    public int outwardX() { return turn(0, -1, rotation)[0]; }
    public int outwardZ() { return turn(0, -1, rotation)[1]; }

    public java.util.List<Arena> arenas() {
        return model.arenas.stream()
                .map(a -> new Arena(a.name(), world(new int[]{a.x(), a.y(), a.z()}), a.radius())).toList();
    }

    int localX(int wx, int wz) { return turn(wx - x, wz - z, -rotation)[0]; }
    int localZ(int wx, int wz) { return turn(wx - x, wz - z, -rotation)[1]; }

    private int field(int wx, int wz) {
        if (wx < minX - model.margin || wx > maxX + model.margin || wz < minZ - model.margin || wz > maxZ + model.margin)
            return -1;
        return model.field(localX(wx, wz), localZ(wx, wz));
    }

    public boolean inside(int wx, int wz) {
        int at = field(wx, wz);
        return at >= 0 && model.edge(at) >= HeavenStairModel.INSIDE;
    }

    public boolean intersects(int x0, int z0, int x1, int z1, int margin) {
        return x0 <= maxX + margin && x1 >= minX - margin && z0 <= maxZ + margin && z1 >= minZ - margin;
    }

    public RegionGeometry.Reservation reservation(int margin) {
        return new RegionGeometry.Reservation(ID, minX - margin, minZ - margin, maxX + margin, maxZ + margin);
    }

    /** 山体内取模型地面，山外一圈由山脚顺坡接到自然地面。坡脚有宽有窄，近山脚处保持原线。 */
    public double height(int wx, int wz, double natural) {
        int at = field(wx, wz);
        if (at < 0) return natural;
        int edge = model.edge(at);
        if (edge == HeavenStairModel.FAR) return natural;
        double ground = baseY + model.ground(at);
        if (edge >= HeavenStairModel.INSIDE) return ground;
        double sway = noise(seed ^ ROUGH, wx / 27.0, wz / 27.0) * 13 + noise(seed ^ FINE, wx / 9.0, wz / 9.0) * 4;
        double distance = edge + sway * smooth(edge / 18.0) * smooth((model.margin - edge) / 18.0);
        return ground + (natural - ground) * smooth(distance / model.margin);
    }

    /** 山体是通天峰，外面不规则的一圈是山麓，再往外沿用中州原有的群系。 */
    public String biome(int wx, int wz) {
        int at = field(wx, wz);
        if (at < 0) return null;
        int edge = model.edge(at);
        if (edge >= HeavenStairModel.INSIDE) return PEAK_BIOME;
        if (edge == HeavenStairModel.FAR) return null;
        double fine = noise(seed ^ FINE, wx / 13.0, wz / 13.0);
        if (edge < 2.5 + fine * 3) return PEAK_BIOME;
        // 三层噪声叠出伸进伸出的山脚林，最窄处只剩十来格，最宽处铺满接坡。
        double reach = 34 + noise(seed ^ BROAD, wx / 74.0, wz / 74.0) * 38 + noise(seed ^ ROUGH, wx / 31.0, wz / 31.0) * 17 + fine * 6;
        return edge < Math.max(8, reach) ? FOOTHILL_BIOME : null;
    }

    /** 山体占用的格子。装饰可以落在山脚一圈没有构件的地面以上。 */
    public boolean reserves(int wx, int y, int wz, boolean decoration) {
        if (wx < minX || wx > maxX || wz < minZ || wz > maxZ) return false;
        int lx = localX(wx, wz), lz = localZ(wx, wz), at = model.field(lx, lz);
        if (at < 0 || model.edge(at) < HeavenStairModel.INSIDE) return false;
        int column = model.column(lx, lz);
        if (y < baseY + model.start(column)) return false;
        return !decoration || y < baseY + model.ground(at) || !soft(at, column);
    }

    boolean soft(int field, int column) {
        return model.edge(field) - HeavenStairModel.INSIDE <= SOFT_RIM && model.end(column) <= model.ground(field) + 1;
    }

    public JsonObject manifest() {
        var json = new JsonObject();
        json.addProperty("x", x);
        json.addProperty("base_y", baseY);
        json.addProperty("z", z);
        json.addProperty("rotation", rotation);
        json.addProperty("template_sha256", model.sha256);
        return json;
    }
}
