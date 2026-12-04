package com.example.yuanxian.client.talisman.array;

import com.example.yuanxian.client.cultivation.panel.CultivationInkTheme;
import com.example.yuanxian.client.cultivation.panel.PanelFonts;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.world.item.ItemStack;

import static com.example.yuanxian.client.talisman.array.TalismanArrayPaper.*;

final class TalismanArrayButton extends Button {
    enum Kind { FORMULA, REALM, PAGE, ORDER, SETTING, START }

    private final Kind kind;
    TalismanArrayLook look = TalismanArrayLook.PAPER;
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
        if (look != TalismanArrayLook.PAPER) {
            look.button(g, kind, this, hover);
            return;
        }
        int color = active ? INK : FAINT;
        var font = PanelFonts.get();
        switch (kind) {
            case FORMULA -> {
                if (selected || hover) g.fill(x, y, x + w, y + h, selected ? WASH : 0xFFE9E4D9);
                if (selected) g.fill(x + 1, y + h - 2, x + w - 1, y + h, SEAL);
                g.renderFakeItem(icon, x + 1, y + (h - 16) / 2);
                CultivationInkTheme.text(g, font, getMessage().getString(), x + 18, y + (h - 8) / 2,
                        w - 19, selected ? SEAL : color);
                return;
            }
            case REALM -> {
                if (hover) g.fill(x, y, x + w, y + h, WASH);
                g.drawString(font, getMessage(), x + 3, y + (h - 8) / 2, MUTED, false);
                g.drawString(font, "›", x + w - 8, y + (h - 8) / 2, SEAL, false);
                return;
            }
            case PAGE -> {
                if (hover) g.fill(x, y, x + w, y + h, WASH);
                color = active ? SEAL : FAINT;
            }
            case ORDER -> {
                if (selected) {
                    g.fill(x, y, x + w, y + h, SEAL);
                    color = PALE;
                } else {
                    if (hover) g.fill(x, y, x + w, y + h, WASH);
                    g.fill(x + 2, y + h - 1, x + w - 2, y + h, RULE);
                }
            }
            case SETTING -> {
                if (hover) g.fill(x, y, x + w, y + h, WASH);
                g.fill(x + 1, y + h - 1, x + w - 1, y + h, hover ? SEAL : RULE);
            }
            case START -> {
                int face = !active ? 0xFFD4CBC0 : selected ? 0xFF574842 : SEAL;
                g.fill(x, y + 1, x + w, y + h, 0xFF74655B);
                g.fill(x, y, x + w, y + h - 1, face);
                g.renderOutline(x + 2, y + 2, w - 4, h - 5, hover ? PALE : 0x66E8D6C3);
                color = active ? PALE : MUTED;
            }
        }
        CultivationInkTheme.centered(g, font, getMessage().getString(), x + 1, y + (h - 8) / 2,
                w - 2, false, color);
    }
}
