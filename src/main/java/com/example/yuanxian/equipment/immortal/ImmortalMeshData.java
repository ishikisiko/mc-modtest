package com.example.yuanxian.equipment.immortal;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.Reader;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import javax.annotation.Nullable;

/** 一套护甲的穿戴外观，由 {@code tools/worn_armor} 导出。这里只有数据，没有客户端类型。 */
public record ImmortalMeshData(String setId, int level, String texture, @Nullable String lightTexture, int sprites,
        List<Emit> emits, List<Surface> surfaces) {
    /** 每个四边形的数值个数：法线 3 个，四个角各为 x、y、z、u、v。坐标是骨骼局部的模型像素。 */
    public static final int STRIDE = 23;
    public static final Set<String> SKIRTS = Set.of("skirt_front", "skirt_front_l", "skirt_front_r", "skirt_back");
    private static final Map<String, Set<String>> BONES = Map.of(
            "head", Set.of("head"),
            "chest", Set.of("body", "right_arm", "left_arm", "skirt_front", "skirt_front_l", "skirt_front_r", "skirt_back"),
            "legs", Set.of("body", "right_leg", "left_leg", "skirt_front", "skirt_front_l", "skirt_front_r", "skirt_back"),
            "feet", Set.of("right_leg", "left_leg"));
    private static final int MAX_QUADS = 12_000;

    public enum Material { CLOTH, GLOW, GLASS }
    public enum MoveKind { SWAY, BOB, SPIN, GROW }
    public record Vec3(float x, float y, float z) { }
    public record Move(MoveKind kind, char axis, Vec3 pivot, float angle, Vec3 lift, float period, float offset, float walk) { }
    /** 覆盖层的明灭：周期、相位、最暗、最亮、峰值的尖锐程度。 */
    public record Light(float period, float offset, float min, float max, float power) {
        public float at(double seconds) {
            double wave = .5 + .5 * Math.cos(2 * Math.PI * (seconds / period - offset));
            return (float) (min + (max - min) * Math.pow(wave, power));
        }
    }
    public record Emit(String slot, String bone, int sprite, int count, Vec3 from, Vec3 to, Vec3 velocity, float life,
            float every, float size, float opacity, float wobble, float wobbleRate, float spin, boolean walk, float fade) { }
    /** {@code profile} 为 both、standard 或 slim；带 {@code light} 的面取自发光贴图，盖在同位置的底面上。 */
    public record Surface(String slot, String bone, String profile, Material material, List<Move> moves,
            @Nullable Light light, float[] quads) {
        public boolean fits(boolean slim) { return !profile.equals(slim ? "standard" : "slim"); }
    }

    public static ImmortalMeshData parse(Reader reader) {
        try {
            return read(JsonParser.parseReader(reader).getAsJsonObject());
        } catch (IllegalArgumentException error) {
            throw error;
        } catch (RuntimeException error) {
            throw new IllegalArgumentException("护甲网格格式错误", error);
        }
    }

    private static ImmortalMeshData read(JsonObject root) {
        require(integer(root, "version", 2, 2) == 2, "版本");
        String id = root.get("set_id").getAsString();
        require(id.matches("[a-z][a-z0-9_]*"), "套装编号");
        String texture = texture(root, "texture"), lights = root.has("light_texture") ? texture(root, "light_texture") : null;
        int sprites = integer(root, "sprites", 1, 256);
        List<Move> moves = list(root, "moves", 256, ImmortalMeshData::move);
        List<Light> strengths = list(root, "lights", 256, ImmortalMeshData::light);
        List<Emit> emits = list(root, "emits", 64, row -> emit(row, sprites));
        int[] total = {0};
        List<Surface> surfaces = list(root, "surfaces", 1024, row -> {
            Surface surface = surface(row, moves, strengths);
            require(surface.light() == null || lights != null, "发光层缺少贴图");
            total[0] += surface.quads().length / STRIDE;
            return surface;
        });
        require(!surfaces.isEmpty() && total[0] <= MAX_QUADS, "面数");
        for (String slot : BONES.keySet()) for (boolean slim : new boolean[]{false, true}) {
            require(surfaces.stream().anyMatch(s -> s.slot().equals(slot) && s.light() == null && s.fits(slim)), "缺少部位 " + slot);
        }
        return new ImmortalMeshData(id, integer(root, "level", 0, 5), texture, lights, sprites, emits, surfaces);
    }

    private static Move move(JsonObject row) {
        String axis = row.get("axis").getAsString();
        require(axis.matches("[xyz]"), "转轴");
        return new Move(MoveKind.valueOf(row.get("kind").getAsString().toUpperCase(java.util.Locale.ROOT)), axis.charAt(0),
                vector(row, "pivot"), number(row, "angle", -720, 720), vector(row, "lift"), number(row, "period", .1f, 600),
                number(row, "offset", -16, 16), number(row, "walk", 0, 90));
    }

    private static Light light(JsonObject row) {
        return new Light(number(row, "period", .1f, 600), number(row, "offset", -16, 16), number(row, "min", 0, 1),
                number(row, "max", 0, 1), number(row, "power", .1f, 16));
    }

    private static Emit emit(JsonObject row, int sprites) {
        // 骨骼在这里只是定位点，例如斗笠檐下的雨跟着身体竖直落下，不随低头倾斜。
        String slot = row.get("slot").getAsString(), bone = row.get("bone").getAsString();
        require(BONES.containsKey(slot) && BONES.values().stream().anyMatch(b -> b.contains(bone)), "飘散物的部位 " + slot + "/" + bone);
        var wobble = row.getAsJsonArray("wobble");
        require(wobble.size() == 2, "摆幅");
        return new Emit(slot, bone, integer(row, "sprite", 0, sprites - 1), integer(row, "count", 1, 64),
                vector(row, "from"), vector(row, "to"), vector(row, "velocity"), number(row, "life", .05f, 60),
                number(row, "every", .05f, 600), number(row, "size", .01f, 8), number(row, "opacity", 0, 1),
                number(wobble.get(0), -16, 16), number(wobble.get(1), -16, 16), number(row, "spin", -3600, 3600),
                row.get("walk").getAsBoolean(), number(row, "fade", .001f, 1));
    }

    private static Surface surface(JsonObject row, List<Move> moves, List<Light> lights) {
        String slot = row.get("slot").getAsString(), profile = row.get("profile").getAsString();
        require(Set.of("both", "standard", "slim").contains(profile), "体型 " + profile);
        List<Move> own = new ArrayList<>();
        for (var index : row.getAsJsonArray("moves")) own.add(moves.get(index.getAsInt()));
        JsonArray quads = row.getAsJsonArray("quads");
        require(!quads.isEmpty() && quads.size() <= MAX_QUADS, "空部件");
        float[] values = new float[quads.size() * STRIDE];
        for (int i = 0; i < quads.size(); i++) quad(quads.get(i).getAsJsonArray(), values, i * STRIDE);
        return new Surface(slot, bone(row, slot), profile,
                Material.valueOf(row.get("material").getAsString().toUpperCase(java.util.Locale.ROOT)), List.copyOf(own),
                row.has("light") ? lights.get(row.get("light").getAsInt()) : null, values);
    }

    private static void quad(JsonArray row, float[] out, int at) {
        require(row.size() == STRIDE, "四边形长度");
        for (int k = 0; k < STRIDE; k++) {
            boolean uv = k >= 3 && (k - 3) % 5 > 2;
            out[at + k] = number(row.get(k), uv ? 0 : k < 3 ? -1.001f : -64, uv || k < 3 ? 1.001f : 64);
        }
        float length = out[at] * out[at] + out[at + 1] * out[at + 1] + out[at + 2] * out[at + 2];
        require(Math.abs(length - 1) < .01f, "法线");
        var corners = new HashSet<Vec3>();
        for (int k = 3; k < STRIDE; k += 5) corners.add(new Vec3(out[at + k], out[at + k + 1], out[at + k + 2]));
        require(corners.size() == 4, "退化的四边形");
    }

    private static String bone(JsonObject row, String slot) {
        String bone = row.get("bone").getAsString();
        require(BONES.containsKey(slot) && BONES.get(slot).contains(bone), "部位 " + slot + " 不能挂在 " + bone);
        return bone;
    }
    private static String texture(JsonObject row, String key) {
        String value = row.get(key).getAsString();
        require(value.matches("yuanxian:textures/immortal_equipment/[a-z0-9_]+\\.png"), "贴图路径 " + value);
        return value;
    }
    private static <T> List<T> list(JsonObject row, String key, int limit, Function<JsonObject, T> reader) {
        JsonArray source = row.getAsJsonArray(key);
        require(source.size() <= limit, key + " 过多");
        List<T> result = new ArrayList<>(source.size());
        for (var element : source) result.add(reader.apply(element.getAsJsonObject()));
        return List.copyOf(result);
    }
    private static Vec3 vector(JsonObject row, String key) {
        JsonArray v = row.getAsJsonArray(key);
        require(v.size() == 3, key);
        return new Vec3(number(v.get(0), -512, 512), number(v.get(1), -512, 512), number(v.get(2), -512, 512));
    }
    private static int integer(JsonObject row, String key, int low, int high) {
        int value = row.get(key).getAsBigDecimal().intValueExact();
        require(value >= low && value <= high, key);
        return value;
    }
    private static float number(JsonObject row, String key, float low, float high) { return number(row.get(key), low, high); }
    private static float number(JsonElement element, float low, float high) {
        float value = element.getAsFloat();
        require(Float.isFinite(value) && value >= low && value <= high, "数值越界 " + value);
        return value;
    }
    private static void require(boolean condition, String reason) {
        if (!condition) throw new IllegalArgumentException("护甲网格：" + reason);
    }
}
