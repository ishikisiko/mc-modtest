package com.example.yuanxian.client.hmenu;

import com.example.yuanxian.aptitude.AptitudeRules;
import com.example.yuanxian.aptitude.AptitudeRuntime;
import com.example.yuanxian.aptitude.AptitudeState;
import com.example.yuanxian.client.cultivation.ClientCultivationEvents;
import com.example.yuanxian.client.cultivation.ClientCultivationIntentSender;
import com.example.yuanxian.client.cultivation.ClientCultivationKeyMappings;
import com.example.yuanxian.client.cultivation.ClientCultivationState;
import com.example.yuanxian.client.cultivation.panel.CraftingReadouts;
import com.example.yuanxian.client.cultivation.panel.PanelContext;
import com.example.yuanxian.client.hmenu.Skin.Node;
import com.example.yuanxian.client.tribulation.TribulationClient;
import com.example.yuanxian.cultivation.CultivationRecovery;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.data.RealmStageDefinition;
import com.example.yuanxian.cultivation.meditation.BasicBreathingSettlement;
import com.example.yuanxian.cultivation.meditation.MeditationState;
import com.example.yuanxian.cultivation.nascent.NascentRules;
import com.example.yuanxian.cultivation.nascent.NascentTrial;
import com.example.yuanxian.cultivation.growth.TechniqueGrowthRules.Effect;
import com.example.yuanxian.cultivation.network.MeditationIntentAction;
import com.example.yuanxian.cultivation.technique.HeartTechniques;
import com.example.yuanxian.item.SpiritStoneTags;
import com.example.yuanxian.spiritstone.SpiritStoneSources;
import com.example.yuanxian.spiritstone.SpiritStoneStorage;
import com.example.yuanxian.tempering.BodyTempering;
import com.example.yuanxian.tempering.BodyTempering.Part;
import com.example.yuanxian.tempering.TemperingRules;
import com.example.yuanxian.tempering.TubMenu;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** 自身：人站中间，境界、修为、属性、灵根、天命、淬体和百艺各就各位。 */
final class SelfPage extends MenuPage implements AutoCloseable {
    static final String[] REALMS = {"qi_refining", "foundation_establishment", "golden_core", "nascent_soul", "spirit_transformation"};
    static final String[] REALM_ICONS = {"xw", "wd", "pill", "sit", "s4"};
    private static final String[] HOW = {"觉醒灵根后打坐，修为满了自动踏入。", "炼气九层圆满后可服筑基丹，或到露天平地潜行捏碎中品及以上筑基丹引劫。",
            "筑基后期圆满后备一颗凝金丹，到露天平地渡金丹雷劫。", "金丹后期圆满后，服凝婴丹、炼化妖丹、斩心魔，三条路选一条。",
            "元婴后期圆满后，带着完整元婴，备一颗化神丹，到露天平地渡化神雷劫。"};
    static final String[] ELEMENTS = {"wood", "fire", "water", "earth", "metal"};
    static final String[] ELEMENT_COLORS = {"#8fd8a4", "#f4a878", "#8fbcf0", "#cdb488", "#d9dbe0"};
    private static final double[] MIRROR = {960, 548};

    private final Figure figure = new Figure();
    SelfPage(HMenuScreen menu) { super(menu); }

    @Override public void close() { figure.close(); }

    private record Action(String icon, String name, boolean ready, boolean lit, Supplier<Tip> tip, Runnable click) { }

    @Override void build(Board b, PanelContext c) {
        boolean lacquer = b.skin.lacquer();
        b.live.add(ui -> {
            double x = lacquer ? 566 : 960, feet = lacquer ? 934 : 892, height = lacquer ? 800 : 676;
            figure.render(ui, height, menu.mouseX() - x, menu.mouseY() - (feet - height * .86), mc().getTimer().getGameTimeDeltaPartialTick(false));
            if (lacquer) {
                figure.reflect(ui, x, feet + 3, 150, .2);
                figure.stand(ui, x, feet);
            } else figure.mirror(ui, x, 548, 387, x, feet);
        });
        String name = mc().player == null ? "" : mc().player.getName().getString();
        if (c.profile() == null) {
            b.text(lacquer ? 1118 : 84, lacquer ? 108 : 172, name, 58).title().shrink(320);
            b.dim(lacquer ? 1118 : 88, lacquer ? 200 : 272, c.text("screen.yuanxian.cultivation.waiting"), 26);
            return;
        }
        if (lacquer) lacquer(b, c, name);
        else bronze(b, c, name);
    }

    // 各块的内容

    private static int realm(PanelContext c) {
        for (int i = 0; i < REALMS.length; i++) if (REALMS[i].equals(c.profile().realmId().getPath())) return i;
        return -1;
    }

    private static long cap(PanelContext c) { return c.currentStage().flatMap(RealmStageDefinition::cultivationCap).orElse(0L); }
    private static int steady(PanelContext c) { return c.currentStage().flatMap(RealmStageDefinition::stabilityCap).orElse(0); }
    private static double share(double value, double cap) { return cap <= 0 ? 1 : Math.clamp(value / cap, 0, 1); }

    private Tip realmTip(PanelContext c, int i) {
        var id = ResourceLocation.fromNamespaceAndPath("yuanxian", REALMS[i]);
        int now = realm(c);
        var p = c.profile();
        var tip = Tip.of(c.realmName(id).getString(), i < now ? "已走过" : i == now ? c.stageName(p.realmId(), p.stageId()).getString() : "还没到").icon(REALM_ICONS[i]);
        c.realm(id).ifPresent(realm -> tip.pair("寿元上限", realm.maximumLifespanYears() + " 年"));
        String quality = i <= now ? StatSheet.quality(p, i + 1) : "";
        if (!quality.isEmpty()) tip.pair("品级", quality);
        if (i == 3 && p.memory().nascentQuality() > 0) tip.pair("护境", p.memory().intact() ? "元婴完整，能挡一次掉境"
                : (p.memory().seedLost() ? "炼养婴种 " : "重凝元婴 ") + p.memory().reformation() + " / " + NascentRules.get().reformationTarget(p.memory()));
        if (i <= now) {
            tip.rule().head("这一境加的");
            record Row(String name, java.util.function.ToDoubleFunction<com.example.yuanxian.stats.CultivationStatsRules.Body> value) { }
            for (var row : List.of(new Row("生命", com.example.yuanxian.stats.CultivationStatsRules.Body::health), new Row("攻击", com.example.yuanxian.stats.CultivationStatsRules.Body::attack),
                    new Row("肉身防御", com.example.yuanxian.stats.CultivationStatsRules.Body::defense), new Row("灵力", com.example.yuanxian.stats.CultivationStatsRules.Body::power))) {
                var parts = StatSheet.realms(c, row.value);
                if (i < parts.size()) tip.pair(row.name, StatSheet.signed(parts.get(i).amount()));
            }
        } else tip.text(HOW[i]);
        return tip;
    }

    private Tip progressTip(PanelContext c) {
        var p = c.profile();
        var tip = Tip.of("修为", c.progressValue()).icon("up");
        rates(tip, c, false);
        rates(tip, c, true);
        if (!c.progressFull() && cap(c) > 0) tip.dim("满了之后，打坐改为积攒稳定度。");
        return tip;
    }

    /** 打坐每半秒结算一次，这里换成每秒。 */
    private static void rates(Tip tip, PanelContext c, boolean stone) {
        var p = c.profile();
        if (!p.awakened()) return;
        int base = stone ? BasicBreathingSettlement.SPIRIT_PROGRESS_PER_SETTLEMENT : p.spiritualAffinity();
        var heart = HeartTechniques.spirit(c.registries(), p).orElse(null);
        int extra = heart == null ? 0 : heart.cultivation() + (stone ? heart.stoneExtra() : 0)
                + HeartTechniques.growth(p, stone ? Effect.FLAT_STONE : Effect.FLAT_NORMAL);
        tip.rule().head(stone ? "灵石修炼，每秒" : "普通打坐，每秒").pair(stone ? "灵石" : "灵气亲和", "+" + base * 2);
        if (extra > 0) tip.pair("心法", "+" + extra * 2);
        tip.total("修为", "+" + (base + extra) * 2);
        if (stone) c.currentStage().flatMap(RealmStageDefinition::spiritStoneCost).ifPresent(cost -> tip.pair("耗下品灵石", cost * 2 + " 块"));
    }

    private static Tip stabilityTip(PanelContext c) {
        var p = c.profile();
        var tip = Tip.of("稳定度", c.stabilityValue()).icon("breath");
        if (CultivationRecovery.canRestore(c.registries(), p)) return tip.dim("复境只需补满修为。");
        c.currentStage().flatMap(s -> s.advancement()).ifPresent(a -> {
            tip.pair("突破要到", Integer.toString(a.requiredStability()));
            if (a.stabilityCost() > 0) tip.pair("突破耗去", Integer.toString(a.stabilityCost()));
        });
        tip.pair("打坐每秒", "+" + p.spiritualAffinity() * 2);
        return tip.dim(c.progressFull() || cap(c) == 0 ? "修为已满，打坐都在积攒稳定度。" : "修为满了之后才开始积攒。");
    }

    private static String stones() {
        if (mc().player == null) return "0";
        return SpiritStoneSources.slots(mc().player, false).stream()
                .map(slot -> SpiritStoneStorage.count(slot.read().get(), stack -> stack.is(SpiritStoneTags.LOW_GRADE_SPIRIT_STONE)))
                .reduce(BigInteger.ZERO, BigInteger::add).toString();
    }

    private static String key(KeyMapping key) { return key.isUnbound() ? "" : "按键 " + key.getTranslatedKeyMessage().getString(); }

    private List<Action> actions(PanelContext c, double popupX, double popupY) {
        var p = c.profile();
        var status = c.meditation();
        boolean trial = TribulationClient.active();
        boolean busy = trial || ClientCultivationEvents.spiritTrialActive()
                || ClientCultivationEvents.nascent().phase() != NascentTrial.Phase.INACTIVE || status != null && status.state().active();
        boolean eligible = p.awakened() && p.learnedTechniques().containsKey(ModCultivationRegistries.BASIC_BREATHING_TECHNIQUE_ID)
                && c.currentStage().flatMap(RealmStageDefinition::stabilityCap).isPresent();
        boolean calm = status != null && !busy && !TribulationClient.recovering() && eligible;
        boolean running = status != null && status.state().active();
        var state = running ? status.state() : MeditationState.IDLE;
        boolean plain = status != null && status.study().isEmpty() && status.practice().isEmpty();
        var out = new ArrayList<Action>();
        if (!p.awakened()) {
            out.add(new Action("soul", "觉醒", true, false, () -> Tip.of("觉醒灵根").icon("soul").text("测出五行灵根，随后选择天命。觉醒时自动学会《基础吐纳诀》。"),
                    () -> ClientCultivationIntentSender.send(MeditationIntentAction.AWAKEN)));
            return out;
        }
        out.add(new Action("sit", "打坐", calm, plain && (state == MeditationState.MEDITATING_NORMAL || state == MeditationState.PREPARING_NORMAL), () -> {
            var tip = Tip.of("普通打坐", running ? c.sessionText() : key(ClientCultivationKeyMappings.START_NORMAL_MEDITATION)).icon("sit");
            rates(tip, c, false);
            return tip;
        }, () -> ClientCultivationIntentSender.send(MeditationIntentAction.START_NORMAL)));
        out.add(new Action("stone", "灵石", calm && cap(c) > 0, state == MeditationState.MEDITATING_SPIRIT || state == MeditationState.PREPARING_SPIRIT, () -> {
            var tip = Tip.of("灵石修炼", running ? c.sessionText() : key(ClientCultivationKeyMappings.START_SPIRIT_MEDITATION)).icon("stone");
            rates(tip, c, true);
            return tip.pair("身上的下品灵石", stones());
        }, () -> ClientCultivationIntentSender.send(MeditationIntentAction.START_SPIRIT)));
        boolean stoppable = trial ? TribulationClient.preparing() : busy;
        out.add(new Action("snuff", "停止", stoppable, false, () -> Tip.of("停止", running ? c.sessionText() : key(ClientCultivationKeyMappings.STOP_MEDITATION)).icon("snuff")
                .text(stoppable ? "起身，已得的修为都留着。" : "现在没有在修炼。"), () -> ClientCultivationIntentSender.send(MeditationIntentAction.STOP)));
        out.add(new Action("up", "突破", Breakthrough.any(c), Breakthrough.open(c), () -> Breakthrough.tip(c),
                () -> menu.popup(new Popup("突破", popupX, popupY, 1, Breakthrough.entries(PanelContext.capture(mc(), mc().font))))));
        return out;
    }

    private record Stat(String icon, String value, Supplier<Tip> tip) { }

    private static List<Stat> stats(PanelContext c) {
        var poise = StatSheet.poise(c, body().poise());
        return List.of(new Stat("hp", short_(StatSheet.health(c)), () -> StatSheet.healthTip(c)),
                new Stat("qi", short_(c.spiritualPowerCap()), () -> StatSheet.powerTip(c)),
                new Stat("atk", short_(StatSheet.attack(c)), () -> StatSheet.attackTip(c)),
                new Stat("def", short_(StatSheet.defense(c)), () -> StatSheet.defenseTip(c)),
                new Stat("rock", StatSheet.number(poise.total()), () -> StatSheet.poiseTip(c, poise)),
                new Stat("life", StatSheet.life(c), () -> StatSheet.lifeTip(c)));
    }

    /** 一位小数，四位数以上取整。 */
    private static String short_(double value) {
        return value >= 1000 || value == Math.rint(value) ? String.format(Locale.ROOT, "%.0f", value) : String.format(Locale.ROOT, "%.1f", value);
    }

    private static int points(PanelContext c, String element) {
        return c.profile().spiritualRoot().map(root -> root.points().getOrDefault(ResourceLocation.fromNamespaceAndPath("yuanxian", element), 0)).orElse(0);
    }

    static Tip rootTip(String element, int points) {
        String name = AptitudeRuntime.name(element);
        var rules = AptitudeRules.get();
        var tip = Tip.of(points > 0 ? name + " " + points : "没有" + name).icon(element);
        if (points > 0) tip.pair(name.substring(0, 1) + "系招式伤害", StatSheet.percent(rules.multiplier(points) - 1));
        String[] grades = {"黄阶", "玄阶", "地阶", "天阶"};
        int reach = 0;
        for (int g = 1; g <= 4; g++) if (points >= rules.minimumForGrade(g) && points > 0) reach = g;
        if (reach > 0) tip.pair("能学" + name.charAt(0) + "系功法", "到" + grades[reach - 1]);
        if (reach < 4) {
            int next = Math.max(1, rules.minimumForGrade(reach + 1));
            tip.pair(grades[reach] + "要求", next + " 点");
        }
        return tip.dim("潜行右键冒出灵气的方块可以炼化灵地，涨灵根点数。");
    }

    private static String effect(Part part, BodyTempering body) {
        double value = switch (part) {
            case SKIN -> body.resistance();
            case BONE -> body.poise();
            case SINEW -> body.dodge();
            case ORGAN -> body.medicine();
        };
        return Component.translatable("screen.yuanxian.bath_tub.effect." + part.key(), Math.round(value * 100)).getString();
    }

    private static Tip temperTip(PanelContext c, Part part, BodyTempering body) {
        var rules = TemperingRules.get();
        int level = body.level(part), cap = (rules.realms().indexOf(c.profile().realmId().getPath()) + 1) * rules.layersPerRealm();
        var tip = Tip.of("淬" + TubMenu.name(part).getString(), level + " / " + rules.maximum() + " 层").icon(part.key());
        if (level > 0) tip.text(effect(part, body));
        if (part == Part.SINEW) {
            if (body.airTicks() > 0) tip.text(Component.translatable("screen.yuanxian.bath_tub.effect.air", body.airTicks() / 20.0).getString());
            else tip.dim(Component.translatable("screen.yuanxian.bath_tub.effect.air_later", rules.airFrom()).getString());
        }
        if (level < rules.maximum()) tip.pair("第 " + (level + 1) + " 层", effect(part, body.with(part, level + 1)));
        tip.pair("当前境界能练到", cap == 0 ? "炼气后开始" : cap + " 层").rule();
        if (body.stage() > 0) tip.pair(TubMenu.stage(body.stage()).getString(), "生命 +" + body.health());
        if (body.stage() < rules.realms().size())
            tip.text("四处都到第 " + (body.stage() + 1) * rules.layersPerRealm() + " 层成" + TubMenu.stage(body.stage() + 1).getString()
                    + "，生命上限再 +" + rules.health().get(body.stage()) + "。");
        return tip.dim("在浴桶里用药材和兽皮兽骨淬炼。");
    }

    private static Tip craftTip(PanelContext c) {
        var state = ClientCultivationState.snapshot().map(s -> s.aptitudes()).orElse(AptitudeState.EMPTY);
        var tip = Tip.of("百艺", c.crafting().initialized() ? "" : c.profile().awakened() ? "确认天命后测定" : "觉醒灵根后测定").icon("anvil");
        for (var row : CraftingReadouts.of(c.crafting(), c.alchemyQualityCap(), c.forgingQualityCap(), c.talismanQualityCap())) {
            if (!row.initialized()) continue;
            boolean talisman = row.professionKey().endsWith("talisman");
            tip.pair(c.text(row.professionKey()), row.score() + (talisman ? "，最高" + c.text(row.qualityKey()) : ""));
        }
        if (state.initialized()) {
            tip.rule();
            for (String weapon : AptitudeRules.get().weapons()) {
                int score = state.scores().get(weapon);
                tip.pair(AptitudeRuntime.name(weapon), score + "，伤害 " + StatSheet.percent(AptitudeRules.get().multiplier(score) - 1));
            }
        }
        state.training().ifPresent(course -> tip.rule().pair("正在研习" + AptitudeRuntime.name(course.aptitude()), course.progress() + " / " + course.required()));
        if (state.initialized()) tip.dim("手持《修行入门录》右键修士可以请教。");
        return tip;
    }

    private static double training() {
        return ClientCultivationState.snapshot().flatMap(s -> s.aptitudes().training())
                .map(course -> share(course.progress(), course.required())).orElse(0.0);
    }

    /** 天命一列。点数没定时给一个入口；多出的收进最后一格。 */
    private void fates(Board b, PanelContext c, int most, java.util.function.IntFunction<double[]> place, double r) {
        if (!c.fates().confirmed()) {
            double[] p = place.apply(0);
            boolean ready = c.profile().awakened();
            b.node(p[0], p[1], r, "star", Node.PLAIN.dim(!ready).now(ready));
            var spot = b.circle(p[0], p[1], r + 3).tip(() -> Tip.of("天命", ready ? "还没选" : "觉醒灵根后选择").icon("star")
                    .text(ready ? "点开选择天命，点数上限内任选，确认后不能更换。" : "先觉醒灵根。"));
            if (ready) spot.click(() -> ClientCultivationIntentSender.send(MeditationIntentAction.RESUME_FATES));
            return;
        }
        var ids = c.fates().selected();
        int shown = ids.size() > most ? most - 1 : ids.size();
        for (int i = 0; i < shown; i++) {
            String id = ids.get(i);
            double[] p = place.apply(i);
            boolean active = Fates.active(c, id);
            b.node(p[0], p[1], r, Fates.icon(id), Node.PLAIN.rim(Fates.color(c, id)).dim(!active));
            var spot = b.circle(p[0], p[1], r + 3).tip(() -> Fates.tip(c, id));
            if (id.endsWith(":beast_forms") && !Fates.forms().isEmpty())
                spot.click(() -> menu.popup(new Popup("换一种真形", p[0] + r + 12, p[1] - 60, 1, Fates.forms())));
        }
        if (shown < ids.size()) {
            double[] p = place.apply(shown);
            b.node(p[0], p[1], r, null, Node.PLAIN);
            b.text(p[0], p[1], "+" + (ids.size() - shown), 26).centre().middle();
            b.circle(p[0], p[1], r + 3).tip("其余天命").click(() -> {
                var entries = new ArrayList<Popup.Entry>();
                for (String id : ids.subList(shown, ids.size()))
                    entries.add(new Popup.Entry(Fates.icon(id), "", "", true, () -> Fates.tip(c, id), null));
                menu.popup(new Popup("其余天命", p[0] + r + 12, p[1] - 60, 6, entries));
            });
        }
    }

    private static BodyTempering body() { return mc().player == null ? BodyTempering.NONE : BodyTempering.of(mc().player); }

    // 螺钿漆

    private void lacquer(Board b, PanelContext c, String name) {
        var p = c.profile();
        b.panel(1080, 64, 776, 952);
        b.text(1118, 108, name, 58).title().shrink(430);
        b.accent(1816, 132, c.stageName(p.realmId(), p.stageId()).getString(), 28).right();
        int now = realm(c);
        b.beads(1158, 234, 155, 5, Math.max(0, now), now, 8, 12);
        for (int i = 0; i < 5; i++) {
            int index = i;
            double x = 1158 + i * 155, r = i == now ? 48 : 37;
            b.node(x, 234, r, REALM_ICONS[i], Node.PLAIN.on(i == now).dim(i > now).zoom(1.4));
            b.circle(x, 234, r + 4).tip(() -> realmTip(c, index));
        }
        long cap = cap(c);
        double progress = share(p.cultivationProgress(), cap);
        b.custom(List.of("dial", Math.round(progress * 720), now), (g, skin) -> {
            ((LacquerSkin) skin).dial(g, 1266, 470, progress, "#cdb0f4");
            if (now != 2) g.icon(now < 0 ? "soul" : REALM_ICONS[now], 1266, 470, 128, Layers.Icon.PLAIN.raised(.3));
        });
        b.orb = now == 2;
        b.circle(1266, 470, 146).tip(() -> progressTip(c));
        b.dim(1470, 310, "修为", 20);
        b.text(1470, 336, p.cultivationProgress(), 56).tail(cap > 0 ? "/ " + cap : "", 25, Tip.argb(b.skin.dim)).shrink(250);
        b.spot(1466, 304, 346, 92).tip(() -> progressTip(c));
        int steady = steady(c);
        b.dim(1470, 412, "稳定度", 20);
        b.dim(1808, 408, p.stability() + (steady > 0 ? " / " + steady : ""), 22).right();
        b.bar(1470, 446, 338, 14, steady == 0 ? 0 : share(p.stability(), steady), "#8fe0c8");
        b.spot(1466, 404, 346, 62).tip(() -> stabilityTip(c));
        var actions = actions(c, 1400, 590);
        for (int i = 0; i < actions.size(); i++) {
            var action = actions.get(i);
            double x = 1470 + i * 87.5;
            b.button(x, 490, 76, 76, action.lit);
            b.icon(action.icon, x + 38, 528, 54, Skin.icon(.25, !action.ready && !action.lit, .2, null));
            b.text(x + 38, 576, action.name, 20).centre().color(action.lit ? Board.ACCENT : action.ready ? 0xffe8e4dd : Board.OFF);
            var spot = b.spot(x, 490, 76, 112).tip(action.tip);
            if (action.ready) spot.click(action.click);
        }
        b.line(1120, 654, 1816, 654);
        var stats = stats(c);
        for (int i = 0; i < stats.size(); i++) {
            var stat = stats.get(i);
            double x = 1178 + i * 116;
            b.icon(stat.icon, x, 691, 50);
            b.text(x, 742, stat.value, 36).centre().middle().shrink(108);
            b.spot(x - 56, 662, 112, 104).tip(stat.tip);
        }
        b.line(1120, 774, 1816, 774);
        for (int i = 0; i < 5; i++) {
            String element = ELEMENTS[i];
            int points = points(c, element);
            double x = 1156 + i * 140;
            b.node(x, 844, 32, element, Node.PLAIN.gauge(Math.min(1, points / 200.0), ELEMENT_COLORS[i]).dim(points == 0).zoom(1.34));
            if (points > 0) b.text(x + 50, 844, points, 27).middle();
            b.spot(x - 42, 802, 132, 84).tip(() -> rootTip(element, points));
        }
        var body = body();
        for (var part : Part.values()) {
            double x = 1156 + part.ordinal() * 140;
            int level = body.level(part);
            b.node(x, 944, 32, part.key(), Node.PLAIN.gauge(share(level, TemperingRules.get().maximum()), "#f0dcae").dim(level == 0).zoom(1.34));
            if (level > 0) b.text(x + 50, 944, level, 27).middle();
            b.spot(x - 42, 902, 132, 84).tip(() -> temperTip(c, part, body));
        }
        boolean crafts = c.crafting().initialized();
        b.node(1716, 944, 32, "anvil", Node.PLAIN.gauge(training(), "#e6b98a").dim(!crafts).zoom(1.34));
        if (crafts) b.text(1766, 944, "百艺", 22).middle();
        b.spot(1674, 902, 132, 84).tip(() -> craftTip(c));
        fates(b, c, 7, i -> new double[]{214, 236 + i * 100}, 36);
    }

    // 铜镜

    private static double[] at(double angle) { return Draw.around(MIRROR[0], MIRROR[1], 462, angle); }

    private void bronze(Board b, PanelContext c, String name) {
        var p = c.profile();
        long cap = cap(c);
        int steady = steady(c);
        double progress = share(p.cultivationProgress(), cap), stability = steady == 0 ? 0 : share(p.stability(), steady);
        b.custom(List.of("mirror", Math.round(progress * 720), Math.round(stability * 720)), (g, skin) -> {
            double x = MIRROR[0], y = MIRROR[1], from = Math.PI / 2, gap = .06, room = Math.PI - 2 * gap;
            BronzeSkin.ring(g, x, y, 500, 2, 24);
            BronzeSkin.ring(g, x, y, 424, 2.5, 26);
            BronzeSkin.ring(g, x, y, 394, 9, 40);
            g.groove(Draw.comb(x, y, 300, 502, 510), 1.8, 26, .4);
            BronzeSkin.ring(g, x, y, 409, 12, -34);
            if (progress > 0) g.shell(Draw.arc(x, y, 409, from + gap, from + gap + room * progress), "#caa6ff", 9);
            if (stability > 0) g.shell(Draw.arc(x, y, 409, from - gap - room * stability, from - gap), "#7fe0c4", 9);
            for (double a : new double[]{.74, 2.36, -2.36, -.86}) BronzeSkin.studs(g, x, y, 462, a);
        });
        int now = realm(c);
        for (int i = 0; i < 5; i++) {
            int index = i;
            double r = i == now ? 35 : 30;
            double[] q = at((i - 2) * .215);
            b.node(q[0], q[1], r, REALM_ICONS[i], Node.PLAIN.on(i == now).dim(i > now));
            b.circle(q[0], q[1], r + 4).tip(() -> realmTip(c, index));
        }
        int[] order = {0, 1, 3, 4, 2};
        for (int i = 0; i < 5; i++) {
            String element = ELEMENTS[order[i]];
            int points = points(c, element);
            double[] q = at(Math.PI / 2 + (i - 2) * .205);
            b.node(q[0], q[1], 30, element, Node.PLAIN.gauge(Math.min(1, points / 200.0), ELEMENT_COLORS[order[i]]).dim(points == 0));
            if (points > 0) b.text(q[0], q[1] + 31, points, 24).centre().middle().halo();
            b.circle(q[0], q[1], 36).tip(() -> rootTip(element, points));
        }
        int chosen = c.fates().confirmed() ? Math.min(5, c.fates().selected().size()) : 1;
        fates(b, c, 5, i -> at(-Math.PI / 2 - (i - (chosen - 1) / 2.0) * .22), 32);
        var body = body();
        for (int i = 0; i < 5; i++) {
            double[] q = at(Math.PI - (i - 2) * .205);
            if (i == 4) {
                boolean crafts = c.crafting().initialized();
                b.node(q[0], q[1], 30, "anvil", Node.PLAIN.gauge(training(), "#e6b98a").dim(!crafts));
                b.circle(q[0], q[1], 36).tip(() -> craftTip(c));
                continue;
            }
            var part = Part.values()[i];
            int level = body.level(part);
            b.node(q[0], q[1], 30, part.key(), Node.PLAIN.gauge(share(level, TemperingRules.get().maximum()), "#ffd890").dim(level == 0));
            if (level > 0) b.text(q[0], q[1] + 31, level, 24).centre().middle().halo();
            b.circle(q[0], q[1], 36).tip(() -> temperTip(c, part, body));
        }
        b.text(84, 172, name, 72).title().halo().shrink(330);
        b.accent(88, 272, c.stageName(p.realmId(), p.stageId()).getString(), 30).halo();
        var stats = stats(c);
        for (int i = 0; i < stats.size(); i++) {
            var stat = stats.get(i);
            b.icon(stat.icon, 118, 392 + i * 92, 54);
            b.text(164, 392 + i * 92, stat.value, 40).middle().halo();
            b.spot(84, 356 + i * 92, 220, 72).tip(stat.tip);
        }
        int soft = Tip.argb(b.skin.dim);
        b.dim(1572, 176, "修为", 20).halo();
        b.text(1572, 200, p.cultivationProgress(), 44).color(0xffd6bcff).halo().tail(cap > 0 ? "/ " + cap : "", 24, soft);
        b.spot(1560, 168, 230, 90).tip(() -> progressTip(c));
        b.dim(1572, 272, "稳定度", 20).halo();
        b.text(1572, 296, p.stability(), 44).color(0xff9fe8d2).halo().tail(steady > 0 ? "/ " + steady : "", 24, soft);
        b.spot(1560, 264, 230, 90).tip(() -> stabilityTip(c));
        var actions = actions(c, 1180, 560);
        for (int i = 0; i < actions.size(); i++) {
            var action = actions.get(i);
            double y = 420 + i * 104;
            b.custom(List.of("action", i, action.lit, action.ready), (g, skin) -> {
                if (action.lit) g.shell(Draw.circle(1610, y, 38), skin.accent, 3);
                else g.wire(Draw.circle(1610, y, 38), 1.6, action.ready ? .95 : .3);
            });
            b.icon(action.icon, 1610, y, 46, Skin.icon(.2, !action.ready && !action.lit, .25, null));
            b.text(1668, y, action.name, 26).middle().halo().color(action.lit ? Board.ACCENT : action.ready ? 0xffe8e4dd : Board.OFF);
            var spot = b.spot(1568, y - 42, 190, 84).tip(action.tip);
            if (action.ready) spot.click(action.click);
        }
    }
}
