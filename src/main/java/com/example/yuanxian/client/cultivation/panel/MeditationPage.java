package com.example.yuanxian.client.cultivation.panel;

import com.example.yuanxian.client.cultivation.ClientCultivationIntentSender;
import com.example.yuanxian.client.cultivation.ClientCultivationKeyMappings;
import com.example.yuanxian.cultivation.CultivationProfile;
import com.example.yuanxian.cultivation.TechniqueProgress;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.data.RealmStageDefinition;
import com.example.yuanxian.cultivation.meditation.BasicBreathingSettlement;
import com.example.yuanxian.cultivation.meditation.MeditationStatus;
import com.example.yuanxian.cultivation.network.MeditationIntentAction;
import com.example.yuanxian.item.SpiritStoneTags;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;

import java.util.Optional;
import java.util.function.Consumer;

/** Server-owned meditation controls with the approved per-realm ink presentation. */
public final class MeditationPage extends PanelPage {
    private static final int GAP = 4;
    private static final int BUTTON_HEIGHT = 18;

    static final int SPIRIT_PROGRESS_PER_BATCH = BasicBreathingSettlement.SPIRIT_PROGRESS_PER_SETTLEMENT;

    private final RealmInkPage inkPage = new RealmInkPage();

    private PanelButton normalButton;
    private PanelButton spiritButton;
    private PanelButton stopButton;
    private PanelButton awakenButton;

    @Override
    public int init(int x, int y, int width, int height, Consumer<AbstractWidget> widgets) {
        Font font = Minecraft.getInstance().font;
        Component normal = label(
                "screen.yuanxian.cultivation.button.normal",
                ClientCultivationKeyMappings.START_NORMAL_MEDITATION);
        Component spirit = label(
                "screen.yuanxian.cultivation.button.spirit",
                ClientCultivationKeyMappings.START_SPIRIT_MEDITATION);
        Component stop = label(
                "screen.yuanxian.cultivation.button.stop",
                ClientCultivationKeyMappings.STOP_MEDITATION);
        int widest = Math.max(Math.max(font.width(normal), font.width(spirit)), font.width(stop)) + 12;
        boolean singleRow = widest * 3 + GAP * 2 <= width;
        int columns = singleRow ? 3 : 2;
        int dock = singleRow ? GAP + BUTTON_HEIGHT : 2 * (GAP + BUTTON_HEIGHT);
        int top = y + height - dock + GAP;
        int cell = (width - GAP * (columns - 1)) / columns;
        normalButton = action(normal, PanelTheme.JADE, MeditationIntentAction.START_NORMAL,
                x, top, cell, widgets);
        spiritButton = action(spirit, PanelTheme.JADE, MeditationIntentAction.START_SPIRIT,
                x + cell + GAP, top, cell, widgets);
        stopButton = action(stop, PanelTheme.RED, MeditationIntentAction.STOP,
                singleRow ? x + 2 * (cell + GAP) : x,
                singleRow ? top : top + BUTTON_HEIGHT + GAP,
                singleRow ? cell : width, widgets);
        awakenButton = action(Component.literal("觉醒灵根"), PanelTheme.JADE, MeditationIntentAction.AWAKEN,
                x, y + height - BUTTON_HEIGHT, width, widgets);
        return dock;
    }

    private static Component label(String translationKey, KeyMapping key) {
        return Component.translatable(
                "screen.yuanxian.cultivation.button_with_key",
                Component.translatable(translationKey),
                key.getTranslatedKeyMessage());
    }

    private static PanelButton action(
            Component label,
            int accent,
            MeditationIntentAction action,
            int x,
            int y,
            int width,
            Consumer<AbstractWidget> widgets) {
        PanelButton button = new PanelButton(
                PanelButton.Style.ACTION,
                accent,
                x,
                y,
                width,
                BUTTON_HEIGHT,
                label,
                pressed -> ClientCultivationIntentSender.send(action));
        button.setInk(true);
        widgets.accept(button);
        return button;
    }

    @Override
    public void setVisible(boolean visible) {
        if (!visible) inkPage.hidden();
        normalButton.visible = visible;
        spiritButton.visible = visible;
        stopButton.visible = visible;
        awakenButton.visible = false;
    }

    @Override
    public void refresh(PanelContext context, boolean visible) {
        boolean unawakened = context.profile() != null && !context.profile().awakened();
        awakenButton.visible = visible && unawakened;
        normalButton.visible = spiritButton.visible = stopButton.visible = visible && !unawakened;
        MeditationStatus status = context.meditation();
        boolean synchronizedStatus = status != null;
        boolean tribulation = com.example.yuanxian.client.tribulation.TribulationClient.active();
        boolean recovering = com.example.yuanxian.client.tribulation.TribulationClient.recovering();
        var phase = com.example.yuanxian.client.cultivation.ClientCultivationEvents.nascent().phase();
        boolean nascent = phase != com.example.yuanxian.cultivation.nascent.NascentTrial.Phase.INACTIVE;
        boolean activeSession = tribulation || nascent || (synchronizedStatus && status.state().active());
        boolean eligible = context.profile() != null && context.profile().awakened()
                && context.profile().learnedTechniques().containsKey(ModCultivationRegistries.BASIC_BREATHING_TECHNIQUE_ID)
                && context.currentStage().flatMap(RealmStageDefinition::stabilityCap).isPresent();
        normalButton.active = visible && synchronizedStatus && !activeSession && !recovering && eligible;
        spiritButton.active = normalButton.active && context.currentStage().flatMap(RealmStageDefinition::cultivationCap).isPresent();
        stopButton.active = visible && (tribulation ? com.example.yuanxian.client.tribulation.TribulationClient.preparing() : activeSession);
    }

    @Override
    public void pointer(int mouseX, int mouseY) { inkPage.pointer(mouseX, mouseY); }

    @Override
    public void renderOverlay(GuiGraphics graphics, PanelContext context, int mouseX, int mouseY) {
        inkPage.renderOverlay(graphics, context, mouseX, mouseY);
    }

    @Override
    public int render(GuiGraphics graphics, PanelContext context, int x, int y, int width, int viewportHeight) {
        return inkPage.render(graphics, context, x, y, width, viewportHeight);
    }
    static java.util.List<String> gainDetails(PanelContext c) {
        return java.util.List.of(
                c.text("screen.yuanxian.cultivation.normal_rate") + " "
                        + c.text("screen.yuanxian.cultivation.rate_per_ten_ticks", c.profile().spiritualAffinity()),
                c.text("screen.yuanxian.cultivation.spirit_rate") + " "
                        + c.text("screen.yuanxian.cultivation.rate_per_ten_ticks", SPIRIT_PROGRESS_PER_BATCH),
                c.text("screen.yuanxian.cultivation.spirit_cost") + " "
                        + spiritCostValue(c, c.currentStage(), c.unavailableText()),
                c.text("screen.yuanxian.cultivation.stability_gain") + " "
                        + stabilityGainValue(c, c.currentStage(), c.unavailableText()),
                c.text("screen.yuanxian.cultivation.basic_breathing_mastery") + " "
                        + basicBreathingMastery(c.profile(), c.unavailableText()),
                c.text("screen.yuanxian.cultivation.spirit_inventory") + " "
                        + spiritStoneInventory(c, c.unavailableText()));
    }

    static String stabilityGainValue(
            PanelContext context,
            Optional<RealmStageDefinition> stage,
            String unavailable) {
        if (stage.isEmpty()
                || stage.orElseThrow().stabilityCap().isEmpty()) {
            return unavailable;
        }
        RealmStageDefinition definition = stage.orElseThrow();
        CultivationProfile profile = context.profile();
        if (profile.cultivationProgress() < definition.cultivationCap().orElse(0L)) {
            return context.text("screen.yuanxian.cultivation.stability_locked");
        }
        if (profile.stability() >= definition.stabilityCap().orElseThrow()) {
            return context.text("screen.yuanxian.cultivation.stability_capped");
        }
        return context.text("screen.yuanxian.cultivation.rate_per_ten_ticks", profile.spiritualAffinity());
    }

    static String spiritCostValue(
            PanelContext context,
            Optional<RealmStageDefinition> stage,
            String unavailable) {
        if (stage.isEmpty()) {
            return unavailable;
        }
        RealmStageDefinition definition = stage.orElseThrow();
        if (definition.cultivationCap().isPresent()
                && context.profile().cultivationProgress() >= definition.cultivationCap().orElseThrow()) {
            return context.text("screen.yuanxian.cultivation.stability_no_stone_cost");
        }
        return definition.spiritStoneCost()
                .map(cost -> context.text("screen.yuanxian.cultivation.cost_per_ten_ticks", cost))
                .orElse(unavailable);
    }

    static String basicBreathingMastery(CultivationProfile profile, String unavailable) {
        TechniqueProgress progress = profile.learnedTechniques()
                .get(ModCultivationRegistries.BASIC_BREATHING_TECHNIQUE_ID);
        return progress == null ? unavailable : Long.toString(progress.masteryPoints());
    }

    static String spiritStoneInventory(PanelContext context, String unavailable) {
        if (context.minecraft() == null || context.minecraft().player == null) {
            return unavailable;
        }
        var count = com.example.yuanxian.spiritstone.SpiritStoneSources.slots(context.minecraft().player, false).stream()
                .map(slot -> com.example.yuanxian.spiritstone.SpiritStoneStorage.count(
                        slot.read().get(), stack -> stack.is(SpiritStoneTags.LOW_GRADE_SPIRIT_STONE))).reduce(java.math.BigInteger.ZERO, java.math.BigInteger::add);
        return count.toString();
    }
}
