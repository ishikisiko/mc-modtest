package com.example.yuanxian.client.story;

import com.example.yuanxian.client.cultivation.panel.CultivationInkTheme;
import com.example.yuanxian.client.cultivation.panel.PanelFonts;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;

final class NpcScrollButton extends Button {
    private final boolean marked;

    NpcScrollButton(int x, int y, int width, int height, String text, boolean marked, OnPress press) {
        super(x, y, width, height, CultivationInkTheme.book(text), press, DEFAULT_NARRATION);
        this.marked = marked;
    }

    @Override protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        var font = PanelFonts.get();
        int x = getX(), y = getY(), w = getWidth(), h = getHeight();
        boolean highlighted = marked || active && isHoveredOrFocused();
        g.fill(x, y, x + w, y + h, highlighted ? 0xff304f46 : 0xddeee2c4);
        g.fill(x, y + h - 1, x + w, y + h, highlighted ? 0xffba9c65 : 0xffb4a283);
        var lines = font.split(getMessage(), Math.max(1, w - 8));
        int capacity = Math.max(1, (h - 4) / 10);
        int color = !active ? CultivationInkTheme.FAINT : highlighted ? 0xfff8ebc9 : CultivationInkTheme.INK;
        if (lines.size() > capacity) {
            var shortRow = CultivationInkTheme.fit(font, getMessage().getString(), w - 8, false);
            g.drawString(font, shortRow, x + (w - font.width(shortRow)) / 2, y + (h - 10) / 2, color, false);
            return;
        }
        g.enableScissor(x + 2, y, x + w - 2, y + h);
        for (int i = 0; i < lines.size(); i++) {
            var row = lines.get(i);
            g.drawString(font, row, x + (w - font.width(row)) / 2, y + (h - lines.size() * 10) / 2 + i * 10, color, false);
        }
        g.disableScissor();
    }
}
