package com.example.yuanxian.client.story;

import static com.example.yuanxian.client.cultivation.panel.CultivationInkTheme.*;
import static com.example.yuanxian.story.net.FirstCraftIntentPayload.Action.*;

import com.example.yuanxian.client.cultivation.panel.PanelButton;
import com.example.yuanxian.client.cultivation.panel.PanelFonts;
import com.example.yuanxian.client.workstation.MachineArt;
import com.example.yuanxian.sim.runtime.commerce.CommerceInventory;
import com.example.yuanxian.story.craft.FirstCraft;
import com.example.yuanxian.story.craft.FirstCraftProgress;
import com.example.yuanxian.story.net.FirstCraftIntentPayload;
import java.util.EnumMap;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/** Shared rows for the journey page and the compact in-world journal shortcut. */
public final class FirstCraftList {
    private final EnumMap<FirstCraft, PanelButton> actions = new EnumMap<>(FirstCraft.class);
    private final int x, y, width, rowHeight;
    private FirstCraftProgress displayed;

    public FirstCraftList(int x, int y, int width, int height, Consumer<AbstractWidget> widgets) {
        this.x = x;
        this.y = y;
        this.width = width;
        rowHeight = Math.min(43, (height - 30) / FirstCraft.values().length);
        for (var task : FirstCraft.values()) {
            var button = new PanelButton(PanelButton.Style.ACTION, JADE, x + width - 60,
                    row(task) + (rowHeight - 20) / 2, 54, 20, Component.literal("追踪"), b -> act(task));
            button.setInk(true);
            actions.put(task, button);
            widgets.accept(button);
        }
        setVisible(false);
    }

    private int row(FirstCraft task) { return y + 30 + task.ordinal() * rowHeight; }

    private void act(FirstCraft task) {
        var current = ClientFirstCrafts.progress();
        if (current.paid(task)) return;
        var action = current.done(task) ? CLAIM : current.tracked() == task ? STOP : TRACK;
        PacketDistributor.sendToServer(new FirstCraftIntentPayload(task, action));
        if (action != CLAIM) Minecraft.getInstance().setScreen(null);
    }

    public void setVisible(boolean visible) {
        var current = ClientFirstCrafts.progress();
        var player = Minecraft.getInstance().player;
        actions.forEach((task, button) -> {
            button.visible = visible && !current.paid(task);
            button.active = player != null && !player.isSpectator();
            if (!current.equals(displayed)) {
                boolean tracked = current.tracked() == task;
                button.setSelected(tracked);
                button.setPrimary(current.done(task));
                button.setMessage(Component.literal(current.done(task) ? "领取奖励" : tracked ? "取消追踪" : "追踪"));
            }
        });
        displayed = current;
    }

    public void render(GuiGraphics g) {
        var font = PanelFonts.get();
        var current = ClientFirstCrafts.progress();
        int right = x + width;
        int gifts = x + Math.max(98, Math.round(width * .40f));
        boolean full = ClientFirstCrafts.inventoryFull();
        title(g, font, "入门任务", x + 4, y + 7, gifts - x - 8);
        text(g, font, full ? "背包空间不足" : "首次奖励", gifts, y + 10, right - gifts - 61, full ? RED : MUTED);
        g.fill(x, y + 28, right, y + 29, RULE);
        for (var task : FirstCraft.values()) {
            int top = row(task), center = top + rowHeight / 2;
            if (current.tracked() == task) {
                g.fill(x, top, right, top + rowHeight - 1, 0x317E9167);
                g.fill(x, top, x + 2, top + rowHeight - 1, JADE);
            }
            int size = width < 278 ? 18 : 24;
            MachineArt.item(g, task.product().getDefaultInstance(), x + 4, center - size / 2, size);
            int label = x + size + 10;
            text(g, font, task.title, label, center - 5, gifts - label - 3, INK);
            drawRewards(g, task, gifts, center, right - 63 - gifts);
            if (current.paid(task)) centered(g, font, "已领取", right - 60, center - 5, 54, false, MUTED);
            if (task != FirstCraft.TALISMAN)
                g.fill(x + 3, top + rowHeight - 1, right - 3, top + rowHeight, 0x65BCB89E);
        }
    }

    private void drawRewards(GuiGraphics g, FirstCraft task, int left, int center, int room) {
        int size = rowHeight < 36 ? 14 : 16;
        int line = size + 2;
        int top = center - size / 2 - (task.rewards().size() - 1) * line / 2;
        for (var reward : task.rewards()) {
            ItemStack stack = CommerceInventory.item(reward.item()).getDefaultInstance();
            MachineArt.item(g, stack, left, top, size);
            String count = "×" + reward.count();
            String name = stack.getHoverName().getString() + " " + count;
            var font = PanelFonts.get();
            text(g, font, font.width(book(name)) <= room - size - 3 ? name : count,
                    left + size + 3, top + (size - 10) / 2, room - size - 3, INK);
            top += line;
        }
    }
}
