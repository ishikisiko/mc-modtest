package com.example.yuanxian.client.hmenu;

import com.example.yuanxian.aptitude.AptitudeRules;
import com.example.yuanxian.client.cultivation.ClientCultivationState;
import com.example.yuanxian.client.cultivation.panel.PanelContext;
import com.example.yuanxian.client.cultivation.panel.TechniqueFacts;
import com.example.yuanxian.combat.art.ArtDefinition;
import com.example.yuanxian.combat.art.MentorshipSwordArt;
import com.example.yuanxian.combat.definition.CombatStyles;
import com.example.yuanxian.combat.runtime.AirMovementRules;
import com.example.yuanxian.combat.runtime.DefenseRules;
import com.example.yuanxian.cultivation.TechniqueProgress;
import com.example.yuanxian.cultivation.data.HeartMethod;
import com.example.yuanxian.cultivation.data.TechniqueCategory;
import com.example.yuanxian.cultivation.data.TechniqueDefinition;
import com.example.yuanxian.cultivation.data.TechniqueEffects;
import com.example.yuanxian.cultivation.growth.TechniqueCombatGrowth;
import com.example.yuanxian.cultivation.growth.TechniqueGrowth;
import com.example.yuanxian.cultivation.growth.TechniqueGrowthRules;
import com.example.yuanxian.cultivation.growth.TechniqueGrowthRules.Effect;
import com.example.yuanxian.cultivation.growth.TechniqueRefinement;
import com.example.yuanxian.cultivation.growth.TechniqueTrainingData;
import com.example.yuanxian.cultivation.growth.TechniqueVariantData;
import com.example.yuanxian.cultivation.meditation.InventoryBatchRemoval;
import com.example.yuanxian.cultivation.technique.HeartTechniques;
import com.example.yuanxian.spiritstone.SpiritStoneDenominations;
import java.math.BigInteger;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import net.minecraft.resources.ResourceLocation;

/** 一门功法修到哪一步、下一步涨什么、要花什么。规则都来自随包数据，这里只读不算。 */
record ArtGrowth(ResourceLocation id, TechniqueDefinition definition, TechniqueGrowthRules.Technique spec, TechniqueProgress progress, int stage,
                 TechniqueRefinement.Offer offer) {
    static final TechniqueGrowthRules RULES = TechniqueGrowthRules.bundled();

    /** 没学会或没有修习条目时给 null。 */
    static ArtGrowth of(PanelContext c, ResourceLocation id) {
        var definition = c.technique(id).orElse(null);
        var progress = c.profile().learnedTechniques().get(id);
        if (definition == null || progress == null) return null;
        var spec = TechniqueGrowth.definition(RULES, id, key -> c.technique(key).orElse(null)).orElse(null);
        if (spec == null) return null;
        int stage = spec.stage(progress.masteryPoints());
        return new ArtGrowth(id, definition, spec, progress, stage, TechniqueGrowth.mastered(spec, progress) ? offer(c, id) : null);
    }

    private static TechniqueRefinement.Offer offer(PanelContext c, ResourceLocation id) {
        return TechniqueRefinement.offer(c.registries(), c.profile(), id, key -> {
            if (AptitudeRules.get().elements().contains(key))
                return c.profile().spiritualRoot().map(root -> root.points().getOrDefault(ResourceLocation.fromNamespaceAndPath("yuanxian", key), 0)).orElse(0);
            return ClientCultivationState.snapshot().map(s -> s.aptitudes().scores().get(key)).orElse(0);
        }).orElse(null);
    }

    static String stageName(int stage) { return RULES.stageNames().get(stage); }
    boolean mastered() { return TechniqueGrowth.mastered(spec, progress); }
    /** 从入门到圆满走了多少，单位是阶。 */
    double at() {
        if (stage >= spec.thresholds().size() - 1) return stage;
        double from = spec.thresholds().get(stage), to = spec.thresholds().get(stage + 1);
        return stage + Math.clamp((progress.masteryPoints() - from) / Math.max(1, to - from), 0, 1);
    }

    int price() { return offer != null ? offer.price().stones() : spec.practiceStones(); }
    boolean affordable(PanelContext c) { return c.minecraft().player != null && InventoryBatchRemoval.hasGrowthPrice(c.minecraft().player, price()); }
    /** 还有路可走，而且条件和灵石都够。 */
    boolean ready(PanelContext c) { return (!mastered() || offer != null && offer.ready()) && affordable(c); }
    String action(PanelContext c) { return !mastered() ? "修习" : offer == null ? "圆满" : "升炼"; }

    static String stones(int amount) {
        return SpiritStoneDenominations.get().decompose(BigInteger.valueOf(amount)).entrySet().stream().map(e -> e.getValue() + switch (e.getKey().getPath()) {
            case "medium_grade" -> " 中品";
            case "high_grade" -> " 上品";
            default -> " 下品";
        }).collect(Collectors.joining(" "));
    }

    Tip practiceTip(PanelContext c, boolean running) {
        if (running) {
            var status = c.meditation();
            var tip = Tip.of("收功", c.sessionText()).icon("cave");
            if (status.refinementDuration() > 0) tip.pair("还要", Math.ceilDiv(status.refinementRemaining(), 20) + " 秒");
            return tip.text("已经结算的修习都留着。");
        }
        if (mastered() && offer == null) return Tip.of("圆满", "已达当前上限").icon("cave");
        String realm = offer == null ? "" : c.realmName(offer.realm()).getString();
        var tip = Tip.of(offer == null ? "闭关修习" : "升炼到" + realm, stageName(stage) + "　" + Math.min(progress.masteryPoints(), spec.cap()) + " / " + spec.cap()).icon("cave");
        if (offer == null) tip.pair("每 " + RULES.practiceTicks() / 20 + " 秒", "修习 +" + spec.practiceGain());
        else tip.pair("用时", offer.price().ticks() / 20 + " 秒");
        tip.pair("耗灵石", stones(price()), affordable(c) ? 0xffdcd7cf : Board.BAD);
        if (offer == null && spec.hitGain() > 0) {
            boolean ward = MentorshipSwordArt.ward(id).isPresent();
            tip.pair(ward ? "每阵首次挡下攻击" : "实战命中一次", "修习 +" + spec.hitGain());
        }
        if (offer != null) {
            if (offer.reference() == null) tip.text("还缺一门" + realm + "的同系功法参证。", Board.BAD);
            else if (offer.shortage() != null) tip.text(offer.shortage().message().getString(), Board.BAD);
            else tip.pair("参证", TechniqueFacts.name(c, offer.reference()));
        }
        tip.rule();
        rows(tip, c);
        return tip;
    }

    /** 五个节点的说明：练到这一阶是什么样。 */
    Tip stageTip(PanelContext c, int at) {
        var tip = Tip.of(stageName(at), at < stage ? "已经练过" : at == stage ? "现在" : "还差 " + (spec.thresholds().get(at) - progress.masteryPoints())).icon("s" + (at + 1));
        if (at == stage) rows(tip, c);
        else rows(tip, c, growth(at), at);
        if (at == RULES.insightUnlockStage() && !spec.insights().isEmpty()) tip.dim("练到这一阶可以参悟。");
        return tip;
    }

    private TechniqueCombatGrowth growth(int at) {
        var now = TechniqueCombatGrowth.fromProgress(progress, id, definition);
        return new TechniqueCombatGrowth(at, now.steps(), TechniqueGrowthRules.UNIT + bonus(Effect.DAMAGE, at), TechniqueGrowthRules.UNIT + bonus(Effect.QI_COST, at));
    }
    private int bonus(Effect effect, int at) { return spec.bonuses().getOrDefault(effect, List.of(0, 0, 0, 0, 0)).get(at); }

    /** 现在的数值，和下一步的数值并排。 */
    private void rows(Tip tip, PanelContext c) {
        var now = TechniqueCombatGrowth.fromProgress(progress, id, definition);
        if (stage < 4) rows(tip, c, growth(stage + 1), stage + 1);
        else if (offer != null) rows(tip, c, new TechniqueCombatGrowth(stage, now.steps() + 1, now.damageBp(), now.costBp()), stage);
        else rows(tip, c, now, stage);
    }

    private void rows(Tip tip, PanelContext c, TechniqueCombatGrowth next, int at) {
        var now = TechniqueCombatGrowth.fromProgress(progress, id, definition);
        if (definition.category() == TechniqueCategory.CORE) {
            heart(tip, at);
            return;
        }
        if (AirMovementRules.isManual(id)) {
            air(tip, new AirMovementRules.Skill(id, stage, stage), new AirMovementRules.Skill(id, at, at));
            return;
        }
        var guard = definition.effects().flatMap(TechniqueEffects::guard).orElse(null);
        if (guard != null) {
            double cap = DefenseRules.get().guardCap();
            change(tip, "单次最多挡下", now.guardCap(cap), next.guardCap(cap), "");
            change(tip, "挡伤耗灵倍率", guard.costScale() * now.guardCost(), guard.costScale() * next.guardCost(), "");
            return;
        }
        var move = definition.effects().flatMap(TechniqueEffects::movement).orElse(null);
        if (move != null) {
            var a = now.dodge(move);
            var b = next.dodge(move);
            change(tip, "距离", a.dashDistance(), b.dashDistance(), " 格");
            change(tip, "冷却", a.cooldownTicks() / 20.0, b.cooldownTicks() / 20.0, " 秒");
            change(tip, "耗灵", a.qiCost(), b.qiCost(), "");
            return;
        }
        if (id.getPath().equals("buhuai_shen")) {
            tip.pair("每击最多损失生命", Math.round(DefenseRules.get().bodyDamageLimit() * 100) + "%");
            return;
        }
        var ward = MentorshipSwordArt.ward(id).orElse(null);
        if (ward != null) {
            if (ward.kind() == MentorshipSwordArt.Kind.SANCTUARY) {
                change(tip, "布阵距离", now.reach(ward.range()), next.reach(ward.range()), " 格");
                change(tip, "保护半径", now.radius(ward.radius()), next.radius(ward.radius()), " 格");
            }
            int cost = definition.effects().flatMap(TechniqueEffects::active).orElseThrow().qiCost();
            change(tip, "耗灵", TechniqueGrowth.cost(cost, now.costMultiplier()), TechniqueGrowth.cost(cost, next.costMultiplier()), "");
            change(tip, "冷却", now.cooldown(ward.cooldown()) / 20.0, next.cooldown(ward.cooldown()) / 20.0, " 秒");
            return;
        }
        change(tip, "伤害", now.damage() * 100, next.damage() * 100, "%");
        var art = ArtDefinition.find(id).orElse(null);
        if (art == null) {
            CombatStyles.bundled().skill(id).ifPresent(skill -> change(tip, "距离", now.reach(skill.range()), next.reach(skill.range()), " 格"));
            int cost = definition.effects().flatMap(TechniqueEffects::active).map(TechniqueEffects.Active::qiCost).orElse(0);
            change(tip, "耗灵", TechniqueGrowth.cost(cost, now.costMultiplier()), TechniqueGrowth.cost(cost, next.costMultiplier()), "");
        } else {
            var phase = art.phases().getFirst();
            var foot = art.realmTimeline().map(t -> t.phases().getFirst().area()).orElse(null);
            String shape = foot == null ? phase.shape() : foot.form().name().toLowerCase(Locale.ROOT);
            double reach = foot == null ? art.realmRange().orElse(phase.reach()) : foot.a(), width = foot == null ? phase.width() : foot.b(), arc = foot == null ? phase.arc() : foot.b();
            if (shape.equals("ring") || shape.equals("disc") || shape.equals("circle")) change(tip, "半径", now.radius(reach), next.radius(reach), " 格");
            else change(tip, "距离", now.reach(reach), next.reach(reach), " 格");
            if (shape.equals("fan")) change(tip, "扇角", now.angle(arc), next.angle(arc), "°");
            else if (shape.equals("line") && width > 0) change(tip, "宽度", now.width(width), next.width(width), " 格");
            int targets = art.realmTimeline().map(t -> t.targets()).orElse(phase.targets());
            change(tip, "最多打中", now.targets(targets), next.targets(targets), " 个");
            change(tip, "耗灵", TechniqueGrowth.cost(art.qiCost(), now.costMultiplier()), TechniqueGrowth.cost(art.qiCost(), next.costMultiplier()), "");
            change(tip, "冷却", now.cooldown(art.cooldownTicks()) / 20.0, next.cooldown(art.cooldownTicks()) / 20.0, " 秒");
        }
        String variant = TechniqueVariantData.route(id).map(r -> switch (r.form()) {
            case "projectile" -> "弹道派生";
            case "field" -> "阵法余势";
            case "finish" -> "收尾派生";
            default -> switch (r.family()) {
                case "sword" -> "剑芒";
                case "spear" -> "贯击";
                default -> "震劲";
            };
        }).orElse("");
        if (!variant.isEmpty()) tip.pair("圆满得到", variant);
    }

    private void heart(Tip tip, int at) {
        if (RULES.find(id).isPresent()) {
            String now = TechniqueFacts.currentEffects(spec, progress);
            if (!now.isEmpty()) tip.text(now);
            if (at != stage) {
                var later = new TechniqueProgress(spec.thresholds().get(at), progress.insight(), progress.insightSpent(), progress.revision());
                String gain = TechniqueFacts.currentEffects(spec, later);
                tip.pair(stageName(at), gain.isEmpty() ? "还没有加成" : "");
                if (!gain.isEmpty()) tip.text(gain);
            }
            return;
        }
        var data = TechniqueTrainingData.get();
        double a = 1 + data.stage("heart", stage) / 10000.0, b = 1 + data.stage("heart", at) / 10000.0;
        switch (HeartTechniques.method(definition).orElse(null)) {
            case HeartMethod.Attack m -> {
                scaled(tip, "攻击", m.attack(), a, b);
                scaled(tip, "固定破防", m.flatPenetration(), a, b);
                scaled(tip, "命中额外伤害", m.extra().map(HeartMethod.AttackExtra::amount).orElse(0.0), a, b);
            }
            case HeartMethod.Defense m -> {
                scaled(tip, "生命", m.maxHealth(), a, b);
                scaled(tip, "防御", m.defense(), a, b);
                scaled(tip, "受击额外防御", m.extra().map(HeartMethod.DefenseExtra::amount).orElse(0.0), a, b);
                scaled(tip, "护盾", m.shield().map(shield -> (double) shield.amount()).orElse(0.0), a, b);
            }
            case HeartMethod.Spirit m -> {
                scaled(tip, "灵力上限", m.capacity(), a, b);
                scaled(tip, "每秒回灵", m.recoveryQuarters() / 4.0, a, b);
                scaled(tip, "普通打坐修为，每秒", m.cultivation() * 2, a, b);
                scaled(tip, "灵石修炼修为，每秒", (m.cultivation() + m.stoneExtra()) * 2, a, b);
            }
            case null -> { }
        }
    }

    private static void air(Tip tip, AirMovementRules.Skill a, AirMovementRules.Skill b) {
        if (!a.flies()) {
            change(tip, "每次腾空", a.steps(), b.steps(), " 步");
            if (b.suspend() > 0) change(tip, "出招悬停", a.suspend() / 20., b.suspend() / 20., " 秒");
            if (b.softLanding()) tip.text(a.softLanding() ? "踏空后免摔伤。" : "下一阶踏空后免摔伤。");
        } else {
            change(tip, "能飞", a.capacity() / 20., b.capacity() / 20., " 秒");
            change(tip, "平飞", a.speed(false), b.speed(false), " 格/秒");
            change(tip, "疾飞", a.speed(true), b.speed(true), " 格/秒");
            change(tip, "闪身", a.dash(), b.dash(), " 格");
            if (b.pursuit() > 0) change(tip, "追击", a.pursuit(), b.pursuit(), " 格");
            if (b.rebounds() > 0) change(tip, "借力", a.rebounds(), b.rebounds(), " 次");
            if (!a.sky() && b.lastDash()) tip.text(a.lastDash() ? "缓降时可以再闪一次。" : "下一阶缓降时可以再闪一次。");
        }
        change(tip, "耗灵", a.costBp(false) / 100., b.costBp(false) / 100., "%");
    }

    private static void scaled(Tip tip, String name, double amount, double a, double b) { if (amount > 0) change(tip, name, amount * a, amount * b, ""); }
    private static void change(Tip tip, String name, double now, double next, String unit) {
        String a = number(now), b = number(next);
        tip.pair(name, a.equals(b) ? a + unit : a + " → " + b + unit);
    }
    private static String number(double value) {
        String text = String.format(Locale.ROOT, "%.2f", value);
        return text.contains(".") ? text.replaceAll("0+$", "").replaceAll("\\.$", "") : text;
    }

    /** 参悟的两条路。 */
    Tip insightTip(PanelContext c, int index) {
        var insight = spec.insights().get(index);
        boolean chosen = insight.id().equals(progress.insight());
        var tip = Tip.of(insight.name(), chosen ? "已悟" : "").icon(index == 0 ? "sit" : "lotus").text(TechniqueFacts.effectText(insight.bonuses()));
        if (chosen) return tip;
        if (progress.insight().isEmpty()) {
            tip.pair("耗心得", Integer.toString(TechniqueGrowth.firstInsightCost(RULES, id, c.profile(), key -> c.technique(key).orElse(null))));
            tip.pair("现有心得", Integer.toString(TechniqueGrowth.availableInsight(RULES, spec, progress)));
        } else tip.pair("改选耗灵石", stones(RULES.respecStones()));
        if (stage < RULES.insightUnlockStage()) tip.text("练到" + stageName(RULES.insightUnlockStage()) + "才能参悟。", Board.BAD);
        else if (c.meditation() != null && c.meditation().state().active()) tip.text("先收功。", Board.BAD);
        return tip;
    }

    boolean choosable(PanelContext c, int index) {
        return c.meditation() != null && !c.meditation().state().active() && !spec.insights().get(index).id().equals(progress.insight())
                && TechniqueGrowth.choose(RULES, id, index, progress.revision(), c.profile(), key -> c.technique(key).orElse(null)).isPresent();
    }

    /** 功法本身的来路去处：后篇、触类旁通。 */
    void lineage(Tip tip, PanelContext c) {
        spec.next().ifPresent(next -> tip.pair("后篇", "《" + TechniqueFacts.name(c, next) + "》"));
        TechniqueGrowth.support(RULES, id, c.profile(), key -> c.technique(key).orElse(null))
                .ifPresent(from -> tip.pair("得益于", "《" + TechniqueFacts.name(c, from.source()) + "》圆满"));
        for (var target : RULES.techniques().entrySet()) for (var link : target.getValue().transfers())
            if (link.source().equals(id)) tip.pair("圆满后研读《" + TechniqueFacts.name(c, target.getKey()) + "》", "+" + link.studyBonusBp() / 100 + "%");
    }
}
