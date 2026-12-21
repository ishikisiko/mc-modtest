package com.example.yuanxian.client.combat;

import com.example.yuanxian.quickuse.QuickSlots;
import com.example.yuanxian.quickuse.QuickUseItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ContainerScreenEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

import java.util.BitSet;

/** 在背包外按原版 18 像素间距排列开关，不覆盖物品槽或更改槽位点击。 */
@EventBusSubscriber(modid = "yuanxian", value = Dist.CLIENT)
final class QuickSlotControls {
    private static final int STEP = 18, HEIGHT = 15;
    private static final BitSet consumed = new BitSet();
    private QuickSlotControls() {}

    private record Row(int x, int y) {
        boolean contains(double mouseX, double mouseY) {
            return mouseY >= y - 1 && mouseY < y + HEIGHT + 1
                    && mouseX >= x - 25 && mouseX < x + STEP * QuickSlots.SIZE + 1;
        }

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
        }
        if (hovered < 0) return;
        String hint = hint(screen, hovered);
        int center = row.x() + STEP * QuickSlots.SIZE / 2;
        int half = mc.font.width(hint) / 2 + 4;
        int top = y + HEIGHT + 5;
        if (screen.getGuiTop() + top + 12 > screen.height) top = y - 14;
        g.fill(center - half, top - 2, center + half, top + 10, 0xEA101817);
        g.drawCenteredString(mc.font, hint, center, top, 0xFFE8DDC3);
    }

    private static String hint(AbstractContainerScreen<?> screen, int index) {
        if (!screen.getMenu().getCarried().isEmpty()) return "请先放下手中的物品";
        if (ClientQuickUse.slots().marked(index)) return "点击取消速用";
        var mc = Minecraft.getInstance();
        var stack = mc.player.getInventory().getItem(index);
        if (!stack.isEmpty() && !QuickUseItems.accepts(stack.getItem())) return "放入丹药或符箓后生效";
        return "勾选后，战斗时按 " + mc.options.keyHotbarSlots[index].getTranslatedKeyMessage().getString() + " 直接使用";
    }

    @SubscribeEvent public static void click(ScreenEvent.MouseButtonPressed.Pre event) {
        if (!(event.getScreen() instanceof AbstractContainerScreen<?> screen)) return;
        Row row = row(screen);
        if (row == null) return;
        double x = event.getMouseX() - screen.getGuiLeft(), y = event.getMouseY() - screen.getGuiTop();
        if (!row.contains(x, y)) return;
        consumed.set(event.getButton());
        event.setCanceled(true);
        int slot = row.hit(x, y);
        if (slot >= 0 && event.getButton() == 0 && screen.getMenu().getCarried().isEmpty()) ClientQuickUse.mark(slot);
    }

    // 开关在背包底图之外。放过同一次松键，原版会把光标上的物品丢到地上。
    @SubscribeEvent public static void release(ScreenEvent.MouseButtonReleased.Pre event) {
        if (!consumed.get(event.getButton())) return;
        consumed.clear(event.getButton());
        event.setCanceled(true);
    }

    @SubscribeEvent public static void close(ScreenEvent.Closing event) { consumed.clear(); }
}
