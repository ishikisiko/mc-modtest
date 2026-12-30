package com.example.yuanxian.client.cultivation.panel;

import com.example.yuanxian.aptitude.AptitudeLearning;
import com.example.yuanxian.aptitude.AptitudeRules;
import com.example.yuanxian.aptitude.AptitudeRuntime;
import com.example.yuanxian.client.cultivation.ClientCultivationState;
import com.example.yuanxian.combat.art.MentorshipSwordArt;
import com.example.yuanxian.cultivation.data.HeartLinkRules;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.data.TechniqueDefinition;
import com.example.yuanxian.cultivation.data.TechniqueTraits;
import com.example.yuanxian.cultivation.fate.FateReworkRules;
import com.example.yuanxian.cultivation.growth.TechniqueGrowth;
import com.example.yuanxian.cultivation.growth.TechniqueGrowthRules;
import com.example.yuanxian.cultivation.study.StudyStart;
import com.example.yuanxian.cultivation.technique.HeartTechniques;
import com.example.yuanxian.exploration.treasure.TreasureRules;
import com.example.yuanxian.item.TechniqueManualItem;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import static com.example.yuanxian.client.cultivation.panel.CultivationInkTheme.*;

/** 同一本功法在货单、背包、任务和已学列表中共用的读数。 */
record TechniqueReading(String title, String kind, String status, int statusColor, List<Line> lines) {
    record Line(String text, int color) {}
    enum Source { CATALOGUE, MANUAL, FRAGMENT, OPEN_ATLAS }

    static TechniqueReading read(PanelContext c, ResourceLocation id, TechniqueDefinition d, Source source,
                                 int comprehension, boolean expanded) {
        var profile = c.profile();
        var progress = profile == null ? null : profile.learnedTechniques().get(id);
        var rules = TechniqueGrowthRules.bundled();
        var growth = TechniqueGrowth.definition(rules, id, key -> c.technique(key).orElse(null)).orElse(null);
        boolean starter = ModCultivationRegistries.BASIC_BREATHING_TECHNIQUE_ID.equals(id);
        var requirements = requirements(c, id, d);
        var status = status(c, id, d);
        var lines = new ArrayList<Line>();
        String brief = PanelAssets.brief(id);
        if (source != Source.OPEN_ATLAS && !brief.isBlank()) lines.add(new Line(brief, INK));
        var effects = new ArrayList<Component>();
        TechniqueTiles.effects(effects, c, id, d, progress, profile == null
                ? d.requirements().minimumRealm().orElse(null) : profile.realmId());
        int shown = Math.min(2, effects.size());
        for (int i = 0; i < shown; i++) lines.add(new Line(effects.get(i).getString(), JADE));
        if (progress == null || expanded)
            for (String line : requirements) lines.add(new Line(line, INK));
        if (source == Source.FRAGMENT) {
            lines.add(new Line("手持 " + TreasureRules.INSTANCE.fragments() + " 张同名残卷右键合成", JADE));
        } else if (source == Source.MANUAL && progress == null) {
            var use = new ArrayList<String>();
            if (status.color() == JADE) use.add(starter ? "右键学习" : c.text("tooltip.yuanxian.manual.use"));
            if (comprehension > 0) use.add(c.text("tooltip.yuanxian.manual.comprehension",
                    TechniqueManualItem.comprehensionPercent(comprehension, d.study().points())));
            if (!use.isEmpty()) lines.add(new Line(String.join(" · ", use), JADE));
        }
        if (expanded) {
            for (int i = shown; i < effects.size(); i++) lines.add(new Line(effects.get(i).getString(), INK));
            traits(lines, id);
        }
        if (progress != null) {
            String stage = growth == null ? "" : rules.stageNames().get(growth.stage(progress.masteryPoints())) + " · ";
            lines.add(new Line(stage + "熟练度 " + progress.masteryPoints(), JADE));
            String gain = expanded && MentorshipSwordArt.ward(id).isEmpty() ? TechniqueFacts.currentEffects(growth, progress) : "";
            if (!gain.isEmpty()) lines.add(new Line(gain, JADE));
        } else if (expanded && !starter && !id.equals(FateReworkRules.HEART_ID)) {
            var study = d.study();
            String gates = study.gates() == 0 ? "" : "，过 " + study.gates() + " 关，每关消耗 " + study.gateStabilityCost() + " 点稳定度";
            lines.add(new Line("研读需 " + study.points() + " 点" + gates, MUTED));
        }
        if (expanded) {
            var heritage = new ArrayList<Component>();
            TechniqueTiles.heritage(heritage, c, id);
            for (var entry : heritage) lines.add(new Line(entry.getString(), MUTED));
        }
        var groups = new ArrayList<String>();
        groups.add(TechniqueTiles.grade(c, d));
        groups.add(TechniqueTiles.category(c, d));
        if (d.isCore()) groups.add(HeartTechniques.slot(d).title());
        String school = TechniqueTiles.school(c, d).map(Component::getString).orElse("");
        if (!school.isBlank()) groups.add(school);
        for (String element : TechniqueTiles.elements(c, d))
            if (!school.equals(element) && !school.equals(element + "法")) groups.add(element);
        String prefix = source == Source.FRAGMENT ? "残卷 · " : "";
        return new TechniqueReading(prefix + c.text(d.translationKey()), String.join(" · ", groups),
                status.text(), status.color(), List.copyOf(lines));
    }

    static void traits(List<Line> lines, ResourceLocation id) {
        var traits = TechniqueTraits.of(id);
        if (traits.isEmpty()) return;
        lines.add(new Line(String.join(" · ", traits.stream().map(t ->
                (t.role().equals("读取") ? "需要" : t.role()) + t.label()).toList()), JADE));
        var rules = TechniqueTraits.heartLinks();
        var attack = rules.attack().get(id);
        if (attack != null) {
            String bonus = "";
            if (attack.use() == HeartLinkRules.AttackUse.STRIKE) bonus = "伤害 +" + attack.percent() + "% · ";
            else if (attack.state() == TechniqueTraits.ContactState.ARMOR_BREAK)
                bonus = "护甲 -" + attack.percent() + "%，持续 " + TechniqueArtText.seconds(rules.armorTicks()) + " · ";
            lines.add(new Line(bonus + "同栏间隔 " + TechniqueArtText.seconds(attack.cooldown()), INK));
        }
        var defense = rules.defense().get(id);
        if (defense != null) {
            String bonus = switch (defense.use()) {
                case SHIELD -> "护盾上限为生命上限的 " + defense.healthPercent() + "% · ";
                case MEND -> "最多回复生命上限的 " + defense.healthPercent() + "% · ";
                case RETALIATE -> "";
            };
            lines.add(new Line(bonus + "同栏间隔 " + TechniqueArtText.seconds(rules.defenseCooldown()), INK));
        }
        var spirit = rules.spirit().get(id);
        if (spirit != null) lines.add(new Line("最多回灵 " + spirit.qi() + " · 同栏间隔 "
                + TechniqueArtText.seconds(rules.spiritCooldown()), INK));
        var passive = rules.passive().get(id);
        if (passive != null) {
            String label = switch (passive.use()) {
                case DURATION -> "持续时间";
                case STACK_DAMAGE -> "每层增伤效果";
                case ABSORPTION -> "护盾吸收量";
            };
            lines.add(new Line(label + " +" + passive.percent() + "%", INK));
        }
    }

    static List<String> requirements(PanelContext c, ResourceLocation id, TechniqueDefinition d) {
        if (id.equals(FateReworkRules.HEART_ID)) return List.of("传授：厚土圣胎");
        return requirements(c, d, TechniqueGrowth.definition(TechniqueGrowthRules.bundled(), id, key -> c.technique(key).orElse(null)).orElse(null),
                ModCultivationRegistries.BASIC_BREATHING_TECHNIQUE_ID.equals(id));
    }

    private static List<String> requirements(PanelContext c, TechniqueDefinition d,
                                              TechniqueGrowthRules.Technique growth, boolean starter) {
        if (starter) return List.of("需觉醒灵根");
        var conditions = new ArrayList<String>();
        var gate = d.requirements();
        gate.minimumRealm().ifPresent(realm -> conditions.add(gate.minimumStage()
                .map(stage -> c.stageName(realm, stage)).orElseGet(() -> c.realmName(realm)).getString()));
        var aptitudes = new LinkedHashMap<>(gate.minimumElementAptitude());
        for (var element : d.elements()) aptitudes.put(element, AptitudeLearning.requiredElement(d, element));
        aptitudes.forEach((id, points) -> {
            if (points > 0) conditions.add(AptitudeRuntime.name(id.getPath()) + " ≥ " + points);
        });
        int minimum = AptitudeRules.get().minimumForGrade(d.grade());
        if (minimum > 0) AptitudeLearning.weapon(c.registries(), d)
                .ifPresent(weapon -> conditions.add(AptitudeRuntime.name(weapon) + "资质 ≥ " + minimum));
        var result = new ArrayList<String>();
        result.add("研读：" + (conditions.isEmpty() ? "觉醒灵根" : String.join(" · ", conditions)));
        d.previous().ifPresent(previous -> {
            String book = "《" + c.techniqueName(previous).getString() + "》";
            if (growth != null && growth.requirePreviousMastery())
                result.add("前置：" + book + "圆满" + (growth.requirePreviousInsight() ? "并完成参悟" : ""));
            else result.add("前置：" + book);
        });
        return result;
    }

    private static Line status(PanelContext c, ResourceLocation id, TechniqueDefinition d) {
        if (c.profile() == null) return new Line("", MUTED);
        if (id.equals(FateReworkRules.HEART_ID) && !c.profile().learnedTechniques().containsKey(id))
            return new Line("天命专属", MUTED);
        var refusal = StudyStart.learnRefusal(id, c.profile(), key -> c.technique(key).orElse(null),
                key -> c.realm(key).orElse(null), key -> c.element(key).isPresent());
        if (refusal.isPresent()) {
            String reason = switch (refusal.get()) {
                case ALREADY_LEARNED -> "已学会";
                case NOT_AWAKENED -> "未觉醒";
                case REALM_TOO_LOW -> "境界不足";
                case AFFINITY_TOO_LOW -> "灵根不足";
                case PREVIOUS_REQUIRED -> "缺少前置";
                case PREVIOUS_MASTERY_REQUIRED -> "前置未圆满";
                case PREVIOUS_INSIGHT_REQUIRED -> "前置未参悟";
                default -> "暂不可学";
            };
            return new Line(reason, refusal.get() == StudyStart.Refusal.ALREADY_LEARNED ? MUTED : RED);
        }
        if (ModCultivationRegistries.BASIC_BREATHING_TECHNIQUE_ID.equals(id)) return new Line("可学习", JADE);
        var missing = AptitudeLearning.shortfall(c.registries(), d, key -> {
            if (AptitudeRules.get().elements().contains(key))
                return c.profile().spiritualRoot().map(root -> root.points().getOrDefault(
                        ResourceLocation.fromNamespaceAndPath("yuanxian", key), 0)).orElse(0);
            return ClientCultivationState.snapshot().map(snapshot -> snapshot.aptitudes().scores().get(key)).orElse(0);
        });
        return missing.map(gap -> new Line(AptitudeRuntime.name(gap.id()) + "差 " + (gap.required() - gap.actual()), RED))
                .orElseGet(() -> new Line("可研读", JADE));
    }
}
