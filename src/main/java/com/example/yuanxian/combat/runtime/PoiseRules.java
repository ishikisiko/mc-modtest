package com.example.yuanxian.combat.runtime;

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
                         int heavyWindup, double heavyFactor, double weakerFactor, double strongerFactor,
                         int player, int melee, int projectile, int heavy, int handSpell,
                         double basicFactor, int castHits, int castLimit,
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
                || !(weakerFactor > 0 && weakerFactor <= 1) || !(strongerFactor >= 1 && strongerFactor <= 5)
                || player <= 0 || melee <= 0 || projectile <= 0 || heavy <= 0 || handSpell <= 0
                || !(basicFactor > 0 && basicFactor <= 1) || castHits <= 0 || castLimit <= 0)
            throw new IllegalArgumentException("韧性参数无效");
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

    /** 普攻和掐诀只磨韧性，打断招式主要靠重招、截锋式或连续压制。 */
    double basic(double points) { return points * basicFactor; }

    /** 多段绝技对同一目标只计前几段，重招仍受总上限约束。 */
    public double castLimit(double points) { return Math.min(castLimit, points * castHits); }

    double scale(int attacker, int defender) {
        if (attacker == defender) return 1;
        return attacker < defender ? weakerFactor : strongerFactor;
    }
}
