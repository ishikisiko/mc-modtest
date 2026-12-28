package com.example.yuanxian.client.story;

import com.example.yuanxian.client.workstation.MachineArt;
import com.example.yuanxian.sim.runtime.commerce.CommerceInventory;
import com.example.yuanxian.story.craft.CraftHint;
import java.util.ArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.neoforged.neoforge.client.event.ContainerScreenEvent;

/** Non-interactive cues. They never steal clicks, fill a slot or advance an objective. */
public final class CraftCues {
    private CraftCues() { }

    public static void mark(GuiGraphics g, AbstractWidget control) {
        if (control.visible) corners(g, control.getX() - 1, control.getY() - 1,
                control.getWidth() + 2, control.getHeight() + 2);
    }

    public static void mark(GuiGraphics g, int left, int top, Slot slot) {
        corners(g, left + slot.x - 2, top + slot.y - 2, 20, 20);
    }

    public static void corners(GuiGraphics g, int x, int y, int w, int h) {
        int length = Math.clamp(Math.min(w, h) / 4, 4, 9);
        for (int i = 0; i < 4; i++) {
            boolean right = (i & 1) != 0, bottom = i >= 2;
            int cx = right ? x + w - 1 : x, cy = bottom ? y + h - 1 : y;
            int hx = right ? cx - length + 1 : cx, vy = bottom ? cy - length + 1 : cy;
            g.fill(hx - 1, cy - 1, hx + length + 1, cy + 2, 0xAC592903);
            g.fill(cx - 1, vy - 1, cx + 2, vy + length + 1, 0xAC592903);
            g.fill(hx, cy, hx + length, cy + 1, 0xFFFFE19B);
            g.fill(cx, vy, cx + 1, vy + length, 0xFFFFE19B);
        }
    }

    static StoryLayout.Rect world(GuiGraphics g, CraftHint hint) {
        var step = hint.step();
        if (step == CraftHint.Step.NONE) return null;
        var mc = Minecraft.getInstance();
        var icon = CommerceInventory.item(step.icon).getDefaultInstance();
        var target = ItemStack.EMPTY;
        if (step.crafting()) {
            target = icon;
            icon = Items.CRAFTING_TABLE.getDefaultInstance();
        } else if (hint.target() != null && mc.level.hasChunkAt(hint.target())) {
            var block = mc.level.getBlockState(hint.target()).getBlock().asItem();
            if (!icon.is(block)) target = block.getDefaultInstance();
        }
        int y = mc.player.getActiveEffects().isEmpty() ? 7 : 56;
        return strip(g, mc.font, g.guiWidth() - 7, y, icon, target, step.text);
    }

    private static StoryLayout.Rect strip(GuiGraphics g, Font font, int right, int y, ItemStack icon, ItemStack result, String text) {
        int x = right - font.width(text) - (result.isEmpty() ? 28 : 54);
        g.fill(x, y, right, y + 22, 0xBE130F0A);
        MachineArt.item(g, icon, x + 3, y + 3, 16);
        if (!result.isEmpty()) {
            g.fill(x + 21, y + 10, x + 27, y + 11, 0xFFFFE8BD);
            g.fill(x + 25, y + 9, x + 27, y + 12, 0xFFFFE8BD);
            g.fill(x + 24, y + 8, x + 25, y + 13, 0xFFFFE8BD);
            MachineArt.item(g, result, x + 29, y + 3, 16);
        }
        g.drawString(font, text, right - font.width(text) - 5, y + 7, 0xFFFFF6E6, true);
        return new StoryLayout.Rect(x, y, right - x, 22);
    }

    /** Vanilla has already translated to the container origin. Read the actual synced shapeless recipe. */
    static void crafting(ContainerScreenEvent.Render.Foreground event) {
        var step = ClientFirstCrafts.hint().step();
        // 两根木棍合木柄，不用逐格指。右上角仍会提示去工作台。
        if (!step.crafting() || step == CraftHint.Step.HANDLE) return;
        var screen = event.getContainerScreen();
        if (!(screen instanceof CraftingScreen) && !(screen instanceof InventoryScreen)) return;
        var mc = Minecraft.getInstance();
        var holder = mc.level.getRecipeManager().byKey(ResourceLocation.parse(step.icon)).orElse(null);
        if (holder == null || !(holder.value() instanceof ShapelessRecipe recipe)) return;
        var product = recipe.getResultItem(mc.level.registryAccess());
        int grid = screen instanceof CraftingScreen ? 9 : 4;
        var menu = screen.getMenu();
        var g = event.getGuiGraphics();
        var output = menu.getSlot(0);
        if (output.getItem().is(product.getItem())) {
            mark(g, 0, 0, output);
            strip(g, mc.font, 174, -25, product, ItemStack.EMPTY, "取走" + product.getItem().getDescription().getString());
            return;
        }
        var needed = new ArrayList<>(recipe.getIngredients());
        Slot empty = null;
        for (int i = 1; i <= grid; i++) {
            Slot input = menu.getSlot(i);
            if (input.hasItem()) {
                var match = needed.stream().filter(item -> item.test(input.getItem())).findFirst();
                if (match.isEmpty()) return;
                needed.remove(match.get());
            } else if (empty == null) empty = input;
        }
        if (needed.isEmpty() || empty == null) return;
        Ingredient next = needed.getFirst();
        Slot source = menu.slots.stream().filter(slot -> slot.container == mc.player.getInventory()
                && next.test(slot.getItem())).findFirst().orElse(null);
        boolean carrying = next.test(menu.getCarried());
        if (source == null && !carrying && next.getItems().length == 0) return;
        ItemStack item = carrying ? menu.getCarried() : source != null ? source.getItem() : next.getItems()[0];
        String name = item.getHoverName().getString();
        if (source != null && !carrying) mark(g, 0, 0, source);
        mark(g, 0, 0, empty);
        strip(g, mc.font, 174, -25, item, product, source == null && !carrying
                ? "还缺" + name : "把" + name + "放进合成格");
    }
}
