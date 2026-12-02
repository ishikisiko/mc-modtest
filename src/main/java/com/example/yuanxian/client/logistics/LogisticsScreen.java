package com.example.yuanxian.client.logistics;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.logistics.LogisticsContent;
import com.example.yuanxian.logistics.LogisticsMenu;
import com.example.yuanxian.logistics.LogisticsTagPayload;
import java.util.function.BooleanSupplier;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

public final class LogisticsScreen extends AbstractContainerScreen<LogisticsMenu> {
    private static final int SHELL = 0xff343631, BRASS = 0xffa38355, INK = 0xfff3e9d4;
    private static final int PAPER = 0xffc9c9b2, DIM = 0xff899388, JADE = 0xffb0dbc1, COPPER = 0xffeac083;
    private static final int WELL = 0xff141d19, LIP = 0xff596256, SHADOW = 0xff19201c;
    private final ItemStack icon = new ItemStack(BuiltInRegistries.ITEM.get(
            ResourceLocation.fromNamespaceAndPath(YuanxianMod.MOD_ID, "logistics_interface")));
    private Button whitelist, blacklist, tagButton, addTag;
    private EditBox tagInput;
    private boolean editingTag;
    private Component tagError;

    public LogisticsScreen(LogisticsMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = LogisticsMenu.WIDTH;
        imageHeight = LogisticsMenu.HEIGHT;
    }

    @Override protected void init() {
        super.init();
        button(106, 11, 40, text("extract"), () -> send(LogisticsMenu.EXTRACT), menu::extracting, COPPER);
        button(150, 11, 40, text("store"), () -> send(LogisticsMenu.STORE), () -> !menu.extracting(), JADE);
        whitelist = button(66, 87, 44, text("allow"), () -> send(LogisticsMenu.ALLOW),
                () -> menu.filtered() && !menu.blacklist(), JADE);
        blacklist = button(112, 87, 44, text("deny"), () -> send(LogisticsMenu.DENY),
                () -> menu.filtered() && menu.blacklist(), COPPER);
        tagButton = button(158, 87, 34, text("tag"), () -> setTagEditor(!editingTag), () -> editingTag, JADE);
        tagInput = addRenderableWidget(new EditBox(font, leftPos + 12, topPos + 128, 146, 12, text("tag")));
        tagInput.setMaxLength(128);
        tagInput.setHint(Component.literal("#c:ingots/copper"));
        tagInput.setResponder(value -> {
            tagError = null;
            tagInput.setTextColor(INK);
        });
        addTag = button(160, 126, 32, text("add"), this::addTag, () -> false, JADE);
        setTagEditor(false);
    }

    private Button button(int x, int y, int width, Component label, Runnable action,
                          BooleanSupplier selected, int accent) {
        return addRenderableWidget(new PanelButton(leftPos + x, topPos + y, width, label, action, selected, accent));
    }

    private void setTagEditor(boolean show) {
        editingTag = show;
        tagError = null;
        tagInput.visible = show;
        tagInput.active = show;
        addTag.visible = show;
        if (show) {
            tagInput.setValue("");
            setFocused(tagInput);
        } else if (getFocused() == tagInput) {
            setFocused(null);
        }
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        boolean wasEditing = editingTag;
        boolean handled = super.mouseClicked(x, y, button);
        if (!wasEditing && editingTag) setFocused(tagInput);
        return handled;
    }

    private void addTag() {
        String value = tagInput.getValue().strip();
        if (value.startsWith("#")) value = value.substring(1);
        ResourceLocation tag = ResourceLocation.tryParse(value);
        if (tag == null || !menu.knownTag(tag)) {
            tagError = text("tag_invalid");
            tagInput.setTextColor(0xffe5ae98);
            return;
        }
        if (menu.containsTag(tag)) {
            tagError = text("tag_duplicate");
            return;
        }
        if (menu.freeRule() < 0) {
            tagError = text("tag_full");
            return;
        }
        if (tag.toString().length() > 128) {
            tagError = text("tag_invalid");
            return;
        }
        PacketDistributor.sendToServer(new LogisticsTagPayload(menu.containerId, tag.toString()));
        setTagEditor(false);
    }

    private void send(int action) {
        if (minecraft != null && minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action);
        }
    }

    @Override public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (editingTag && key == GLFW.GLFW_KEY_ESCAPE) {
            setTagEditor(false);
            return true;
        }
        if (editingTag && tagInput.isFocused()) {
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) addTag();
            else tagInput.keyPressed(key, scanCode, modifiers);
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    @Override public void render(GuiGraphics draw, int mouseX, int mouseY, float tick) {
        boolean active = menu.filtered();
        whitelist.active = blacklist.active = tagButton.active = active;
        if (!active && editingTag) setTagEditor(false);
        super.render(draw, mouseX, mouseY, tick);
        renderTooltip(draw, mouseX, mouseY);
        if (tagError != null) {
            draw.renderTooltip(font, tagError, leftPos + 128, topPos + 139);
        } else if (hoveredSlot != null && !hoveredSlot.hasItem() && menu.getCarried().isEmpty()) {
            if (hoveredSlot.index == LogisticsMenu.FILTER_SLOT) {
                draw.renderTooltip(font, text("filter_slot"), mouseX, mouseY);
            } else if (hoveredSlot.index == LogisticsMenu.UPGRADE_SLOT) {
                draw.renderTooltip(font, text("upgrade_slot"), mouseX, mouseY);
            }
        }
    }

    @Override protected void renderBg(GuiGraphics draw, float tick, int mouseX, int mouseY) {
        box(draw, -1, -1, imageWidth + 1, imageHeight + 1, 0xff111611);
        box(draw, 0, 0, imageWidth, imageHeight, BRASS);
        box(draw, 1, 1, imageWidth - 1, imageHeight - 1, SHELL);
        box(draw, 3, 3, imageWidth - 3, 36, 0xff283a32);
        box(draw, 3, 36, imageWidth - 3, 37, 0xff667766);
        box(draw, 4, 39, imageWidth - 4, 124, 0xff29322b);
        box(draw, 9, 48, 102, 82, 0xff354339);
        box(draw, 104, 48, imageWidth - 9, 82, 0xff39423a);
        box(draw, 8, 104, imageWidth - 8, 126, 0xff303e33);
        box(draw, 4, 126, imageWidth - 4, imageHeight - 4, 0xff303630);
        for (int index = 0; index < menu.slots.size(); index++) {
            var slot = menu.getSlot(index);
            boolean rule = index >= LogisticsMenu.FIRST_RULE && index < LogisticsMenu.FIRST_RULE + LogisticsMenu.RULE_COUNT;
            int face = rule && !menu.filtered() ? 0xff2c342c : WELL;
            box(draw, slot.x - 1, slot.y - 1, slot.x + 17, slot.y + 17, LIP);
            box(draw, slot.x - 1, slot.y - 1, slot.x + 16, slot.y + 16, SHADOW);
            box(draw, slot.x, slot.y, slot.x + 16, slot.y + 16, face);
        }
        draw.renderFakeItem(icon, leftPos + 10, topPos + 10);
        box(draw, 7, 6, 9, 8, COPPER);
        box(draw, imageWidth - 9, 6, imageWidth - 7, 8, COPPER);
    }

    private void box(GuiGraphics draw, int x1, int y1, int x2, int y2, int color) {
        draw.fill(leftPos + x1, topPos + y1, leftPos + x2, topPos + y2, color);
    }

    @Override protected void renderLabels(GuiGraphics draw, int mouseX, int mouseY) {
        draw.drawString(font, title, 32, 10, INK, false);
        draw.drawString(font, text(menu.extracting() ? "to_network" : "to_device"), 32, 23,
                menu.extracting() ? COPPER : JADE, false);
        draw.drawString(font, text("filter_slot"), 37, 54, INK, false);
        boolean emptyWhitelist = menu.filtered() && !menu.blacklist() && !menu.hasRules();
        String filterStatus = emptyWhitelist ? "empty_allow" : menu.filtered() ? "enabled" : "pass";
        draw.drawString(font, text(filterStatus), 37, 68, emptyWhitelist ? COPPER : menu.filtered() ? JADE : PAPER, false);
        draw.drawString(font, text("upgrade_slot"), 134, 54, INK, false);
        draw.drawString(font, menu.extracting() ? text("rate", menu.interval(), menu.batch()) : text("extract_only"),
                134, 68, menu.extracting() ? COPPER : PAPER, false);
        draw.drawString(font, text("filter_title"), 13, 91, menu.filtered() ? INK : DIM, false);
        if (!editingTag) {
            draw.drawString(font, playerInventoryTitle, 22, 131, PAPER, false);
            if (menu.filtered()) {
                Component hint = text("rule_hint");
                draw.drawString(font, hint, 182 - font.width(hint), 131, PAPER, false);
            }
        }
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("gui.yuanxian.logistics." + key, args);
    }

    private final class PanelButton extends Button {
        private final BooleanSupplier selected;
        private final int accent;

        PanelButton(int x, int y, int width, Component label, Runnable action, BooleanSupplier selected, int accent) {
            super(x, y, width, 14, label, ignored -> action.run(), DEFAULT_NARRATION);
            this.selected = selected;
            this.accent = accent;
        }

        @Override protected void renderWidget(GuiGraphics draw, int mouseX, int mouseY, float tick) {
            boolean lit = active && selected.getAsBoolean();
            boolean hot = active && isHoveredOrFocused();
            int x = getX(), y = getY(), end = x + getWidth();
            draw.fill(x, y, end, y + 14, hot ? INK : lit ? accent : LIP);
            draw.fill(x + 1, y + 1, end - 1, y + 13, lit ? 0xff43584b : hot ? 0xff4f5544 : WELL);
            draw.fill(x + 1, y + 12, end - 1, y + 13, SHADOW);
            draw.drawCenteredString(font, getMessage(), (x + end) / 2, y + 3, !active ? DIM : lit ? accent : INK);
        }
    }

    @EventBusSubscriber(modid = YuanxianMod.MOD_ID, value = Dist.CLIENT)
    public static final class ClientEvents {
        @SubscribeEvent public static void screens(RegisterMenuScreensEvent event) {
            event.register(LogisticsContent.MENU.get(), LogisticsScreen::new);
        }
    }
}
