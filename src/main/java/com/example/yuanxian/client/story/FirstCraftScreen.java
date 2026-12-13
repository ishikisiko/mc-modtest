package com.example.yuanxian.client.story;

import com.example.yuanxian.client.cultivation.panel.CultivationInkTheme;
import com.example.yuanxian.client.cultivation.panel.PanelButton;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Compact list for the journal shortcut or while another journey occupies the panel. */
public final class FirstCraftScreen extends Screen {
    private final Screen parent;
    private StoryLayout.Rect panel;
    private FirstCraftList tasks;

    private FirstCraftScreen(Screen parent) {
        super(Component.literal("入门任务"));
        this.parent = parent;
    }

    public static void open(Screen parent) {
        Minecraft.getInstance().setScreen(new FirstCraftScreen(parent));
    }

    @Override protected void init() {
        int w = Math.min(356, width - 20);
        panel = new StoryLayout.Rect((width - w) / 2, (height - 176) / 2, w, 176);
        var exit = new PanelButton(PanelButton.Style.ACTION, CultivationInkTheme.JADE,
                panel.right() - 66, panel.y() + 10, 54, 18, Component.literal("返回游戏"), b -> minecraft.setScreen(null));
        exit.setInk(true);
        addRenderableWidget(exit);
        tasks = new FirstCraftList(panel.x() + 9, panel.y() + 6, w - 18, 159, this::addRenderableWidget);
        tasks.setVisible(true);
    }

    @Override public void tick() {
        if (minecraft.player == null || !minecraft.player.isAlive()) minecraft.setScreen(null);
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() { minecraft.setScreen(parent); }
    @Override public boolean keyPressed(int key, int scan, int mods) {
        if (!StoryClient.JOURNAL.matches(key, scan)) return super.keyPressed(key, scan, mods);
        minecraft.setScreen(null);
        return true;
    }

    @Override public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
        g.fill(0, 0, width, height, 0x650C1712);
        CultivationInkTheme.paper(g, panel.x(), panel.y(), panel.width(), panel.height());
        tasks.setVisible(true);
        tasks.render(g);
    }
}
