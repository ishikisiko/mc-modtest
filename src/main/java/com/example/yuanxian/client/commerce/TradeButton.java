package com.example.yuanxian.client.commerce;

import com.example.yuanxian.client.cultivation.panel.CultivationInkTheme;
import com.example.yuanxian.client.cultivation.panel.PanelFonts;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;

/** 买卖卷轴上的按钮：左侧页签、货物分类、小按钮和成交按钮。 */
final class TradeButton extends Button {
    enum Look { TAB, CHIP, SMALL, MAIN }

    private final Look look;
    private boolean chosen;
    private int badge;

    TradeButton(Look look, int x, int y, int width, int height, String text, Runnable press) {
        super(x, y, width, height, CultivationInkTheme.book(text), button -> press.run(), DEFAULT_NARRATION);
        this.look = look;
    }

    TradeButton chosen(boolean value) { chosen = value; return this; }
    TradeButton badge(int value) { badge = value; return this; }
    void text(String text) { setMessage(CultivationInkTheme.book(text)); }

    @Override protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int x = getX(), y = getY(), right = x + getWidth(), bottom = y + getHeight();
        // 鼠标点过之后界面会清掉焦点，这里的焦点只来自键盘切换。
        boolean lit = active && (isHovered() || isFocused());
        int color = switch (look) {
            case TAB -> {
                g.fill(x, y, right, bottom, chosen ? 0xffefe6cf : lit ? 0xff43685d : 0x801d3a3a);
                if (chosen) g.fill(x, y, x + 2, bottom, 0xffba9c65);
                yield chosen ? CultivationInkTheme.INK : 0xffe8dcb8;
            }
            case CHIP -> {
                if (chosen) g.fill(x, bottom - 2, right, bottom, CultivationInkTheme.JADE);
                yield chosen || lit ? CultivationInkTheme.INK : CultivationInkTheme.MUTED;
            }
            case SMALL -> {
                g.fill(x, y, right, bottom, lit ? 0xff304f46 : 0xffeee2c4);
                g.fill(x, bottom - 1, right, bottom, lit ? 0xffba9c65 : 0xffb4a283);
                yield !active ? 0xffb0aa8d : lit ? 0xfff8ebc9 : CultivationInkTheme.INK;
            }
            case MAIN -> {
                g.fill(x, y, right, bottom, !active ? 0xffd6cdb0 : lit ? 0xff40695b : 0xff304f46);
                g.renderOutline(x, y, getWidth(), getHeight(), active ? 0xffba9c65 : 0xffbfb48f);
                yield active ? 0xfff8ebc9 : 0xff8b866b;
            }
        };
        var font = PanelFonts.get();
        float scale = look == Look.MAIN && font.width(getMessage()) * 1.2F <= getWidth() - 8 ? 1.2F : 1;
        var label = font.width(getMessage()) > getWidth() - 2
                ? CultivationInkTheme.fit(font, getMessage().getString(), getWidth() - 2, false) : getMessage();
        g.pose().pushPose();
        g.pose().translate(x + (getWidth() - font.width(label) * scale) / 2, y + (getHeight() - 9 * scale) / 2, 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, label, 0, 0, color, false);
        g.pose().popPose();
        if (badge > 0) {
            String count = Integer.toString(badge);
            int width = Math.max(10, font.width(count) + 4);
            g.fill(right - width - 1, y + 1, right - 1, y + 11, 0xffa5503c);
            g.drawString(font, count, right - 1 - (width + font.width(count)) / 2, y + 2, 0xfffff2d5, false);
        }
    }
}
