package com.example.yuanxian.client.forging;

import com.example.yuanxian.client.cultivation.ClientCultivationState;
import com.example.yuanxian.client.workstation.MachineArt;
import com.example.yuanxian.client.workstation.MachineArt.Face;
import com.example.yuanxian.client.workstation.MachineArt.Part;
import com.example.yuanxian.client.workstation.WorkstationScreen;
import com.example.yuanxian.forging.*;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.world.entity.player.Inventory;

/** The same private infusion batch, presented as a page in the workshop. */
public final class CopperInfusionScreen extends WorkstationScreen<CopperInfusionMenu> {
    private static final String KEY = "screen.yuanxian.infusion.";
    private static final Style BOOK = Style.EMPTY;
    private static final int INK = 0xFF353B32;
    private Button start;

    public CopperInfusionScreen(CopperInfusionMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = ForgingMenu.WIDTH;
        imageHeight = ForgingMenu.HEIGHT;
    }

    private static Component text(String key, Object... args) {
        return Component.translatable(KEY + key, args).withStyle(BOOK);
    }

    private void send(int action) {
        if (minecraft != null && minecraft.gameMode != null)
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action);
    }

    @Override
    protected void init() {
        super.init();
        control(Part.BACK, 204, 4, 88, 17, text("back"), b -> send(CopperInfusionMenu.BACK));
        start =
                control(
                        Part.COIL,
                        131,
                        40,
                        50,
                        43,
                        text("start"),
                        b ->
                                send(
                                        menu.running()
                                                ? CopperInfusionMenu.PAUSE
                                                : CopperInfusionMenu.START));
    }

    @Override
    protected void renderStation(GuiGraphics g, float delta, int mx, int my) {
        int x = leftPos, y = topPos;
        casing(g, Face.BRONZE);
        MachineArt.bevel(
                g, x + 102, y + 62, 96, 5, MachineArt.WELL, MachineArt.LIGHT, MachineArt.EDGE);
        var state =
                com.example.yuanxian.block.ModBlocks.FORGING_TABLE
                        .get()
                        .defaultBlockState()
                        .setValue(
                                net.minecraft.world.level.block.state.properties
                                        .BlockStateProperties.LIT,
                                menu.running());
        StationPanel.station(g, x + 12, y + 44, 64, 69, state, delta);
        sockets(g);
        MachineArt.trough(
                g,
                x + 100,
                y + 86,
                115,
                6,
                menu.paidQi(),
                InfusionRules.get().qiPerIngot(),
                MachineArt.HEAT);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        g.drawString(font, title, 10, 8, INK, false);
        g.drawString(font, text("batch", InfusionRules.get().maxBatch()), 16, 31, INK, false);
        long power = ClientCultivationState.latest().map(p -> p.currentSpiritualPower()).orElse(0L);
        g.drawString(font, text("power", power), 101, 28, INK, false);
        int remaining =
                Math.max(0, InfusionRules.get().qiPerIngot() - menu.paidQi()) * menu.count();
        var remainingText = text("remaining", remaining);
        g.drawString(font, remainingText, 156 - font.width(remainingText) / 2, 101, INK, false);
        var status = text("status." + menu.status());
        g.drawString(font, status, 156 - font.width(status) / 2, 121, INK, false);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float delta) {
        start.active = menu.ready() || menu.running();
        start.setMessage(text(menu.running() ? "pause" : "start"));
        super.render(g, mx, my, delta);
        renderTooltip(g, mx, my);
    }
}
