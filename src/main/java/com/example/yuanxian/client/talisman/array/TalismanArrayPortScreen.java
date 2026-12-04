package com.example.yuanxian.client.talisman.array;

import com.example.yuanxian.client.cultivation.panel.CultivationInkTheme;
import com.example.yuanxian.talisman.array.TalismanArrayPortMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

final class TalismanArrayPortScreen extends AbstractContainerScreen<TalismanArrayPortMenu> {
    private Button mode, route;

    TalismanArrayPortScreen(TalismanArrayPortMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 204;
        imageHeight = 54;
    }

    @Override protected void init() {
        super.init();
        mode = addRenderableWidget(new TalismanArrayButton(TalismanArrayButton.Kind.SETTING, leftPos + 12, topPos + 27, 84, 19, "", () -> send(0)));
        route = addRenderableWidget(new TalismanArrayButton(TalismanArrayButton.Kind.SETTING, leftPos + 104, topPos + 27, 87, 19, "", () -> send(1)));
    }

    private void send(int id) {
        if (minecraft != null && minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
    }

    @Override public void render(GuiGraphics g, int mx, int my, float delta) {
        boolean output = menu.value(0) != 0;
        mode.setMessage(CultivationInkTheme.book(output ? "出料口" : "进料口"));
        route.setMessage(CultivationInkTheme.book(menu.value(1) == 0 ? "通用出口" : "出料路 " + menu.value(1)));
        route.visible = output;
        route.active = output && menu.value(2) == 3;
        super.render(g, mx, my, delta);
    }

    @Override protected void renderBg(GuiGraphics g, float delta, int mx, int my) {
        TalismanArrayPaper.sheet(g, leftPos, topPos, imageWidth, imageHeight);
        g.fill(leftPos + 10, topPos + 22, leftPos + imageWidth - 10, topPos + 23, TalismanArrayPaper.RULE);
    }

    @Override protected void renderLabels(GuiGraphics g, int mx, int my) {
        CultivationInkTheme.text(g, font, "拓符物料口", 12, 9, 55, TalismanArrayPaper.INK);
        if (menu.value(2) == 0)
            CultivationInkTheme.text(g, font, "请装在外露基石上，端口朝外", 73, 9, 121, TalismanArrayPaper.SEAL);
    }
}
