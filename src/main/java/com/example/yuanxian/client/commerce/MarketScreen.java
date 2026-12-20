package com.example.yuanxian.client.commerce;

import com.example.yuanxian.client.workstation.MachineArt;
import com.example.yuanxian.client.workstation.MachineControl;
import com.example.yuanxian.client.workstation.WorkstationScreen;
import com.example.yuanxian.market.MarketMenu;
import com.example.yuanxian.sim.runtime.commerce.CommerceIntentPayload;
import com.example.yuanxian.spiritstone.SpiritStoneSources;
import com.example.yuanxian.spiritstone.SpiritStoneStorage;
import java.math.BigInteger;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

public final class MarketScreen extends WorkstationScreen<MarketMenu> {
    private static final int ROWS = 4;
    private final MachineControl[] goods = new MachineControl[ROWS];
    private Button previous, next, buy, less, more;
    private EditBox lots;
    private int selection, pending = -1, feedbackSequence = -1;
    private long feedbackUntil;

    public MarketScreen(MarketMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = MarketMenu.WIDTH;
        imageHeight = MarketMenu.HEIGHT;
    }

    private int page() { return selection / ROWS; }
    private int pages() { return (menu.offers().size() + ROWS - 1) / ROWS; }
    private MarketMenu.Offer offer() { return menu.offers().get(selection); }
    private int quantity() { return lots.getValue().isEmpty() ? 0 : Integer.parseInt(lots.getValue()); }

    @Override protected void init() {
        String amount = lots == null ? "1" : lots.getValue();
        super.init();
        for (int i = 0; i < ROWS; i++) {
            int row = i;
            goods[i] = addRenderableWidget(new MachineControl(leftPos + 7, topPos + 26 + i * 22, 127, 20,
                    MachineArt.Part.SLIP, Component.empty(), b -> select(page() * ROWS + row),
                    () -> row == selection % ROWS));
        }
        previous = control(MachineArt.Part.LEFT, 20, 116, 18, 17, Component.literal("上一页"), b -> select((page() - 1) * ROWS));
        next = control(MachineArt.Part.RIGHT, 103, 116, 18, 17, Component.literal("下一页"), b -> select((page() + 1) * ROWS));
        less = addRenderableWidget(Button.builder(Component.literal("−"), b -> adjust(-1)).bounds(leftPos + 147, topPos + 115, 18, 18).build());
        lots = new EditBox(font, leftPos + 168, topPos + 115, 39, 18, Component.literal("购买份数"));
        lots.setMaxLength(5);
        lots.setFilter(s -> s.isEmpty() || s.matches("[0-9]{1,5}") && Integer.parseInt(s) <= offer().maxLots());
        lots.setValue(amount);
        addRenderableWidget(lots);
        more = addRenderableWidget(Button.builder(Component.literal("+"), b -> adjust(1)).bounds(leftPos + 210, topPos + 115, 18, 18).build());
        buy = control(MachineArt.Part.SEAL, 234, 115, 59, 18, Component.literal("购买"), b -> purchase());
        updateRows();
    }

    private void select(int index) {
        if (index < 0 || index >= menu.offers().size() || index == selection) return;
        selection = index;
        lots.setValue("1");
        feedbackUntil = 0;
        updateRows();
    }

    private void updateRows() {
        for (int i = 0; i < ROWS; i++) {
            int index = page() * ROWS + i;
            goods[i].visible = index < menu.offers().size();
            if (!goods[i].visible) continue;
            var product = menu.offers().get(index).product();
            goods[i].item(() -> product);
            goods[i].setMessage(product.getHoverName().copy().append(product.getCount() == 1 ? "" : " ×" + product.getCount()));
            goods[i].setTooltip(null);
        }
        previous.visible = next.visible = pages() > 1;
        previous.active = page() > 0;
        next.active = page() + 1 < pages();
        lots.setTooltip(Tooltip.create(Component.literal("购买份数，每份 " + offer().product().getCount() + " 件")));
    }

    private void adjust(int delta) {
        lots.setValue(Integer.toString(Math.clamp(quantity() + delta, 1, offer().maxLots())));
    }

    private void purchase() {
        if (pending == menu.sequence() || !menu.getCarried().isEmpty() || quantity() < 1) return;
        pending = menu.sequence();
        PacketDistributor.sendToServer(new CommerceIntentPayload(menu.containerId, menu.token(), pending, selection, quantity()));
    }

    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        if (lots.isFocused() && key != 256) {
            if (key == 257 || key == 335) purchase();
            else lots.keyPressed(key, scan, modifiers);
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (x >= leftPos && x < leftPos + 140 && y >= topPos && y < topPos + workHeight() && vertical != 0) {
            select((page() + (vertical > 0 ? -1 : 1)) * ROWS);
            return true;
        }
        return super.mouseScrolled(x, y, horizontal, vertical);
    }

    @Override protected void renderStation(GuiGraphics g, float partial, int mx, int my) {
        casing(g, MachineArt.Face.PAPER);
        g.fill(leftPos + 139, topPos + 25, leftPos + 140, topPos + 135, 0x66766658);
        var sources = SpiritStoneSources.slots(minecraft.player, true);
        int x = leftPos + 148;
        int y = topPos + 27;
        g.drawString(font, "合计 " + offer().product().getCount() * quantity() + " 件", x, y, MachineArt.INK, false);
        g.drawString(font, "应付", x + 20, y + 13, MachineArt.MUTED, false);
        g.drawString(font, "持有", x + 84, y + 13, MachineArt.MUTED, false);
        for (int i = 0; i < offer().prices().size(); i++) {
            var price = offer().prices().get(i);
            int py = y + 24 + i * 19;
            var coin = SpiritStoneStorage.ordinary(price.coin());
            var balance = sources.stream().map(slot -> SpiritStoneStorage.count(slot.read().get(), coin))
                    .reduce(BigInteger.ZERO, BigInteger::add);
            var cost = price.total(quantity());
            g.renderItem(price.coin(), x, py);
            g.drawString(font, cost.toString(), x + 20, py + 4, MachineArt.INK, false);
            String value = balance.toString();
            if (font.width(value) > 59) value = font.plainSubstrByWidth(value, 48) + "…";
            g.drawString(font, value, x + 84, py + 4, balance.compareTo(cost) < 0 ? 0xff993622 : MachineArt.COPPER, false);
        }
    }

    @Override protected void renderLabels(GuiGraphics g, int mx, int my) {
        g.drawString(font, font.plainSubstrByWidth(title.getString(), 135), 9, 8, MachineArt.INK, false);
        if (pages() > 1) g.drawCenteredString(font, (page() + 1) + " / " + pages(), 70, 121, MachineArt.INK);
        if (feedbackSequence != menu.sequence()) {
            feedbackSequence = menu.sequence();
            feedbackUntil = net.minecraft.Util.getMillis() + 2400;
        }
        if (net.minecraft.Util.getMillis() < feedbackUntil) {
            String status = switch (menu.result()) {
                case FULL -> "背包装不下这批货物";
                case SHORT -> "所需品级的灵石不足";
                case CHANGED -> "物品已变化，请重新购买";
                case BOUGHT -> "已放入背包";
                default -> "";
            };
            g.drawString(font, status, 148, 8, MachineArt.COPPER, false);
        }
    }

    @Override public void render(GuiGraphics g, int mx, int my, float partial) {
        less.active = quantity() > 1;
        more.active = quantity() < offer().maxLots();
        buy.active = quantity() > 0 && menu.getCarried().isEmpty() && pending != menu.sequence();
        super.render(g, mx, my, partial);
        renderTooltip(g, mx, my);
        for (int i = 0; i < ROWS; i++) {
            if (goods[i].visible && goods[i].isHovered()) g.renderTooltip(font, menu.offers().get(page() * ROWS + i).product(), mx, my);
        }
        for (int i = 0; i < offer().prices().size(); i++) {
            int y = topPos + 51 + i * 19;
            if (mx >= leftPos + 148 && mx < leftPos + 164 && my >= y && my < y + 16) {
                g.renderTooltip(font, offer().prices().get(i).coin(), mx, my);
            }
        }
    }
}
