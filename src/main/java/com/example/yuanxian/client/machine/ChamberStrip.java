package com.example.yuanxian.client.machine;

import com.example.yuanxian.client.workstation.MachineArt;
import com.example.yuanxian.machine.ChamberContent;
import com.example.yuanxian.machine.ChamberEntity;
import com.example.yuanxian.machine.ChamberHost;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

public final class ChamberStrip {
    private record Installed(int index, ChamberEntity part, boolean forge) {
        String label() {
            return forge && part.mode() == ChamberEntity.Mode.SPIRIT ? "蕴灵舱" : part.mode().label;
        }
    }
    private final int columns, rows;
    private int page;
    private List<Installed> entries = List.of();

    public ChamberStrip(int columns, int rows) {
        this.columns = columns;
        this.rows = rows;
    }

    public void refresh(BlockPos controller) {
        var level = Minecraft.getInstance().level;
        if (level == null || !(level.getBlockEntity(controller) instanceof ChamberHost host)) {
            entries = List.of();
            return;
        }
        var seats = host.chamberSeats(false);
        var list = new ArrayList<Installed>();
        for (int i = 0; i < seats.size(); i++) {
            var seat = seats.get(i);
            if (level.hasChunkAt(seat.pos()) && level.getBlockEntity(seat.pos()) instanceof ChamberEntity part
                    && seat.faces(part.outward())) list.add(new Installed(i, part, host instanceof com.example.yuanxian.forging.array.ForgingArrayBlockEntity));
        }
        entries = List.copyOf(list);
        page = Math.min(page, pages() - 1);
    }

    private int pageSize() { return columns * rows; }
    private int pages() { return Math.max(1, (entries.size() + pageSize() - 1) / pageSize()); }

    public void render(GuiGraphics g, int x, int y, int mouseX, int mouseY) {
        var font = Minecraft.getInstance().font;
        g.drawString(font, "舱室", x + 1, y, MachineArt.INK, false);
        for (int i = 0; i < pageSize(); i++) {
            int at = page * pageSize() + i;
            if (at >= entries.size()) break;
            int xx = x + (i % columns) * 21, yy = y + 13 + i / columns * 21;
            MachineArt.socket(g, xx + 1, yy + 1);
            var part = entries.get(at).part();
            g.renderFakeItem(new ItemStack(ChamberContent.BLOCK.get()), xx + 1, yy + 1);
            String mark = switch (part.mode()) { case INPUT -> "进"; case OUTPUT -> "出"; case SPIRIT -> "灵"; };
            g.drawString(font, mark, xx + 10, yy + 11, 0xFFEEF0DE, true);
        }
        if (entries.isEmpty() && columns >= 3)
            g.drawString(font, "暂无装配", x + 1, y + 18, MachineArt.MUTED, false);
        if (pages() > 1) g.drawString(font, "‹ " + (page + 1) + " ›", x + 2, y + rows * 21 + 14, MachineArt.INK, false);
    }

    public void tooltip(GuiGraphics g, int x, int y, int mx, int my) {
        var entry = hovered(x, y, mx, my);
        if (entry != null) {
            var pos = entry.part().getBlockPos();
            g.renderTooltip(Minecraft.getInstance().font,
                    Component.literal(entry.label() + "  " + pos.toShortString()), mx, my);
        }
    }

    private Installed hovered(int x, int y, double mx, double my) {
        double rowY = my - y - 13;
        if (mx < x || rowY < 0 || mx >= x + columns * 21 || rowY >= rows * 21) return null;
        int index = page * pageSize() + (int) (rowY / 21) * columns + (int) ((mx - x) / 21);
        return index < entries.size() ? entries.get(index) : null;
    }

    public boolean click(int x, int y, double mx, double my, int button, IntConsumer send) {
        if (button != 0) return false;
        var entry = hovered(x, y, mx, my);
        if (entry != null) {
            send.accept(ChamberHost.CHAMBER_BUTTON + entry.index());
            return true;
        }
        if (pages() > 1 && mx >= x && mx <= x + columns * 21
                && my >= y + rows * 21 + 11 && my < y + rows * 21 + 25) {
            int delta = mx < x + 15 ? -1 : 1;
            page = Math.floorMod(page + delta, pages());
            return true;
        }
        return false;
    }
}
