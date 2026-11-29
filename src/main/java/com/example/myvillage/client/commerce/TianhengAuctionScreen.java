package com.example.myvillage.client.commerce;

import static com.example.myvillage.client.cultivation.panel.CultivationInkTheme.INK;
import static com.example.myvillage.client.cultivation.panel.CultivationInkTheme.JADE;
import static com.example.myvillage.client.cultivation.panel.CultivationInkTheme.MUTED;
import static com.example.myvillage.client.cultivation.panel.CultivationInkTheme.RED;
import static com.example.myvillage.client.cultivation.panel.CultivationInkTheme.RULE;

import com.example.myvillage.client.cultivation.panel.CultivationInkTheme;
import com.example.myvillage.client.cultivation.panel.PanelButton;
import com.example.myvillage.client.cultivation.panel.PanelFonts;
import com.example.myvillage.sim.runtime.commerce.CommerceInventory;
import com.example.myvillage.sim.runtime.economy.EconomyIntentPayload;
import com.example.myvillage.sim.runtime.economy.EconomyMenu;
import com.example.myvillage.sim.runtime.economy.TianhengAuctions;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

final class TianhengAuctionScreen extends AbstractContainerScreen<EconomyMenu> {
    private static final int MARGIN = 12;
    private static final int AUCTION_RIGHT = 183;
    private static final int LIST_X = 197;
    private static final int LIST_Y = 64;
    private static final int ROW_HEIGHT = 26;
    private static final int FOOTER_HEIGHT = 33;

    private final boolean opening;
    private final int claimRow;
    private final List<ItemStack> icons;
    private PanelButton bid;
    private PanelButton claim;
    private int pending = -1;
    private int featuredLot = -1;
    private int displayedBid;

    TianhengAuctionScreen(EconomyMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        opening = menu.rows.getFirst().id().equals(TianhengAuctions.OPEN);
        claimRow = menu.rows.size() - 1;
        imageWidth = opening ? 272 : 312;
        imageHeight = opening ? 143 : 184;
        icons = menu.rows.stream().map(row -> row.item().equals("minecraft:air")
                ? ItemStack.EMPTY : new ItemStack(CommerceInventory.item(row.item()))).toList();
    }

    @Override
    protected void init() {
        super.init();
        int bidX = opening ? (imageWidth - 106) / 2 : MARGIN;
        int bidY = opening ? 78 : 122;
        bid = addRenderableWidget(new PanelButton(PanelButton.Style.ACTION, JADE,
                leftPos + bidX, topPos + bidY, 106, 20, Component.empty(),
                button -> send(opening ? 0 : featuredLot, displayedBid)));
        bid.setInk(true);
        bid.setPrimary(true);

        claim = addRenderableWidget(new PanelButton(PanelButton.Style.ACTION, JADE,
                leftPos + imageWidth - MARGIN - 86, topPos + imageHeight - 26, 86, 17,
                Component.literal("领取拍卖款物"), button -> send(claimRow, 0)));
        claim.setInk(true);
        claim.setTooltip(Tooltip.create(Component.literal("先领取退回的灵石，再逐件领取成交拍品。")));

        var close = addRenderableWidget(new PanelButton(PanelButton.Style.NAV, JADE,
                leftPos + imageWidth - MARGIN - 26, topPos + 9, 26, 16,
                Component.literal("关闭"), button -> onClose()));
        close.setInk(true);
        refresh();
    }

    private void send(int row, int quote) {
        int sequence = menu.sequence();
        if (row < 0 || row >= menu.rows.size() || pending == sequence) return;
        pending = sequence;
        PacketDistributor.sendToServer(new EconomyIntentPayload(menu.containerId, menu.token, sequence, row, quote));
        refresh();
    }

    private int firstUnfinishedLot() {
        for (int i = 0; i < claimRow; i++) {
            int state = menu.auctionQuote(i).state();
            if (state != TianhengAuctions.SOLD && state != TianhengAuctions.PASSED) return i;
        }
        return -1;
    }

    private void refresh() {
        boolean ready = pending != menu.sequence();
        claim.active = ready && menu.auctionQuote(claimRow).state() == TianhengAuctions.CLAIMABLE;
        if (opening) {
            displayedBid = 0;
            bid.setMessage(Component.literal("开场"));
            bid.active = ready && menu.auctionQuote(0).state() == TianhengAuctions.STARTABLE;
            return;
        }
        featuredLot = firstUnfinishedLot();
        bid.visible = featuredLot >= 0;
        bid.active = false;
        if (featuredLot < 0) return;
        var quote = menu.auctionQuote(featuredLot);
        displayedBid = quote.next();
        bid.setMessage(Component.literal(displayedBid > 0 ? "出价 " + displayedBid : "出价"));
        bid.active = ready && quote.state() == TianhengAuctions.LIVE
                && quote.leader() != TianhengAuctions.YOU && displayedBid > 0;
    }

    @Override
    protected void renderBg(GuiGraphics g, float delta, int mouseX, int mouseY) {
        CultivationInkTheme.paper(g, leftPos, topPos, imageWidth, imageHeight);
        CultivationInkTheme.title(g, PanelFonts.get(), title.getString(), leftPos + MARGIN, topPos + 12, imageWidth - 58);
        if (!menu.bidders.isEmpty()) text(g, "受邀竞拍者  " + String.join("、", menu.bidders), MARGIN, 28, imageWidth - 24, MUTED);
        rule(g, 38, MARGIN, imageWidth - MARGIN);
        if (opening) {
            CultivationInkTheme.centered(g, PanelFonts.get(), "本城每天可开一场，依次拍卖三件物品。",
                    leftPos + MARGIN, topPos + 56, imageWidth - 24, false, INK);
        } else {
            drawFeatured(g);
            drawList(g);
        }
        drawFooter(g);
    }

    private void drawFeatured(GuiGraphics g) {
        if (featuredLot < 0) {
            text(g, "本场已结束", MARGIN, 68, AUCTION_RIGHT - MARGIN, INK);
            text(g, "明日可再开场。", MARGIN, 86, AUCTION_RIGHT - MARGIN, MUTED);
            return;
        }
        var row = menu.rows.get(featuredLot);
        var quote = menu.auctionQuote(featuredLot);
        boolean live = quote.state() == TianhengAuctions.LIVE;
        String timing = live ? "剩 " + quote.seconds() + " 秒" : quote.state() == TianhengAuctions.PREVIEW
                ? quote.seconds() + " 秒后开拍" : "等待报价";
        CultivationInkTheme.pair(g, PanelFonts.get(), live ? "正在拍卖" : "下一件拍品", timing,
                leftPos + MARGIN, topPos + 49, AUCTION_RIGHT - MARGIN, live ? JADE : MUTED);

        int iconX = leftPos + MARGIN, iconY = topPos + 66;
        g.fill(iconX, iconY, iconX + 34, iconY + 34, 0x33BCB89E);
        g.renderOutline(iconX, iconY, 34, 34, RULE);
        g.pose().pushPose();
        g.pose().translate(iconX + 1, iconY + 1, 0);
        g.pose().scale(2, 2, 1);
        g.renderItem(icons.get(featuredLot), 0, 0);
        g.pose().popPose();

        CultivationInkTheme.title(g, PanelFonts.get(), row.name(), leftPos + 53, topPos + 68, AUCTION_RIGHT - 53);
        text(g, row.detail(), 53, 85, AUCTION_RIGHT - 53, MUTED);
        String price = quote.price() == 0 ? "起拍 " + row.cost() : bidder(quote.leader()) + "出价 " + quote.price();
        text(g, price, MARGIN, 106, AUCTION_RIGHT - MARGIN, INK);
    }

    private void drawList(GuiGraphics g) {
        g.vLine(leftPos + 190, topPos + 47, topPos + 141, RULE);
        text(g, "本场拍品", LIST_X, 49, imageWidth - LIST_X - MARGIN, INK);
        for (int index = 0; index < claimRow; index++) {
            int y = LIST_Y + index * ROW_HEIGHT;
            var quote = menu.auctionQuote(index);
            if (index == featuredLot) g.fill(leftPos + LIST_X - 3, topPos + y, leftPos + LIST_X - 1, topPos + y + 20, JADE);
            g.renderItem(icons.get(index), leftPos + LIST_X + 1, topPos + y + 1);
            text(g, menu.rows.get(index).name(), LIST_X + 22, y, imageWidth - LIST_X - 22 - MARGIN, INK);
            String state = switch (quote.state()) {
                case TianhengAuctions.PREVIEW -> quote.seconds() + " 秒后开拍";
                case TianhengAuctions.LIVE -> "竞价中";
                case TianhengAuctions.SOLD -> "成交 " + quote.price();
                case TianhengAuctions.PASSED -> "流拍";
                default -> "";
            };
            text(g, state, LIST_X + 22, y + 11, imageWidth - LIST_X - 22 - MARGIN, MUTED);
            if (index + 1 < claimRow) rule(g, y + 23, LIST_X, imageWidth - MARGIN);
        }
    }

    private void drawFooter(GuiGraphics g) {
        rule(g, imageHeight - FOOTER_HEIGHT, MARGIN, imageWidth - MARGIN);
        String status = switch (menu.status()) {
            case "bid_placed" -> "已出价，灵石由拍卖厅保管。";
            case "claimed" -> "已领取。";
            case "inventory_full" -> "背包空间不足。";
            case "missing_items" -> "灵石不足。";
            case "not_ready" -> "当前没有待领款物。";
            case "stale" -> "报价已变化，请查看当前拍品。";
            case "busy" -> "操作过快，请稍候。";
            case "unavailable" -> "这场拍卖暂时无法办理。";
            default -> "";
        };
        int color = switch (menu.status()) {
            case "ok" -> MUTED;
            case "bid_placed", "claimed" -> JADE;
            default -> RED;
        };
        String footer = status.isEmpty() ? "报价以下品灵石计" : status;
        text(g, footer, MARGIN, imageHeight - 21, imageWidth - 118, color);
    }

    private String bidder(int leader) {
        if (leader == TianhengAuctions.YOU) return "你";
        if (leader == TianhengAuctions.OTHER_PLAYER) return "另一位修士";
        int index = leader - TianhengAuctions.NPC;
        return index >= 0 && index < menu.bidders.size() ? menu.bidders.get(index) : "";
    }

    private void text(GuiGraphics g, String text, int x, int y, int width, int color) {
        CultivationInkTheme.text(g, PanelFonts.get(), text, leftPos + x, topPos + y, width, color);
    }

    private void rule(GuiGraphics g, int y, int from, int to) {
        g.fill(leftPos + from, topPos + y, leftPos + to, topPos + y + 1, RULE);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {}

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        refresh();
        super.render(g, mouseX, mouseY, delta);
        int y = mouseY - topPos - LIST_Y;
        int index = y / ROW_HEIGHT;
        if (!opening && mouseX >= leftPos + LIST_X && mouseX < leftPos + imageWidth - MARGIN
                && y >= 0 && index < claimRow && y % ROW_HEIGHT < 22) {
            var row = menu.rows.get(index);
            g.renderTooltip(PanelFonts.get(), List.of(CultivationInkTheme.book(row.name()),
                    CultivationInkTheme.book(row.detail())), Optional.empty(), mouseX, mouseY);
        }
    }
}
