package com.example.yuanxian.client.combat;

import com.example.yuanxian.quickuse.QuickSlots;
import com.example.yuanxian.quickuse.QuickUseItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ContainerScreenEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

/** 在背包外按原版 18 像素间距排列开关，不覆盖物品槽或更改槽位点击。 */
@EventBusSubscriber(modid = "yuanxian", value = Dist.CLIENT)
final class QuickSlotControls {
    private static final int STEP = 18, HEIGHT = 15;
    private QuickSlotControls() {}

    private record Row(int x, int y) {
        int hit(double mouseX, double mouseY) {
            if (mouseY < y || mouseY >= y + HEIGHT || mouseX < x || mouseX >= x + STEP * QuickSlots.SIZE) return -1;
            return (int) (mouseX - x) / STEP;
        }
    }

    private static Row row(AbstractContainerScreen<?> screen) {
        var player = Minecraft.getInstance().player;
        if (player == null || player.isSpectator()) return null;
        if (screen instanceof InventoryScreen inv) {
            if (inv.width < 379 && inv.getRecipeBookComponent().isVisible()) return null;
            return new Row(7, screen.getYSize() + 2);
        }
        if (screen instanceof CreativeModeInventoryScreen creative && creative.isInventoryOpen()) {
            return new Row(8, screen.getYSize() + 30);
        }
        return null;
    }

    @SubscribeEvent public static void render(ContainerScreenEvent.Render.Foreground event) {
        var screen = event.getContainerScreen();
        Row row = row(screen);
        if (row == null) return;
        var mc = Minecraft.getInstance();
        var g = event.getGuiGraphics();
        int hovered = row.hit(event.getMouseX() - screen.getGuiLeft(), event.getMouseY() - screen.getGuiTop());
        int y = row.y();
        g.fill(row.x() - 25, y - 1, row.x() + STEP * QuickSlots.SIZE + 1, y + HEIGHT + 1, 0xEA101817);
        g.drawString(mc.font, "速用", row.x() - 22, y + 3, 0xFFE8DDC3, false);
        for (int i = 0; i < QuickSlots.SIZE; i++) {
            int x = row.x() + i * STEP;
            boolean marked = ClientQuickUse.slots().marked(i);
            int edge = i == hovered ? 0xFFFFE2A7 : marked ? 0xFF7FD1B9 : 0xFF545C59;
            g.fill(x, y, x + STEP - 1, y + HEIGHT, edge);
            g.fill(x + 1, y + 1, x + STEP - 2, y + HEIGHT - 1, marked ? 0xFF225148 : 0xFF232A29);
            var key = mc.options.keyHotbarSlots[i].getTranslatedKeyMessage();
            String label = mc.font.plainSubstrByWidth(key.getString(), STEP - 4);
            g.drawCenteredString(mc.font, label, x + 8, y + 3, marked ? 0xFFE0FFF3 : 0xFFBBBEB7);
            if (i != hovered) continue;
            var stack = mc.player.getInventory().getItem(i);
            var tip = Component.literal(marked ? "点击取消速用" : "点击设为速用").append("：").append(key);
            if (!stack.isEmpty() && !QuickUseItems.accepts(stack.getItem())) {
                tip.append("（当前物品仍按原方式切换）");
            } else {
                tip.append("（战斗模式下直接服丹或施符）");
            }
            screen.setTooltipForNextRenderPass(tip);
        }
    }

    @SubscribeEvent public static void click(ScreenEvent.MouseButtonPressed.Pre event) {
        if (!(event.getScreen() instanceof AbstractContainerScreen<?> screen)) return;
        Row row = row(screen);
        if (row == null) return;
        int slot = row.hit(event.getMouseX() - screen.getGuiLeft(), event.getMouseY() - screen.getGuiTop());
        if (slot < 0) return;
        event.setCanceled(true);
        if (event.getButton() == 0 && screen.getMenu().getCarried().isEmpty()) ClientQuickUse.mark(slot);
    }
}
