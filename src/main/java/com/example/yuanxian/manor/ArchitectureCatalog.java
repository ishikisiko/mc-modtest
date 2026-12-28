package com.example.yuanxian.manor;

import com.example.yuanxian.qianji.ProceduralBooks;
import com.example.yuanxian.resources.BuiltinResources;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.function.Function;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 各类建筑只读一次总目录。体积不包含材质；客户端用同一批坐标绘制表面。 */
public final class ArchitectureCatalog {
    public static final String PATH = "data/yuanxian/architecture/catalog.json";
    private static final Set<String> FAMILIES = Set.of("lord_manors", "qianji", "tianheng", "quarters", "dungeon", "wayside", "sect");

    public record Box(float x, float y, float z, float x1, float y1, float z1) {
        public Box {
            if (!(x >= 0 && y >= 0 && z >= 0 && x < x1 && y < y1 && z < z1 && x1 <= 16 && y1 <= 16 && z1 <= 16))
                throw new IllegalArgumentException("建筑构件越出方块");
        }

        static Box read(JsonArray row) {
            if (row.size() != 6) throw new IllegalArgumentException("建筑体积坐标不完整");
            return new Box(row.get(0).getAsFloat(), row.get(1).getAsFloat(), row.get(2).getAsFloat(),
                    row.get(3).getAsFloat(), row.get(4).getAsFloat(), row.get(5).getAsFloat());
        }

        VoxelShape shape(int turn) {
            return switch (turn) {
                case 0 -> Block.box(x, y, z, x1, y1, z1);
                case 1 -> Block.box(16-z1, y, x, 16-z, y1, x1);
                case 2 -> Block.box(16-x1, y, 16-z1, 16-x, y1, 16-z);
                case 3 -> Block.box(z, y, 16-x1, z1, y1, 16-x);
                default -> throw new IllegalArgumentException("无效的构件转向");
            };
        }
    }

    /** 选框、碰撞、遮挡和相邻玻璃遮罩共用按朝向延迟计算的体积。 */
    public static final class Volume {
        private final List<Box> boxes;
        private final AtomicReferenceArray<VoxelShape> cache = new AtomicReferenceArray<>(4);

        public Volume(List<Box> boxes) {
            if (boxes.size() > 128) throw new IllegalArgumentException("建筑构件体积过密");
            this.boxes = List.copyOf(boxes);
        }

        public boolean isEmpty() { return boxes.isEmpty(); }

        public VoxelShape shape(Direction facing) {
            int turn = ManorCatalog.turn(facing);
            var value = cache.get(turn);
            if (value != null) return value;
            var result = Shapes.empty();
            for (Box box : boxes) result = Shapes.or(result, box.shape(turn));
            value = result.optimize();
            if (cache.compareAndSet(turn, null, value)) return value;
            return cache.get(turn);
        }
    }

    public record Base(Box box, int mask) {
        public Base {
            if (mask <= 0 || mask >= 64) throw new IllegalArgumentException("构件可见面无效");
        }
    }

    public record UV(float u, float v, float u1, float v1, int rotation) {
        public UV {
            if (!(u >= 0 && u <= 16 && v >= 0 && v <= 16 && u1 >= 0 && u1 <= 16 && v1 >= 0 && v1 <= 16)
                    || (rotation != 0 && rotation != 180)) throw new IllegalArgumentException("构件贴图范围无效");
        }
    }

    public enum Layer { SOLID, CUTOUT, TRANSLUCENT }
    /** uv 为空时按方块坐标取样；lengthwise 表示木纹转 90°，顺着构件长边。 */
    public record Finish(ResourceLocation texture, Layer layer, int light, UV uv, boolean lengthwise) {
        public Finish {
            if (light < 0 || light > 15) throw new IllegalArgumentException("构件表面亮度无效");
        }
    }
    public record Part(Base base, Finish finish) {}
    public record Model(ResourceLocation particle, List<Part> parts) {}

    private final JsonObject families;
    private final Map<String, List<ManorCatalog.Profile>> banks = new HashMap<>();
    private final Set<String> fixed = new java.util.HashSet<>();
    private final Map<String, String> meshes = new HashMap<>();
    private final Map<String, List<Direction>> meshFacings = new HashMap<>();
    private final List<ResourceLocation> textures;
    private final List<ResourceLocation> bookTextures;

    private ArchitectureCatalog(JsonObject data) {
        if (data.get("schema").getAsInt() != 1) throw new IllegalArgumentException("建筑构件目录版本不符");
        List<Box> bounds = rows(data, "bounds", Box::read);
        List<Volume> volumes = rows(data, "volumes", row -> {
            var boxes = new ArrayList<Box>(row.size());
            for (int i = 0; i < row.size(); i++) boxes.add(bounds.get(number(row, i)));
            return new Volume(boxes);
        });
        textures = textures(data.getAsJsonArray("textures"));
        bookTextures = textures(data.getAsJsonArray("book_textures"));
        List<Base> bases = rows(data, "bases", row -> new Base(bounds.get(number(row, 0)), number(row, 1)));
        List<Finish> finishes = rows(data, "finishes", this::finish);
        List<Model> models = rows(data, "models", row -> {
            if (row.size() % 2 != 1) throw new IllegalArgumentException("构件底框与材质未成对");
            var parts = new ArrayList<Part>(row.size() / 2);
            for (int i = 1; i < row.size(); i += 2)
                parts.add(new Part(bases.get(number(row, i)), finishes.get(number(row, i+1))));
            return new Model(textures.get(number(row, 0)), List.copyOf(parts));
        });
        families = data.getAsJsonObject("families");
        if (!families.keySet().equals(FAMILIES)) throw new IllegalArgumentException("建筑构件来源不齐全");
        for (var entry : families.entrySet()) {
            var family = entry.getValue().getAsJsonObject();
            if (family.get("schema").getAsInt() != 1 || !family.get("source_sha256").getAsString().matches("[0-9a-f]{64}"))
                throw new IllegalArgumentException("构件来源格式错误：" + entry.getKey());
            for (var bank : family.getAsJsonArray("banks")) {
                var group = bank.getAsJsonObject();
                String id = group.get("id").getAsString();
                if (!id.matches("[a-z0-9_]+")) throw new IllegalArgumentException("无效的建筑构件组名");
                if (entry.getKey().equals("sect")) fixed.add(id);
                if (group.has("mesh")) {
                    meshes.put(id, ResourceLocation.parse(group.get("mesh").getAsString()).toString());
                    var directions = new ArrayList<Direction>();
                    for (var value : group.getAsJsonArray("facings")) {
                        Direction side = Direction.byName(value.getAsString());
                        if (side == null || !side.getAxis().isHorizontal() || directions.contains(side))
                            throw new IllegalArgumentException("陈设方向无效：" + id);
                        directions.add(side);
                    }
                    if (directions.isEmpty()) throw new IllegalArgumentException("陈设缺方向：" + id);
                    meshFacings.put(id, List.copyOf(directions));
                }
                var profiles = new ArrayList<ManorCatalog.Profile>();
                for (var row : group.getAsJsonArray("profiles"))
                    profiles.add(profile(row.getAsJsonObject(), volumes, models, meshes.containsKey(id)));
                boolean kit = entry.getKey().equals("wayside");
                if (kit != group.has("cuts") || kit && group.getAsJsonArray("cuts").size() != profiles.size())
                    throw new IllegalArgumentException("建材款式与造型不符：" + id);
                if (profiles.isEmpty() || profiles.size() > 32 || banks.putIfAbsent(id, List.copyOf(profiles)) != null)
                    throw new IllegalArgumentException("重复的构件组或形状不齐：" + id);
            }
        }
    }

    // 解析后只保留各自注册所需的名称、声音、亮度等属性，避免常驻第二套几何数据。
    private static ManorCatalog.Profile profile(JsonObject row, List<Volume> volumes, List<Model> models, boolean mesh) {
        var outline = volumes.get(index(row.remove("boxes")));
        var collision = volumes.get(index(row.remove("collision")));
        var occlusion = volumes.get(index(row.remove("occlusion")));
        var glass = new HashMap<String, Volume>();
        for (var entry : row.remove("translucent").getAsJsonObject().entrySet())
            glass.put(entry.getKey(), volumes.get(index(entry.getValue())));
        var books = rows(row, "books", ProceduralBooks.Region::fromJson);
        var model = mesh ? null : models.get(index(row.remove("model")));
        if (books.size() > 32 || books.isEmpty() && (outline.isEmpty() || !mesh && model.parts().isEmpty()))
            throw new IllegalArgumentException("构件缺少体积、可见面或书架区域过多");
        return new ManorCatalog.Profile(outline, collision, occlusion, Map.copyOf(glass), model, books);
    }

    private Finish finish(JsonArray row) {
        boolean lengthwise = row.size() == 4 && number(row, 3) == 90;
        if (row.size() != 3 && row.size() != 8 && !lengthwise) throw new IllegalArgumentException("构件材质字段错误");
        var layer = Layer.valueOf(row.get(1).getAsString().toUpperCase(java.util.Locale.ROOT));
        UV uv = row.size() != 8 ? null : new UV(row.get(3).getAsFloat(), row.get(4).getAsFloat(),
                row.get(5).getAsFloat(), row.get(6).getAsFloat(), number(row, 7));
        return new Finish(textures.get(number(row, 0)), layer, number(row, 2), uv, lengthwise);
    }

    private static int index(JsonElement value) { return value.getAsBigDecimal().intValueExact(); }
    private static int number(JsonArray row, int i) { return index(row.get(i)); }

    private static List<ResourceLocation> textures(JsonArray data) {
        return data.asList().stream().map(value -> ResourceLocation.parse(value.getAsString())).toList();
    }

    private static <T> List<T> rows(JsonObject source, String key, Function<JsonArray, T> parse) {
        var data = source.remove(key);
        if (data == null && key.equals("books")) return List.of();
        return data.getAsJsonArray().asList().stream().map(row -> parse.apply(row.getAsJsonArray())).toList();
    }

    public List<ResourceLocation> textures() { return textures; }
    public List<ResourceLocation> bookTextures() { return bookTextures; }
    public boolean fixed(String id) { return fixed.contains(id); }
    public String mesh(String id) { return meshes.get(id); }
    public List<Direction> facings(String id) { return meshFacings.getOrDefault(id, List.of(Direction.NORTH)); }
    public Set<String> ids() { return java.util.Collections.unmodifiableSet(banks.keySet()); }
    public List<ManorCatalog.Profile> profiles(String id) { return Objects.requireNonNull(banks.get(id), id); }
    public JsonObject family(String name) { return Objects.requireNonNull(families.getAsJsonObject(name), name); }

    private static class Holder {
        static final ArchitectureCatalog DATA = load();

        static ArchitectureCatalog load() {
            try (var stream = BuiltinResources.open(PATH)) {
                if (stream == null) throw new IOException("缺少 " + PATH);
                try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                    return new ArchitectureCatalog(JsonParser.parseReader(reader).getAsJsonObject());
                }
            } catch (IOException e) {
                throw new UncheckedIOException("读取建筑构件总目录失败", e);
            }
        }
    }

    public static ArchitectureCatalog get() { return Holder.DATA; }
}
