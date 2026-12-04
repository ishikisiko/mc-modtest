package com.example.yuanxian.client.talisman.array;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

enum TalismanArrayLook {
    PAPER("paper", 0xFF3B3027, 0xFF6D5945, 0xFF9B4936, 0xFFC8BAA0),
    IRON("iron", 0xFF262B32, 0xFF44484B, 0xFF9A5135, 0xFF969493),
    WOOD("wood", 0xFFFFECD0, 0xFFE1C7A3, 0xFFE2AB69, 0xFF4F3B32);
    final int ink, muted, accent, pocket;
    final ResourceLocation chassis;
    static final int SHEET_INK = 0xFF40352C, SEAL = 0xFF984C37;
    static final ResourceLocation LEVER_UP = sprite("lever_up"),
            LEVER_DOWN = sprite("lever_down"),
            GEAR = sprite("feed_gear");

    TalismanArrayLook(String finish, int ink, int muted, int accent, int pocket) {
        chassis = sprite("console_" + finish);
        this.ink = ink;
        this.muted = muted;
        this.accent = accent;
        this.pocket = pocket;
    }

    private static ResourceLocation sprite(String name) {
        return ResourceLocation.fromNamespaceAndPath("yuanxian", "talisman/" + name);
    }

    static void bevel(GuiGraphics g, int x, int y, int w, int h, int face, int top, int shadow) {
        g.fill(x, y, x + w, y + h, shadow);
        g.fill(x, y, x + w - 1, y + h - 1, top);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, face);
    }

    static void item(GuiGraphics g, ItemStack item, int x, int y, float scale) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1);
        g.renderFakeItem(item, 0, 0);
        g.pose().popPose();
    }

    static void corner(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.fill(x, y, x + 5, y + 1, color);
        g.fill(x, y, x + 1, y + 4, color);
        g.fill(x + w - 5, y + h - 1, x + w, y + h, color);
        g.fill(x + w - 1, y + h - 4, x + w, y + h, color);
    }

    static void wheel(GuiGraphics g, int x, int y, boolean hover) {
        bevel(g, x, y, 6, 10, 0xFFA88463, hover ? 0xFFFFDB9F : 0xFFE0BD90, 0xFF564839);
        for (int i = 2; i < 9; i += 3) g.fill(x + 1, y + i, x + 5, y + i + 1, 0xFF725A44);
    }

    static void tooth(GuiGraphics g, int x, int y, boolean selected) {
        int color = selected ? 0xFFFFC570 : 0xFFB19474;
        g.fill(x, y, x + 8, y + 2, 0xFF56483B);
        g.fill(x + 2, y + 2, x + 6, y + 4, color);
    }
}
