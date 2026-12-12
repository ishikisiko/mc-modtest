package com.example.yuanxian.client.landmark;

import com.example.yuanxian.aptitude.AptitudeRuntime;
import com.example.yuanxian.client.cultivation.panel.CultivationInkTheme;
import com.example.yuanxian.client.cultivation.panel.InkPanelTheme;
import com.example.yuanxian.client.cultivation.panel.PanelButton;
import com.example.yuanxian.client.cultivation.panel.PanelFonts;
import com.example.yuanxian.worldplan.landmark.ArmillarySelection;
import com.example.yuanxian.worldplan.landmark.ArmillaryTransfer;
import com.example.yuanxian.worldplan.landmark.LandmarkMenu;
import com.example.yuanxian.worldplan.landmark.LandmarkProblem;
import com.example.yuanxian.worldplan.landmark.LandmarkRules;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

final class ArmillaryScreen extends AbstractContainerScreen<LandmarkMenu> {
    private final PanelButton[] sources = new PanelButton[ArmillaryTransfer.IDS.size()];
    private final PanelButton[] targets = new PanelButton[sources.length];
    private PanelButton downTen, down, up, upTen, all, confirm;

    ArmillaryScreen(LandmarkMenu menu, Inventory inventory, Component title) {
        super(menu,inventory,title);
        imageWidth = 300;
        imageHeight = 232;
    }

    @Override protected void init() {
        super.init();
        for (int i = 0; i < sources.length; i++) {
            int y = 37 + i * 16 + (i >= ArmillaryTransfer.ELEMENTS ? 3 : 0);
            sources[i] = button(10,y,137,"",ArmillarySelection.FROM+i);
            targets[i] = button(153,y,137,"",ArmillarySelection.TO+i);
        }
        downTen = button(10,174,31,"−10",ArmillarySelection.MINUS_TEN);
        down = button(43,174,25,"−1",ArmillarySelection.MINUS);
        up = button(131,174,25,"+1",ArmillarySelection.PLUS);
        upTen = button(158,174,31,"+10",ArmillarySelection.PLUS_TEN);
        all = button(191,174,34,"全部",ArmillarySelection.ALL);
        confirm = button(228,174,62,"转移",LandmarkMenu.SUBMIT);
        confirm.setPrimary(true);
        update();
    }

    private PanelButton button(int x, int y, int width, String label, int action) {
        var button = new PanelButton(PanelButton.Style.ACTION,InkPanelTheme.JADE,leftPos+x,topPos+y,width,15,
                Component.literal(label), b -> {
                    if (minecraft != null && minecraft.gameMode != null)
                        minecraft.gameMode.handleInventoryButtonClick(menu.containerId,action);
                });
        button.setInk(true);
        return addRenderableWidget(button);
    }

    @Override protected void containerTick() {
        super.containerTick();
        update();
    }

    private void update() {
        var state = menu.selection();
        for (int i = 0; i < sources.length; i++) {
            String name = AptitudeRuntime.name(ArmillaryTransfer.IDS.get(i));
            sources[i].setMessage(Component.literal(name+"   "+state.trained(i)+" / "+state.score(i)));
            sources[i].setSelected(state.source() == i);
            sources[i].active = state.trained(i) > 0;
            targets[i].setMessage(Component.literal(name+"   "+state.score(i)));
            targets[i].setSelected(state.target() == i);
            targets[i].active = ArmillaryTransfer.pair(state.source(),i);
        }
        down.active = downTen.active = state.amount() > 1;
        up.active = upTen.active = all.active = state.amount() < state.limit();
        confirm.active = state.amount() > 0 && state.amount() <= state.limit();
    }

    @Override protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        var ink = PanelFonts.get();
        var state = menu.selection();
        CultivationInkTheme.paper(g,leftPos,topPos,imageWidth,imageHeight);
        CultivationInkTheme.title(g,ink,title.getString(),leftPos+10,topPos+9,220);
        g.fill(leftPos+10,topPos+22,leftPos+290,topPos+23,InkPanelTheme.DIVIDER);
        g.drawString(ink,"转出    可转 / 当前",leftPos+12,topPos+26,InkPanelTheme.MUTED,false);
        g.drawString(ink,"转入    当前",leftPos+155,topPos+26,InkPanelTheme.MUTED,false);
        String amount = Integer.toString(state.amount());
        g.drawString(ink,amount,leftPos+99-ink.width(amount)/2,topPos+177,InkPanelTheme.TEXT,false);
        if (confirm.active) {
            int a = state.source(), b = state.target();
            String result = AptitudeRuntime.name(ArmillaryTransfer.IDS.get(a))+" "+(state.score(a)-state.amount())
                    +"      "+AptitudeRuntime.name(ArmillaryTransfer.IDS.get(b))+" "+(state.score(b)+state.amount());
            g.drawString(ink,"转移后   "+result,leftPos+12,topPos+196,InkPanelTheme.JADE,false);
            g.drawString(ink,"下品灵石 × "+LandmarkRules.INSTANCE.transferCost(state.amount()),
                    leftPos+12,topPos+211,InkPanelTheme.MUTED,false);
        } else {
            g.drawString(ink,state.trained(state.source()) == 0 ? "只有培养获得的点数可以转出。" : "目标资质已满。",
                    leftPos+12,topPos+196,InkPanelTheme.MUTED,false);
        }
        if (menu.problem() != LandmarkProblem.NONE)
            g.drawString(ink,menu.problem().message,leftPos+151,topPos+211,InkPanelTheme.RED,false);
    }

    @Override protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {}
}
