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
        imageHeight = 84;
    }

    @Override protected void init() {
        super.init();
        mode = addRenderableWidget(new TalismanArrayButton(TalismanArrayButton.Kind.SETTING, leftPos + 12, topPos + 52, 84, 19, "", () -> send(0)));
        route = addRenderableWidget(new TalismanArrayButton(TalismanArrayButton.Kind.SETTING, leftPos + 104, topPos + 52, 87, 19, "", () -> send(1)));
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
        g.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, TalismanArrayButton.PAPER);
        g.renderOutline(leftPos, topPos, imageWidth, imageHeight, TalismanArrayButton.SIDEBAR);
        g.fill(leftPos + 1, topPos + 1, leftPos + imageWidth - 1, topPos + 26, TalismanArrayButton.SIDEBAR);
    }

    @Override protected void renderLabels(GuiGraphics g, int mx, int my) {
        CultivationInkTheme.text(g, font, "拓符物料口", 12, 11, 180, 0xFFE6DDC1);
        CultivationInkTheme.text(g, font, menu.value(2) == 0 ? "请装在拓符阵外露的基石位并朝外"
                : "管线或漏斗接到物料口的外侧", 12, 33, 180, TalismanArrayButton.MUTED);
    }
}
