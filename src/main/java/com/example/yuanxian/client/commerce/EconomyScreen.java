package com.example.yuanxian.client.commerce;

import com.example.yuanxian.sim.runtime.economy.EconomyIntentPayload;
import com.example.yuanxian.sim.commerce.SupplyRules;
import com.example.yuanxian.sim.runtime.economy.EconomyMenu;
import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/** 琳琅阁与江湖榜的中文界面，显示服务器冻结的报价和奖励。 */
public final class EconomyScreen extends AbstractContainerScreen<EconomyMenu> {
    private final List<Button> actions = new ArrayList<>();
    private Button previous, next;
    private EditBox quantity;
    private List<Integer> displayRows = List.of();
    private int previousMarket = -1, nextMarket = -1;
    private int page, pending = -1;
    private static final int ROWS = 3;
    public EconomyScreen(EconomyMenu menu, Inventory inventory, Component title) { super(menu, inventory, title); imageWidth = 340; imageHeight = 230; }
    @Override protected void init() {
        super.init(); actions.clear();
        var visible = new ArrayList<Integer>();
        int tabX = 10;
        for (int i = 0; i < menu.rows.size(); i++) {
            var row = menu.rows.get(i);
            if (!row.id().startsWith("nav/") || row.count() > 0) {
                visible.add(i);
                continue;
            }
            if (row.name().equals("上一页")) { previousMarket = i; continue; }
            if (row.name().equals("下一页")) { nextMarket = i; continue; }
            final int index = i;
            int width = font.width(row.name()) + 18;
            var tab = addRenderableWidget(Button.builder(Component.literal(row.name()), b -> sendIndex(index))
                    .bounds(leftPos + tabX, topPos + 23, width, 18).build());
            String target = row.id().substring(4);
            tab.active = !menu.marketView.equals(target) && !(target.endsWith("/0")
                    && menu.marketView.startsWith(target.substring(0, target.length()-1)));
            tabX += width + 4;
        }
        displayRows = List.copyOf(visible);
        if (menu.marketView.equals("procure")) {
            quantity = new EditBox(font, leftPos + 284, topPos + 23, 45, 18, Component.literal("交付数量"));
            quantity.setMaxLength(2);
            quantity.setFilter(input -> input.matches("[0-9]{0,2}"));
            quantity.setValue("1");
            quantity.setTooltip(Tooltip.create(Component.literal("每次交付的件数")));
            addRenderableWidget(quantity);
        }
        for (int i = 0; i < ROWS; i++) { final int row = i; actions.add(addRenderableWidget(Button.builder(Component.empty(), b -> send(row)).bounds(leftPos + 267, topPos + 54 + i * 43, 62, 20).build())); }
        previous = addRenderableWidget(Button.builder(Component.literal("上一页"), b -> { if (previousMarket >= 0) sendIndex(previousMarket); else { page--; update(); } }).bounds(leftPos + 170, topPos + 192, 55, 18).build());
        next = addRenderableWidget(Button.builder(Component.literal("下一页"), b -> { if (nextMarket >= 0) sendIndex(nextMarket); else { page++; update(); } }).bounds(leftPos + 275, topPos + 192, 55, 18).build());
        addRenderableWidget(Button.builder(Component.literal("关闭"), b -> onClose()).bounds(leftPos + 10, topPos + 192, 55, 18).build());
        update();
    }
    private void send(int row) {
        int index = page * ROWS + row;
        if (index < visibleRows()) sendIndex(displayRows.get(index));
    }
    private void sendIndex(int index) {
        if (index >= menu.rows.size() || pending == menu.sequence()) return;
        pending = menu.sequence();
        PacketDistributor.sendToServer(new EconomyIntentPayload(menu.containerId, menu.token, pending, index, menu.rows.get(index).id().startsWith("proc/") ? quantity() : 0));
        update();
    }
    private int quantity() {
        return quantity == null || quantity.getValue().isEmpty() ? 0 : Integer.parseInt(quantity.getValue());
    }
    private int visibleRows() { return displayRows.size(); }
    private boolean locked(EconomyMenu.Row row) { return row.requiredTier() > menu.supplyTier(); }
    private String action(EconomyMenu.Row row) {
        if (locked(row)) return "未解锁";
        if (row.id().startsWith("nav/")) return "查看";
        if (row.id().startsWith("book/")) return "下单";
        if (row.id().startsWith("claim/")) return "领书";
        if (row.id().equals("cancel")) return "取消";
        if (row.id().startsWith("proc/")) return row.count() == 0 ? "已限额" : "交付";
        if (row.id().equals("barter")) return row.count() == 0 ? "已限购" : "换取";
        if (row.id().startsWith("shelf/")) return row.count() == 0 ? "已限购" : menu.ownSect() ? "兑换" : "购买";
        if (row.id().startsWith("guest/")) return "换取";
        if (menu.townStore()) return "购买";
        if (row.id().startsWith("expedition/")) return "办理远征";
        return menu.activeTask() ? "交付事务" : "接取事务";
    }
    private void update() {
        page = Math.clamp(page, 0, Math.max(0, (visibleRows() - 1) / ROWS));
        for (int i = 0; i < actions.size(); i++) {
            int index = page * ROWS + i; var button = actions.get(i); button.visible = index < visibleRows(); if (!button.visible) continue;
            int rowIndex = displayRows.get(index);
            var row = menu.rows.get(rowIndex);
            String id = row.id();
            button.visible = !id.equals("info");
            button.setMessage(Component.literal(action(row)));
            boolean available;
            if (id.startsWith("proc/")) available = quantity() > 0 && quantity() <= row.count();
            else if (id.startsWith("shelf/")) available = row.count() > 0 && menu.standing() >= 0
                    && (!menu.ownSect() || menu.contribution() >= row.cost());
            else if (id.equals("barter")) available = row.count() > 0 && menu.standing() >= 0;
            else if (id.startsWith("guest/")) available = row.count() > 0;
            else if (menu.townStore() || id.startsWith("expedition/")) available = true;
            else available = menu.activeTask() ? menu.activeRow() == rowIndex : menu.canAccept();
            button.active = pending != menu.sequence() && !locked(row) && available;
            if (!row.detail().isEmpty()) button.setTooltip(Tooltip.create(Component.literal(row.detail())));
            else button.setTooltip(null);
        }
        if (previous != null) { previous.active = previousMarket >= 0 || page > 0; next.active = nextMarket >= 0 || (page + 1) * ROWS < visibleRows(); }
    }
    @Override protected void renderBg(GuiGraphics g, float delta, int mx, int my) {
        int x = leftPos, y = topPos; g.fill(x - 1, y - 1, x + imageWidth + 1, y + imageHeight + 1, 0xFF8C7850); g.fill(x, y, x + imageWidth, y + imageHeight, 0xFF242C28);
        for (int i = 0; i < ROWS; i++) {
            int index = page * ROWS + i; if (index >= visibleRows()) break; var row = menu.rows.get(displayRows.get(index)); int yy = y + 47 + i * 43;
            g.fill(x + 7, yy - 2, x + imageWidth - 7, yy + 38, 0xFF333F37);
            if (!row.item().equals("minecraft:air")) { var stack = new ItemStack(com.example.yuanxian.sim.runtime.commerce.CommerceInventory.item(row.item())); if (row.quality() > 1) stack.set(com.example.yuanxian.item.ModDataComponents.PILL_QUALITY.get(), row.quality()); g.renderItem(stack, x + 11, yy + 3); }
            String name = row.name();
            g.drawString(font, font.plainSubstrByWidth(name, 228), x + 32, yy + 1, locked(row) ? 0xFF9C9D8C : 0xFFE2D3A8, false);
            int split = row.detail().indexOf(" 奖励：");
            String detail = split < 0 ? row.detail() : row.detail().substring(0, split);
            if (!menu.linlang && menu.activeRow() == index) detail = "进度 " + menu.progress() + "/" + row.count() + "；" + detail;
            g.drawString(font, font.plainSubstrByWidth(detail, 228), x + 32, yy + 13, 0xFFCCDEBF, false);
            if (split >= 0) g.drawString(font, font.plainSubstrByWidth(row.detail().substring(split + 1), 228), x + 32, yy + 25, 0xFFE2D3A8, false);
            if (menu.townStore() && locked(row)) {
                g.drawString(font, "需 " + SupplyRules.townLabel(row.requiredTier()), x + 32, yy + 25, 0xFFE2D3A8, false);
            } else if (row.cost() > 0) {
                String currency = menu.sectSupply() && menu.ownSect() ? " 宗门贡献" : " 下品灵石";
                g.drawString(font, row.cost() + currency, x + 32, yy + 25, 0xFFE2D3A8, false);
            }
        }
    }
    @Override protected void renderLabels(GuiGraphics g, int mx, int my) {
        if (menu.townStore() || menu.sectSupply()) {
            String label = menu.townStore() ? "商行 " + SupplyRules.townLabel(menu.supplyTier())
                    : menu.sectSupplyLabel() + "    交情 " + menu.standing()
                        + (menu.ownSect() ? "    贡献 " + menu.contribution() : "");
            int right = 330 - font.width(label);
            g.drawString(font, font.plainSubstrByWidth(title.getString(), Math.max(0, right - 18)), 10, 9, 0xFFE2D3A8, false);
            g.drawString(font, label, right, 9, 0xFFCCDEBF, false);
        } else {
            g.drawString(font, font.plainSubstrByWidth(title.getString(), 320), 10, 9, 0xFFE2D3A8, false);
            g.drawString(font, "宗门贡献 " + menu.contribution() + "    江湖声望 " + menu.reputation(),
                    10, 27, 0xFFCCDEBF, false);
        }
        if (visibleRows() == 0) g.drawString(font, "当前没有可办理的项目", 10, 58, 0xFFCCDEBF, false);
        if (!menu.status().equals("ok")) {
            String supplyStatus = EconomyMenu.supplyStatus(menu.status());
            var status = supplyStatus.isEmpty() ? Component.translatable("screen.yuanxian.economy.status." + menu.status())
                    : Component.literal(supplyStatus);
            g.drawString(font, status, 10, 181, 0xFFE2D3A8, false);
        }
        if (previousMarket < 0 && nextMarket < 0 && visibleRows() > ROWS)
            g.drawString(font, (page + 1) + "/" + ((visibleRows() + ROWS - 1) / ROWS), 237, 197, 0xFFCCDEBF, false);
    }
    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        if (quantity != null && quantity.isFocused() && key != 256 && key != 258)
            return quantity.keyPressed(key, scan, modifiers);
        return super.keyPressed(key, scan, modifiers);
    }
    @Override public void render(GuiGraphics g, int mx, int my, float delta) { update(); super.render(g, mx, my, delta); renderTooltip(g, mx, my); }
}
