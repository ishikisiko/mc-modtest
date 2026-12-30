package com.example.yuanxian.client.cultivation.panel;

import com.example.yuanxian.combat.art.ArtDefinition;
import com.example.yuanxian.combat.art.MentorshipSwordArt;
import com.example.yuanxian.combat.art.RealmArtTimeline;
import com.example.yuanxian.combat.definition.CombatSkillDefinition;
import com.example.yuanxian.combat.definition.CombatStyles;
import com.example.yuanxian.combat.elemental.ElementalRules;
import com.example.yuanxian.combat.elemental.ElementalSpell;
import com.example.yuanxian.combat.runtime.DefenseRules;
import com.example.yuanxian.cultivation.data.TechniqueDefinition;
import com.example.yuanxian.cultivation.data.TechniqueEffects;
import com.example.yuanxian.cultivation.growth.TechniqueCombatGrowth;
import com.example.yuanxian.cultivation.growth.TechniqueGrowth;
import com.example.yuanxian.legacy.LegacyRules;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** 悬停时读取招式本身的数值，计入修习阶段和升炼，不假定装备、敌人或命中条件。 */
final class TechniqueArtText {
    private TechniqueArtText() {}

    static void append(List<Component> lines, ResourceLocation id, TechniqueDefinition definition, TechniqueCombatGrowth growth) {
        var effects = definition.effects().orElse(null);
        if (effects == null) return;
        var art = ArtDefinition.find(id).orElse(null);
        if (art != null) {
            long cost = TechniqueGrowth.cost(art.qiCost(), growth.costMultiplier());
            lines.add(Component.literal("耗灵 " + cost + " · 冷却 " + seconds(growth.cooldown(art.cooldownTicks()))));
            if (art.realmTimeline().isPresent()) realm(lines, art.realmTimeline().get(), growth);
            else if (art.elemental().isPresent()) spell(lines, art.elemental().get().grown(growth), growth.damage());
            else if (art.family().equals("legacy")) LegacyRules.get().art(id).ifPresent(spec -> legacy(lines, spec, growth));
            else weapon(lines, art, growth);
        } else if (effects.active().isPresent()) {
            var active = effects.active().get();
            CombatStyles.bundled().skill(active.skill()).ifPresent(skill ->
                    wave(lines, growth.wave(skill, id), active.qiCost(), growth));
        } else if (effects.movement().isPresent() || effects.guard().isPresent()) {
            var rules = DefenseRules.get();
            effects.movement().ifPresent(base -> {
                var move = growth.dodge(base);
                lines.add(Component.literal("空闪耗灵 " + move.qiCost() + " · 冷却 " + seconds(move.cooldownTicks())));
                lines.add(Component.literal("闪身 " + number(move.dashDistance()) + " 格 · 无敌 " + seconds(move.invulnerableTicks())));
                lines.add(Component.literal("地面闪身不耗灵 · 出招中闪身 " + number(rules.combatDistance()) + " 格"));
            });
            effects.guard().ifPresent(guard -> guard(lines, id, growth, guard, rules));
            var special = rules.specials().get(id.getPath());
            if (special != null) lines.add(Component.literal("特殊效果" + (special.cost() == 0 ? "" : "耗灵 " + special.cost())
                    + " · 冷却 " + seconds(special.cooldown())));
        }
    }

    private static void guard(List<Component> lines, ResourceLocation id, TechniqueCombatGrowth growth,
                              TechniqueEffects.Guard guard, DefenseRules rules) {
        String direction = guard.allAround() ? "全身" : "正面";
        String rate = guard.ranged() == guard.reduction() ? percent(guard.reduction())
                : "近战 " + percent(guard.reduction()) + "，远程 " + percent(guard.ranged());
        lines.add(Component.literal(direction + "减伤 " + rate + " · 移速 " + percent(guard.speed())));
        if (id.getPath().equals("buhuai_shen")) {
            lines.add(Component.literal("每击最多承受生命上限的 " + percent(rules.bodyDamageLimit()) + "，持续至多 " + seconds(rules.bodyTicks())));
        } else {
            double absorbed = rules.absorbedPerQi() / (guard.costScale() * growth.guardCost());
            lines.add(Component.literal("每挡下 " + number(absorbed) + " 点伤害耗灵 1，向上取整"));
            lines.add(Component.literal("每击防护上限 " + number(growth.guardCap(rules.guardCap()))
                    + (guard.reserveTicks() > 0 ? "，每层势另加 " + number(rules.capPerCharge()) : "")));
        }
        lines.add(Component.literal(weaponName(guard.weapon()) + (guard.casting() ? " · 可同时出招" : " · 护身时不能出招")));
    }

    private static void wave(List<Component> lines, CombatSkillDefinition skill, int base, TechniqueCombatGrowth growth) {
        long low = TechniqueGrowth.cost(skill.qiCost(base, 0), growth.costMultiplier());
        long full = TechniqueGrowth.cost(skill.qiCost(base, 255), growth.costMultiplier());
        double damage = skill.damageMultiplier() * growth.damage();
        lines.add(Component.literal("耗灵 " + low + "～" + full + " · 冷却 " + number(skill.cooldownTicks(0) / 20.0)
                + "～" + seconds(skill.cooldownTicks(255))));
        lines.add(Component.literal("射程 " + number(skill.range()) + "～" + number(skill.range(255)) + " 格 · 伤害 "
                + number(damage) + "～" + multiple(damage * skill.scale(255))));
        lines.add(Component.literal("蓄满 " + seconds(skill.chargeTicks()) + " · 最多贯穿 " + skill.maximumTargets() + " 个目标"));
    }

    private static void realm(List<Component> lines, RealmArtTimeline spec, TechniqueCombatGrowth growth) {
        double reach = spec.phases().stream().map(phase -> growth.footprint(phase.area()))
                .mapToDouble(area -> area.center().horizontalDistance() + area.radius()).max().orElse(0);
        lines.add(Component.literal(spec.role() + " · 范围 " + number(reach) + " 格 · 最多 " + growth.targets(spec.targets()) + " 个目标"));
        lines.add(Component.literal("动作 " + seconds(spec.length()) + " · 每个目标最多 " + spec.perEnemy() + " 段"));
        var groups = new LinkedHashMap<Integer, List<RealmArtTimeline.Strike>>();
        for (var strike : spec.strikes())
            groups.computeIfAbsent(strike.group(), ignored -> new java.util.ArrayList<>()).add(strike);
        for (var strikes : groups.values()) {
            var hit = strikes.getFirst();
            String peak = hit.peak() > 0 ? "，最高 " + multiple(hit.peak() / 100.0 * growth.damage()) : "";
            String count = strikes.size() > 1 ? "，共 " + strikes.size() + " 段" : "";
            lines.add(Component.literal(hit.label() + " " + multiple(hit.base() / 100.0 * growth.damage()) + peak + count
                    + "，最多 " + growth.targets(hit.targets()) + " 个目标"));
        }
    }

    private static void weapon(List<Component> lines, ArtDefinition art, TechniqueCombatGrowth growth) {
        var sword = MentorshipSwordArt.find(art.id()).orElse(null);
        if (sword != null) {
            mentorSword(lines, sword, growth);
            return;
        }
        var lock = art.lock().orElse(null);
        if (lock != null) {
            double damage = art.phases().getFirst().damage() * growth.damage();
            lines.add(Component.literal("锁定距离 " + number(growth.reach(lock.range())) + " 格 · 半径 " + number(growth.radius(lock.radius())) + " 格"));
            lines.add(Component.literal(lock.strikes() + " 段，每段 " + multiple(damage)
                    + (lock.finalMultiplier() == 1 ? "" : "，末段 " + multiple(damage * lock.finalMultiplier()))));
            if (lock.hasSplash()) lines.add(Component.literal("周围目标承受主目标伤害的 " + percent(lock.splashMultiplier())));
            armorBreak(lines, lock.armorBreakFraction(), lock.armorBreakTicks());
            return;
        }
        if (art.phases().size() > 1) {
            double reach = art.phases().stream().map(growth::phase).mapToDouble(ArtDefinition.Phase::reach).max().orElse(0);
            var damage = art.phases().stream().map(hit -> number(hit.damage() * growth.damage())).toList();
            lines.add(Component.literal("伤害 " + String.join(" / ", damage) + " 倍 · 最远 " + number(reach) + " 格"));
        }
        if (art.guardReduction() > 0)
            lines.add(Component.literal("起手减伤 " + percent(art.guardReduction()) + " · 反击 " + multiple(art.counterMultiplier())));
        for (int i = 0; i < art.phases().size(); i++) {
            var hit = growth.phase(art.phases().get(i));
            lines.add(Component.literal("第 " + (i + 1) + " 段  " + multiple(hit.damage() * growth.damage()) + " · "
                    + number(hit.reach()) + " 格 · 最多 " + hit.targets() + " 个目标"));
        }
    }

    private static void mentorSword(List<Component> lines, MentorshipSwordArt sword, TechniqueCombatGrowth growth) {
        String duration = seconds(sword.durationTicks());
        String radius = number(growth.radius(sword.radius())) + " 格";
        switch (sword.kind()) {
            case SWEEP -> {
                lines.add(Component.literal("射程 " + number(growth.reach(sword.range())) + " 格 · 剑气宽 "
                        + number(growth.width(sword.radius()) * 2) + " 格"));
                lines.add(Component.literal("伤害 " + multiple(sword.damage() * growth.damage())
                        + " · 最多贯穿 " + growth.targets(sword.targets()) + " 个目标"));
            }
            case BARRAGE -> {
                lines.add(Component.literal("前方 " + number(sword.range()) + " 格布阵 · 半径 " + radius));
                lines.add(Component.literal("持续 " + duration + "，每 " + seconds(sword.intervalTicks()) + " 攻击一次"));
                lines.add(Component.literal("每次伤害 " + multiple(sword.damage() * growth.damage())
                        + " · 最多击退 " + growth.targets(sword.targets()) + " 个目标"));
            }
            case ORBIT -> lines.add(Component.literal("飞剑随身最多 " + duration + "，可抵挡 " + sword.arrows() + " 支箭"));
            case SANCTUARY -> {
                lines.add(Component.literal("布阵距离 " + number(growth.reach(sword.range())) + " 格 · 半径 " + radius));
                lines.add(Component.literal("持续 " + duration + " · 阵内同伴减伤 " + percent(sword.reduction())));
                lines.add(Component.literal("全阵共可抵挡 " + sword.arrows() + " 支箭"));
            }
        }
    }

    private static void spell(List<Component> lines, ElementalSpell spell, double damageScale) {
        if (spell.role().equals("aura")) {
            lines.add(Component.literal("半径 " + number(spell.radius()) + " 格 · 持续 "
                    + seconds(ElementalRules.integer("fire_ring_ticks", 1, 1200)) + " · 灼伤 " + multiple(spell.damage() * damageScale)));
        } else if (spell.role().equals("escape")) {
            lines.add(Component.literal("最远移动 " + number(spell.range()) + " 格 · 起手 " + seconds(spell.windup())));
        } else {
            double reach = spell.shape().equals("cone") ? spell.footprintRadius() : spell.range();
            lines.add(Component.literal("距离 " + number(reach) + " 格 · 每段 " + multiple(spell.damage() * damageScale)
                    + " · 最多 " + spell.targets() + " 个目标"));
            if (spell.pulses() > 1) lines.add(Component.literal("半径 " + number(spell.radius()) + " 格，共 "
                    + spell.pulses() + " 段，间隔 " + seconds(spell.interval())));
            else if (spell.shape().equals("burst") || spell.shape().equals("impact"))
                lines.add(Component.literal("作用半径 " + number(spell.radius()) + " 格"));
        }
        if (spell.slowTicks() > 0) lines.add(Component.literal("迟滞 " + seconds(spell.slowTicks())));
        armorBreak(lines, spell.armorBreak(), spell.armorTicks());
        if (spell.dot()) lines.add(Component.literal("每 " + seconds(ElementalRules.integer("dot_interval_ticks", 1, 100))
                + " 造成 " + multiple(ElementalRules.number("dot_multiplier", .01, 2)) + " 伤害，持续 "
                + seconds(ElementalRules.integer("dot_lifetime_ticks", 1, 400))));
    }

    private static void legacy(List<Component> lines, LegacyRules.Art art, TechniqueCombatGrowth growth) {
        lines.add(Component.literal("最远 " + number(growth.reach(art.range())) + " 格 · 最长 " + seconds(art.duration()) + " · 再次触发不耗灵"));
        double radius = art.mode().equals("sword") ? growth.width(art.radius()) : growth.radius(art.radius());
        if (art.damage() > 0) lines.add(Component.literal("半径 " + number(radius) + " 格 · 伤害 " + multiple(art.damage() * growth.damage())));
        art.item().ifPresent(item -> lines.add(Component.literal("需手持").append(Component.translatable(item.toLanguageKey("item")))));
    }

    private static void armorBreak(List<Component> lines, double fraction, int ticks) {
        if (fraction > 0) lines.add(Component.literal("削弱 " + percent(fraction) + " 护甲，持续 " + seconds(ticks)));
    }

    private static String weaponName(String weapon) {
        return switch (weapon) {
            case "sword" -> "需持剑";
            case "spear" -> "需持枪";
            case "fist" -> "需戴拳套";
            default -> "不限兵器";
        };
    }

    private static String multiple(double value) { return number(value) + " 倍"; }
    static String seconds(int ticks) { return number(ticks / 20.0) + " 秒"; }
    private static String percent(double fraction) { return number(100 * fraction) + "%"; }
    private static String number(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }
}
