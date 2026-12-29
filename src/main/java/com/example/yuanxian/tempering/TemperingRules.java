package com.example.yuanxian.tempering;

import com.example.yuanxian.tempering.BodyTempering.Part;
import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/** 淬体数值。resistance、poise、dodge、medicine 是练满时的总量，各层均分。 */
public record TemperingRules(List<String> realms, int layersPerRealm, int seconds, int herbs, List<Integer> stones,
                             List<Integer> health, double resistance, double poise, double dodge, double medicine,
                             int airFrom, int airTicks, List<Boss> bosses) {
    /** 首领材料一份顶掉这一层的全部药材和皮骨。 */
    public record Boss(Part part, int layer, String item) {}

    public TemperingRules {
        realms = List.copyOf(realms);
        stones = List.copyOf(stones);
        health = List.copyOf(health);
        bosses = List.copyOf(bosses);
        if (realms.isEmpty() || realms.size() != stones.size() || realms.size() != health.size()
                || layersPerRealm < 1 || seconds < 1 || herbs < 1 || stones.stream().anyMatch(n -> n < 1)
                || health.stream().anyMatch(n -> n < 0) || airTicks < 0
                || !(resistance >= 0 && resistance < 1 && poise >= 0 && dodge >= 0 && dodge < 1 && medicine >= 0)
                || bosses.stream().anyMatch(boss -> boss.part() == null || boss.item() == null))
            throw new IllegalArgumentException("淬体参数无效");
    }

    private static final class Holder {
        static final TemperingRules DATA = load();
    }

    public static TemperingRules get() { return Holder.DATA; }

    private static TemperingRules load() {
        try (var stream = TemperingRules.class.getResourceAsStream("/data/yuanxian/body_tempering/rules.json")) {
            if (stream == null) throw new IllegalStateException("缺少淬体配置");
            return new Gson().fromJson(new InputStreamReader(stream, StandardCharsets.UTF_8), TemperingRules.class);
        } catch (IOException failure) {
            throw new IllegalStateException("无法加载淬体配置", failure);
        }
    }

    public int maximum() { return realms.size() * layersPerRealm; }

    /** 第几层落在哪个大境界，层数从一数起。 */
    public int realmOf(int layer) { return Math.clamp((layer - 1) / layersPerRealm, 0, realms.size() - 1); }

    /** 皮和筋用兽皮，骨和脏用兽骨；每个大境界的最后一层要不凡以上。 */
    public String carcass(Part part, int layer) {
        return "#yuanxian:beast_" + (part.hide() ? "hides/" : "bones/") + realms.get(realmOf(layer))
                + (layer % layersPerRealm == 0 ? "_fine" : "");
    }

    public static String herb(Part part) { return "#yuanxian:body_tempering/" + part.key(); }

    public Map<String, Integer> materials(Part part, int layer) {
        return Map.of(herb(part), herbs, carcass(part, layer), 1);
    }

    public int stones(int layer) { return stones.get(realmOf(layer)); }

    /** 这一层没有对应的首领材料时为 null。 */
    public String boss(Part part, int layer) {
        return bosses.stream().filter(boss -> boss.part() == part && boss.layer() == layer).map(Boss::item).findFirst().orElse(null);
    }
}
