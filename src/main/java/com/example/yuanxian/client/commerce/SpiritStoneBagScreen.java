package com.example.yuanxian.client.commerce;

import com.example.yuanxian.client.workstation.MachineArt;
import com.example.yuanxian.client.workstation.WorkstationScreen;
import com.example.yuanxian.spiritstone.OpenSpiritStoneBag;
import com.example.yuanxian.spiritstone.SpiritStoneBagMenu;
import com.example.yuanxian.spiritstone.SpiritStoneSources;
import com.example.yuanxian.spiritstone.SpiritStoneStorage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.network.PacketDistributor;

public final class SpiritStoneBagScreen extends WorkstationScreen<SpiritStoneBagMenu> {
    private final Button[] take = new Button[SpiritStoneBagMenu.ROWS * 2];
    private Button previous, next, auto;

    public SpiritStoneBagScreen(SpiritStoneBagMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = SpiritStoneBagMenu.WIDTH;
        imageHeight = SpiritStoneBagMenu.HEIGHT;
    }

    @EventBusSubscriber(modid = "yuanxian", value = Dist.CLIENT)
    public static final class Input {
        @SubscribeEvent public static void click(ScreenEvent.MouseButtonPressed.Pre event) {
            if (event.getButton() != 1 || Screen.hasShiftDown()
                    || !(event.getScreen() instanceof AbstractContainerScreen<?> screen)
                    || screen instanceof SpiritStoneBagScreen || !screen.getMenu().getCarried().isEmpty()) return;
            var slot = screen.getSlotUnderMouse();
            var player = Minecraft.getInstance().player;
            if (player == null || player.isSpectator() || slot == null || !slot.isActive()
                    || !SpiritStoneStorage.isBag(slot.getItem())) return;
            // Chest slots and creative catalogue copies are not a player's payment sources.
            for (var source : SpiritStoneSources.slots(player, true)) {
                if (source.read().get() == slot.getItem()) {
                    event.setCanceled(true);
                    PacketDistributor.sendToServer(new OpenSpiritStoneBag(player.containerMenu.containerId, source.key()));
                    return;
                }
            }
        }
    }

    @Override protected void init() {
        super.init();
        previous = control(MachineArt.Part.LEFT, 84, 3, 17, 17, Component.literal("上一页"), b -> send(SpiritStoneBagMenu.PREVIOUS));
        next = control(MachineArt.Part.RIGHT, 136, 3, 17, 17, Component.literal("下一页"), b -> send(SpiritStoneBagMenu.NEXT));
        auto = control(MachineArt.Part.LEVER, 164, 3, 89, 17, Component.empty(), b -> send(SpiritStoneBagMenu.TOGGLE));
        for (int i = 0; i < take.length; i++) {
            int action = SpiritStoneBagMenu.TAKE + i;
            boolean stack = i % 2 == 1;
            take[i] = control(MachineArt.Part.SLIP, stack ? 195 : 144, 27 + i / 2 * 22, stack ? 58 : 48, 18,
                    Component.literal(stack ? "取一叠" : "取 1"), b -> send(action));
            take[i].setTooltip(Tooltip.create(Component.literal("取出后暂停此袋的自动收纳")));
        }
        update();
    }

    private void send(int action) {
        if (minecraft.gameMode != null && menu.getCarried().isEmpty()) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, menu.button(action));
        }
    }

    private void update() {
        var bag = menu.bag();
        int size = SpiritStoneStorage.entries(bag).size();
        int pages = SpiritStoneBagMenu.pages(size);
        boolean ready = menu.getCarried().isEmpty();
        previous.visible = next.visible = pages > 1;
        previous.active = ready && menu.page() > 0;
        next.active = ready && menu.page() + 1 < pages;
        auto.active = ready;
        auto.setMessage(Component.literal(SpiritStoneStorage.autoCollect(bag) ? "收纳：开启" : "收纳：暂停"));
        for (int i = 0; i < take.length; i++) {
            take[i].visible = menu.page() * SpiritStoneBagMenu.ROWS + i / 2 < size;
            take[i].active = ready;
        }
    }

    @Override protected void renderStation(GuiGraphics g, float partial, int mx, int my) {
        casing(g, MachineArt.Face.PAPER);
        var entries = SpiritStoneStorage.entries(menu.bag());
        for (int row = 0; row < SpiritStoneBagMenu.ROWS; row++) {
            int index = menu.page() * SpiritStoneBagMenu.ROWS + row;
            if (index >= entries.size()) break;
            var entry = entries.get(index);
            int y = topPos + 27 + 22 * row;
            var item = entry.item();
            g.renderItem(item, leftPos + 9, y + 1);
            g.drawString(font, font.plainSubstrByWidth(item.getHoverName().getString(), 109), leftPos + 30, y, MachineArt.INK, false);
            String count = entry.quantity().toString();
            if (font.width(count) > 109) count = font.plainSubstrByWidth(count, 98) + "…";
            g.drawString(font, count, leftPos + 30, y + 10, MachineArt.COPPER, false);
        }
    }

    @Override protected void renderLabels(GuiGraphics g, int mx, int my) {
        var entries = SpiritStoneStorage.entries(menu.bag());
        g.drawString(font, font.plainSubstrByWidth(title.getString(), previous.visible ? 72 : 148), 9, 8, MachineArt.INK, false);
        if (previous.visible) g.drawCenteredString(font, (menu.page() + 1) + "/" + SpiritStoneBagMenu.pages(entries.size()), 118, 8, MachineArt.INK);
        if (entries.isEmpty()) g.drawCenteredString(font, "袋中暂无灵石", imageWidth / 2, 56, MachineArt.MUTED);
        String error = switch (menu.result()) {
            case FULL -> "背包空间不足";
            case CHANGED -> "物品已变化，请重新取出";
            default -> "";
        };
        if (!error.isEmpty()) g.drawString(font, error, 9, 93, 0xff993622, false);
    }

    @Override public void render(GuiGraphics g, int mx, int my, float partial) {
        update();
        super.render(g, mx, my, partial);
        renderTooltip(g, mx, my);
        int row = (my - topPos - 27) / 22;
        if (mx < leftPos + 8 || mx >= leftPos + 141 || my < topPos + 27 || row >= SpiritStoneBagMenu.ROWS) return;
        var entries = SpiritStoneStorage.entries(menu.bag());
        int index = menu.page() * SpiritStoneBagMenu.ROWS + row;
        if (index < entries.size()) {
            var entry = entries.get(index);
            if (mx < leftPos + 28) g.renderTooltip(font, entry.item(), mx, my);
            else g.renderTooltip(font, entry.item().getHoverName().copy().append(" × " + entry.quantity()), mx, my);
        }
    }
}
