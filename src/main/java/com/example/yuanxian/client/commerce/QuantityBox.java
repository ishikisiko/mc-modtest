package com.example.yuanxian.client.commerce;

import com.example.yuanxian.client.cultivation.panel.CultivationInkTheme;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

/** 数字居中的数量框，整个框都能点。 */
final class QuantityBox extends EditBox {
    private final Font font;
    private final int boxWidth, boxHeight;
    private int boxX, boxY;

    QuantityBox(Font font, int width, int height) {
        super(font, 0, 0, width - 8, 9, Component.literal("数量"));
        this.font = font;
        boxWidth = width;
        boxHeight = height;
        setBordered(false);
        setTextColor(CultivationInkTheme.INK);
        setTextShadow(false);
        setMaxLength(5);
        setFilter(text -> text.matches("[0-9]*"));
    }

    void place(int x, int y) { boxX = x; boxY = y; }

    @Override public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (isVisible()) {
            g.fill(boxX, boxY, boxX + boxWidth, boxY + boxHeight, 0xfff9f3e0);
            g.renderOutline(boxX, boxY, boxWidth, boxHeight, isFocused() ? CultivationInkTheme.JADE : 0xffa89f7c);
            setX(boxX + Math.max(4, (boxWidth - font.width(getValue())) / 2));
            setY(boxY + (boxHeight - 9) / 2);
        }
        super.renderWidget(g, mouseX, mouseY, partialTick);
    }

    private boolean inside(double x, double y) {
        return active && visible && x >= boxX && x < boxX + boxWidth && y >= boxY && y < boxY + boxHeight;
    }
    @Override protected boolean clicked(double x, double y) { return inside(x, y); }
    @Override public boolean isMouseOver(double x, double y) { return inside(x, y); }
}
