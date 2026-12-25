package com.example.yuanxian.client.story;

import com.example.yuanxian.client.cultivation.panel.CultivationInkTheme;
import com.example.yuanxian.client.cultivation.panel.PanelAssets;
import com.example.yuanxian.client.cultivation.panel.PanelContext;
import com.example.yuanxian.client.cultivation.panel.TechniqueTiles;
import com.example.yuanxian.client.story.StoryLayout.Rect;
import com.example.yuanxian.client.combat.TechniqueDemo;
import com.example.yuanxian.npc.NpcDialogueDetails;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.FormattedCharSequence;

/** The description stays open when the pointer leaves the list, so long entries can be read and scrolled. */
final class NpcTechniqueBook {
    private static final int MIN_ROW = 34, LINE = 13;
    private record Entry(NpcDialogueDetails.Technique technique, PanelAssets.Icon icon, String kind, String role, int color) {}
    private record InkLine(int x, int y, FormattedCharSequence value, int color) {}
    private final List<Entry> entries;
    private final List<InkLine> text = new ArrayList<>();
    private final PanelContext context;
    private final NpcDialogueDetails details;
    private final Rect list, description;
    private final int rowHeight;
    private int selected = -1, scroll, readScroll, readHeight, headingHeight;
    private TechniqueDemo demo;
    private long started;
    private int stageHeight;

    NpcTechniqueBook(PanelContext context, NpcDialogueDetails details, StoryLayout.Dossier layout) {
        this.context = context;
        this.details = details;
        var area = layout.list();
        int visible = Math.max(1, area.height() / MIN_ROW);
        rowHeight = area.height() / visible;
        list = new Rect(area.x(), area.y(), area.width(), visible * rowHeight);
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
        var reading = TechniqueTiles.npcDetails(context, entry.technique(), details.realm());
        demo = reading.demo();
        started = Util.getMillis();
        stageHeight = Math.clamp(description.height() / 3, 48, 82);
        text.clear();
        readHeight = 3;
        var title = CultivationInkTheme.brush(entry.technique().name());
        for (var line : context.font().split(title, description.width() - 45)) {
            text.add(new InkLine(38, readHeight, line, CultivationInkTheme.INK));
            readHeight += 15;
        }
        String type = entry.kind();
        if (!reading.discipline().isEmpty()) type += " · " + reading.discipline();
        readHeight += 3;
        append(type, 38, entry.color());
        headingHeight = Math.max(39, readHeight + 4);
        readHeight = headingHeight + 5;
        if (demo != null) readHeight += stageHeight + 5;
        for (var line : reading.practice()) append(line.getString(), 2, CultivationInkTheme.JADE);
        if (!reading.practice().isEmpty()) readHeight += 4;
        for (var line : reading.effects()) append(line.getString(), 2, CultivationInkTheme.INK);
        readHeight += 6;
        for (var line : reading.study()) append(line.getString(), 2, CultivationInkTheme.MUTED);
        readHeight += 3;
    }

    private void append(String paragraph, int x, int color) {
        for (String line : StoryLayout.readingLines(paragraph, description.width() - x - 8, context.font()::width)) {
            text.add(new InkLine(x, readHeight, CultivationInkTheme.book(line).getVisualOrderText(), color));
            readHeight += LINE;
        }
    }

    boolean scroll(int x, int y, double wheel) {
        if (description.contains(x, y)) {
            readScroll = StoryLayout.scroll(readScroll - (int)Math.round(wheel * 2 * LINE), readHeight, description.height());
        } else if (list.contains(x, y)) {
            int rows = (int) Math.copySign(Math.ceil(Math.abs(wheel)), wheel);
            scroll = StoryLayout.scroll(scroll - rows * rowHeight, entries.size() * rowHeight, list.height());
        } else return false;
        return true;
    }

    void page(int key) {
        int target = NpcDialogueScreen.byKey(key, scroll, entries.size() * rowHeight, list.height());
        scroll = Math.round((float) target / rowHeight) * rowHeight;
    }

    void draw(GuiGraphics g, int mouseX, int mouseY) {
        if (entries.isEmpty()) {
            CultivationInkTheme.text(g, context.font(), "暂无功法记录", list.x(), list.y() + 6, list.width(), CultivationInkTheme.MUTED);
            return;
        }
        if (list.contains(mouseX, mouseY)) {
            int index = (mouseY - list.y() + scroll) / rowHeight;
            if (index < entries.size()) select(index);
        }
        g.fill(list.right() + 3, list.y(), list.right() + 4, list.bottom(), CultivationInkTheme.RULE);
        g.enableScissor(list.x(), list.y(), list.right(), list.bottom());
        int end = Math.min(entries.size(), (scroll + list.height()) / rowHeight);
        for (int i = scroll / rowHeight; i < end; i++)
            drawEntry(g, entries.get(i), list.y() + i * rowHeight - scroll, i == selected);
        g.disableScissor();
        NpcDialogueScreen.scrollbar(g, list, scroll, entries.size() * rowHeight);
        drawDescription(g, entries.get(selected));
    }

    private void drawEntry(GuiGraphics g, Entry entry, int y, boolean active) {
        int x = list.x(), right = list.right() - 4;
        if (active) {
            g.fillGradient(x, y, right, y + rowHeight - 1, 0xffdce4ce, 0xffc7d5bc);
            g.fill(x, y, x + 3, y + rowHeight - 1, CultivationInkTheme.JADE);
        }
        g.fill(x, y + rowHeight - 1, right, y + rowHeight, 0xffcfc6a8);
        int icon = list.width() < 125 ? 20 : 25;
        PanelAssets.draw(g, entry.icon(), x + 5, y + (rowHeight - icon) / 2, icon);
        int left = x + icon + 9;
        y += (rowHeight - MIN_ROW) / 2;
        CultivationInkTheme.text(g, context.font(), entry.technique().name(), left, y + 5, right - left - 3, CultivationInkTheme.INK);
        CultivationInkTheme.text(g, context.font(), entry.role().isEmpty() ? entry.kind() : entry.role(),
                left, y + 18, right - left - 3, entry.role().isEmpty() ? entry.color() : CultivationInkTheme.JADE);
    }

    private void drawDescription(GuiGraphics g, Entry entry) {
        var font = context.font();
        int x = description.x() + 2, y = description.y() - readScroll;
        g.enableScissor(description.x(), description.y(), description.right(), description.bottom());
        PanelAssets.draw(g, entry.icon(), x, y + 1, 33);
        g.fill(x, y + headingHeight, description.right() - 5, y + headingHeight + 1, CultivationInkTheme.GOLD);
        int stageY = y + headingHeight + 5;
        if (demo != null && stageY + stageHeight > description.y() && stageY < description.bottom())
            demo.draw(g, x, stageY, description.width() - 9, stageHeight, (Util.getMillis() - started) / 50.0);
        for (var row : text) {
            int top = y + row.y();
            if (top >= description.bottom()) break;
            if (top + LINE >= description.y()) g.drawString(font, row.value(), x + row.x(), top, row.color(), false);
        }
        g.disableScissor();
        NpcDialogueScreen.scrollbar(g, description, readScroll, readHeight);
    }
}
