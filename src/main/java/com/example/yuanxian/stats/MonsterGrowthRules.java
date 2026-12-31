package com.example.yuanxian.stats;

import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** 妖兽、亡灵与野生动物的境界成长。每项属性有多个版本的曲线，种族各选一条，与修士的境界表分开。 */
public record MonsterGrowthRules(Map<String, Map<String, List<Double>>> health,
                                 Map<String, Map<String, List<Double>>> attack,
                                 Map<String, Map<String, List<Double>>> defense,
                                 Elite elite, Map<String, Curve> curves) {
    public static final String RESOURCE = "/data/yuanxian/stats/monster_growth.json";

    /** 精英在所选曲线的增量上再乘一次。 */
    public record Elite(double health, double attack, double defense, List<String> entities) {
        public Elite {
            if (!(health >= 1 && health <= 10) || !(attack >= 1 && attack <= 10) || !(defense >= 1 && defense <= 10))
                throw new IllegalArgumentException("精英倍率无效");
            entities = List.copyOf(entities);
        }
    }

    public record Curve(String name, String health, String attack, String defense, List<String> entities) {
        public Curve {
            if (name == null || name.isBlank()) throw new IllegalArgumentException("曲线缺少名称");
            entities = List.copyOf(entities);
        }
    }

    /** 叠加在种族自身基础值上的增量。 */
    public record Growth(double health, double attack, double defense) {}

    public MonsterGrowthRules {
        health = versions(health);
        attack = versions(attack);
        defense = versions(defense);
        curves = Map.copyOf(curves);
        for (var entry : curves.entrySet()) {
            var curve = entry.getValue();
            if (!health.containsKey(curve.health()) || !attack.containsKey(curve.attack())
                    || !defense.containsKey(curve.defense()))
                throw new IllegalArgumentException("曲线引用了不存在的版本：" + entry.getKey());
        }
        var owners = index(curves);
        for (String id : elite.entities())
            if (!owners.containsKey(id)) throw new IllegalArgumentException("精英没有所属曲线：" + id);
    }

    private static final class Holder {
        static final MonsterGrowthRules RULES = load();
        static final Map<String, Curve> ENTITIES = index(RULES.curves());
    }

    public static MonsterGrowthRules get() { return Holder.RULES; }

    /** 该实体在指定境界的增量。没有登记曲线的实体返回空，继续使用原有规则。 */
    public static Optional<Growth> growth(String entity, RealmKey realm) {
        return growth(entity, realm, false);
    }

    /** 精英变体与天生精英共用一套倍率，二者只计一次。 */
    public static Optional<Growth> growth(String entity, RealmKey realm, boolean eliteVariant) {
        if (!entity.startsWith("yuanxian:")) return Optional.empty();
        String id = entity.substring("yuanxian:".length());
        return Optional.ofNullable(Holder.ENTITIES.get(id)).map(curve -> get().at(id, curve, realm, eliteVariant));
    }

    private Growth at(String id, Curve curve, RealmKey realm, boolean eliteVariant) {
        boolean strong = eliteVariant || elite.entities().contains(id);
        return new Growth(value(health.get(curve.health()), realm) * (strong ? elite.health() : 1),
                value(attack.get(curve.attack()), realm) * (strong ? elite.attack() : 1),
                value(defense.get(curve.defense()), realm) * (strong ? elite.defense() : 1));
    }

    static MonsterGrowthRules parse(Reader reader) {
        return new Gson().fromJson(reader, MonsterGrowthRules.class);
    }

    private static double value(Map<String, List<Double>> version, RealmKey realm) {
        return version.get(realm.realmId()).get(realm.stage());
    }

    private static MonsterGrowthRules load() {
        try (var stream = MonsterGrowthRules.class.getResourceAsStream(RESOURCE)) {
            if (stream == null) throw new IllegalStateException("缺少怪物成长曲线");
            return parse(new InputStreamReader(stream, StandardCharsets.UTF_8));
        } catch (IOException exception) {
            throw new IllegalStateException("无法读取怪物成长曲线", exception);
        }
    }

    /** 每个版本都要写满全部境界，数值随境界不降。键统一成带命名空间的境界编号。 */
    private static Map<String, Map<String, List<Double>>> versions(Map<String, Map<String, List<Double>>> source) {
        var realms = StatsRules.bundled().realms();
        var result = new HashMap<String, Map<String, List<Double>>>();
        for (var version : source.entrySet()) {
            var table = new HashMap<String, List<Double>>();
            double last = 0;
            for (var realm : realms) {
                var stages = version.getValue().get(realm.id().substring("yuanxian:".length()));
                if (stages == null || stages.size() != realm.stages())
                    throw new IllegalArgumentException("成长曲线缺少阶段：" + version.getKey() + " " + realm.id());
                for (double amount : stages) {
                    if (!Double.isFinite(amount) || amount < last)
                        throw new IllegalArgumentException("成长曲线不得下降：" + version.getKey() + " " + realm.id());
                    last = amount;
                }
                table.put(realm.id(), List.copyOf(stages));
            }
            if (table.size() != version.getValue().size())
                throw new IllegalArgumentException("成长曲线含未知境界：" + version.getKey());
            result.put(version.getKey(), Map.copyOf(table));
        }
        return Map.copyOf(result);
    }

    private static Map<String, Curve> index(Map<String, Curve> curves) {
        var table = new HashMap<String, Curve>();
        for (var curve : curves.values())
            for (String id : curve.entities())
                if (table.put(id, curve) != null) throw new IllegalArgumentException("重复的成长曲线：" + id);
        return Map.copyOf(table);
    }
}
