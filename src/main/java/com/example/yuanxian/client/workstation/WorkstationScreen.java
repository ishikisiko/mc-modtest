package com.example.yuanxian.client.workstation;

import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;

/** A work surface with a separate, consistently drawn pocket for the player's real slots. */
public abstract class WorkstationScreen<M extends AbstractContainerMenu> extends AbstractContainerScreen<M> {
    protected final List<Slot> stationSlots;
    private final List<Slot> playerSlots;
    private final ScreenRectangle pocket;

    protected WorkstationScreen(M menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        stationSlots = menu.slots.stream().filter(slot -> slot.container != inventory).toList();
        playerSlots = menu.slots.stream().filter(slot -> slot.container == inventory).toList();
        int left = playerSlots.stream().mapToInt(slot -> slot.x).min().orElseThrow() - 4;
        int top = playerSlots.stream().mapToInt(slot -> slot.y).min().orElseThrow() - 4;
        int right = playerSlots.stream().mapToInt(slot -> slot.x).max().orElseThrow() + 20;
        int bottom = playerSlots.stream().mapToInt(slot -> slot.y).max().orElseThrow() + 20;
        pocket = new ScreenRectangle(left, top, right - left, bottom - top);
    }

    protected abstract void renderStation(GuiGraphics graphics, float partialTick, int mouseX, int mouseY);

    @Override
    protected final void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        renderStation(graphics, partialTick, mouseX, mouseY);
        int x = leftPos + pocket.left(), y = topPos + pocket.top();
        int right = x + pocket.width(), bottom = y + pocket.height();
        graphics.fill(x, y, right, bottom, 0xFF1D2A30);
        graphics.fill(x + 1, y + 1, right - 1, bottom - 1, 0xFF59696B);
        graphics.fill(x + 2, y + 2, right - 2, bottom - 2, 0xFF46585B);
        for (Slot slot : playerSlots) {
            if (!slot.isActive()) continue;
            int sx = leftPos + slot.x, sy = topPos + slot.y;
            boolean hotbar = slot.getContainerSlot() < 9;
            graphics.fill(sx - 1, sy - 1, sx + 17, sy + 17, 0xFF657572);
            graphics.fill(sx - 1, sy - 1, sx + 16, sy + 16, 0xFF253439);
            graphics.fill(sx, sy, sx + 16, sy + 16, hotbar ? 0xFF425353 : 0xFF36464B);
            if (slot.getContainerSlot() == 0)
                graphics.fill(x + 3, sy - 3, right - 3, sy - 2, 0xFFB09971);
        }
    }
}
