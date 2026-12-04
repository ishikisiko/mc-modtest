package com.example.yuanxian.client.talisman.array;

import com.example.yuanxian.client.cultivation.panel.CultivationInkTheme;
import com.example.yuanxian.client.cultivation.panel.PanelFonts;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.world.item.ItemStack;

final class TalismanArrayButton extends Button {
    enum Kind { FORMULA, REALM, PAGE, ORDER, SETTING, START }

    static final int SIDEBAR = 0xFF263F3B, PAPER = 0xFFEEE4C8, INK = 0xFF303D32;
    static final int MUTED = 0xFF655F4B, BONE = 0xFFF6EBCB, GOLD = 0xFFC9A76A;
    static final int VERMILION = 0xFF994A37, JADE = 0xFF446D58;

    private final Kind kind;
    ItemStack icon = ItemStack.EMPTY;
    boolean selected;

    TalismanArrayButton(Kind kind, int x, int y, int width, int height, String label, Runnable action) {
        super(x, y, width, height, CultivationInkTheme.book(label), ignored -> action.run(), DEFAULT_NARRATION);
        this.kind = kind;
    }

    void label(String text) {
        setMessage(CultivationInkTheme.book(text));
    }

    @Override protected void renderWidget(GuiGraphics g, int mx, int my, float delta) {
        int x = getX(), y = getY(), w = getWidth(), h = getHeight();
        boolean hover = active && isHoveredOrFocused();
        int textColor = INK;
        var font = PanelFonts.get();
        switch (kind) {
            case FORMULA -> {
                if (selected || hover) g.fill(x, y, x + w, y + h, selected ? 0xFF4E6958 : 0xFF36534B);
                if (selected) g.fill(x, y + 1, x + 2, y + h - 1, GOLD);
                g.renderFakeItem(icon, x + 5, y + (h - 16) / 2);
                var name = CultivationInkTheme.fit(font, getMessage().getString(), w - 27, false);
                g.drawString(font, name, x + 25, y + (h - 8) / 2, selected || active ? BONE : 0xFFB1B9A4, false);
                return;
            }
            case REALM, PAGE -> {
                if (hover || kind == Kind.REALM) g.fill(x, y, x + w, y + h, hover ? 0xFF50685B : 0xFF354E47);
                textColor = active ? BONE : 0xFF85968B;
                if (kind == Kind.REALM) {
                    g.drawString(font, getMessage(), x + 5, y + (h - 8) / 2, textColor, false);
                    g.drawString(font, "›", x + w - 9, y + (h - 8) / 2, GOLD, false);
                    return;
                }
            }
            case ORDER -> {
                if (selected || hover) g.fill(x, y, x + w, y + h, selected ? SIDEBAR : 0xFFD0D0B7);
                g.fill(x + 2, y + h - 1, x + w - 2, y + h, selected ? JADE : 0xFFBAAF8F);
                textColor = selected ? BONE : MUTED;
            }
            case SETTING -> {
                g.fill(x, y, x + w, y + h, hover ? 0xFFCEC6A5 : 0xFFE1D8BA);
                g.fill(x, y + h - 1, x + w, y + h, hover ? JADE : 0xFFBAAD8C);
                textColor = active ? INK : 0xFF786F59;
            }
            case START -> {
                int face = !active ? 0xFFC8BFA7 : selected ? JADE : VERMILION;
                g.fill(x, y + 1, x + w, y + h, 0xFF6C5B49);
                g.fill(x, y, x + w, y + h - 1, face);
                if (hover) g.renderOutline(x + 1, y + 1, w - 2, h - 3, 0xFFDEBE8B);
                textColor = active ? BONE : MUTED;
                int sx = x + 7, sy = y + h / 2 - 3;
                if (selected) {
                    g.fill(sx, sy, sx + 2, sy + 6, textColor);
                    g.fill(sx + 4, sy, sx + 6, sy + 6, textColor);
                } else {
                    g.fill(sx, sy, sx + 2, sy + 7, textColor);
                    g.fill(sx + 2, sy + 1, sx + 4, sy + 6, textColor);
                    g.fill(sx + 4, sy + 2, sx + 6, sy + 5, textColor);
                }
                x += 11;
                w -= 11;
            }
        }
        CultivationInkTheme.centered(g, font, getMessage().getString(), x + 1, y + (h - 8) / 2, w - 2, false, textColor);
    }
}
