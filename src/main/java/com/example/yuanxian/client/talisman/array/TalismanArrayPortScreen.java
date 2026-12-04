package com.example.yuanxian.client.talisman.array;

import com.example.yuanxian.client.cultivation.panel.CultivationInkTheme;
import com.example.yuanxian.talisman.array.TalismanArrayContent;
import com.example.yuanxian.talisman.array.TalismanArrayLayout;
import com.example.yuanxian.talisman.array.TalismanArrayPortMenu;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

final class TalismanArrayPortScreen extends AbstractContainerScreen<TalismanArrayPortMenu> {
    private final ItemStack port =
            new ItemStack(TalismanArrayContent.part(TalismanArrayLayout.Part.PORT));
    private TalismanArrayButton direction, route;

    TalismanArrayPortScreen(TalismanArrayPortMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 177;
        imageHeight = 70;
    }

    @Override
    protected void init() {
        super.init();
        direction =
                addRenderableWidget(
                        new TalismanArrayButton(
                                leftPos + 14,
                                topPos + 25,
                                76,
                                32,
                                () -> send(0),
                                (g, x, y, h) -> {
                                    TalismanArrayLook.item(g, port, x + 1, y - 1, 1.8f);
                                    boolean output = menu.value(0) != 0;
                                    CultivationInkTheme.text(
                                            g,
                                            font,
                                            output ? "→" : "←",
                                            x + 34,
                                            y + 4,
                                            20,
                                            h ? 0xFF95432D : 0xFF49443E);
                                    CultivationInkTheme.text(
                                            g,
                                            font,
                                            output ? "出料" : "进料",
                                            x + 31,
                                            y + 19,
                                            33,
                                            0xFF463C34);
                                    if (h)
                                        TalismanArrayLook.corner(
                                                g, x, y, 30, 29, TalismanArrayLook.SEAL);
                                }));
        route =
                addRenderableWidget(
                        new TalismanArrayButton(
                                leftPos + 101,
                                topPos + 28,
                                59,
                                24,
                                () -> send(1),
                                (g, x, y, h) -> {
                                    TalismanArrayLook.wheel(g, x + 1, y + 6, h);
                                    String label =
                                            menu.value(1) == 0 ? "通用出口" : "出料 " + menu.value(1);
                                    CultivationInkTheme.text(
                                            g, font, label, x + 12, y + 7, 48, 0xFF493E33);
                                }));
    }

    private void send(int id) {
        if (minecraft != null && minecraft.gameMode != null)
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float delta) {
        boolean output = menu.value(0) != 0;
        direction.describe(output ? "切换为进料口" : "切换为出料口");
        route.visible = output && menu.value(2) == 3;
        route.describe("调节出料路");
        super.render(g, mx, my, delta);
    }

    @Override
    protected void renderBg(GuiGraphics g, float delta, int mx, int my) {
        TalismanArrayLook.bevel(
                g, leftPos, topPos, imageWidth, imageHeight, 0xFFB9B5AC, 0xFFE0DBCD, 0xFF515052);
        g.fill(leftPos + 7, topPos + 20, leftPos + imageWidth - 7, topPos + 21, 0xFF8E8981);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        CultivationInkTheme.text(g, font, "拓符物料口", 10, 7, 75, 0xFF302B29);
        if (menu.value(2) == 0)
            CultivationInkTheme.text(g, font, "请装在外露基石上，端口朝外", 12, 57, 153, 0xFF87432D);
    }
}
