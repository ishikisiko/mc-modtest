package com.example.yuanxian.client.machine;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.client.workstation.MachineArt;
import com.example.yuanxian.client.workstation.WorkstationScreen;
import com.example.yuanxian.machine.ChamberContent;
import com.example.yuanxian.machine.ChamberEntity;
import com.example.yuanxian.machine.ChamberMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = YuanxianMod.MOD_ID, value = Dist.CLIENT)
public final class ChamberScreen extends WorkstationScreen<ChamberMenu> {
    private final Button[] choices = new Button[3];
    private Button route, back;

    public ChamberScreen(ChamberMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = ChamberMenu.WIDTH;
        imageHeight = ChamberMenu.HEIGHT;
    }

    @SubscribeEvent public static void screens(RegisterMenuScreensEvent event) {
        event.register(ChamberContent.MENU.get(), ChamberScreen::new);
    }

    private void send(int button) {
        if (minecraft != null && minecraft.gameMode != null)
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
    }

    @Override protected void init() {
        super.init();
        for (int i = 0; i < choices.length; i++) {
            final int mode = i;
            choices[i] = control(MachineArt.Part.SLIP, 10 + i * 52, 21, 49, 17,
                    Component.literal(ChamberEntity.Mode.values()[i].label), button -> send(mode));
        }
        route = control(MachineArt.Part.WHEEL, 12, 95, 104, 17, Component.empty(), button -> send(ChamberMenu.ROUTE));
        back = control(MachineArt.Part.BACK, 143, 3, 21, 16, Component.literal("主控"), button -> send(ChamberMenu.BACK));
        back.setTooltip(Tooltip.create(Component.literal("返回多方块主控")));
        refresh();
    }

    private void refresh() {
        for (int i = 0; i < choices.length; i++) choices[i].active = i != menu.mode().ordinal();
        choices[2].setMessage(Component.literal(menu.forge() ? "蕴灵舱" : "供灵舱"));
        choices[2].setTooltip(Tooltip.create(Component.literal("先取出灵石，再切换舱室用途。")));
        route.visible = menu.mode() == ChamberEntity.Mode.OUTPUT && menu.routes() > 0;
        if (route.visible) route.setMessage(Component.literal(menu.route() == 0 ? "总口" : "第 " + menu.route() + " 路"));
        back.visible = menu.canReturn();
    }

    @Override protected void containerTick() {
        super.containerTick();
        refresh();
    }

    @Override protected void renderStation(GuiGraphics g, float delta, int mx, int my) {
        casing(g, MachineArt.Face.IRON);
        sockets(g);
    }

    @Override protected void renderLabels(GuiGraphics g, int mx, int my) {
        g.drawString(font, title, 10, 8, MachineArt.INK, false);
        if (menu.mode() == ChamberEntity.Mode.SPIRIT) {
            for (int i = 0; i < ChamberMenu.GRADES.length; i++)
                g.drawString(font, ChamberMenu.GRADES[i] + "灵石", 43, 47 + i * 22, MachineArt.INK, false);
        } else if (!menu.connected()) {
            g.drawString(font, "等待机体成型", 23, 60, MachineArt.MUTED, false);
        }
    }

    @Override public void render(GuiGraphics g, int x, int y, float delta) {
        super.render(g, x, y, delta);
        renderTooltip(g, x, y);
    }
}
