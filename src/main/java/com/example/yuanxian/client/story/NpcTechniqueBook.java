package com.example.yuanxian.client.story;

import com.example.yuanxian.client.cultivation.panel.CultivationInkTheme;
import com.example.yuanxian.client.cultivation.panel.PanelAssets;
import com.example.yuanxian.client.cultivation.panel.PanelContext;
import com.example.yuanxian.client.cultivation.panel.TechniqueTiles;
import com.example.yuanxian.client.story.StoryLayout.Rect;
import com.example.yuanxian.client.combat.TechniqueDemo;
import com.example.yuanxian.npc.MentorPage;
import com.example.yuanxian.npc.NpcDialogueDetails;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

/** Ordinary techniques follow the pointer. Rows with server actions stay pinned until clicked. */
final class NpcTechniqueBook {
    private static final int MIN_ROW = 34, LINE = 13;
    private record Entry(String title, String subtitle, String heading, int color, PanelAssets.Icon icon, ItemStack item) {
        boolean hasIcon() { return icon != null || !item.isEmpty(); }

        void drawIcon(GuiGraphics g, int x, int y, int size) {
            if (icon != null) {
                PanelAssets.draw(g, icon, x, y, size);
            } else if (!item.isEmpty()) {
                g.pose().pushPose();
                g.pose().translate(x, y, 0);
                g.pose().scale(size / 16f, size / 16f, 1);
                g.renderFakeItem(item, 0, 0);
                g.pose().popPose();
            }
        }
    }
    private record InkLine(int x, int y, FormattedCharSequence value, int color, boolean emphasis) {}
    private final List<Entry> entries;
    private final List<MentorPage.Row> offers;
    private final List<InkLine> text = new ArrayList<>();
    private final PanelContext context;
    private final NpcDialogueDetails details;
    private final Rect list, description;
    private final StoryLayout.Actions actions;
    private final int rowHeight;
    private int selected = -1, scroll, readScroll, readHeight, headingHeight;
    private TechniqueDemo demo;
    private long started;
    private int stageHeight, stageTop;
    private boolean overReading;

    NpcTechniqueBook(PanelContext context, NpcDialogueDetails details, StoryLayout.Dossier layout,
                     List<MentorPage.Row> offers, String focus, int first) {
        this.context = context;
        this.details = details;
        this.offers = offers;
        var area = layout.list();
        int visible = Math.max(1, area.height() / MIN_ROW);
        rowHeight = area.height() / visible;
        list = new Rect(area.x(), area.y(), area.width(), visible * rowHeight);
        int index = 0;
        for (int i = 0; i < offers.size(); i++) {
            if (offers.get(i).key().equals(focus)) {
                index = i;
                break;
            }
        }
        actions = StoryLayout.actions(layout.description(), offers.isEmpty() ? 0 : offers.get(index).actions().size());
        description = actions.reading();
        entries = offers.isEmpty() ? details.techniques().stream().map(this::entry).toList()
                : offers.stream().map(this::offerEntry).toList();
        scroll = StoryLayout.focusedFirst(first, index, entries.size(), visible) * rowHeight;
        if (!entries.isEmpty()) select(index);
    }

    List<MentorPage.Action> choices() { return offers.isEmpty() ? List.of() : offers.get(selected).actions(); }
    Rect button(int index) { return actions.buttons().get(index); }
    int first() { return scroll / rowHeight; }

    String clicked(double x, double y) {
        if (offers.isEmpty() || !list.contains(x, y) || x >= list.right() - 4) return null;
        int index = ((int)y - list.y() + scroll) / rowHeight;
        return index < offers.size() && index != selected ? offers.get(index).key() : null;
    }

    private Entry offerEntry(MentorPage.Row row) {
        var technique = row.technique().isBlank() ? null : ResourceLocation.tryParse(row.technique());
        var id = technique != null || row.icon().isBlank() ? null : ResourceLocation.tryParse(row.icon());
        var item = id == null ? ItemStack.EMPTY : BuiltInRegistries.ITEM.getOptional(id).map(ItemStack::new).orElse(ItemStack.EMPTY);
        int color = row.actions().isEmpty() ? CultivationInkTheme.MUTED : CultivationInkTheme.JADE;
        if (!row.actions().isEmpty() && row.actions().stream().noneMatch(MentorPage.Action::enabled))
            color = CultivationInkTheme.RED;
        return new Entry(row.title(), row.subtitle(), row.heading(), color,
                technique == null ? null : TechniqueTiles.icon(context, technique), item);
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
        return new Entry(row.name(), role.isEmpty() ? kind : role, kind,
                PanelAssets.grade(definition == null ? 0 : definition.grade()).text(),
                TechniqueTiles.icon(context, row.id()), ItemStack.EMPTY);
    }

    private void select(int index) {
        if (index == selected) return;
        selected = index;
        readScroll = 0;
        var entry = entries.get(index);
        started = Util.getMillis();
        text.clear();
        readHeight = 3;
        int indent = entry.hasIcon() ? 38 : 2;
        var title = CultivationInkTheme.brush(entry.title());
        for (var line : context.font().split(title, description.width() - indent - 8)) {
            text.add(new InkLine(indent, readHeight, line, CultivationInkTheme.INK, false));
            readHeight += 15;
        }
        readHeight += 3;
        if (!offers.isEmpty()) {
            describeOffer(offers.get(index), indent);
            return;
        }
        var row = details.techniques().get(index);
        var reading = TechniqueTiles.npcDetails(context, row, details.realm());
        String type = entry.heading();
        if (!reading.discipline().isEmpty()) type += " · " + reading.discipline();
        append(type, indent, entry.color());
        finishHeading();
        stage(reading.demo());
        for (var line : reading.practice()) append(line.getString(), 2, CultivationInkTheme.JADE);
        if (!reading.practice().isEmpty()) readHeight += 4;
        for (var line : reading.effects()) append(line.getString(), 2, CultivationInkTheme.INK);
        readHeight += 6;
        for (var line : reading.study()) append(line.getString(), 2, CultivationInkTheme.MUTED);
        readHeight += 3;
    }

    private void finishHeading() {
        headingHeight = Math.max(39, readHeight + 4);
        readHeight = headingHeight + 5;
    }

    private void stage(TechniqueDemo animation) {
        demo = animation;
        if (demo == null) return;
        stageTop = readHeight;
        stageHeight = Math.clamp(description.height() / 3, 48, 82);
        readHeight += stageHeight + 5;
    }

    private void describeOffer(MentorPage.Row row, int indent) {
        append(row.heading(), indent, 0xff805932);
        finishHeading();
        var id = row.technique().isBlank() ? null : ResourceLocation.tryParse(row.technique());
        int first = 0;
        if (id != null) {
            String brief = PanelAssets.brief(id);
            if (!brief.isBlank()) offerLine(brief);
            else if (!row.lines().isEmpty() && !row.lines().getFirst().matches("[!+=].*")) {
                offerLine(row.lines().getFirst());
                first = 1;
            }
            var technique = details.techniques().stream().filter(t -> t.id().equals(id)).findFirst()
                    .orElseGet(() -> new NpcDialogueDetails.Technique(id, row.title(), false, Optional.empty(), Optional.empty()));
            stage(TechniqueTiles.npcDetails(context, technique, details.realm()).demo());
        }
        for (int i = first; i < row.lines().size(); i++) offerLine(row.lines().get(i));
    }

    private void offerLine(String line) {
        if (line.startsWith("=")) {
            var value = CultivationInkTheme.book(line.substring(1));
            if (context.font().width(value) * 1.7f <= description.width() - 12) {
                text.add(new InkLine(0, readHeight, value.getVisualOrderText(), CultivationInkTheme.JADE, true));
                readHeight += 39;
            } else append(line.substring(1), 2, CultivationInkTheme.JADE);
        } else if (line.startsWith("!")) append(line.substring(1), 2, CultivationInkTheme.RED);
        else if (line.startsWith("+")) append(line.substring(1), 2, CultivationInkTheme.JADE);
        else append(line, 2, CultivationInkTheme.INK);
        readHeight += 5;
    }

    private void append(String paragraph, int x, int color) {
        for (String line : StoryLayout.readingLines(paragraph, description.width() - x - 8, context.font()::width)) {
            text.add(new InkLine(x, readHeight, CultivationInkTheme.book(line).getVisualOrderText(), color, false));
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
        if (overReading) {
            readScroll = NpcDialogueScreen.byKey(key, readScroll, readHeight, description.height());
            return;
        }
        int target = NpcDialogueScreen.byKey(key, scroll, entries.size() * rowHeight, list.height());
        scroll = Math.round((float) target / rowHeight) * rowHeight;
    }

    void draw(GuiGraphics g, int mouseX, int mouseY) {
        if (entries.isEmpty()) {
            CultivationInkTheme.text(g, context.font(), "暂无功法记录", list.x(), list.y() + 6, list.width(), CultivationInkTheme.MUTED);
            return;
        }
        overReading = description.contains(mouseX, mouseY);
        int hovered = list.contains(mouseX, mouseY) ? (mouseY - list.y() + scroll) / rowHeight : -1;
        if (offers.isEmpty() && hovered >= 0 && hovered < entries.size()) select(hovered);
        g.fill(list.right() + 3, list.y(), list.right() + 4, list.bottom(), CultivationInkTheme.RULE);
        g.enableScissor(list.x(), list.y(), list.right(), list.bottom());
        int end = Math.min(entries.size(), (scroll + list.height()) / rowHeight);
        for (int i = scroll / rowHeight; i < end; i++)
            drawEntry(g, entries.get(i), list.y() + i * rowHeight - scroll, i == selected, i == hovered);
        g.disableScissor();
        NpcDialogueScreen.scrollbar(g, list, scroll, entries.size() * rowHeight);
        drawDescription(g, entries.get(selected));
        if (!offers.isEmpty() && hovered >= 0 && hovered < entries.size()) {
            var row = entries.get(hovered);
            int room = list.width() - textInset(row) - 7;
            if (context.font().width(row.title()) > room || context.font().width(row.subtitle()) > room)
                g.renderTooltip(context.font(), CultivationInkTheme.book(row.title() + "　" + row.subtitle()), mouseX, mouseY);
        }
    }

    private int textInset(Entry entry) {
        if (!entry.hasIcon()) return 8;
        return list.width() < 125 ? 29 : 34;
    }

    private void drawEntry(GuiGraphics g, Entry entry, int y, boolean active, boolean hovered) {
        int x = list.x(), right = list.right() - 4;
        if (active) {
            g.fillGradient(x, y, right, y + rowHeight - 1, 0xffdce4ce, 0xffc7d5bc);
            g.fill(x, y, x + 3, y + rowHeight - 1, CultivationInkTheme.JADE);
        } else if (hovered) g.fill(x, y, right, y + rowHeight - 1, 0x243f6b57);
        g.fill(x, y + rowHeight - 1, right, y + rowHeight, 0xffcfc6a8);
        int left = x + textInset(entry);
        if (entry.hasIcon()) {
            int icon = left - x - 9;
            entry.drawIcon(g, x + 5, y + (rowHeight - icon) / 2, icon);
        }
        y += (rowHeight - MIN_ROW) / 2;
        CultivationInkTheme.text(g, context.font(), entry.title(), left, y + 5, right - left - 3, CultivationInkTheme.INK);
        int color = offers.isEmpty() && !entry.subtitle().equals(entry.heading()) ? CultivationInkTheme.JADE : entry.color();
        CultivationInkTheme.text(g, context.font(), entry.subtitle(), left, y + 18, right - left - 3, color);
    }

    private void drawDescription(GuiGraphics g, Entry entry) {
        var font = context.font();
        int x = description.x() + 2, y = description.y() - readScroll;
        g.enableScissor(description.x(), description.y(), description.right(), description.bottom());
        entry.drawIcon(g, x, y + 1, 33);
        g.fill(x, y + headingHeight, description.right() - 5, y + headingHeight + 1, CultivationInkTheme.GOLD);
        int stageY = y + stageTop;
        if (demo != null && stageY + stageHeight > description.y() && stageY < description.bottom())
            demo.draw(g, x, stageY, description.width() - 9, stageHeight, (Util.getMillis() - started) / 50.0);
        for (var row : text) {
            int top = y + row.y();
            if (top >= description.bottom()) break;
            if (row.emphasis()) {
                int right = description.right() - 5;
                g.fill(x, top, right, top + 39, 0x44d8c997);
                g.fill(x, top, right, top + 1, CultivationInkTheme.RULE);
                g.fill(x, top + 38, right, top + 39, CultivationInkTheme.RULE);
                g.pose().pushPose();
                g.pose().translate((x + right) / 2f, top + 10, 0);
                g.pose().scale(1.7f, 1.7f, 1);
                g.drawString(font, row.value(), -font.width(row.value()) / 2, 0, row.color(), false);
                g.pose().popPose();
            } else if (top + LINE >= description.y()) g.drawString(font, row.value(), x + row.x(), top, row.color(), false);
        }
        g.disableScissor();
        NpcDialogueScreen.scrollbar(g, description, readScroll, readHeight);
    }
}
