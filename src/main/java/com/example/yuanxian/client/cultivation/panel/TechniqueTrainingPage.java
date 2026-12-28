package com.example.yuanxian.client.cultivation.panel;

import com.example.yuanxian.combat.runtime.DefenseRules;
import com.example.yuanxian.combat.runtime.AirMovementRules;
import com.example.yuanxian.aptitude.AptitudeRules;
import com.example.yuanxian.client.combat.ClientSkillBindings;
import com.example.yuanxian.client.cultivation.ClientCultivationIntentSender;
import com.example.yuanxian.client.cultivation.ClientCultivationState;
import com.example.yuanxian.combat.art.ArtDefinition;
import com.example.yuanxian.combat.definition.CombatStyles;
import com.example.yuanxian.cultivation.TechniqueProgress;
import com.example.yuanxian.cultivation.data.HeartMethod;
import com.example.yuanxian.cultivation.data.TechniqueCategory;
import com.example.yuanxian.cultivation.data.TechniqueDefinition;
import com.example.yuanxian.cultivation.data.TechniqueEffects;
import com.example.yuanxian.cultivation.growth.TechniqueCombatGrowth;
import com.example.yuanxian.cultivation.growth.TechniqueGrowth;
import com.example.yuanxian.cultivation.growth.TechniqueGrowthRules;
import com.example.yuanxian.cultivation.growth.TechniqueRefinement;
import com.example.yuanxian.cultivation.growth.TechniqueTrainingData;
import com.example.yuanxian.cultivation.growth.TechniqueVariantData;
import com.example.yuanxian.cultivation.technique.HeartTechniques;
import com.example.yuanxian.cultivation.meditation.InventoryBatchRemoval;
import com.example.yuanxian.cultivation.network.MeditationIntentAction;
import com.example.yuanxian.spiritstone.SpiritStoneDenominations;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

public final class TechniqueTrainingPage extends PanelPage {
    private static final int ROW = 20;
    private static final String[] FILTERS = {"常用", "招式", "心法", "身法"};
    private static ResourceLocation lastSelected;
    private static final TechniqueGrowthRules RULES = TechniqueGrowthRules.bundled();
    private final List<PanelButton> filters = new ArrayList<>();
    private final TechniqueGrowthPage scroll = new TechniqueGrowthPage(() -> reading = false);
    private ResourceLocation selected = lastSelected;
    private boolean reading, visible;
    private int filter, offset, rowLimit, listX, listY, listWidth, detailX, dockY, bodyWidth;
    private PanelButton action, viewScroll;
    private int actionCode;
    private boolean running;
    private List<ResourceLocation> rows = List.of();

    public void select(ResourceLocation id) {
        selected = lastSelected = id;
        filter = 0;
        offset = 0;
        reading = false;
    }

    @Override public int topInset() { return reading ? 18 : 21; }
    @Override public int dockHeight(int height) { return reading ? 0 : height; }

    @Override public int init(int x, int y, int width, int height, Consumer<AbstractWidget> widgets) {
        listX = x;
        bodyWidth = width;
        listWidth = Math.max(45, width * 32 / 100);
        detailX = x + listWidth + 7;
        dockY = y + height - 23;
        filters.clear();
        int buttonWidth = Math.max(24, Math.min(48, width / 5));
        for (int i = 0; i < FILTERS.length; i++) {
            int category = i;
            filters.add(button(widgets, x + (buttonWidth + 2) * i, y, buttonWidth, FILTERS[i], () -> {
                filter = category;
                offset = 0;
            }));
        }
        action = button(widgets, x + width - 77, dockY, 77, "闭关修习", () -> {
            if (running) ClientCultivationIntentSender.send(MeditationIntentAction.STOP);
            else if (selected != null) ClientCultivationState.latest().map(p -> p.learnedTechniques().get(selected))
                    .ifPresent(p -> ClientCultivationIntentSender.sendGrowth(selected, actionCode, p.revision()));
        });
        viewScroll = button(widgets, x + width - 58, y, 58, "活卷参悟", () -> {
            reading = true;
            scroll.select(selected);
        });
        scroll.init(x, y, width, height, widgets);
        return 23;
    }

    private static PanelButton button(Consumer<AbstractWidget> widgets, int x, int y, int width, String label, Runnable use) {
        var result = new PanelButton(PanelButton.Style.ACTION, InkPanelTheme.JADE,
                x, y, width, 18, Component.literal(label), ignored -> use.run());
        result.setInk(true);
        widgets.accept(result);
        return result;
    }

    @Override public void setVisible(boolean visible) {
        this.visible = visible;
        for (var button : filters) button.visible = visible && !reading;
        action.visible = visible && !reading;
        viewScroll.visible = visible && !reading && selected != null && RULES.find(selected).isPresent();
        scroll.setVisible(visible && reading);
    }

    @Override public void refresh(PanelContext c, boolean shown) {
        if (c.profile() == null || !shown) return;
        if (reading) { scroll.refresh(c, true); return; }
        rows = choices(c);
        if (selected == null || !c.profile().learnedTechniques().containsKey(selected) || c.technique(selected).isEmpty())
            selected = lastSelected = rows.isEmpty() ? null : rows.getFirst();
        for (int i = 0; i < filters.size(); i++) filters.get(i).setSelected(i == filter);
        var definition = selected == null ? null : c.technique(selected).orElse(null);
        var spec = definition == null ? null : TechniqueGrowth.definition(RULES, selected, ignored -> definition).orElse(null);
        var progress = selected == null ? null : c.profile().learnedTechniques().get(selected);
        boolean busy = c.meditation() != null && c.meditation().state().active();
        running = busy && c.meditation().practice().filter(id -> id.equals(selected)).isPresent();
        boolean mastered = spec != null && TechniqueGrowth.mastered(spec, progress);
        var offer = mastered ? offer(c) : null;
        actionCode = mastered ? 3 : 0;
        int price = offer != null ? offer.price().stones() : spec != null ? spec.practiceStones() : 0;
        action.visible = visible && (spec != null && (running || !mastered || offer != null));
        action.setMessage(Component.literal(running ? "收功" : offer == null ? "闭关修习" : "升炼至 " + c.realmName(offer.realm()).getString()));
        action.active = running || !busy && spec != null && (!mastered || offer != null && offer.ready())
                && c.minecraft().player != null && InventoryBatchRemoval.hasGrowthPrice(c.minecraft().player, price);
        viewScroll.visible = visible && selected != null && RULES.find(selected).isPresent();
    }

    private TechniqueRefinement.Offer offer(PanelContext c) {
        return TechniqueRefinement.offer(c.registries(), c.profile(), selected, key -> {
            if (AptitudeRules.get().elements().contains(key))
                return c.profile().spiritualRoot().map(root -> root.points().getOrDefault(
                        ResourceLocation.fromNamespaceAndPath("yuanxian", key), 0)).orElse(0);
            return ClientCultivationState.snapshot().map(s -> s.aptitudes().scores().get(key)).orElse(0);
        }).orElse(null);
    }

    private List<ResourceLocation> choices(PanelContext c) {
        var available = c.profile().learnedTechniques().keySet().stream()
                .filter(id -> TechniqueGrowth.definition(RULES, id, key -> c.technique(key).orElse(null)).isPresent()).toList();
        if (filter != 0) {
            var category = switch (filter) {
                case 1 -> TechniqueCategory.ACTIVE;
                case 2 -> TechniqueCategory.CORE;
                default -> TechniqueCategory.MOVEMENT;
            };
            return available.stream().filter(id -> c.technique(id).orElseThrow().category() == category).toList();
        }
        var sorted = new LinkedHashSet<ResourceLocation>();
        var bound = ClientSkillBindings.current();
        if (bound != null) sorted.addAll(bound.slots());
        for (var slot : HeartMethod.Slot.values()) c.profile().equippedHeart(slot).ifPresent(sorted::add);
        available.stream().filter(id -> c.technique(id).orElseThrow().category() == TechniqueCategory.MOVEMENT).forEach(sorted::add);
        sorted.retainAll(available);
        sorted.addAll(available);
        return List.copyOf(sorted);
    }

    @Override public boolean mouseScrolled(double x, double y, double dy) {
        if (reading || x < listX || x >= listX + listWidth || y < listY || dy == 0) return false;
        offset = Math.clamp(offset - (int) Math.signum(dy) * 2, 0, Math.max(0, rows.size() - rowLimit));
        return true;
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        if (reading || button != 0 || x < listX || x >= listX + listWidth || y < listY) return false;
        int row = (int) (y - listY) / ROW;
        if (row >= rowLimit || offset + row >= rows.size()) return false;
        selected = lastSelected = rows.get(offset + row);
        return true;
    }

    @Override public int render(GuiGraphics g, PanelContext c, int x, int y, int width, int viewport) {
        if (reading) return scroll.render(g, c, x, y, width, viewport);
        listY = y;
        rowLimit = Math.max(1, viewport / ROW);
        offset = Math.min(offset, Math.max(0, rows.size() - rowLimit));
        for (int i = 0; i < rowLimit && i + offset < rows.size(); i++) {
            var id = rows.get(i + offset);
            int top = y + i * ROW;
            if (id.equals(selected)) g.fill(x, top, x + listWidth, top + ROW - 1, 0x3A578D73);
            PanelAssets.draw(g, TechniqueTiles.icon(c, id), x + 2, top + 2, 15);
            var spec = TechniqueGrowth.definition(RULES, id, key -> c.technique(key).orElse(null)).orElseThrow();
            String stage = RULES.stageNames().get(spec.stage(c.profile().learnedTechniques().get(id).masteryPoints()));
            int room = Math.max(8, listWidth - 22 - c.font().width(stage));
            g.drawString(c.font(), InkPanelTheme.fit(c.font(), name(c, id), room), x + 19, top + 6, CultivationInkTheme.INK, false);
            g.drawString(c.font(), stage, x + listWidth - c.font().width(stage) - 1, top + 6, InkPanelTheme.MUTED, false);
        }
        if (selected == null) return viewport;
        var definition = c.technique(selected).orElse(null);
        var spec = TechniqueGrowth.definition(RULES, selected, ignored -> definition).orElse(null);
        var progress = c.profile().learnedTechniques().get(selected);
        if (spec == null || progress == null) return viewport;
        int room = width - (detailX - x);
        int stage = spec.stage(progress.masteryPoints());
        PanelAssets.draw(g, TechniqueTiles.icon(c, selected), detailX, y + 1, 22);
        draw(g, c, name(c, selected), detailX + 26, y + 2, room - 26, CultivationInkTheme.INK);
        var data = TechniqueTrainingData.get();
        int realm = data.originalRealm(definition) + progress.refinedRealmSteps();
        String identity = c.text("screen.yuanxian.cultivation.grade_name." + definition.grade()) + " · " + RULES.stageNames().get(stage);
        if (realm >= 0 && realm < data.realms()) identity += " · " + c.realmName(data.realm(realm)).getString();
        draw(g, c, identity, detailX + 26, y + 13, room - 26, InkPanelTheme.MUTED);
        int segment = Math.max(2, (room - 12) / 5);
        for (int i = 0; i < 5; i++)
            g.fill(detailX + i * (segment + 2), y + 27, detailX + i * (segment + 2) + segment, y + 31,
                    i <= stage ? InkPanelTheme.JADE : 0x52728176);
        draw(g, c, Math.min(progress.masteryPoints(), spec.cap()) + " / " + spec.cap(), detailX, y + 34, room, InkPanelTheme.MUTED);
        var offer = stage == 4 ? offer(c) : null;
        var current = TechniqueCombatGrowth.of(c.profile(), selected, definition);
        var next = stage < 4 ? new TechniqueCombatGrowth(stage + 1, current.steps(),
                TechniqueGrowthRules.UNIT + spec.bonuses().getOrDefault(TechniqueGrowthRules.Effect.DAMAGE,
                        List.of(0,0,0,0,0)).get(stage + 1),
                TechniqueGrowthRules.UNIT + spec.bonuses().getOrDefault(TechniqueGrowthRules.Effect.QI_COST,
                        List.of(0,0,0,0,0)).get(stage + 1))
                : new TechniqueCombatGrowth(stage, current.steps() + (offer == null ? 0 : 1), current.damageBp(), current.costBp());

        int line = y + 48;
        if (definition.category() == TechniqueCategory.CORE) {
            heartDetails(g, c, definition, detailX, line, room, current.stage(), next.stage());
        } else if (AirMovementRules.isManual(selected)) {
            airDetails(g, c, detailX, line, room, current.stage(), next.stage());
        } else if (selected.getPath().equals("buhuai_shen")) {
            var rules = DefenseRules.get();
            draw(g, c, "每击最多损失最大生命的 " + Math.round(rules.bodyDamageLimit() * 100) + "%",
                    detailX, line, room, CultivationInkTheme.INK);
            draw(g, c, "施展耗灵 " + rules.specials().get(selected.getPath()).cost(),
                    detailX, line + 12, room, CultivationInkTheme.INK);
        } else if (definition.effects().flatMap(TechniqueEffects::guard).isPresent()) {
            var guard = definition.effects().flatMap(TechniqueEffects::guard).orElseThrow();
            double cap = DefenseRules.get().guardCap();
            draw(g, c, "单次上限 " + format(current.guardCap(cap)) + " → " + format(next.guardCap(cap)),
                    detailX, line, room, CultivationInkTheme.INK);
            draw(g, c, "挡伤耗灵倍率 " + format(guard.costScale() * current.guardCost()) + " → "
                    + format(guard.costScale() * next.guardCost()), detailX, line + 12, room, CultivationInkTheme.INK);
        } else {
            var geometry = Geometry.of(selected, definition);
            int size = Math.max(20, Math.min(78, Math.min(room / 3, viewport - 70)));
            geometry.draw(g, detailX, line, size, current, next);
            int tx = detailX + size + 6;
            int remaining = Math.max(4, room - size - 6);
            String reach = format(geometry.range(current)) + " → " + format(geometry.range(next)) + " 格";
            draw(g, c, "距离 " + reach, tx, line, remaining, CultivationInkTheme.INK);
            if (definition.category() == TechniqueCategory.ACTIVE) {
                String measure = geometry.type().equals("fan") ? "扇角 " + whole(current.angle(geometry.arc())) + "° → "
                        + whole(next.angle(geometry.arc())) + "°" : geometry.type().equals("line") && geometry.width() > 0
                        ? "宽度 " + format(current.width(geometry.width())) + " → " + format(next.width(geometry.width())) : "";
                String targets = "目标 " + current.targets(geometry.targets()) + " → " + next.targets(geometry.targets());
                draw(g, c, measure.isEmpty() ? targets : measure, tx, line + 12, remaining, CultivationInkTheme.INK);
                draw(g, c, "伤害 " + format(current.damage()) + " → " + format(next.damage()), tx, line + 24, remaining, CultivationInkTheme.INK);
                draw(g, c, "耗灵 " + TechniqueGrowth.cost(geometry.cost(), current.costMultiplier()) + " → "
                        + TechniqueGrowth.cost(geometry.cost(), next.costMultiplier()) + " · 冷却 "
                        + format(current.cooldown(geometry.cooldown()) / 20.0) + " 秒", tx, line + 36, remaining, CultivationInkTheme.INK);
                String variant = variantName();
                if (!variant.isEmpty() && stage < 4) variant += "（圆满解锁）";
                draw(g, c, measure.isEmpty() ? variant : targets + (variant.isEmpty() ? "" : " · " + variant),
                        tx, line + 48, remaining, InkPanelTheme.MUTED);
            } else {
                var a = current.dodge(geometry.movement());
                var b = next.dodge(geometry.movement());
                draw(g, c, "冷却 " + a.cooldownTicks() + " → " + b.cooldownTicks() + " 刻", tx, line + 12, remaining, CultivationInkTheme.INK);
                draw(g, c, "空闪耗灵 " + a.qiCost() + " → " + b.qiCost(), tx, line + 24, remaining, CultivationInkTheme.INK);
            }
        }
        if (offer != null && !running) {
            String prerequisite = offer.reference() == null ? "缺 " + c.realmName(offer.realm()).getString() + "同系参证"
                    : offer.shortage() != null ? offer.shortage().message().getString() : "参证 " + name(c, offer.reference());
            draw(g, c, prerequisite, detailX, y + viewport - 13, room, offer.ready() ? InkPanelTheme.MUTED : 0xFFE28876);
        }
        if (running && c.meditation().refinementDuration() > 0) {
            var m = c.meditation();
            CultivationInkTheme.bar(g, detailX, y + viewport - 35, room, 1 - m.refinementRemaining() / (double) m.refinementDuration(), InkPanelTheme.JADE);
        }
        return viewport;
    }

    private void airDetails(GuiGraphics g, PanelContext c, int x, int y, int room, int stage, int next) {
        var a = new AirMovementRules.Skill(selected, stage, stage);
        var b = new AirMovementRules.Skill(selected, next, next);
        List<String> lines = new ArrayList<>();
        if (!a.flies()) {
            lines.add("每次腾空 " + change(a.steps(), b.steps()) + " 步");
            if (b.softLanding()) lines.add(a.softLanding() ? "踏空后免摔伤" : "下一阶踏空后免摔伤");
            if (b.suspend() > 0) lines.add("出招悬停 " + change(a.suspend() / 20., b.suspend() / 20.) + " 秒");
        } else {
            lines.add("余量 " + change(a.capacity() / 20., b.capacity() / 20.) + " 秒");
            lines.add("平飞 " + change(a.speed(false), b.speed(false)) + " 格/秒");
            lines.add("疾飞 " + change(a.speed(true), b.speed(true)) + " 格/秒");
            lines.add("闪身 " + change(a.dash(), b.dash()) + " 格");
            if (b.pursuit() > 0) lines.add("追击 " + change(a.pursuit(), b.pursuit()) + " 格");
            if (b.rebounds() > 0) lines.add("借力 " + change(a.rebounds(), b.rebounds()) + " 次");
            if (!a.sky() && b.lastDash()) lines.add(a.lastDash() ? "缓降时可再闪一次" : "下一阶缓降时可再闪一次");
        }
        lines.add("耗灵 " + change(a.costBp(false) / 100., b.costBp(false) / 100.) + "%");
        for (int i = 0; i < lines.size(); i++)
            draw(g, c, lines.get(i), x, y + 12 * i, room, CultivationInkTheme.INK);
    }

    private static String change(double current, double next) {
        return format(current) + (current == next ? "" : " → " + format(next));
    }

    @Override public void renderOverlay(GuiGraphics g, PanelContext c, int mouseX, int mouseY) {
        if (reading) { scroll.renderOverlay(g, c, mouseX, mouseY); return; }
        if (selected == null || c.profile() == null) return;
        var spec = TechniqueGrowth.definition(RULES, selected, id -> c.technique(id).orElse(null)).orElse(null);
        var progress = c.profile().learnedTechniques().get(selected);
        if (spec == null || progress == null) return;
        int stage = spec.stage(progress.masteryPoints());
        var offer = stage == 4 ? offer(c) : null;
        if (offer != null || stage < 4) {
            int cost = offer == null ? spec.practiceStones() : offer.price().stones();
            String fee = price(cost);
            boolean afford = c.minecraft().player != null && InventoryBatchRemoval.hasGrowthPrice(c.minecraft().player, cost);
            draw(g, c, (offer == null ? RULES.practiceTicks() / 20 + " 秒 · +" + spec.practiceGain() : offer.price().ticks() / 20 + " 秒")
                    + " · " + fee, listX, dockY + 5, Math.max(8, bodyWidth - 83),
                    afford ? CultivationInkTheme.INK : 0xFFE28876);
            if (offer != null) {
                String prerequisite = offer.reference() == null ? "缺 " + c.realmName(offer.realm()).getString() + "同系参证"
                        : offer.shortage() != null ? offer.shortage().message().getString() : "参证 " + name(c, offer.reference());
                action.setTooltip(Tooltip.create(Component.literal(prerequisite + "\n" + fee)));
            } else action.setTooltip(null);
        } else draw(g, c, "已达当前上限", listX, dockY + 5, Math.max(8, bodyWidth - 83), InkPanelTheme.MUTED);
        if (mouseX >= listX && mouseX < listX + listWidth && mouseY >= listY) {
            int row = (mouseY - listY) / ROW;
            if (row < rowLimit && offset + row < rows.size())
                TechniqueTiles.tooltip(g, c, rows.get(offset + row), mouseX, mouseY);
        }
    }

    private record Metric(String name, double amount) { }

    private void heartDetails(GuiGraphics g, PanelContext c, TechniqueDefinition definition, int x, int y, int width, int stage, int next) {
        if (RULES.find(selected).isPresent()) {
            draw(g, c, TechniqueGrowthPage.currentEffects(c, selected), x, y, width, CultivationInkTheme.INK);
        } else {
            var method = HeartTechniques.method(definition).orElse(null);
            List<Metric> metrics = switch (method) {
                case HeartMethod.Attack a -> List.of(new Metric("攻击", a.attack()), new Metric("破防", a.flatPenetration()),
                        new Metric("额外伤害", a.extra().map(HeartMethod.AttackExtra::amount).orElse(0.0)));
                case HeartMethod.Defense d -> List.of(new Metric("生命", d.maxHealth()), new Metric("防御", d.defense()),
                        new Metric("受击额外防御", d.extra().map(HeartMethod.DefenseExtra::amount).orElse(0.0)),
                        new Metric("护盾", d.shield().map(h -> (double) h.amount()).orElse(0.0)));
                case HeartMethod.Spirit l -> List.of(new Metric("灵力容量", l.capacity()), new Metric("回灵/秒", l.recoveryQuarters() / 4.0),
                        new Metric("普通打坐修为", l.cultivation()), new Metric("灵石打坐修为", l.cultivation() + l.stoneExtra()));
                case null -> List.of();
            };
            var data = TechniqueTrainingData.get();
            double current = 1 + data.stage("heart", stage) / 10000.0;
            double following = 1 + data.stage("heart", next) / 10000.0;
            for (var metric : metrics) {
                if (metric.amount() <= 0) continue;
                draw(g, c, metric.name() + " " + format(metric.amount() * current) + " → "
                        + format(metric.amount() * following), x, y, width, CultivationInkTheme.INK);
                y += 12;
            }
        }
        int summaryY = y + 12;
        TechniqueGrowth.support(RULES, selected, c.profile(), key -> c.technique(key).orElse(null))
                .ifPresent(t -> draw(g, c, "承接 " + name(c, t.source()) + " · 研读 +" + t.studyBonusBp() / 100 + "%",
                        x, summaryY, width, InkPanelTheme.MUTED));
    }

    private String variantName() {
        return TechniqueVariantData.route(selected).map(r -> switch (r.form()) {
            case "projectile" -> "弹道派生";
            case "field" -> "阵法余势";
            case "finish" -> "收尾派生";
            default -> switch (r.family()) {
                case "sword" -> "剑芒";
                case "spear" -> "贯击";
                default -> "震劲";
            };
        }).orElse("");
    }
    private static long whole(double value) { return Math.round(value); }

    private static String price(int amount) {
        var config = SpiritStoneDenominations.get();
        return config.decompose(BigInteger.valueOf(amount)).entrySet().stream().map(e -> e.getValue() + switch (e.getKey().getPath()) {
            case "medium_grade" -> " 中品";
            case "high_grade" -> " 上品";
            default -> " 下品";
        }).collect(java.util.stream.Collectors.joining(" "));
    }
    private static String name(PanelContext c, ResourceLocation id) {
        return c.technique(id).map(t -> c.text(t.translationKey())).orElse(id.getPath());
    }
    private static String format(double value) { return String.format(Locale.ROOT, "%.2f", value); }
    private static void draw(GuiGraphics g, PanelContext c, String text, int x, int y, int width, int color) {
        g.drawString(c.font(), InkPanelTheme.fit(c.font(), text, Math.max(1, width)), x, y, color, false);
    }

    private record Geometry(String type, double reach, double width, double arc, int cost, int targets,
                            int cooldown, TechniqueEffects.Movement movement) {
        static Geometry of(ResourceLocation id, TechniqueDefinition definition) {
            var move = definition.effects().flatMap(TechniqueEffects::movement).orElse(null);
            if (move != null) return new Geometry("line", move.dashDistance(), 0, 0, move.qiCost(), 1, move.cooldownTicks(), move);
            var art = ArtDefinition.find(id).orElse(null);
            if (art != null) {
                var phase = art.phases().getFirst();
                var footprint = art.realmTimeline().map(t -> t.phases().getFirst().area()).orElse(null);
                String shape = footprint == null ? phase.shape() : footprint.form().name().toLowerCase(Locale.ROOT);
                double distance = footprint == null ? art.realmRange().orElse(phase.reach()) : footprint.a();
                return new Geometry(shape, distance, footprint == null ? phase.width() : footprint.b(),
                        footprint == null ? phase.arc() : footprint.b(), art.qiCost(),
                        art.realmTimeline().map(t -> t.targets()).orElse(phase.targets()), art.cooldownTicks(), null);
            }
            int cost = definition.effects().flatMap(TechniqueEffects::active).map(TechniqueEffects.Active::qiCost).orElse(0);
            return CombatStyles.bundled().skill(id).map(s -> new Geometry("line", s.range(), s.halfWidth() * 2, 0,
                            cost, s.maximumTargets(), s.releaseTicks() + s.travelTicks(0) + s.recoveryTicks(), null))
                    .orElse(new Geometry("line", 0, 0, 0, cost, 1, 0, null));
        }

        double range(TechniqueCombatGrowth growth) {
            return movement != null ? growth.dodge(movement).dashDistance()
                    : type.equals("ring") || type.equals("disc") || type.equals("circle") ? growth.radius(reach) : growth.reach(reach);
        }

        void draw(GuiGraphics g, int x, int y, int size, TechniqueCombatGrowth current, TechniqueCombatGrowth next) {
            InkPanelTheme.frame(g, x, y, size, size);
            var brush = new VectorBrush(g).begin();
            float scale = (size / 2f - 3) / (float) Math.max(1, Math.max(range(next), next.width(width) / 2));
            float cx = x + size / 2f, cy = y + size / 2f;
            mark(brush, cx, cy, (float) (reach * scale), (float) (width * scale / 2), arc, 0x80687D72, false);
            mark(brush, cx, cy, (float) (range(current) * scale), (float) (current.width(width) * scale / 2),
                    current.angle(arc), InkPanelTheme.JADE, false);
            if (Math.abs(range(next) - range(current)) > .001 || next.width(width) != current.width(width)
                    || next.angle(arc) != current.angle(arc)) {
                mark(brush, cx, cy, (float) (range(next) * scale), (float) (next.width(width) * scale / 2),
                        next.angle(arc), 0xAAE1B97D, true);
            }
            brush.disc(cx, cy, 2, .6f, CultivationInkTheme.INK, 1, 0).end(false);
        }

        private void mark(VectorBrush brush, float cx, float cy, float radius, float halfWidth,
                          double angle, int color, boolean dashed) {
            if (type.equals("line")) {
                float edge = Math.max(1, halfWidth);
                if (dashed) {
                    for (float n = 0; n < radius; n += 5) {
                        float end = Math.min(n + 3, radius);
                        brush.rect(cx - edge, cy - end, cx - edge + 1, cy - n, color, 1);
                        brush.rect(cx + edge - 1, cy - end, cx + edge, cy - n, color, 1);
                    }
                    brush.rect(cx - edge, cy - radius, cx + edge, cy - radius + 1, color, 1);
                } else {
                    brush.stroke(new float[]{cx, cx - edge, cx - edge, cx + edge, cx + edge, cx},
                            new float[]{cy, cy, cy - radius, cy - radius, cy, cy}, 0, 5, 1, .5f, color, .9f, null);
                }
            } else {
                boolean fan = type.equals("fan");
                float extent = fan ? (float) Math.toRadians(angle / 2) : (float) Math.PI;
                float start = (float) (-Math.PI / 2) - extent;
                if (dashed) {
                    int count = Math.max(4, Math.round(2 * extent * radius / 5));
                    float step = 2 * extent / count;
                    for (int i = 0; i < count; i++) brush.arc(cx, cy, radius, 1, .5f, start + i * step, step * .6f, color, 1);
                } else {
                    brush.arc(cx, cy, radius, 1, .5f, start, 2 * extent, color, 1);
                }
            }
        }
    }
}
