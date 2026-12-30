package com.example.yuanxian.client.hmenu;

import com.example.yuanxian.client.cultivation.panel.PanelContext;
import com.example.yuanxian.combat.runtime.PoiseRules;
import com.example.yuanxian.cultivation.CultivationProfile;
import com.example.yuanxian.cultivation.CultivationStats;
import com.example.yuanxian.cultivation.fate.EverlastingRules;
import com.example.yuanxian.cultivation.nascent.NascentTrial;
import com.example.yuanxian.cultivation.technique.HeartTechniques;
import com.example.yuanxian.cultivation.tribulation.SpiritTrial;
import com.example.yuanxian.enchanting.SealRune;
import com.example.yuanxian.equipment.immortal.ArmorSetEquipment;
import com.example.yuanxian.equipment.immortal.ArmorSetRules;
import com.example.yuanxian.equipment.traits.InnateGearCombat;
import com.example.yuanxian.stats.CultivationStatsRules;
import com.example.yuanxian.stats.CultivationStatsRules.Body;
import com.example.yuanxian.stats.RealmKey;
import com.example.yuanxian.stats.StatsRules;
import com.example.yuanxian.stats.runtime.ModStatsAttributes;
import com.example.yuanxian.stats.runtime.StatsRuntime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.ToDoubleFunction;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;

/** 把一项属性拆成来源。读的是服务器同步过来的属性修饰，合计就是角色身上的实际数值。 */
final class StatSheet {
    record Part(String name, double amount) { }

    private static final List<String> REALMS = List.of("mortal", "qi_refining", "foundation_establishment", "golden_core", "nascent_soul",
            "spirit_transformation");
    private static final int[] STAGES = {2, 9, 3, 3, 3, 3};

    private StatSheet() { }

    static String number(double value) {
        double shown = Math.round(value * 100) / 100.0;
        return shown == Math.rint(shown) ? String.format(Locale.ROOT, "%.0f", shown)
                : String.format(Locale.ROOT, "%.2f", shown).replaceAll("0$", "");
    }
    static String signed(double value) { return (value < 0 ? "−" : "+") + number(Math.abs(value)); }
    static String percent(double share) { return signed(share * 100) + "%"; }

    /** 从炼气到当前境界，每个大境界各加了多少。 */
    static List<Part> realms(PanelContext c, ToDoubleFunction<Body> value) {
        var profile = c.profile();
        var rules = CultivationStatsRules.bundled();
        var out = new ArrayList<Part>();
        try {
            RealmKey key = StatsRules.bundled().playerKey(profile.realmId().toString(), profile.stageId().toString());
            int last = REALMS.indexOf(profile.realmId().getPath());
            double before = value.applyAsDouble(rules.reference());
            for (int i = last == 0 ? 0 : 1; i <= last; i++) {
                int stage = i == last ? key.stage() : STAGES[i] - 1;
                double now = value.applyAsDouble(rules.at(new RealmKey("yuanxian:" + REALMS.get(i), stage), profile.foundationQuality(),
                        profile.goldenCoreQuality(), profile.memory().nascentQuality(), profile.memory().spiritQuality()));
                String name = i == last ? c.stageName(profile.realmId(), profile.stageId()).getString()
                        : c.text("cultivation.realm.yuanxian." + REALMS.get(i));
                String quality = quality(profile, i);
                out.add(new Part(quality.isEmpty() ? name : name + "，" + quality, now - before));
                before = now;
            }
        } catch (IllegalArgumentException unsupported) {
            return List.of();
        }
        return out;
    }

    /** 大境界序号：筑基二、金丹三、元婴四、化神五。没有品级时为空。 */
    static String quality(CultivationProfile p, int realm) {
        return switch (realm) {
            case 2 -> p.foundationQuality() > 0 ? CultivationStats.foundationName(p.foundationQuality()) : "";
            case 3 -> p.goldenCoreQuality() > 0 ? CultivationStats.goldenName(p.goldenCoreQuality()) : "";
            case 4 -> p.memory().nascentQuality() > 0 ? NascentTrial.qualityName(p.memory().nascentQuality()) : "";
            case 5 -> p.memory().spiritQuality() > 0 ? SpiritTrial.Route.values()[p.memory().spiritQuality() - 1].title() : "";
            default -> "";
        };
    }

    private static final Map<String, String> NAMES = Map.ofEntries(
            Map.entry("stats.heart_health", "心法"), Map.entry("stats.heart_attack", "心法"), Map.entry("stats.heart_defense", "心法"),
            Map.entry("stats.heart_flat_penetration", "心法"), Map.entry("stats.heart_armor", "心法"),
            Map.entry("stats.heart_armor_toughness", "心法"), Map.entry("stats.heart_knockback_resistance", "心法"),
            Map.entry("stats.heart_physical_resistance", "心法"),
            Map.entry("heart_link_attack", "心法招式"), Map.entry("heart_link_defense", "心法招式"),
            Map.entry("stats.body_tempering", "淬体"), Map.entry("fate_health", "天命"), Map.entry("fate_speed", "天命"),
            Map.entry("fate_earth_resistance", "天命"), Map.entry("fate_water_resistance", "天命"),
            Map.entry("spirit_body_health", "灵体"), Map.entry("spirit_body_defense", "灵体"),
            Map.entry("everlasting_health", "长生道胎"), Map.entry("everlasting_defense", "长生道胎"), Map.entry("everlasting_attack", "长生道胎"),
            Map.entry("wind_step_speed", "踏风步"), Map.entry("phoenix_ember_speed", "余烬"), Map.entry("ascendant_flow_speed", "护身功法"),
            Map.entry("kitchen/ground_speed", "灵膳"), Map.entry("armor_set/dodge_speed", "套装"), Map.entry("guard_speed", "正在格挡"),
            Map.entry("sword_armor_break", "被破甲"), Map.entry("foundation_root_speed", "被定住"), Map.entry("foundation_slow_speed", "被减速"));

    private static Map<ResourceLocation, String> labels(Player player, Holder<Attribute> attribute) {
        var names = new HashMap<ResourceLocation, String>();
        for (var kind : ArmorSetRules.Kind.values()) names.put(kind.source(), ArmorSetRules.get(kind).name() + "套装");
        for (var effect : player.getActiveEffects())
            effect.getEffect().value().createModifiers(effect.getAmplifier(), (holder, modifier) -> {
                if (holder.equals(attribute)) names.put(modifier.id(), Component.translatable(effect.getDescriptionId()).getString());
            });
        for (var slot : EquipmentSlot.values()) {
            var stack = player.getItemBySlot(slot);
            if (!stack.isEmpty()) stack.forEachModifier(slot, (holder, modifier) -> {
                if (holder.equals(attribute)) names.put(modifier.id(), stack.getHoverName().getString());
            });
        }
        return names;
    }

    private static String name(ResourceLocation id, Map<ResourceLocation, String> labels) {
        String known = labels.get(id);
        if (known != null) return known;
        String path = id.getPath();
        if (id.getNamespace().equals("yuanxian")) {
            known = NAMES.get(path);
            if (known != null) return known;
            if (path.startsWith("talisman_")) return "符箓";
            if (path.startsWith("innate")) return "器物词条";
        }
        return path.equals("sprinting") ? "疾跑" : "其他";
    }

    /** 逐条列来源，最后给合计。share 表示这项属性本身是比例。 */
    static Tip explain(Tip tip, PanelContext c, Holder<Attribute> attribute, String total, boolean share, ToDoubleFunction<Body> realm,
                       ResourceLocation realmId) {
        var player = c.minecraft().player;
        var instance = player == null ? null : player.getAttribute(attribute);
        if (instance == null) return tip;
        var labels = labels(player, attribute);
        var flat = new ArrayList<Part>();
        var scaled = new ArrayList<Part>();
        if (instance.getBaseValue() != 0) flat.add(new Part("本身", instance.getBaseValue()));
        for (var modifier : instance.getModifiers()) {
            if (modifier.id().equals(realmId) && realm != null) {
                var parts = realms(c, realm);
                if (Math.abs(parts.stream().mapToDouble(Part::amount).sum() - modifier.amount()) < .02) {
                    parts.stream().filter(part -> part.amount() != 0).forEach(flat::add);
                    continue;
                }
                flat.add(new Part(c.stageName(c.profile().realmId(), c.profile().stageId()).getString(), modifier.amount()));
                continue;
            }
            if (modifier.amount() == 0) continue;
            (modifier.operation() == Operation.ADD_VALUE ? flat : scaled).add(new Part(name(modifier.id(), labels), modifier.amount()));
        }
        for (var part : merge(flat)) tip.pair(part.name, share ? percent(part.amount) : part.name.equals("本身") ? number(part.amount) : signed(part.amount));
        for (var part : merge(scaled)) tip.pair(part.name, percent(part.amount));
        return tip.total(total, share ? number(instance.getValue() * 100) + "%" : number(instance.getValue()));
    }

    /** 同名的加在一起，保持先后。 */
    private static List<Part> merge(List<Part> parts) {
        var out = new java.util.LinkedHashMap<String, Double>();
        for (var part : parts) out.merge(part.name, part.amount, Double::sum);
        return out.entrySet().stream().map(e -> new Part(e.getKey(), e.getValue())).toList();
    }

    private static double value(PanelContext c, Holder<Attribute> attribute) {
        var player = c.minecraft().player;
        return player == null || player.getAttribute(attribute) == null ? 0 : player.getAttributeValue(attribute);
    }

    static double health(PanelContext c) { return value(c, Attributes.MAX_HEALTH); }
    static double attack(PanelContext c) { return value(c, Attributes.ATTACK_DAMAGE); }
    static double defense(PanelContext c) { return value(c, ModStatsAttributes.BODY_DEFENSE); }

    static Tip healthTip(PanelContext c) {
        var player = c.minecraft().player;
        var tip = Tip.of("生命", "现有 " + number(player.getHealth()) + " / " + number(player.getMaxHealth())).icon("hp");
        explain(tip, c, Attributes.MAX_HEALTH, "生命上限", false, Body::health, StatsRuntime.REALM_HEALTH);
        if (player.getAbsorptionAmount() > 0) tip.rule().pair("额外吸收", number(player.getAbsorptionAmount()));
        return tip;
    }

    static Tip attackTip(PanelContext c) {
        var tip = Tip.of("攻击", "算上手里的兵器").icon("atk");
        explain(tip, c, Attributes.ATTACK_DAMAGE, "攻击", false, Body::attack, StatsRuntime.REALM_ATTACK);
        tip.rule();
        double through = value(c, ModStatsAttributes.FLAT_DEFENSE_PENETRATION);
        if (through > 0) tip.pair("无视肉身防御", number(through));
        return tip.pair("每秒出手", number(value(c, Attributes.ATTACK_SPEED)) + " 次");
    }

    static Tip defenseTip(PanelContext c) {
        var tip = Tip.of("肉身防御").icon("def");
        explain(tip, c, ModStatsAttributes.BODY_DEFENSE, "肉身防御", false, Body::defense, StatsRuntime.REALM_DEFENSE);
        tip.rule().pair("护甲", number(value(c, Attributes.ARMOR)));
        if (value(c, Attributes.ARMOR_TOUGHNESS) > 0) tip.pair("护甲韧性", number(value(c, Attributes.ARMOR_TOUGHNESS)));
        record Resist(String name, Holder<Attribute> attribute) { }
        for (var each : List.of(new Resist("物理抗性", ModStatsAttributes.PHYSICAL_RESISTANCE), new Resist("金系抗性", ModStatsAttributes.METAL_RESISTANCE),
                new Resist("木系抗性", ModStatsAttributes.WOOD_RESISTANCE), new Resist("水系抗性", ModStatsAttributes.WATER_RESISTANCE),
                new Resist("火系抗性", ModStatsAttributes.FIRE_RESISTANCE), new Resist("土系抗性", ModStatsAttributes.EARTH_RESISTANCE)))
            if (value(c, each.attribute) != 0) tip.pair(each.name, number(value(c, each.attribute) * 100) + "%");
        return tip;
    }

    static PoiseRules.PlayerCapacity poise(PanelContext c, double boneBonus) {
        var profile = c.profile();
        RealmKey realm;
        try {
            realm = StatsRules.bundled().playerKey(profile.realmId().toString(), profile.stageId().toString());
        } catch (IllegalArgumentException unsupported) {
            realm = new RealmKey("mortal", 0);
        }
        var kind = ArmorSetRules.Kind.ZIXIAO;
        double bonus = ArmorSetEquipment.eligible(c.minecraft().player, profile, kind, 2) ? ArmorSetRules.get(kind).two() : 0;
        return PoiseRules.get().playerCapacity(realm, boneBonus, bonus);
    }

    static Tip poiseTip(PanelContext c, PoiseRules.PlayerCapacity poise) {
        var tip = Tip.of("韧性", "耗尽时会失衡，打断当前招式").icon("rock");
        tip.pair(c.stageName(c.profile().realmId(), c.profile().stageId()).getString(), number(poise.base()));
        if (poise.boneBonus() > 0)
            tip.pair("炼骨 " + percent(poise.boneBonus()), signed(poise.base() * poise.boneBonus()));
        if (poise.setBonus() > 0)
            tip.pair(ArmorSetRules.get(ArmorSetRules.Kind.ZIXIAO).name() + "两件 " + percent(poise.setBonus()),
                    signed(poise.base() * poise.setBonus()));
        return tip.total("韧性上限", number(poise.total()))
                .pair("慢招期间", number(poise.total() * PoiseRules.get().heavyFactor()));
    }

    static Tip powerTip(PanelContext c) {
        var p = c.profile();
        LivingEntity player = c.minecraft().player;
        var tip = Tip.of("灵力", "现有 " + p.currentSpiritualPower() + " / " + c.spiritualPowerCap()).icon("qi");
        for (var part : realms(c, Body::power)) if (part.amount() != 0) tip.pair(part.name(), signed(part.amount()));
        if (c.fates().confirmed()) for (String id : c.fates().selected()) {
            var fate = c.fateDefinitions().get(id);
            double bonus = fate == null || !fate.active(p.spiritualRoot()) ? 0 : fate.effect("power_cap_bonus");
            if (bonus != 0) tip.pair(c.text(fate.translationKey()), percent(bonus));
        }
        int heart = HeartTechniques.spiritCapacity(c.registries(), p);
        if (heart > 0) tip.pair("心法", signed(heart));
        long set = ArmorSetEquipment.spiritBonus(player, p);
        if (set > 0) tip.pair(ArmorSetRules.get(ArmorSetRules.Kind.YUHENG).name() + "套装", signed(set));
        double seal = SealRune.JULING.worn(player, EquipmentSlot.HEAD);
        if (seal > 0) tip.pair("聚灵封印", percent(seal));
        double gear = InnateGearCombat.capacityBonus(player);
        if (gear > 0) tip.pair("器物词条", percent(gear));
        return tip.total("灵力上限", Long.toString(c.spiritualPowerCap()));
    }

    static Tip lifeTip(PanelContext c) {
        var time = c.time();
        var tip = Tip.of("寿元", c.remainingLifespanValue()).icon("life");
        if (time == null || !time.lifespanAvailable()) return tip;
        var realm = c.realm(c.profile().realmId()).map(r -> r.maximumLifespanYears()).orElse(0);
        if (realm > 0) tip.pair(c.realmName(c.profile().realmId()).getString() + "寿元", realm + " 年");
        if (realm > 0 && time.maximumLifespanYears() > realm) tip.pair("长生道胎", "+" + (time.maximumLifespanYears() - realm) + " 年");
        double year = (double) time.ticksPerDay() * time.daysPerYear();
        return tip.pair("已过", "−" + (int) Math.floor(time.lifespanConsumedTicks() / year) + " 年").total("剩余", life(c) + " 年")
                .rule().pair("宗历", c.calendarValue()).pair("一年", time.daysPerYear() + " 天，每月 " + time.daysPerMonth() + " 天");
    }

    /** 剩余年数，数据没到时为短横。 */
    static String life(PanelContext c) {
        var time = c.time();
        if (time == null || !time.lifespanAvailable()) return "—";
        double year = (double) time.ticksPerDay() * time.daysPerYear();
        return time.exhausted() ? "0" : Integer.toString((int) Math.ceil(time.remainingLifespanTicks() / year));
    }
}
