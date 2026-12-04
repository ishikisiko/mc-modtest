package com.example.yuanxian.client.logistics;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.client.workstation.MachineArt;
import com.example.yuanxian.client.workstation.MachineArt.Face;
import com.example.yuanxian.client.workstation.MachineArt.Part;
import com.example.yuanxian.client.workstation.WorkstationScreen;
import com.example.yuanxian.logistics.LogisticsContent;
import com.example.yuanxian.logistics.LogisticsMenu;
import com.example.yuanxian.logistics.LogisticsTagPayload;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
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

public final class LogisticsScreen extends WorkstationScreen<LogisticsMenu> {
    private static final int SHELL = 0xff343631, BRASS = 0xffa38355, INK = MachineArt.INK;
    private static final int PAPER = MachineArt.MUTED,
            DIM = MachineArt.FAINT,
            JADE = 0xFF5A555C,
            COPPER = MachineArt.COPPER;
    private static final int WELL = 0xff141d19, LIP = 0xff596256, SHADOW = 0xff19201c;
    private final ItemStack icon =
            new ItemStack(
                    BuiltInRegistries.ITEM.get(
                            ResourceLocation.fromNamespaceAndPath(
                                    YuanxianMod.MOD_ID, "logistics_interface")));
    private Button direction, filter, tagButton, addTag;
    private EditBox tagInput;
    private boolean editingTag;
    private Component tagError;

    public LogisticsScreen(LogisticsMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = LogisticsMenu.WIDTH;
        imageHeight = LogisticsMenu.HEIGHT;
    }

    @Override
    protected void init() {
        super.init();
        direction =
                control(
                        Part.SHUTTLE,
                        126,
                        5,
                        68,
                        20,
                        Component.empty(),
                        b -> send(menu.extracting() ? LogisticsMenu.STORE : LogisticsMenu.EXTRACT));
        filter =
                control(
                        Part.WHEEL,
                        66,
                        86,
                        81,
                        17,
                        Component.empty(),
                        b -> send(menu.blacklist() ? LogisticsMenu.ALLOW : LogisticsMenu.DENY));
        tagButton =
                control(Part.SLIP, 150, 85, 46, 18, text("tag"), b -> setTagEditor(!editingTag));
        tagInput =
                addRenderableWidget(
                        new EditBox(font, leftPos + 12, topPos + 33, 139, 13, text("tag")));
        tagInput.setMaxLength(128);
        tagInput.setHint(Component.literal("#c:ingots/copper"));
        tagInput.setResponder(
                value -> {
                    tagError = null;
                    tagInput.setTextColor(0xFFE8E6DE);
                });
        addTag = control(Part.SEAL, 153, 30, 44, 19, text("add"), b -> addTag());
        setTagEditor(false);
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

    @Override
    public boolean mouseClicked(double x, double y, int button) {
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

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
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

    @Override
    public void render(GuiGraphics draw, int mouseX, int mouseY, float tick) {
        boolean active = menu.filtered();
        filter.active = tagButton.active = active;
        direction.setMessage(text(menu.extracting() ? "extract" : "store"));
        filter.setMessage(text(menu.blacklist() ? "deny" : "allow"));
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

    @Override
    protected void renderStation(GuiGraphics draw, float tick, int mouseX, int mouseY) {
        casing(draw, Face.IRON);
        MachineArt.bevel(
                draw,
                leftPos + 28,
                topPos + 65,
                79,
                4,
                MachineArt.WELL,
                MachineArt.LIGHT,
                MachineArt.EDGE);
        sockets(draw);
        draw.renderFakeItem(icon, leftPos + 9, topPos + 5);
    }

    @Override
    protected void renderLabels(GuiGraphics draw, int mouseX, int mouseY) {
        draw.drawString(font, title, 32, 10, INK, false);
        if (!editingTag)
            draw.drawString(
                    font,
                    text(menu.extracting() ? "to_network" : "to_device"),
                    15,
                    34,
                    menu.extracting() ? COPPER : JADE,
                    false);
        draw.drawString(font, text("filter_slot"), 37, 54, INK, false);
        boolean emptyWhitelist = menu.filtered() && !menu.blacklist() && !menu.hasRules();
        String filterStatus = emptyWhitelist ? "empty_allow" : menu.filtered() ? "enabled" : "pass";
        draw.drawString(
                font,
                text(filterStatus),
                37,
                68,
                emptyWhitelist ? COPPER : menu.filtered() ? JADE : PAPER,
                false);
        draw.drawString(font, text("upgrade_slot"), 134, 54, INK, false);
        draw.drawString(
                font,
                menu.extracting()
                        ? text("rate", menu.interval(), menu.batch())
                        : text("extract_only"),
                134,
                68,
                menu.extracting() ? COPPER : PAPER,
                false);
        draw.drawString(font, text("filter_title"), 13, 91, menu.filtered() ? INK : DIM, false);
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("gui.yuanxian.logistics." + key, args);
    }

    @EventBusSubscriber(modid = YuanxianMod.MOD_ID, value = Dist.CLIENT)
    public static final class ClientEvents {
        @SubscribeEvent
        public static void screens(RegisterMenuScreensEvent event) {
            event.register(LogisticsContent.MENU.get(), LogisticsScreen::new);
        }
    }
}
