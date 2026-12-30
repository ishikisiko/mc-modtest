package com.example.yuanxian.combat.runtime;

import com.example.yuanxian.stats.RealmKey;
import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/** 身体基础值与招式的每段削韧都由同一份战斗数据定义。 */
public record PoiseRules(int recoveryTicks, int graceTicks, int stunTicks, int bossStunTicks,
                         int heavyWindup, double heavyFactor, Map<String, List<Double>> growth,
                         int player, int melee, int projectile, int heavy,
                         double basicFactor, int castHits, int castLimit, Map<String, List<Integer>> hands,
                         Map<String, Tier> tiers, Map<String, Integer> techniques) {
    public record Tier(int capacity, List<String> entities) {
        public Tier {
            if (capacity <= 0) throw new IllegalArgumentException("韧性上限必须为正");
            entities = List.copyOf(entities);
        }
    }

    public PoiseRules {
        if (recoveryTicks <= 0 || graceTicks <= 0 || stunTicks <= 0 || bossStunTicks <= 0
                || heavyWindup <= 0 || !(heavyFactor >= 1 && heavyFactor <= 5)
                || growth.values().stream().anyMatch(stages -> stages.isEmpty() || stages.stream().anyMatch(n -> !(n > 0 && n <= 100)))
                || player <= 0 || melee <= 0 || projectile <= 0 || heavy <= 0
                || !(basicFactor > 0 && basicFactor <= 1) || castHits <= 0 || castLimit <= 0)
            throw new IllegalArgumentException("韧性参数无效");
        if (hands.values().stream().anyMatch(steps -> steps.isEmpty() || steps.stream().anyMatch(n -> n <= 0)))
            throw new IllegalArgumentException("掐诀削韧无效");
        growth = Map.copyOf(growth);
        hands = Map.copyOf(hands);
        tiers = Map.copyOf(tiers);
        techniques = Map.copyOf(techniques);
        if (!tiers.keySet().containsAll(List.of("beast", "cultivator", "boss"))
                || techniques.values().stream().anyMatch(n -> n < 0 || n > castLimit))
            throw new IllegalArgumentException("韧性分档或单次削韧超出范围");
    }

    private static final class Holder {
        static final PoiseRules RULES = load();
        static final Map<ResourceLocation, Tier> ENTITIES = index(RULES.tiers());
    }

    public static PoiseRules get() { return Holder.RULES; }

    private static PoiseRules load() {
        try (var stream = PoiseRules.class.getResourceAsStream("/data/yuanxian/combat/poise.json")) {
            if (stream == null) throw new IllegalStateException("缺少韧性配置");
            return new Gson().fromJson(new InputStreamReader(stream, StandardCharsets.UTF_8), PoiseRules.class);
        } catch (IOException exception) {
            throw new IllegalStateException("无法读取韧性配置", exception);
        }
    }

    private static Map<ResourceLocation, Tier> index(Map<String, Tier> tiers) {
        var table = new HashMap<ResourceLocation, Tier>();
        for (Tier tier : tiers.values()) {
            for (String id : tier.entities()) {
                if (table.put(ResourceLocation.fromNamespaceAndPath("yuanxian", id), tier) != null)
                    throw new IllegalArgumentException("重复的韧性分档：" + id);
            }
        }
        return Map.copyOf(table);
    }

    Tier tier(ResourceLocation id) {
        return Holder.ENTITIES.getOrDefault(id, tiers.get("beast"));
    }

    public boolean boss(ResourceLocation id) { return tier(id) == tiers.get("boss"); }

    /** 炼骨和套装都按境界基础值加成，慢招的临时倍率在受击时另算。 */
    public record PlayerCapacity(double base, double boneBonus, double setBonus) {
        public double total() { return base * (1 + boneBonus + setBonus); }
    }

    public PlayerCapacity playerCapacity(RealmKey realm, double boneBonus, double setBonus) {
        return new PlayerCapacity(player * growth(realm), boneBonus, setBonus);
    }

    /** 掐诀按段削韧，收尾最重。段数与连段数据逐项对应。 */
    public double hand(ResourceLocation book, int step) { return hands.get(book.getPath()).get(step - 1); }

    /** 兵器普攻只磨韧性，打断招式主要靠破韧绝技、截锋式或连续压制。 */
    double basic(double points) { return points * basicFactor; }

    /** 多段绝技对同一目标只计前几段，破韧绝技仍受总上限约束。 */
    public double castLimit(double points) { return Math.min(castLimit, points * castHits); }

    /** 韧性上限和削韧各乘自身境界的系数，每个大境界翻倍，与生命和攻击无关。 */
    double growth(RealmKey realm) {
        return growth.get(ResourceLocation.parse(realm.realmId()).getPath()).get(realm.stage());
    }
}
