package com.example.yuanxian.client.workstation;

import com.example.yuanxian.client.story.CraftCues;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Only the work surface is themed. Player slots use the active pack's InventoryScreen artwork. */
public abstract class WorkstationScreen<M extends AbstractContainerMenu> extends AbstractContainerScreen<M> {
    private static final ResourceLocation INVENTORY_TEXTURE =
            ResourceLocation.withDefaultNamespace("textures/gui/container/inventory.png");
    // Vanilla 1.21.1: the first player slot is (8,84), the hotbar starts at y=142.
    // The contiguous region from y=79 to y=166 includes both grids, their margins and bottom corners.
    private static final int INVENTORY_U = 0, INVENTORY_V = 79, INVENTORY_WIDTH = 176, INVENTORY_HEIGHT = 87;
    protected List<Slot> stationSlots;
    private final Inventory playerInventory;
    private int packX, packY;

    protected WorkstationScreen(M menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        playerInventory = inventory;
        refreshSlotLayout();
    }

    private void refreshSlotLayout() {
        stationSlots = menu.slots.stream().filter(slot -> slot.container != playerInventory).toList();
        Slot first = menu.slots.stream().filter(slot -> slot.container == playerInventory && slot.getContainerSlot() == 9)
                .findFirst().orElseThrow();
        packX = first.x - 8;
        packY = first.y - (84 - INVENTORY_V);
    }

    /** 重新排布后，悬停和拖拽不能继续引用旧格子。 */
    protected final void reflow(int panelWidth, int panelHeight) {
        imageWidth = panelWidth;
        imageHeight = panelHeight;
        refreshSlotLayout();
        hoveredSlot = null;
        isQuickCrafting = false;
        quickCraftSlots.clear();
    }

    /** Lower edge of the work surface, leaving a gap above the unmodified inventory texture. */
    protected final int workHeight() { return packY - 3; }

    /** A side column for work controls which extend alongside the bag. */
    protected final void workSide(GuiGraphics g, boolean right, int bottom, int edge, int face) {
        int x1 = leftPos + (right ? packX + INVENTORY_WIDTH + 2 : 0);
        int x2 = leftPos + (right ? imageWidth : packX - 2);
        int y1 = topPos + workHeight() - 1, y2 = topPos + bottom;
        g.fill(x1, y1, x2, y2, edge);
        g.fill(x1 + 2, y1 + 1, x2 - 2, y2 - 2, face);
    }

    protected abstract void renderStation(GuiGraphics graphics, float partialTick, int mouseX, int mouseY);

    protected final MachineControl control(MachineArt.Part part, int x, int y, int width, int height,
                                           Component label, Button.OnPress press) {
        return addRenderableWidget(new MachineControl(leftPos + x, topPos + y, width, height, part, label, press));
    }

    protected final void casing(GuiGraphics g, MachineArt.Face face) {
        MachineArt.casework(g, face, leftPos, topPos, imageWidth, workHeight());
    }

    protected final void sockets(GuiGraphics g) {
        for (Slot slot : stationSlots) if (slot.isActive()) MachineArt.socket(g, leftPos + slot.x, topPos + slot.y);
    }

    /** A single tracked action in the free part of the title bar. Render before tooltips. */
    protected final void guide(GuiGraphics g, String action, ItemStack icon) {
        int end = leftPos + imageWidth - 10;
        int start = leftPos + 18 + font.width(title) + (icon.isEmpty() ? 0 : 18);
        String label = font.plainSubstrByWidth(action, Math.max(0, end - start));
        int x = end - font.width(label);
        if (!icon.isEmpty()) MachineArt.item(g, icon, x - 18, topPos + 4, 14);
        g.drawString(font, label, x, topPos + 8, MachineArt.INK, false);
    }

    protected final void guideSlot(GuiGraphics g, int index) {
        CraftCues.mark(g, leftPos, topPos, menu.getSlot(index));
    }

    protected final void guideIngredient(GuiGraphics g, int index, ItemStack sample, Predicate<ItemStack> accepts,
                                         int missing, String name) {
        var destination = menu.getSlot(index);
        if (!destination.hasItem()) ingredientHint(g, destination, sample, 0x809D958B);
        guideSlot(g, index);
        boolean carrying = accepts.test(menu.getCarried());
        var source = menu.slots.stream().filter(slot -> slot.container == minecraft.player.getInventory()
                && accepts.test(slot.getItem())).findFirst().orElse(null);
        if (!carrying && source != null) CraftCues.mark(g, leftPos, topPos, source);
        guide(g, !carrying && source == null ? "还缺" + name + " ×" + missing : "放入" + name, sample);
    }

    @Override
    protected final void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        renderStation(graphics, partialTick, mouseX, mouseY);
        graphics.blit(INVENTORY_TEXTURE, leftPos + packX, topPos + packY, INVENTORY_U, INVENTORY_V,
                INVENTORY_WIDTH, INVENTORY_HEIGHT, 256, 256);
    }

    /** A smaller, faded sample belongs to an empty ingredient slot on the work surface. */
    protected final void ingredientHint(GuiGraphics g, Slot slot, ItemStack display, int shade) {
        int x = leftPos + slot.x, y = topPos + slot.y;
        g.pose().pushPose();
        g.pose().translate(x + 2, y + 2, 0);
        g.pose().scale(0.75f, 0.75f, 1.0f);
        g.renderFakeItem(display, 0, 0);
        g.pose().popPose();
        g.fill(RenderType.guiOverlay(), x, y, x + 16, y + 16, 170, shade);
    }
}
