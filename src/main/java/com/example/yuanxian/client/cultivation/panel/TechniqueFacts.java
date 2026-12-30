package com.example.yuanxian.client.cultivation.panel;

import com.example.yuanxian.client.combat.TechniqueDemo;
import com.example.yuanxian.cultivation.TechniqueProgress;
import com.example.yuanxian.cultivation.growth.TechniqueGrowth;
import com.example.yuanxian.cultivation.growth.TechniqueGrowthRules;
import com.example.yuanxian.cultivation.growth.TechniqueGrowthRules.Effect;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/** 功法的文字读数，不带版面和颜色，别的界面自己排。 */
public final class TechniqueFacts {
    public enum Tone { LEAD, PLAIN, DIM, BAD }
    public record Fact(String text, Tone tone) { }
    /** kind 是品阶、类别和流派一行。 */
    public record Reading(String kind, List<Fact> facts) { }

    private TechniqueFacts() { }

    public static String name(PanelContext c, ResourceLocation id) { return TechniqueTiles.name(c, id); }
    public static String brief(ResourceLocation id) { return PanelAssets.brief(id); }

    /** 天命神通和法衣特性没有功法条目，用它们自己的说明。 */
    public static Reading of(PanelContext c, ResourceLocation id) {
        var definition = c.technique(id).orElse(null);
        if (definition == null) {
            var lines = TechniqueTiles.details(c, id);
            var facts = lines.stream().skip(2).map(line -> new Fact(line.getString(), Tone.PLAIN)).toList();
            return new Reading(lines.size() > 1 ? lines.get(1).getString() : "", facts);
        }
        var reading = TechniqueReading.read(c, id, definition, TechniqueReading.Source.CATALOGUE, 0, true);
        var known = c.profile() != null && c.profile().learnedTechniques().containsKey(id)
                ? TechniqueReading.requirements(c, id, definition) : List.<String>of();
        var facts = new ArrayList<Fact>();
        for (var line : reading.lines()) {
            if (known.contains(line.text())) continue;
            facts.add(new Fact(line.text(), line.color() == CultivationInkTheme.JADE ? Tone.LEAD : line.color() == CultivationInkTheme.MUTED ? Tone.DIM
                    : line.color() == CultivationInkTheme.RED ? Tone.BAD : Tone.PLAIN));
        }
        return new Reading(reading.kind(), List.copyOf(facts));
    }

    /** 没有招式可演的给 null。 */
    public static TechniqueDemo demo(PanelContext c, ResourceLocation id) {
        var definition = c.technique(id).orElse(null);
        if (definition == null) return null;
        return TechniqueTiles.demo(c, id, definition, c.profile() == null ? null : c.profile().learnedTechniques().get(id));
    }

    static String currentEffects(PanelContext c, ResourceLocation id) {
        return currentEffects(TechniqueGrowthRules.bundled().find(id).orElse(null), c.profile().learnedTechniques().get(id));
    }

    public static String currentEffects(TechniqueGrowthRules.Technique technique, TechniqueProgress progress) {
        var map = new EnumMap<Effect, Integer>(Effect.class);
        for (Effect effect : Effect.values()) {
            int bonus = TechniqueGrowth.bonus(technique, progress, effect);
            if (bonus != 0) map.put(effect, bonus);
        }
        return effectText(map);
    }

    public static String effectText(Map<Effect, Integer> values) {
        var lines = new ArrayList<String>();
        for (Effect effect : Effect.values()) if (values.getOrDefault(effect, 0) != 0) {
            int value = values.get(effect);
            String name = switch (effect) {
                case CULTIVATION -> "修为获取";
                case RECOVERY -> "灵力恢复";
                case DAMAGE -> "伤害";
                case QI_COST -> "耗灵";
                case FLAT_NORMAL -> "每批普通修为";
                case FLAT_STONE -> "每批灵石修为";
                case RECOVERY_QUARTERS -> "自然回灵";
            };
            String amount = !effect.fixed() ? String.format(Locale.ROOT, "%.1f%%", Math.abs(value) / 100.0)
                    : effect == Effect.RECOVERY_QUARTERS ? BigDecimal.valueOf(value).divide(BigDecimal.valueOf(4)).stripTrailingZeros().toPlainString() + " 点/秒"
                    : value + " 点";
            lines.add(name + (value > 0 ? " +" : " −") + amount);
        }
        return String.join("，", lines);
    }
}
