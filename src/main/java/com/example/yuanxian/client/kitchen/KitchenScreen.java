package com.example.yuanxian.client.kitchen;

import static com.example.yuanxian.kitchen.KitchenStoveBlockEntity.*;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.client.workstation.MachineArt;
import com.example.yuanxian.client.workstation.MachineArt.Part;
import com.example.yuanxian.client.workstation.MachineControl;
import com.example.yuanxian.client.workstation.WorkstationScreen;
import com.example.yuanxian.kitchen.KitchenContent;
import com.example.yuanxian.kitchen.KitchenMenu;
import com.example.yuanxian.kitchen.KitchenRules;
import com.example.yuanxian.kitchen.KitchenStoveBlockEntity;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

import java.util.ArrayList;
import java.util.List;

public final class KitchenScreen extends WorkstationScreen<KitchenMenu> {
    private static final int INK = 0xFF33281B;
    private static final int MUTED = 0xFF64533F;
    private MachineControl cook, book, earlier, later;
    private final List<MachineControl> dishes = new ArrayList<>();
    private boolean choosing;
    private int page;
    private static final int PAGE = 9;

    public KitchenScreen(KitchenMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = KitchenMenu.WIDTH;
        imageHeight = KitchenMenu.HEIGHT;
    }

    @Override
    protected void init() {
        super.init();
        dishes.clear();
        book =
                control(
                        Part.BOOK,
                        12,
                        22,
                        205,
                        23,
                        Component.literal("食谱"),
                        b -> {
                            choosing = true;
                            page = menu.value(SELECTED) / PAGE;
                        });
        for (int i = 0; i < KitchenRules.get().stove.size(); i++) {
            int id = i;
            var recipe = KitchenRules.get().stove.get(i);
            dishes.add(
                    control(
                                    Part.SLIP,
                                    25 + i % PAGE * 20,
                                    24,
                                    20,
                                    20,
                                    recipe.result().getHoverName(),
                                    b -> {
                                        send(id);
                                        choosing = false;
                                    })
                            .item(recipe::result));
        }
        earlier = control(Part.LEFT, 5, 25, 17, 17, Component.literal("上一页"), b -> page--);
        later = control(Part.RIGHT, 207, 25, 17, 17, Component.literal("下一页"), b -> page++);
        cook =
                control(
                        Part.POT,
                        107,
                        48,
                        45,
                        43,
                        text("start"),
                        b -> send(KitchenMenu.TOGGLE_COOK));
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == 256 && choosing) {
            choosing = false;
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    private void send(int button) {
        if (minecraft != null && minecraft.gameMode != null)
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("gui.yuanxian.kitchen." + key, args);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        book.visible = !choosing;
        book.setMessage(
                menu.recipe()
                        .result()
                        .getHoverName()
                        .copy()
                        .append(" · " + menu.recipe().method()));
        for (int i = 0; i < dishes.size(); i++)
            dishes.get(i).visible = choosing && i / PAGE == page;
        earlier.visible = later.visible = choosing && dishes.size() > PAGE;
        earlier.active = page > 0;
        later.active = (page + 1) * PAGE < dishes.size();
        cook.setMessage(text(menu.value(MANUAL) == 1 ? "pause" : "start"));
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderStation(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        casing(graphics, MachineArt.Face.CLAY);
        MachineArt.face(graphics, MachineArt.Face.PAPER, leftPos + 8, topPos + 22, 216, 23);
        MachineArt.bevel(
                graphics, leftPos + 105, topPos + 87, 49, 24, 0xFF89624D, 0xFFBF9473, 0xFF59473F);
        MachineArt.bevel(
                graphics, leftPos + 112, topPos + 92, 34, 13, 0xFF49403C, 0xFF664D40, 0xFFB59072);
        if (menu.value(STATUS) == COOKING) {
            int flame = 5 + menu.value(PROGRESS) % 4;
            graphics.fill(
                    leftPos + 121,
                    topPos + 103 - flame,
                    leftPos + 126,
                    topPos + 103,
                    MachineArt.HEAT);
            graphics.fill(leftPos + 128, topPos + 99, leftPos + 135, topPos + 103, 0xFFF3BA61);
        }
        sockets(graphics);
        var recipe = menu.recipe();
        for (int slot = 0; slot < INPUTS; slot++) {
            var ingredient = KitchenStoveBlockEntity.material(recipe, slot);
            if (ingredient != null) ghost(graphics, slot, ingredient.stack());
        }
        if (recipe.servedInBowl()) ghost(graphics, BOWLS, Items.BOWL.getDefaultInstance());
        ghost(graphics, FUEL, Items.CHARCOAL.getDefaultInstance());
        ghost(graphics, PRODUCT, recipe.result());
        int progress = Math.clamp(menu.value(PROGRESS), 0, recipe.ticks());
        MachineArt.trough(
                graphics,
                leftPos + 108,
                topPos + 113,
                43,
                5,
                progress,
                recipe.ticks(),
                MachineArt.HEAT);
    }

    private void ghost(GuiGraphics graphics, int index, ItemStack display) {
        var slot = menu.getSlot(index);
        int x = leftPos + slot.x, y = topPos + slot.y;
        if (slot.hasItem()) return;
        ingredientHint(graphics, slot, display, 0x8FE9DFC2);
        if (display.getCount() > 1)
            graphics.drawString(
                    font, Integer.toString(display.getCount()), x + 9, y + 8, INK, false);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, titleLabelX, titleLabelY, INK, false);
        var recipe = menu.recipe();

        graphics.drawString(font, text("input"), 15, 50, MUTED, false);
        graphics.drawString(font, text("output"), 156, 50, MUTED, false);
        graphics.drawString(font, text("bowls"), 17, 84, MUTED, false);
        graphics.drawString(font, text("fuel"), 58, 84, MUTED, false);
        graphics.drawString(font, text("status." + menu.value(STATUS)), 13, 121, MUTED, false);
    }

    @EventBusSubscriber(modid = YuanxianMod.MOD_ID, value = Dist.CLIENT)
    public static final class ClientEvents {
        @SubscribeEvent
        public static void register(RegisterMenuScreensEvent event) {
            event.register(KitchenContent.MENU.get(), KitchenScreen::new);
        }
    }
}
