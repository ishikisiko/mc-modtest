package com.example.yuanxian.wilderness.arena;

import com.example.yuanxian.aptitude.AptitudeRules;
import com.example.yuanxian.resources.BuiltinResources;
import com.example.yuanxian.worldplan.WorldPlanRules;
import com.google.gson.FieldNamingPolicy;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonDeserializer;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.zip.GZIPInputStream;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;

/** 落点和遭遇读取同一份施工数据。世界预设通过古迹清单锁定这份资源。 */
public record ArenaRules(Survey survey, Encounter encounter, List<Form> grounds) {
    public enum Landform { RIDGE, SALT, SHORE, PEAK, LAKE, RIFT, FEN, MOON_POOL }

    public record Survey(int step, int edge, int maxSamples, int rim, int beam) {
        public Survey {
            if (step < 8 || edge < 1 || maxSamples < 1 || rim < 2 || rim > 32 || beam < 1)
                throw new IllegalArgumentException("首领场地采样参数无效");
        }
    }

    public record Encounter(int visitPeriod, int hintInterval, int resetTicks, int retryTicks, int humanRadius,
                            int fieldRadius, int skyRadius, int lightingInterval, int stairInterval,
                            int wakeTicks, int medicinePrice, int wakeCost, int practicePeriod, double echoChance, int stepTimeout,
                            int joinLimit, int dismountTicks) {
        public Encounter {
            if (visitPeriod < 1 || resetTicks < visitPeriod || retryTicks < 1 || hintInterval < visitPeriod
                    || humanRadius < 1 || fieldRadius < 1 || skyRadius < 1 || echoChance < 0 || echoChance > 1
                    || lightingInterval < 1 || stairInterval < 1 || wakeTicks < 1
                    || medicinePrice < 1 || wakeCost < 1 || practicePeriod < visitPeriod || stepTimeout < 1
                    || joinLimit < 1 || joinLimit > 16 || dismountTicks < 1)
                throw new IllegalArgumentException("首领遭遇参数无效");
        }
    }

    public record Tree(ResourceLocation feature, int x, int z) {}

    /** 坐标相对于场地基准点。runs 保存建筑、特制地貌及林带，不写空气和地下填方。 */
    public record Column(int x, int z, int height, int distance, int[] runs) {
        boolean owns() { return distance == 0; }
    }

    public record Change(BlockPos at, int rest, int active) {}

    public record Treatise(String family, int tier) {
        public Treatise {
            var rules = AptitudeRules.get();
            if (family == null || !("challenger".equals(family) || rules.weapons().contains(family))
                    || tier < 1 || tier > rules.growth("item_tiers"))
                throw new IllegalArgumentException("首领通论的流派或品阶无效");
        }

        String forChallenger(String weapon) {
            return family.equals("challenger") ? weapon : family;
        }
    }

    public record Form(String id, String title, String region, String biome, Landform landform,
                       BlockPos entry, BlockPos home, BlockPos start, BlockPos airEntry, int[] trigger, String hint,
                       List<Tree> trees, ResourceLocation reward, Treatise treatise, List<String> palette,
                       List<Column> columns, List<Change> changes, int lakeRadius) {
        public Form {
            trees = List.copyOf(trees);
            palette = List.copyOf(palette);
            columns = List.copyOf(columns);
            changes = List.copyOf(changes);
            if ((landform == Landform.PEAK) != (airEntry != null)) throw new IllegalArgumentException("峰侧空战入口无效");
            if ((landform == Landform.MOON_POOL) != (lakeRadius > 0)) throw new IllegalArgumentException("青丘月泽水面范围无效");
            if (trigger.length != 6 || reward == null || treatise == null || palette.isEmpty() || !palette.getFirst().equals("minecraft:air")
                    || !id.matches("[a-z0-9_]+") || (landform == Landform.PEAK) != columns.isEmpty())
                throw new IllegalArgumentException("首领场地定义无效：" + id);
            Set<Long> used = new HashSet<>();
            for (Column column : columns) {
                if (!used.add(BlockPos.asLong(column.x(), 0, column.z())) || column.runs().length % 3 != 0
                        || !column.owns() && column.runs().length != 0 || column.distance() < 0)
                    throw new IllegalArgumentException("重复或错误的场地列：" + id);
                int end = Integer.MIN_VALUE;
                int[] runs = column.runs();
                for (int i = 0; i < runs.length; i += 3) {
                    if (runs[i] < end || runs[i] >= runs[i+1] || runs[i+2] < 1 || runs[i+2] >= palette.size())
                        throw new IllegalArgumentException("场地列高度段无效：" + id);
                    end = runs[i+1];
                }
            }
            for (Change c : changes) {
                if (c.rest() == c.active() || Math.min(c.rest(), c.active()) < 0
                        || Math.max(c.rest(), c.active()) >= palette.size())
                    throw new IllegalArgumentException("场地变化索引错误：" + id);
            }
        }

        public boolean human() {
            return landform == Landform.SALT || landform == Landform.RIDGE || landform == Landform.SHORE;
        }

        public boolean sky() { return landform == Landform.PEAK || landform == Landform.LAKE; }

        public boolean requiresHuashen() { return sky() || landform == Landform.MOON_POOL; }
    }

    public ArenaRules {
        grounds = List.copyOf(grounds);
        if (grounds.size() != Landform.values().length || grounds.stream().map(Form::id).distinct().count() != grounds.size()
                || grounds.stream().map(Form::landform).distinct().count() != grounds.size())
            throw new IllegalArgumentException("首领场地重复或缺失");
    }

    public static ArenaRules load(String expected) {
        final String file = "/data/yuanxian/dungeon/boss_grounds.json.gz";
        final int limit = 12 << 20;
        String text;
        try (var in = BuiltinResources.open(file)) {
            if (in == null) throw new IOException("缺少 " + file);
            try (var zip = new GZIPInputStream(in)) {
                byte[] bytes = zip.readNBytes(limit + 1);
                if (bytes.length > limit) throw new IOException("场地清单过大");
                text = new String(bytes, StandardCharsets.UTF_8);
            }
        } catch (IOException e) {
            throw new IllegalStateException("无法读取首领场地", e);
        }
        if (!WorldPlanRules.sha256(text).equals(expected)) throw new IllegalArgumentException("首领场地与世界预设不匹配");
        return new GsonBuilder().setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES)
                .registerTypeAdapter(ResourceLocation.class, (JsonDeserializer<ResourceLocation>) (v,t,c) ->
                        ResourceLocation.parse(v.getAsString()))
                .registerTypeAdapter(Landform.class, (JsonDeserializer<Landform>) (v,t,c) ->
                        Landform.valueOf(v.getAsString().toUpperCase(java.util.Locale.ROOT)))
                .registerTypeAdapter(BlockPos.class, (JsonDeserializer<BlockPos>) (v,t,c) -> {
                    var a = v.getAsJsonArray();
                    return new BlockPos(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt());
                })
                .registerTypeAdapter(Tree.class, (JsonDeserializer<Tree>) (v,t,c) -> {
                    var a = v.getAsJsonArray();
                    return new Tree(ResourceLocation.withDefaultNamespace(a.get(0).getAsString()),
                            a.get(1).getAsInt(), a.get(2).getAsInt());
                })
                .registerTypeAdapter(Column.class, (JsonDeserializer<Column>) (v,t,c) -> {
                    var a = v.getAsJsonArray();
                    int[] runs = new int[a.size()-4];
                    for (int i = 0; i < runs.length; i++) runs[i] = a.get(i+4).getAsInt();
                    return new Column(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt(), a.get(3).getAsInt(), runs);
                })
                .registerTypeAdapter(Change.class, (JsonDeserializer<Change>) (v,t,c) -> {
                    var a = v.getAsJsonArray();
                    return new Change(new BlockPos(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt()),
                            a.get(3).getAsInt(), a.get(4).getAsInt());
                })
                .create().fromJson(text, ArenaRules.class);
    }
}
