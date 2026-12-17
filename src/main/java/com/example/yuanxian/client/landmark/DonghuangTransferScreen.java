package com.example.yuanxian.client.landmark;

import com.example.yuanxian.client.cultivation.ClientCultivationState;
import com.example.yuanxian.client.cultivation.ManualIcons;
import com.example.yuanxian.client.cultivation.panel.CultivationInkTheme;
import com.example.yuanxian.client.cultivation.panel.InkPanelTheme;
import com.example.yuanxian.client.cultivation.panel.PanelAssets;
import com.example.yuanxian.client.cultivation.panel.PanelButton;
import com.example.yuanxian.client.cultivation.panel.PanelFonts;
import com.example.yuanxian.cultivation.CultivationProfile;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.growth.TechniqueTrainingData;
import com.example.yuanxian.cultivation.growth.TechniqueVariantData;
import com.example.yuanxian.worldplan.landmark.DonghuangTransferIntent;
import com.example.yuanxian.worldplan.landmark.DonghuangTransferMenu;
import com.example.yuanxian.worldplan.landmark.MasteryTransfer;
import com.example.yuanxian.worldplan.landmark.MasteryTransfer.Entry;
import com.example.yuanxian.worldplan.landmark.MasteryTransfer.Problem;
import com.example.yuanxian.worldplan.landmark.MasteryTransfer.Quote;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

final class DonghuangTransferScreen extends AbstractContainerScreen<DonghuangTransferMenu> {
    private static final int LEFT = 10, RIGHT = 156, CARD = 130, ROWS = 5, ROW_HEIGHT = 20, LIST_Y = 29;
    private static final int ACTION_Y = 130;
    private final Inventory inventory;
    private final TechniqueButton[] rows = new TechniqueButton[ROWS];

    private PanelButton close, previous, next, minus, plus, confirm;
    private TechniqueButton fromButton, toButton;
    private AmountSlider slider;
    private @Nullable CultivationProfile observed;
    private Map<ResourceLocation, Entry> byId = Map.of();
    private List<Entry> learned = List.of();
    private @Nullable ResourceLocation fromId, toId;
    private @Nullable Side picking;
    private int scroll, amount, seenFeedback;
    private boolean pending;
    private Problem feedback = Problem.NONE;

    private enum Side { FROM, TO }

    DonghuangTransferScreen(DonghuangTransferMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.inventory = inventory;
        imageWidth = 296;
        imageHeight = 154;
    }

    @Override
    protected void init() {
        super.init();
        close = button(244, 7, 42, 16, "close", false, ignored -> back());
        fromButton = addRenderableWidget(new TechniqueButton(LEFT, 45, CARD, 27, ignored -> showPicker(Side.FROM)));
        toButton = addRenderableWidget(new TechniqueButton(RIGHT, 45, CARD, 27, ignored -> showPicker(Side.TO)));
        for (int i = 0; i < rows.length; i++) {
            final int index = i;
            rows[i] = addRenderableWidget(new TechniqueButton(LEFT, LIST_Y + i * ROW_HEIGHT,
                    imageWidth - LEFT * 2, ROW_HEIGHT - 1, ignored -> select(index)));
        }
        previous = button(239, ACTION_Y + 2, 22, 16, "previous", false, ignored -> scroll(-ROWS));
        next = button(264, ACTION_Y + 2, 22, 16, "next", false, ignored -> scroll(ROWS));
        minus = button(LEFT, ACTION_Y, 20, 16, "less", false, ignored -> setAmount(amount - 1));
        plus = button(194, ACTION_Y, 20, 16, "more", false, ignored -> setAmount(amount + 1));
        confirm = button(218, ACTION_Y, 68, 16, "submit", true, ignored -> transfer());
        slider = addRenderableWidget(new AmountSlider());
        refreshProfile();
        refresh();
    }

    private PanelButton button(int x, int y, int width, int height, String text, boolean primary, Button.OnPress action) {
        var button = new PanelButton(PanelButton.Style.ACTION, InkPanelTheme.JADE, leftPos + x, topPos + y,
                width, height, label(text), action);
        button.setInk(true);
        button.setPrimary(primary);
        return addRenderableWidget(button);
    }

    private static Component label(String key, Object... args) {
        return Component.translatable(MasteryTransfer.TEXT + key, args);
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (seenFeedback != menu.feedbackSequence()) {
            seenFeedback = menu.feedbackSequence();
            pending = false;
            feedback = menu.problem();
        }
        refreshProfile();
        refresh();
    }

    private void refreshProfile() {
        var profile = ClientCultivationState.latest().orElse(null);
        if (profile == observed) return;
        observed = profile;
        Map<ResourceLocation, Entry> entries = new HashMap<>();
        if (profile != null) {
            for (var id : profile.learnedTechniques().keySet()) {
                Entry entry = MasteryTransfer.entry(inventory.player.registryAccess(), profile, id);
                if (entry != null) entries.put(id, entry);
            }
        }
        learned = entries.values().stream().sorted(Comparator.comparingInt(Entry::originalRealm)
                .thenComparingInt(entry -> entry.definition().grade()).thenComparing(entry -> entry.name().getString())
                .thenComparing(Entry::id)).toList();
        byId = entries;
        if (fromId != null && !byId.containsKey(fromId)) fromId = null;
        if (toId != null && !byId.containsKey(toId)) toId = null;
        scroll = Math.clamp(scroll, 0, lastScroll());
    }

    private Entry from() { return fromId == null ? null : byId.get(fromId); }
    private Entry to() { return toId == null ? null : byId.get(toId); }
    private Quote quote() { return MasteryTransfer.quote(from(), to()); }
    private int lastScroll() { return Math.max(0, learned.size() - ROWS); }

    private void refresh() {
        boolean choose = picking != null;
        Quote quote = quote();
        int limit = quote.limit();
        amount = limit == 0 ? 0 : Math.clamp(amount, 1, limit);
        close.setMessage(label(choose ? "back" : "close"));
        fromButton.visible = toButton.visible = !choose;
        fromButton.active = toButton.active = !pending;
        fromButton.entry(from());
        toButton.entry(to());
        confirm.visible = slider.visible = minus.visible = plus.visible = !choose;
        confirm.active = !pending && limit > 0 && amount > 0;
        confirm.setMessage(amount > 0 ? label("submit_points", amount) : label("submit"));
        slider.update(limit);
        minus.active = !pending && amount > 1;
        plus.active = !pending && amount < limit;
        previous.visible = next.visible = choose && lastScroll() > 0;
        previous.active = scroll > 0;
        next.active = scroll < lastScroll();
        ResourceLocation selected = picking == Side.FROM ? fromId : toId;
        for (int i = 0; i < rows.length; i++) {
            Entry entry = choose && scroll + i < learned.size() ? learned.get(scroll + i) : null;
            rows[i].visible = entry != null;
            rows[i].selected = entry != null && Objects.equals(entry.id(), selected);
            rows[i].entry(entry);
        }
    }

    private void showPicker(Side side) {
        picking = side;
        Entry selected = side == Side.FROM ? from() : to();
        scroll = selected == null ? 0 : Math.clamp(learned.indexOf(selected), 0, lastScroll());
        refresh();
    }

    private void select(int row) {
        if (picking == null || scroll + row >= learned.size()) return;
        ResourceLocation id = learned.get(scroll + row).id();
        if (picking == Side.FROM) fromId = id;
        else toId = id;
        picking = null;
        feedback = Problem.NONE;
        amount = quote().limit();
        refresh();
    }

    private void scroll(int delta) {
        scroll = Math.clamp(scroll + delta, 0, lastScroll());
        refresh();
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (picking != null && dy != 0 && x >= leftPos && x < leftPos + imageWidth
                && y >= topPos && y < topPos + imageHeight) {
            scroll(dy > 0 ? -1 : 1);
            return true;
        }
        return super.mouseScrolled(x, y, dx, dy);
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (picking != null && key == GLFW.GLFW_KEY_ESCAPE) {
            back();
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    private void back() {
        if (picking == null) onClose();
        else {
            picking = null;
            refresh();
        }
    }

    private void setAmount(int value) {
        if (pending) return;
        amount = value;
        feedback = Problem.NONE;
        refresh();
    }

    private void transfer() {
        var from = from();
        var to = to();
        if (pending || from == null || to == null || amount < 1 || amount > quote().limit()) return;
        pending = true;
        feedback = Problem.NONE;
        refresh();
        PacketDistributor.sendToServer(new DonghuangTransferIntent(menu.containerId, menu.session(), from.id(), to.id(),
                amount, from.points(), to.points()));
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        CultivationInkTheme.paper(g, leftPos, topPos, imageWidth, imageHeight);
        String heading = picking == null ? title.getString() : label(picking == Side.FROM ? "pick_from" : "pick_to").getString();
        CultivationInkTheme.title(g, PanelFonts.get(), heading, leftPos + LEFT, topPos + 9, 220);
        g.fill(leftPos + LEFT, topPos + 25, leftPos + imageWidth - LEFT, topPos + 26, InkPanelTheme.DIVIDER);
        if (picking != null) {
            if (learned.isEmpty()) text(g, label("no_techniques"), LEFT, 42, CARD * 2, InkPanelTheme.MUTED);
            if (lastScroll() > 0) text(g, Component.literal((scroll + 1) + "–" + Math.min(scroll + ROWS, learned.size())
                    + " / " + learned.size()), LEFT, ACTION_Y + 5, 100, InkPanelTheme.MUTED);
            return;
        }

        text(g, label("from"), LEFT, 32, CARD, InkPanelTheme.MUTED);
        text(g, label("to"), RIGHT, 32, CARD, InkPanelTheme.MUTED);
        text(g, Component.literal("→"), 142, 54, 13, InkPanelTheme.GOLD_BRIGHT);
        renderProgress(g, from(), LEFT, -amount);
        renderProgress(g, to(), RIGHT, amount);
        g.fill(leftPos + LEFT, topPos + 124, leftPos + imageWidth - LEFT, topPos + 125, InkPanelTheme.DIVIDER);
        Component message = status();
        if (message != null) text(g, message, LEFT, 110, imageWidth - LEFT * 2, InkPanelTheme.RED);
    }

    private @Nullable Component status() {
        if (pending) return label("settling");
        if (feedback != Problem.NONE) return feedback.message();
        if (learned.isEmpty()) return label(observed == null ? "loading" : "no_techniques");
        Quote quote = quote();
        if (quote.problem() != Problem.NONE) return quote.problem().message();
        Entry from = from();
        if (from != null && from.points() >= from.cap() && from.points() - amount < from.cap()
                && TechniqueVariantData.route(from.id()).isPresent()) return label("variant_paused", from.name());
        return null;
    }

    private void renderProgress(GuiGraphics g, @Nullable Entry entry, int x, int delta) {
        if (entry == null) return;
        long result = entry.points() + delta;
        String points = delta == 0 ? entry.points() + " / " + entry.cap()
                : entry.points() + " → " + result + " / " + entry.cap();
        int color = delta < 0 ? InkPanelTheme.RED : InkPanelTheme.JADE;
        text(g, Component.literal(points), x, 77, CARD, color);
        var stage = entry.stage(entry.points());
        var resultStage = entry.stage(result);
        text(g, Component.literal(stage.equals(resultStage) ? stage : stage + " → " + resultStage),
                x, 89, CARD, InkPanelTheme.MUTED);
        CultivationInkTheme.bar(g, leftPos + x, topPos + 101, CARD,
                Math.min(1, result / (double) entry.cap()), color);
    }

    private void text(GuiGraphics graphics, Component component, int x, int y, int width, int color) {
        CultivationInkTheme.text(graphics, PanelFonts.get(), component.getString(), leftPos + x, topPos + y, width, color);
    }

    @Override protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {}

    private Component realm(Entry entry) {
        var id = TechniqueTrainingData.get().realm(entry.originalRealm());
        return inventory.player.registryAccess().registry(ModCultivationRegistries.REALMS)
                .flatMap(registry -> registry.getOptional(id))
                .map(definition -> Component.translatable(definition.translationKey()))
                .orElseGet(() -> Component.literal(id.getPath()));
    }

    private final class TechniqueButton extends Button {
        private @Nullable Entry entry;
        private boolean selected;

        TechniqueButton(int x, int y, int width, int height, OnPress onPress) {
            super(leftPos + x, topPos + y, width, height, label("choose"), onPress, DEFAULT_NARRATION);
        }

        void entry(@Nullable Entry value) {
            if (entry != value) {
                entry = value;
                setMessage(value == null ? label("choose") : value.name());
            }
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            boolean highlight = active && (isHoveredOrFocused() || selected);
            graphics.fill(x, y, x + w, y + h, highlight ? 0xFFD9DCC4 : 0xFFE8E1CC);
            graphics.renderOutline(x, y, w, h, highlight ? InkPanelTheme.JADE : InkPanelTheme.DIVIDER);
            var font = PanelFonts.get();
            if (entry == null) {
                CultivationInkTheme.centered(graphics, font, getMessage().getString(), x + 3,
                        y + (h - 10) / 2, w - 6, false, InkPanelTheme.MUTED);
                return;
            }
            var texture = ManualIcons.texture(entry.id(), entry.definition());
            var icon = texture == null ? PanelAssets.category(entry.definition().category())
                    : new PanelAssets.Icon(texture, ManualIcons.SIZE);
            PanelAssets.draw(graphics, icon, x + 3, y + (h - 16) / 2, 16);
            int grade = entry.definition().grade();
            var palette = PanelAssets.grade(grade);
            String gradeLabel = Component.translatable("screen.yuanxian.cultivation.grade_name." + grade).getString();
            if (h >= 24) {
                CultivationInkTheme.text(graphics, font, getMessage().getString(), x + 24, y + 3, w - 29, InkPanelTheme.TEXT);
                badge(graphics, x + 24, y + 14, palette, gradeLabel);
                int realmX = x + 30 + font.width(gradeLabel);
                CultivationInkTheme.text(graphics, font, realm(entry).getString(), realmX, y + 15,
                        x + w - realmX - 3, InkPanelTheme.MUTED);
            } else {
                CultivationInkTheme.text(graphics, font, getMessage().getString(), x + 24, y + 5, w - 126, InkPanelTheme.TEXT);
                CultivationInkTheme.text(graphics, font, realm(entry).getString(), x + w - 92, y + 5, 41, InkPanelTheme.MUTED);
                badge(graphics, x + w - 49, y + 4, palette, gradeLabel);
            }
        }

        private void badge(GuiGraphics g, int x, int y, PanelAssets.Grade palette, String name) {
            var font = PanelFonts.get();
            g.fill(x, y, x + font.width(name) + 4, y + 10, palette.color());
            g.drawString(font, name, x + 2, y + 1, palette.label(), false);
        }
    }

    private final class AmountSlider extends AbstractSliderButton {
        private int limit;

        AmountSlider() {
            super(leftPos + 35, topPos + ACTION_Y, 154, 16, label("amount", 0), 0);
        }

        void update(int limit) {
            this.limit = limit;
            value = limit <= 1 ? 0 : (amount - 1) / (double) (limit - 1);
            active = limit > 1 && !pending;
            updateMessage();
        }

        @Override protected void updateMessage() {
            setMessage(label("amount", amount));
        }

        @Override protected void applyValue() {
            if (limit > 1) setAmount(1 + (int) Math.round(value * (limit - 1)));
        }

        @Override
        public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            int x = getX(), right = x + getWidth(), y = getY() + 8;
            int thumb = x + 3 + (int) Math.round(value * (getWidth() - 6));
            g.fill(x, y - 2, right, y + 2, InkPanelTheme.BAR_TRACK);
            if (limit > 0) {
                g.fill(x, y - 2, thumb, y + 2, InkPanelTheme.JADE);
                g.fill(thumb - 3, y - 6, thumb + 3, y + 6, InkPanelTheme.PANEL);
                g.renderOutline(thumb - 3, y - 6, 6, 12,
                        isHoveredOrFocused() ? InkPanelTheme.JADE : InkPanelTheme.GOLD);
            }
        }
    }
}
