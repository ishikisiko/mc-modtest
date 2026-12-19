package com.example.yuanxian.quest;

import com.example.yuanxian.resources.BuiltinResources;
import com.example.yuanxian.resources.BlockRun;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.GZIPInputStream;

/** 一次载入基图及其差量。实例只保存布局 ID；灯光、守敌与出口都取自同一份布局。 */
public record QuestMap(String id, String name, String layout, String layoutName, String exitName,
                       int[] size, int[] origin, int[] entry, int[] exit, String realmPool, int stones, int reputation,
                       List<String> palette, List<BlockRun> runs, List<Group> groups, List<int[]> lightProbes) {
    public record Actor(String kind, String entity, String weapon, boolean boss, int[] pos) {}
    public record Group(String id, String name, boolean required, int stage, List<Actor> actors) {}
    private static final Map<String, Map<String, QuestMap>> CACHE = new ConcurrentHashMap<>();

    static Map<String, QuestMap> layouts(String id) {
        return CACHE.computeIfAbsent(id, QuestMap::load);
    }

    /** 榜单只读各布局共用的签发条件和报酬。 */
    public static QuestMap get(String id) {
        return layouts(id).get("base");
    }

    public static QuestMap get(QuestState.Instance instance) {
        var map = layouts(instance.map).get(instance.layout);
        if (map == null) throw new IllegalStateException("远征布局无效：" + instance.layout);
        return map;
    }

    /** 同类悬赏一轮抽完再重排。可以同时换入口和归程台时，优先换掉两段路线。 */
    static QuestMap choose(String id, long seed, List<String> recent) {
        var all = layouts(id);
        var last = recent.isEmpty() ? null : all.get(recent.getLast());
        var choices = all.values().stream().filter(map -> !recent.contains(map.layout)).toList();
        if (choices.isEmpty()) {
            // 新一轮不紧接着重走上一局；保留随机性，避免只在两个对角组合之间循环。
            choices = all.values().stream().filter(map -> map != last).toList();
        } else if (last != null) {
            var different = choices.stream().filter(map ->
                    !Arrays.equals(map.entry, last.entry) && !Arrays.equals(map.exit, last.exit)).toList();
            if (!different.isEmpty()) choices = different;
        }
        if (choices.isEmpty()) return get(id);
        return choices.get(new SplittableRandom(seed).nextInt(choices.size()));
    }

    private static int[] point(JsonElement value) {
        if (value == null || !value.isJsonArray() || value.getAsJsonArray().size() != 3)
            throw new IllegalArgumentException("远征坐标无效");
        int[] p = new int[3];
        for (int i = 0; i < 3; i++) p[i] = (int)Math.round(value.getAsJsonArray().get(i).getAsDouble());
        return p;
    }

    private static int[] inside(JsonElement value, int[] size) {
        int[] p = point(value);
        for (int i = 0; i < 3; i++) {
            if (p[i] < 0 || p[i] >= size[i]) throw new IllegalArgumentException("远征点位越界");
        }
        return p;
    }

    private static QuestMap parseLayout(JsonObject root, JsonObject data, int[] size, List<String> palette, List<BlockRun> runs) {
        var groups = new ArrayList<Group>();
        var seen = new HashSet<String>();
        for (var value : data.getAsJsonArray("encounters")) {
            var group = value.getAsJsonObject();
            String id = group.get("id").getAsString();
            if (!seen.add(id)) throw new IllegalArgumentException("远征遭遇重复");
            var actors = new ArrayList<Actor>();
            for (var actor : group.getAsJsonArray("actors")) {
                var a = actor.getAsJsonObject();
                actors.add(new Actor(a.get("kind").getAsString(), a.get("entity").getAsString(),
                        a.get("weapon").getAsString(), a.get("boss").getAsBoolean(), inside(a.get("pos"), size)));
            }
            if (actors.isEmpty() || actors.size() > 6) throw new IllegalArgumentException("远征敌群越界");
            groups.add(new Group(id, group.get("name").getAsString(), group.get("required").getAsBoolean(),
                    group.get("stage").getAsInt(), List.copyOf(actors)));
        }
        if (groups.stream().noneMatch(Group::required)) throw new IllegalArgumentException("远征缺少目标");
        var probes = new ArrayList<int[]>();
        data.getAsJsonArray("lighting_probes").forEach(v -> probes.add(inside(v, size)));
        if (probes.isEmpty()) throw new IllegalArgumentException("远征缺少光照检查点");
        String layout = data.get("layout").getAsString();
        if (!layout.matches("[a-z0-9_]+([+][a-z0-9_]+)*")) throw new IllegalArgumentException("远征布局名称无效");
        return new QuestMap(root.get("id").getAsString(), root.get("name").getAsString(), layout,
                data.get("layout_name").getAsString(), data.get("exit_name").getAsString(), size, point(root.get("origin")),
                inside(data.get("entry"), size), inside(data.get("exit"), size), root.get("realm_pool").getAsString(),
                root.get("stones").getAsInt(), root.get("reputation").getAsInt(), palette, runs, List.copyOf(groups), List.copyOf(probes));
    }

    // 只重建发生变化的列，其余竖直段复用基图对象。向临时世界逐格施工时不需要先盖再拆。
    private static List<BlockRun> overlay(List<BlockRun> base, List<BlockRun> changes, int width, int height) {
        var result = new ArrayList<BlockRun>(base.size());
        int[] column = new int[height + 1];
        int cursor = 0, edit = 0;
        while (edit < changes.size()) {
            var first = changes.get(edit);
            int index = first.column(width);
            while (cursor < base.size() && base.get(cursor).column(width) < index) result.add(base.get(cursor++));
            Arrays.fill(column, 0);
            while (cursor < base.size() && base.get(cursor).column(width) == index) {
                var run = base.get(cursor++);
                Arrays.fill(column, run.y(), run.y() + run.height(), run.material());
            }
            while (edit < changes.size() && changes.get(edit).column(width) == index) {
                var run = changes.get(edit++);
                Arrays.fill(column, run.y(), run.y() + run.height(), run.material());
            }
            int start = 0;
            for (int y = 1; y <= height; y++) {
                if (column[y] == column[start]) continue;
                if (column[start] != 0)
                    result.add(new BlockRun(first.x(), start, first.z(), y - start, column[start]));
                start = y;
            }
        }
        result.addAll(base.subList(cursor, base.size()));
        return List.copyOf(result);
    }

    private static Map<String, QuestMap> parse(JsonObject root) {
        if (root.get("schema").getAsInt() != 2) throw new IllegalArgumentException("远征场景版本无效");
        int[] size = point(root.get("size"));
        for (int value : size) if (value < 1 || value > 512) throw new IllegalArgumentException("远征尺寸越界");
        var states = new ArrayList<String>();
        root.getAsJsonArray("palette").forEach(v -> states.add(v.getAsString()));
        if (states.isEmpty() || states.size() > 1024 || !states.getFirst().equals("minecraft:air"))
            throw new IllegalArgumentException("远征材质表无效");
        var palette = List.copyOf(states);
        var base = BlockRun.read(root.getAsJsonArray("runs"), size[0], size[1], size[2], palette.size(), false);
        var main = parseLayout(root, root, size, palette, base);
        if (!main.layout.equals("base")) throw new IllegalArgumentException("缺少远征基图");
        var layouts = new LinkedHashMap<String, QuestMap>();
        layouts.put(main.layout, main);
        for (var value : root.getAsJsonArray("variants")) {
            var data = value.getAsJsonObject();
            var changes = BlockRun.read(data.getAsJsonArray("changes"), size[0], size[1], size[2], palette.size(), true);
            var map = parseLayout(root, data, size, palette, overlay(base, changes, size[0], size[1]));
            if (layouts.putIfAbsent(map.layout, map) != null) throw new IllegalArgumentException("远征布局重复");
        }
        return Collections.unmodifiableMap(layouts);
    }

    private static Map<String, QuestMap> load(String id) {
        if (!QuestRules.get().maps().contains(id)) throw new IllegalArgumentException("未知远征地图");
        try (var in = BuiltinResources.open("/data/yuanxian/expedition/" + id + ".json.gz")) {
            if (in == null) throw new IllegalArgumentException("远征地图资源缺失");
            byte[] bytes = in.readAllBytes();
            if (!HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)).equals(QuestRules.get().hash(id)))
                throw new IllegalArgumentException("远征地图资源摘要不符");
            try (var gzip = new GZIPInputStream(new ByteArrayInputStream(bytes))) {
                byte[] raw = gzip.readNBytes(64_000_001);
                if (raw.length > 64_000_000) throw new IllegalArgumentException("远征地图资源过大");
                var root = JsonParser.parseString(new String(raw, StandardCharsets.UTF_8)).getAsJsonObject();
                if (!root.get("id").getAsString().equals(id)) throw new IllegalArgumentException("远征地图身份不符");
                return parse(root);
            }
        } catch (Exception error) {
            throw new IllegalStateException("无法读取远征地图：" + id, error);
        }
    }
}
