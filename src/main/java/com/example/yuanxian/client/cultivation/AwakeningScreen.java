package com.example.yuanxian.client.cultivation;

import com.example.yuanxian.aptitude.AptitudeRules;
import com.example.yuanxian.aptitude.FateAptitudes;
import com.example.yuanxian.client.cultivation.AwakeningLayout.Rect;
import com.example.yuanxian.client.cultivation.panel.FateCardRenderer;
import com.example.yuanxian.client.cultivation.panel.FatePresentation;
import com.example.yuanxian.client.cultivation.panel.PanelButton;
import com.example.yuanxian.client.cultivation.panel.PanelContext;
import com.example.yuanxian.client.cultivation.panel.PanelTheme;
import com.example.yuanxian.cultivation.SpiritualRoot;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.fate.FateDefinition;
import com.example.yuanxian.cultivation.fate.FateReworkRules;
import com.example.yuanxian.cultivation.fate.FateSelection;
import com.example.yuanxian.cultivation.fate.SchoolInsight;
import com.example.yuanxian.cultivation.fate.SchoolInsightRuntime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

/** H 面板和测灵碑共用一份同步目录。勾选只留在当前界面，最后一次性提交给服务器。 */
public final class AwakeningScreen extends Screen {
    private enum Step { CHOOSE, SCHOOL, WEAPON, REVIEW, DONE }
    private static final List<String> TIERS = List.of("普通", "稀有", "罕见", "传说", "神级", "大道");
    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger(AwakeningScreen.class);
    private final Optional<BlockPos> stelePos;
    private final long sessionToken;
    private final Set<String> selected = new LinkedHashSet<>();
    private final List<FateButton> cards = new ArrayList<>();
    private final List<PanelButton> options = new ArrayList<>();
    private final List<List<String>> columns = new ArrayList<>();
    private Map<String, FateDefinition> definitions;
    private ResourceKey<Level> dimension;
    private AwakeningLayout layout;
    private SpiritualRoot root;
    private Step step = Step.CHOOSE;
    private PanelButton back, confirm;
    private long revision = -1;
    private int budget, spent, pendingTicks, rows, firstRow, maxScroll;
    private String school = "";
    private int weapon = -1;
    private boolean closed;

    public AwakeningScreen(Optional<BlockPos> stelePos, long sessionToken) {
        super(Component.translatable("awakening.yuanxian.title"));
        this.stelePos = stelePos;
        this.sessionToken = sessionToken;
    }

    public long sessionToken() { return sessionToken; }

    @Override protected void init() {
        if (dimension == null && minecraft.level != null) dimension = minecraft.level.dimension();
        var c = PanelContext.capture(minecraft, font);
        definitions = c.fateDefinitions();
        root = c.profile() == null ? null : c.profile().spiritualRoot().orElse(null);
        budget = c.fateBudget();
        var state = c.fates();
        if (revision != state.revision()) {
            revision = state.revision();
            selected.clear();
            selected.addAll(state.selected());
            pendingTicks = 0;
            school = "";
            weapon = -1;
            step = state.confirmed() ? Step.DONE : Step.CHOOSE;
        }
        cards.clear();
        options.clear();
        columns.clear();
        LOGGER.info("AWAKENING_UI gui={}x{} step={} revision={} confirmed={}", width, height,
                step == Step.CHOOSE ? "fates" : step.name(), revision, state.confirmed());
        if (step == Step.SCHOOL || step == Step.WEAPON) buildOptions(c);
        else buildCatalogue();
        back = action(layout.back(), "清空", this::back);
        confirm = action(layout.confirm(), "确认选择", this::advance);
        action(layout.close(), "×", this::onClose);
        logRect("confirm", layout.confirm());
        logRect("back", layout.back());
        logRect("close", layout.close());
        refresh();
    }

    private void buildCatalogue() {
        layout = AwakeningLayout.at(width, height);
        var aptitudes = new ArrayList<>(AptitudeRules.get().weapons());
        aptitudes.addAll(AptitudeRules.get().elements());
        for (int i = 0; i < AwakeningLayout.TIERS; i++) columns.add(new ArrayList<>());
        definitions.forEach((id, def) -> {
            if (def.enabled()) columns.get(def.tier()).add(id);
        });
        int longest = columns.stream().mapToInt(List::size).max().orElse(0);
        rows = Math.clamp(longest, 1, layout.capacity());
        maxScroll = Math.max(0, longest - rows);
        firstRow = Math.clamp(firstRow, 0, maxScroll);
        for (int tier = 0; tier < columns.size(); tier++) {
            var ids = columns.get(tier);
            ids.sort(Comparator.comparingInt((String id) -> {
                var def = definitions.get(id);
                for (int i = 0; i < aptitudes.size(); i++)
                    if (def.effect(aptitudes.get(i) + FateAptitudes.SUFFIX) > 0) return i;
                return aptitudes.size();
            }).thenComparing(id -> id));
            for (int i = firstRow; i < Math.min(ids.size(), firstRow + rows); i++) {
                String id = ids.get(i);
                var rect = layout.card(tier, i - firstRow, rows);
                cards.add(addRenderableWidget(new FateButton(id, rect)));
                logRect("fate_" + ResourceLocation.parse(id).getPath(), rect);
            }
        }
    }

    private void buildOptions(PanelContext c) {
        maxScroll = 0;
        if (step == Step.SCHOOL) {
            var schools = SchoolInsightRuntime.schools(c.registries());
            layout = AwakeningLayout.forOptions(width, height, schools.size());
            schools.forEach((id, definition) -> option(schools.size(), Component.translatable(definition.translationKey()),
                    () -> school = id, id.equals(school)));
        } else {
            var rules = FateReworkRules.get();
            layout = AwakeningLayout.forOptions(width, height, rules.weapons().size());
            for (int i = 0; i < rules.weapons().size(); i++) {
                int index = i;
                option(rules.weapons().size(), rules.weaponName(i), () -> weapon = index, i == weapon);
            }
        }
    }

    private void option(int count, Component label, Runnable choose, boolean selectedOption) {
        var rect = layout.option(options.size(), count);
        var option = addRenderableWidget(new PanelButton(PanelButton.Style.NAV, PanelTheme.JADE,
                rect.x(), rect.y(), rect.width(), rect.height(), label, pressed -> {
                    choose.run();
                    options.forEach(button -> button.setSelected(button == pressed));
                    refresh();
                }));
        option.setSelected(selectedOption);
        logRect("option_" + options.size(), rect);
        options.add(option);
    }

    private PanelButton action(Rect rect, String label, Runnable run) {
        return addRenderableWidget(new PanelButton(PanelButton.Style.ACTION, PanelTheme.JADE,
                rect.x(), rect.y(), rect.width(), rect.height(), Component.literal(label), ignored -> run.run()));
    }

    private void toggle(String id) {
        if (step == Step.DONE || pendingTicks > 0) return;
        if (!selected.remove(id) && spent + definitions.get(id).cost() <= budget) selected.add(id);
        if (!selected.contains(FateReworkRules.GIFT_ID)) weapon = -1;
        if (!SchoolInsight.requiresSchool(List.copyOf(selected), definitions)) school = "";
        step = Step.CHOOSE;
        refresh();
    }

    private void back() {
        if (step == Step.CHOOSE) selected.clear();
        school = "";
        weapon = -1;
        step = Step.CHOOSE;
        rebuildWidgets();
    }

    private void advance() {
        if (closed || pendingTicks > 0) return;
        if (step == Step.DONE) {
            onClose();
            return;
        }
        var ids = List.copyOf(selected);
        if (step == Step.REVIEW) {
            if (ClientCultivationIntentSender.sendFate(revision, ids, sessionToken, school, weapon)) {
                pendingTicks = 40;
                refresh();
            }
            return;
        }
        if (school.isEmpty() && SchoolInsight.requiresSchool(ids, definitions)) step = Step.SCHOOL;
        else if (weapon < 0 && selected.contains(FateReworkRules.GIFT_ID)) step = Step.WEAPON;
        else step = Step.REVIEW;
        rebuildWidgets();
    }

    private void refresh() {
        spent = selected.stream().map(definitions::get).filter(java.util.Objects::nonNull).mapToInt(FateDefinition::cost).sum();
        boolean editing = pendingTicks == 0 && step != Step.DONE;
        for (var card : cards) {
            card.chosen = selected.contains(card.id);
            card.affordable = card.chosen || spent + card.definition.cost() <= budget;
            card.active = editing && card.affordable && root != null;
        }
        back.visible = step != Step.DONE;
        back.active = editing && (step != Step.CHOOSE || !selected.isEmpty());
        back.setMessage(Component.literal(step == Step.CHOOSE ? "清空" : "返回修改"));
        confirm.active = step == Step.DONE || editing && root != null
                && FateSelection.validate(List.copyOf(selected), definitions, budget).isEmpty()
                && (step != Step.SCHOOL || !school.isEmpty()) && (step != Step.WEAPON || weapon >= 0);
        confirm.setMessage(switch (step) {
            case CHOOSE -> selected.isEmpty() ? Component.literal("不选天命") : Component.translatable("fate.yuanxian.confirm");
            case SCHOOL -> Component.translatable("fate.yuanxian.school_accept");
            case WEAPON -> Component.translatable("fate.yuanxian.weapon_accept");
            case REVIEW -> Component.translatable("fate.yuanxian.confirm_final");
            case DONE -> Component.translatable("awakening.yuanxian.done");
        });
    }

    @Override public void tick() {
        if (minecraft.player == null || minecraft.level == null || !minecraft.player.isAlive()
                || !minecraft.level.dimension().equals(dimension) || !ClientAwakening.atStele(minecraft, stelePos)) {
            onClose();
            return;
        }
        var c = PanelContext.capture(minecraft, font);
        if (c.fates().revision() != revision || c.fateBudget() != budget
                || !java.util.Objects.equals(root, c.profile() == null ? null : c.profile().spiritualRoot().orElse(null))) {
            rebuildWidgets();
        } else if (pendingTicks > 0 && --pendingTicks == 0) refresh();
    }

    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (maxScroll == 0 || dy == 0 || !layout.grid().contains(x, y)) return super.mouseScrolled(x, y, dx, dy);
        firstRow = Math.clamp(firstRow + (dy < 0 ? 1 : -1), 0, maxScroll);
        rebuildWidgets();
        return true;
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        var f = layout.frame();
        var c = PanelContext.capture(minecraft, font);
        g.fillGradient(0, 0, width, height, PanelTheme.BACKDROP_TOP, PanelTheme.BACKDROP_BOTTOM);
        g.fill(f.x(), f.y(), f.right(), f.bottom(), PanelTheme.PANEL);
        g.renderOutline(f.x(), f.y(), f.width(), f.height(), PanelTheme.DIVIDER);
        g.fill(f.x() + 8, f.y(), f.x() + 56, f.y() + 2, PanelTheme.JADE);
        Component heading = switch (step) {
            case SCHOOL -> Component.translatable("fate.yuanxian.school_choose");
            case WEAPON -> Component.translatable("fate.yuanxian.weapon_choose");
            case REVIEW -> reviewHeading(c);
            case DONE -> Component.literal("已确认天命");
            default -> title;
        };
        g.drawString(font, heading, f.x() + 9, f.y() + 9, PanelTheme.GOLD_BRIGHT, false);
        var points = Component.translatable("fate.yuanxian.selection", selected.size(), spent, budget);
        g.drawString(font, points, layout.close().x() - 9 - font.width(points), f.y() + 9,
                spent > budget ? PanelTheme.RED : PanelTheme.JADE, false);
        renderRoots(g, c);
        for (var option : options) {
            int x = option.getX(), y = option.getY();
            g.fill(x, y, x + option.getWidth(), y + option.getHeight(), PanelTheme.CARD);
            g.renderOutline(x, y, option.getWidth(), option.getHeight(), PanelTheme.CARD_BORDER);
        }
        for (int i = 0; i < columns.size(); i++) {
            if (columns.get(i).isEmpty()) continue;
            int color = FatePresentation.color(i);
            var rect = layout.card(i, 0, rows);
            int cost = definitions.get(columns.get(i).getFirst()).cost();
            String label = TIERS.get(i) + " " + cost + "点";
            g.drawString(font, label, rect.x() + (rect.width() - font.width(label)) / 2, rect.y() - 13, color, false);
            g.fill(rect.x(), rect.y() - 3, rect.right(), rect.y() - 2, color);
        }
        var summary = layout.summary();
        String note = footer(c);
        g.drawString(font, PanelTheme.fit(font, note, summary.width()), summary.x(), summary.y(),
                step == Step.REVIEW ? PanelTheme.GOLD_BRIGHT : PanelTheme.MUTED, false);
        super.render(g, mouseX, mouseY, partialTick);
        tooltip(g, mouseX, mouseY);
    }

    private Component reviewHeading(PanelContext c) {
        var choices = new ArrayList<String>();
        if (!school.isEmpty()) {
            ModCultivationRegistries.school(c.registries(), ResourceLocation.parse(school))
                    .ifPresent(def -> choices.add(c.text(def.translationKey())));
        }
        if (weapon >= 0) choices.add(FateReworkRules.get().weaponName(weapon).getString());
        return Component.literal(choices.isEmpty() ? "确认天命" : "确认天命：" + String.join("、", choices));
    }

    private void renderRoots(GuiGraphics g, PanelContext c) {
        if (root == null) return;
        var bounds = layout.roots();
        var elements = AptitudeRules.get().elements();
        int cell = bounds.width() / Math.max(1, elements.size());
        for (int i = 0; i < elements.size(); i++) {
            var key = ResourceLocation.fromNamespaceAndPath("yuanxian", elements.get(i));
            int points = root.points().getOrDefault(key, 0);
            String label = c.elementName(key).getString() + " " + points;
            if (step != Step.DONE) {
                int extra = bonus(key.getPath());
                if (extra > 0) label += " +" + extra;
            }
            int x = bounds.x() + i * cell;
            g.drawString(font, PanelTheme.fit(font, label, cell - 3), x, bounds.y(), c.elementColor(key), false);
            g.fill(x, bounds.y() + 11, x + cell - 5, bounds.y() + 12, PanelTheme.DIVIDER);
        }
    }

    private int bonus(String key) {
        return selected.stream().map(definitions::get).filter(java.util.Objects::nonNull)
                .mapToInt(def -> (int) def.effect(key + FateAptitudes.SUFFIX)).sum();
    }

    private String footer(PanelContext c) {
        if (pendingTicks > 0 || root == null) return c.text("awakening.yuanxian.waiting");
        if (step == Step.REVIEW) return selected.isEmpty() ? "确认后不能补选天命。" : "确认后不能改选。";
        if (step == Step.SCHOOL) return c.text("fate.yuanxian.school_choice_hint");
        if (step == Step.WEAPON) return c.text("fate.yuanxian.weapon_hint");
        if (spent > budget && step != Step.DONE) return c.text("fate.yuanxian.error.budget");
        if (step == Step.DONE && selected.isEmpty()) return "未选择天命";
        var names = new ArrayList<String>();
        for (String key : AptitudeRules.get().weapons()) {
            int amount = bonus(key);
            if (amount > 0) names.add(c.text("fate.yuanxian.effect." + key + FateAptitudes.SUFFIX) + " +" + amount);
        }
        if (!names.isEmpty()) return String.join("、", names);
        return maxScroll == 0 ? "" : "滚动查看更多天命";
    }

    private void tooltip(GuiGraphics g, int mouseX, int mouseY) {
        FateButton target = null;
        for (var card : cards) if (card.rect.contains(mouseX, mouseY)) {
            target = card;
            break;
        }
        if (target == null && minecraft.getLastInputType().isKeyboard() && getFocused() instanceof FateButton focused)
            target = focused;
        if (target == null) return;
        var lines = new ArrayList<>(FatePresentation.description(target.definition));
        if (!target.affordable && step != Step.DONE)
            lines.add(Component.literal("还差 " + (spent + target.definition.cost() - budget) + " 点。"));
        FatePresentation.tooltip(g, font, lines, mouseX, mouseY, width, height);
    }

    private static void logRect(String control, Rect r) {
        LOGGER.info("AWAKENING_UI control={} x={} y={} w={} h={}", control, r.x(), r.y(), r.width(), r.height());
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {}
    @Override public void onClose() { closeSession(); super.onClose(); }
    @Override public void removed() { closeSession(); super.removed(); }
    private void closeSession() {
        if (closed) return;
        closed = true;
        ClientCultivationIntentSender.sendAwakeningClose(sessionToken);
    }

    private final class FateButton extends Button {
        private final String id;
        private final FateDefinition definition;
        private final Rect rect;
        private final String bonus;
        private boolean chosen, affordable;

        FateButton(String id, Rect rect) {
            super(rect.x(), rect.y(), rect.width(), rect.height(), Component.translatable(definitions.get(id).translationKey()),
                    ignored -> toggle(id), DEFAULT_NARRATION);
            this.id = id;
            this.rect = rect;
            this.definition = definitions.get(id);
            this.bonus = FatePresentation.bonus(definition);
        }

        @Override protected void renderWidget(GuiGraphics g, int x, int y, float partialTick) {
            FateCardRenderer.choice(g, font, getX(), getY(), getWidth(), getHeight(), getMessage().getString(),
                    bonus, definition.tier(), affordable, chosen, isHoveredOrFocused());
        }
    }
}
