package com.example.yuanxian.client.cultivation.panel;

import com.example.yuanxian.cultivation.fate.FateDefinition;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** 玩家选择与 NPC 只读词条共用的卡片绘制。 */
public final class FateCardRenderer {
    private FateCardRenderer() { }
    /** 玩家目录按列标价。小视口只画名称，完整说明和资质加点保留在悬停层。 */
    public static void choice(GuiGraphics g, Font font, int x, int y, int w, int h,
                              String name, String bonus, int tier, boolean affordable, boolean chosen, boolean hovered) {
        int accent = FatePresentation.color(tier);
        int background = chosen ? 0xFF22473F : hovered ? 0xFF2A3836 : affordable ? PanelTheme.CARD : 0xFF161D1F;
        g.fill(x, y, x + w, y + h, background);
        if (chosen || hovered)
            g.renderOutline(x, y, w, h, chosen ? PanelTheme.JADE : PanelTheme.GOLD_DIM);
        if (chosen) g.fill(x + 1, y + 1, x + 3, y + h - 1, PanelTheme.JADE);
        boolean twoRows = !bonus.isEmpty() && h >= 23 && font.width(bonus) <= w - 6;
        int color = chosen ? PanelTheme.TEXT : affordable || hovered ? accent : 0xFF808984;
        centered(g, font, name, x, y + (h - (twoRows ? 19 : 9)) / 2, w, color);
        if (twoRows) centered(g, font, bonus, x, y + (h - 19) / 2 + 11, w, chosen ? PanelTheme.JADE : PanelTheme.MUTED);
    }

    private static void centered(GuiGraphics g, Font font, String text, int x, int y, int width, int color) {
        int length = font.width(text);
        if (length <= width - 6) {
            g.drawString(font, text, x + (width - length) / 2, y, color, false);
            return;
        }
        float scale = (width - 6f) / length;
        g.pose().pushPose();
        g.pose().translate(x + 3, y + (1 - scale) * 4, 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, text, 0, 0, color, false);
        g.pose().popPose();
    }

    public static void draw(GuiGraphics g, Font font, int x, int y, int w, int h,
            FateDefinition definition, Component name, boolean available) {
        int accent = !available ? PanelTheme.MUTED : FatePresentation.color(definition.tier());
        g.fill(x, y, x + w, y + h, available ? 0xFF233B35 : 0xFF192325);
        g.renderOutline(x, y, w, h, available ? PanelTheme.JADE : PanelTheme.CARD_BORDER);
        g.fill(x + 1, y + 1, x + 3, y + h - 1, accent);
        String cost = definition == null ? "?" : Component.translatable("awakening.yuanxian.cost", definition.cost()).getString();
        int costWidth = font.width(cost);
        g.drawString(font, PanelTheme.fit(font, name.getString(), w - 24), x + 7, y + 4, accent, false);
        if (available) PanelTheme.diamond(g, x + w - 8, y + 7, 2, PanelTheme.JADE);
        if (definition != null && h >= 40) {
            var brief = Component.translatableWithFallback(definition.translationKey() + ".brief",
                    Component.translatable(definition.descriptionKey()).getString());
            var lines = font.getSplitter().splitLines(brief, w - 14, net.minecraft.network.chat.Style.EMPTY);
            int count = Math.min(lines.size(), (h - 30) / 10);
            for (int i = 0; i < count; i++) {
                String line = lines.get(i).getString();
                if (i == count - 1 && lines.size() > count)
                    line = font.plainSubstrByWidth(line, w - 14 - font.width("…")) + "…";
                g.drawString(font, line, x + 7, y + 18 + i * 10, PanelTheme.MUTED, false);
            }
        }
        String status = Component.translatable(available ? "awakening.yuanxian.selected_short"
                : "screen.yuanxian.cultivation.unavailable").getString();
        g.drawString(font, PanelTheme.fit(font, status, w - costWidth - 17), x + 7, y + h - 12,
                available ? PanelTheme.JADE : PanelTheme.MUTED, false);
        g.drawString(font, cost, x + w - costWidth - 5, y + h - 12, PanelTheme.GOLD_BRIGHT, false);
    }
}
