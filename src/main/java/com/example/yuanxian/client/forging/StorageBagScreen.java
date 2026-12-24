package com.example.yuanxian.client.forging;

import com.example.yuanxian.aptitude.AptitudeLearning;
import com.example.yuanxian.aptitude.AptitudeRules;
import com.example.yuanxian.client.cultivation.ClientCultivationState;
import com.example.yuanxian.client.workstation.WorkstationScreen;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.study.StudyMessages;
import com.example.yuanxian.cultivation.study.StudyStart;
import com.example.yuanxian.item.TechniqueManualItem;
import com.example.yuanxian.storagebag.BagLayout;
import com.example.yuanxian.storagebag.StorageBagMenu;
import com.example.yuanxian.storagebag.StorageBagRules.Kind;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

public final class StorageBagScreen extends WorkstationScreen<StorageBagMenu> {
    static final String TEXT = "screen.yuanxian.storage_bag.";
    private static final int INK = 0xff353b32;
    private Button previous, next, automatic;

    public StorageBagScreen(StorageBagMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Override
    protected void init() {
        var layout = BagLayout.storage(menu.bagSlots(), width, height);
        if (menu.arrange(layout) && minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, menu.resizeButton());
        }
        reflow(layout.width(), layout.height());
        super.init();
        previous = next = null;
        if (menu.pages() > 1) {
            previous = button(imageWidth / 2 - 44, 25, 18, Component.literal("‹"), StorageBagMenu.PREVIOUS_PAGE);
            next = button(imageWidth / 2 + 26, 25, 18, Component.literal("›"), StorageBagMenu.NEXT_PAGE);
        }
        if (menu.kind() == Kind.MATERIAL) {
            automatic = button(imageWidth - 68, 5, 59, Component.empty(), StorageBagMenu.TOGGLE_PICKUP);
        }
        updateButtons();
    }

    private Button button(int x, int y, int width, Component label, int action) {
        return addRenderableWidget(new WorkshopScreen.InkButton(leftPos + x, topPos + y, width, 16, label,
                ignored -> {
                    if (minecraft != null && minecraft.gameMode != null) {
                        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action);
                    }
                }, () -> false));
    }

    private void updateButtons() {
        if (previous != null) previous.active = menu.page() > 0 && menu.getCarried().isEmpty();
        if (next != null) next.active = menu.page() + 1 < menu.pages() && menu.getCarried().isEmpty();
        if (automatic != null) automatic.setMessage(Component.translatable(TEXT + (menu.automatic() ? "auto_on" : "auto_off")));
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        updateButtons();
    }

    @Override
    protected void renderStation(GuiGraphics g, float partial, int mouseX, int mouseY) {
        StationPanel.paper(g, leftPos, topPos, imageWidth, workHeight());
        for (var slot : stationSlots) {
            if (slot.isActive()) StationPanel.slot(g, leftPos + slot.x, topPos + slot.y);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        int room = imageWidth - (automatic == null ? 18 : 82);
        g.drawString(font, font.plainSubstrByWidth(title.getString(), room), 9, 8, INK, false);
        if (menu.pages() > 1) {
            var number = Component.translatable(TEXT + "page", menu.page() + 1, menu.pages());
            g.drawString(font, number, (imageWidth - font.width(number)) / 2, 29, INK, false);
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        renderTooltip(g, mouseX, mouseY);
    }

    @Override
    protected List<Component> getTooltipFromContainerItem(ItemStack stack) {
        var tooltip = super.getTooltipFromContainerItem(stack);
        if (menu.kind() != Kind.MANUAL || hoveredSlot == null || hoveredSlot.index >= menu.bagSlots()
                || minecraft == null || minecraft.level == null) return tooltip;
        var snapshot = ClientCultivationState.snapshot().orElse(null);
        if (snapshot == null) return tooltip;
        var registries = minecraft.level.registryAccess();
        var techniques = registries.registry(ModCultivationRegistries.TECHNIQUES).orElse(null);
        var realms = registries.registry(ModCultivationRegistries.REALMS).orElse(null);
        var elements = registries.registry(ModCultivationRegistries.SPIRITUAL_ELEMENTS).orElse(null);
        if (techniques == null || realms == null || elements == null) return tooltip;
        var id = TechniqueManualItem.technique(stack, registries).orElse(null);
        var definition = id == null ? null : techniques.get(id);
        if (definition == null) return tooltip;

        var lines = new ArrayList<>(tooltip);
        var refusal = StudyStart.learnRefusal(id, snapshot.profile(), techniques::get, realms::get, elements::containsKey);
        if (refusal.isPresent()) {
            var reason = refusal.get();
            var subject = switch (reason) {
                case PREVIOUS_REQUIRED, PREVIOUS_MASTERY_REQUIRED, PREVIOUS_INSIGHT_REQUIRED ->
                        definition.previous().map(techniques::get).orElse(definition);
                default -> definition;
            };
            var color = reason == StudyStart.Refusal.ALREADY_LEARNED ? ChatFormatting.GRAY : ChatFormatting.RED;
            lines.add(Component.translatable(StudyMessages.key(reason),
                    Component.translatable(subject.translationKey())).withStyle(color));
            return lines;
        }
        var shortfall = AptitudeLearning.shortfall(registries, definition, key -> {
            if (AptitudeRules.get().elements().contains(key)) {
                return snapshot.profile().spiritualRoot().map(root -> root.points()
                        .getOrDefault(ResourceLocation.fromNamespaceAndPath("yuanxian", key), 0)).orElse(0);
            }
            return snapshot.aptitudes().scores().get(key);
        });
        lines.add(shortfall.map(missing -> missing.message().copy().withStyle(ChatFormatting.RED))
                .orElseGet(() -> Component.translatable(TEXT + "ready_to_study").withStyle(ChatFormatting.GREEN)));
        return lines;
    }
}
