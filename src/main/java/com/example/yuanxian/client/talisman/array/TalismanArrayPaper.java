package com.example.yuanxian.client.talisman.array;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

final class TalismanArrayPaper {
    private static final ResourceLocation SHEET =
            ResourceLocation.fromNamespaceAndPath("yuanxian", "talisman/print_sheet");

    private TalismanArrayPaper() {}

    static void sheet(GuiGraphics g, int x, int y, int width, int height) {
        g.blitSprite(SHEET, x, y, width, height);
    }
}
