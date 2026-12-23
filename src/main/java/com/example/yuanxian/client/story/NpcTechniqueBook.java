package com.example.yuanxian.client.story;

import com.example.yuanxian.client.cultivation.panel.CultivationInkTheme;
import com.example.yuanxian.client.cultivation.panel.PanelAssets;
import com.example.yuanxian.client.cultivation.panel.PanelContext;
import com.example.yuanxian.client.cultivation.panel.TechniqueTiles;
import com.example.yuanxian.client.story.StoryLayout.Rect;
import com.example.yuanxian.npc.NpcDialogueDetails;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.FormattedCharSequence;

/** The description stays open when the pointer leaves the list, so long entries can be read and scrolled. */
final class NpcTechniqueBook {
    private static final int ROW = 34, LINE = 13;
    private record Entry(NpcDialogueDetails.Technique technique, PanelAssets.Icon icon, String kind, String role, int color) {}
    private final List<Entry> entries;
    private final PanelContext context;
    private final NpcDialogueDetails details;
    private final Rect list, description;
    private int selected = -1, scroll, readScroll, readHeight, headingHeight;
    private List<FormattedCharSequence> heading = List.of(), text = List.of();

    NpcTechniqueBook(PanelContext context, NpcDialogueDetails details, StoryLayout.Dossier layout) {
        this.context = context;
        this.details = details;
        list = layout.list();
        description = layout.description();
        entries = details.techniques().stream().map(this::entry).toList();
        if (!entries.isEmpty()) select(0);
    }

    private Entry entry(NpcDialogueDetails.Technique row) {
        var definition = context.technique(row.id()).orElse(null);
        String kind = definition == null ? "" : TechniqueTiles.grade(context, definition) + " · " + TechniqueTiles.category(context, definition);
        String slot = row.equipped().map(s -> switch (s) {
            case SPIRIT -> "灵修心法";
            case ATTACK -> "攻击心法";
            case DEFENSE -> "防守心法";
        }).orElse("");
        String role = row.primary() ? (slot.isEmpty() ? "主修" : "主修 · " + slot) : slot;
        return new Entry(row, TechniqueTiles.icon(context, row.id()), kind, role,
                PanelAssets.grade(definition == null ? 0 : definition.grade()).text());
    }

    private void select(int index) {
        if (index == selected) return;
        selected = index;
        readScroll = 0;
        var entry = entries.get(index);
        var font = context.font();
        heading = font.split(CultivationInkTheme.brush(entry.technique().name()), description.width() - 45);
        headingHeight = Math.max(40, heading.size() * 15 + 22);
        var lines = new ArrayList<FormattedCharSequence>();
        for (var line : TechniqueTiles.npcDetails(context, entry.technique(), details.realm()))
            lines.addAll(font.split(CultivationInkTheme.book(line.getString()), description.width() - 10));
        text = List.copyOf(lines);
        readHeight = headingHeight + text.size() * LINE + 5;
    }

    boolean scroll(int x, int y, double wheel) {
        if (description.contains(x, y)) {
            readScroll = StoryLayout.scroll(readScroll - (int)Math.round(wheel * 2 * LINE), readHeight, description.height());
        } else if (list.contains(x, y)) {
            scroll = StoryLayout.scroll(scroll - (int)Math.round(wheel * ROW), entries.size() * ROW, list.height());
        } else return false;
        return true;
    }

    void page(int key) {
        scroll = NpcDialogueScreen.byKey(key, scroll, entries.size() * ROW, list.height());
    }

    void draw(GuiGraphics g, int mouseX, int mouseY) {
        if (entries.isEmpty()) {
            CultivationInkTheme.text(g, context.font(), "暂无功法记录", list.x(), list.y() + 6, list.width(), CultivationInkTheme.MUTED);
            return;
        }
        if (list.contains(mouseX, mouseY)) {
            int index = (mouseY - list.y() + scroll) / ROW;
            if (index < entries.size()) select(index);
        }
        g.fill(list.right() + 3, list.y(), list.right() + 4, list.bottom(), CultivationInkTheme.RULE);
        g.enableScissor(list.x(), list.y(), list.right(), list.bottom());
        int end = Math.min(entries.size(), (scroll + list.height() + ROW - 1) / ROW);
        for (int i = scroll / ROW; i < end; i++) drawEntry(g, entries.get(i), list.y() + i * ROW - scroll, i == selected);
        g.disableScissor();
        NpcDialogueScreen.scrollbar(g, list, scroll, entries.size() * ROW);
        drawDescription(g, entries.get(selected));
    }

    private void drawEntry(GuiGraphics g, Entry entry, int y, boolean active) {
        int x = list.x(), right = list.right() - 4;
        if (active) {
            g.fillGradient(x, y, right, y + ROW - 1, 0xffdce4ce, 0xffc7d5bc);
            g.fill(x, y, x + 3, y + ROW - 1, CultivationInkTheme.JADE);
        }
        g.fill(x, y + ROW - 1, right, y + ROW, 0xffcfc6a8);
        int icon = list.width() < 125 ? 20 : 25;
        PanelAssets.draw(g, entry.icon(), x + 5, y + (ROW - icon) / 2, icon);
        int left = x + icon + 9;
        CultivationInkTheme.text(g, context.font(), entry.technique().name(), left, y + 5, right - left - 3, CultivationInkTheme.INK);
        CultivationInkTheme.text(g, context.font(), entry.role().isEmpty() ? entry.kind() : entry.role(),
                left, y + 18, right - left - 3, entry.role().isEmpty() ? entry.color() : CultivationInkTheme.JADE);
    }

    private void drawDescription(GuiGraphics g, Entry entry) {
        var font = context.font();
        int x = description.x() + 2, y = description.y() - readScroll;
        g.enableScissor(description.x(), description.y(), description.right(), description.bottom());
        PanelAssets.draw(g, entry.icon(), x, y + 1, 33);
        for (int i = 0; i < heading.size(); i++)
            g.drawString(font, heading.get(i), x + 38, y + 3 + i * 15, CultivationInkTheme.INK, false);
        CultivationInkTheme.text(g, font, entry.kind(), x + 38, y + heading.size() * 15 + 6,
                description.width() - 43, entry.color());
        y += headingHeight;
        g.fill(x, y - 3, description.right() - 5, y - 2, CultivationInkTheme.GOLD);
        for (var row : text) {
            if (y >= description.bottom()) break;
            if (y + LINE >= description.y()) g.drawString(font, row, x + 2, y + 3, CultivationInkTheme.INK, false);
            y += LINE;
        }
        g.disableScissor();
        NpcDialogueScreen.scrollbar(g, description, readScroll, readHeight);
    }
}
