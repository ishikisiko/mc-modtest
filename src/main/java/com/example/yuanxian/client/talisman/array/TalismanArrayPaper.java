package com.example.yuanxian.client.talisman.array;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

final class TalismanArrayPaper {
    static final int INK = 0xFF352D29, MUTED = 0xFF71665D, FAINT = 0xFF92877C;
    static final int SEAL = 0xFF974330, WASH = 0xFFEBDAD0, RULE = 0xFFC6BBAE;
    static final int PALE = 0xFFF8F3E9, COPPER = 0xFFA97148;
    private static final ResourceLocation SHEET = ResourceLocation.fromNamespaceAndPath("yuanxian", "talisman/print_sheet");

    private TalismanArrayPaper() {}

    static void sheet(GuiGraphics g, int x, int y, int width, int height) {
        g.blitSprite(SHEET, x, y, width, height);
    }
}
