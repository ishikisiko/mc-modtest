package com.example.yuanxian.client.commerce;

import com.example.yuanxian.sim.commerce.SupplyRules;
import static com.example.yuanxian.client.cultivation.panel.CultivationInkTheme.INK;
import static com.example.yuanxian.client.cultivation.panel.CultivationInkTheme.JADE;
import static com.example.yuanxian.client.cultivation.panel.CultivationInkTheme.MUTED;
import static com.example.yuanxian.client.cultivation.panel.CultivationInkTheme.RED;
import static com.example.yuanxian.client.cultivation.panel.CultivationInkTheme.RULE;
import static com.example.yuanxian.sim.runtime.economy.TianhengAuctions.*;

import com.example.yuanxian.client.cultivation.panel.CultivationInkTheme;
import com.example.yuanxian.client.cultivation.panel.PanelButton;
import com.example.yuanxian.client.cultivation.panel.PanelFonts;
import com.example.yuanxian.client.cultivation.panel.TechniquePreview;
import com.example.yuanxian.sim.runtime.economy.EconomyIntentPayload;
import com.example.yuanxian.sim.runtime.economy.EconomyMenu;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.IntUnaryOperator;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

final class TianhengAuctionScreen extends AbstractContainerScreen<EconomyMenu> {
    private static final int MARGIN = 12;
    private static final int DIVIDER = 150;
    private static final int LIST_X = 157;
    private static final int LIST_Y = 70;
    private static final int ROW_HEIGHT = 17;
    private static final int FOOTER_Y = 209;
    private static final int SCHOOLS_PER_PAGE = 12;
    private static final int AUTO_SELECT = -1;
    private static final int CATALOGUE_ONLY = -2;

    private final int openRow, claimRow, regularRow, themeRow, activeRow;
    private final List<Integer> options = new ArrayList<>();
    private final List<ItemStack> icons;
    private final List<PanelButton> schoolButtons = new ArrayList<>();
    private PanelButton main, skip, startAll, claim, regular, theme, active, choose, previous, next;
    private int pending = -1;
    private int selected = AUTO_SELECT;
    private int featured = -1;
    private int schoolPage;
    private int school = -1;
    private boolean choosing;

    TianhengAuctionScreen(EconomyMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        openRow = row(OPEN);
        claimRow = row(CLAIM);
        regularRow = row(REGULAR);
        themeRow = row(THEME);
        activeRow = row(ACTIVE);
        for (int i = 0; i < menu.rows.size(); i++) {
            if (menu.rows.get(i).id().startsWith(SCHOOL_PREFIX)) options.add(i);
        }
        icons = menu.rows.subList(0, openRow).stream()
                .map(row -> EconomyScreen.icon(row, inventory.player.registryAccess())).toList();
        imageWidth = 316;
        imageHeight = 233;
    }

    private int row(String id) {
        for (int i = 0; i < menu.rows.size(); i++) if (menu.rows.get(i).id().equals(id)) return i;
        throw new IllegalArgumentException("缺少拍卖菜单选项 " + id);
    }

    @Override
    protected void init() {
        super.init();
        button(PanelButton.Style.NAV, imageWidth - MARGIN - 29, 8, 29, 17, "离场", b -> onClose())
                .setTooltip(Tooltip.create(Component.literal("退出拍卖界面。你已出的价仍然有效。")));
        regular = button(PanelButton.Style.NAV, MARGIN, 30, 50, 17, "普通场", b -> navigateRegular());
        theme = button(PanelButton.Style.NAV, 65, 30, 82, 17, "流派专场", b -> navigateTheme());
        active = button(PanelButton.Style.NAV, 150, 30, 76, 17, "正在拍卖", b -> send(activeRow));

        main = button(PanelButton.Style.ACTION, MARGIN, 158, DIVIDER - MARGIN - 8, 21, "只拍这件", b -> actOnLot());
        main.setPrimary(true);
        skip = button(PanelButton.Style.ACTION, MARGIN, 183, DIVIDER - MARGIN - 8, 18, "跳过本件", b -> skipFeaturedLot());
        skip.setTooltip(Tooltip.create(Component.literal("查看下一件待拍物品。你已出的价仍然有效。")));
        startAll = button(PanelButton.Style.ACTION, MARGIN, 183, DIVIDER - MARGIN - 8, 18, "按顺序开拍", b -> {
            send(openRow);
            selected = AUTO_SELECT;
        });

        schoolButtons.clear();
        for (int i = 0; i < SCHOOLS_PER_PAGE; i++) {
            int index = i;
            schoolButtons.add(button(PanelButton.Style.ACTION, MARGIN + i % 3 * 99, 93 + i / 3 * 21, 93, 18,
                    "", b -> {
                        school = options.get(schoolPage * SCHOOLS_PER_PAGE + index);
                        refresh();
                    }));
        }
        choose = button(PanelButton.Style.ACTION, imageWidth - MARGIN - 98, 183, 98, 18,
                "选定并预览", b -> send(school));
        choose.setPrimary(true);
        previous = button(PanelButton.Style.NAV, MARGIN, 183, 48, 18, "上一页", b -> schoolPage--);
        next = button(PanelButton.Style.NAV, MARGIN + 50, 183, 48, 18, "下一页", b -> schoolPage++);

        claim = button(PanelButton.Style.ACTION, imageWidth - MARGIN - 85, 213, 85, 17,
                "领取拍卖款物", b -> send(claimRow));
        claim.setTooltip(Tooltip.create(Component.literal(menu.rows.get(claimRow).detail())));
        refresh();
    }

    private PanelButton button(PanelButton.Style style, int x, int y, int w, int h, String label,
                               net.minecraft.client.gui.components.Button.OnPress action) {
        var button = addRenderableWidget(new PanelButton(style, JADE, leftPos + x, topPos + y, w, h,
                Component.literal(label), action));
        button.setInk(true);
        return button;
    }

    private void navigateRegular() {
        if (menu.auctionQuote(regularRow).state() == STARTABLE) send(regularRow);
        else choosing = false;
    }

    private void navigateTheme() {
        int state = menu.auctionQuote(themeRow).state();
        if (state == RESUME_THEME) send(themeRow);
        else if (state == PICK_THEME && !options.isEmpty()) {
            choosing = !choosing;
            if (choosing) {
                school = -1;
                schoolPage = 0;
            }
        }
    }

    private void actOnLot() {
        if (featured < 0) return;
        var quote = menu.auctionQuote(featured);
        if (quote.state() == LIVE) send(featured, quote.next(), EconomyIntentPayload.DEFAULT);
        if (quote.state() == STARTABLE) send(featured, 0, EconomyIntentPayload.ONLY_LOT);
    }

    private void skipFeaturedLot() {
        if (featured < 0) return;
        int nextLot = nextUnfinishedLot(featured, openRow, i -> menu.auctionQuote(i).state());
        selected = nextLot < 0 ? CATALOGUE_ONLY : nextLot;
        refresh();
    }

    static int nextUnfinishedLot(int current, int lotCount, IntUnaryOperator stateAt) {
        for (int offset = 1; offset < lotCount; offset++) {
            int index = (current + offset) % lotCount;
            if (unfinished(stateAt.applyAsInt(index))) return index;
        }
        return -1;
    }

    private static boolean unfinished(int state) {
        return state != SOLD && state != PASSED;
    }

    private void send(int index) { send(index, 0, EconomyIntentPayload.DEFAULT); }

    private void send(int index, int quote, int operation) {
        int sequence = menu.sequence();
        if (index < 0 || index >= menu.rows.size() || pending == sequence) return;
        pending = sequence;
        PacketDistributor.sendToServer(new EconomyIntentPayload(menu.containerId, menu.token, sequence, index, quote, operation));
        refresh();
    }

    private int featuredLot() {
        if (selected != AUTO_SELECT) return selected;
        int first = -1;
        for (int i = 0; i < openRow; i++) {
            int state = menu.auctionQuote(i).state();
            if (state == LIVE || state == PREVIEW) return i;
            if (first < 0 && unfinished(state)) first = i;
        }
        return first < 0 ? 0 : first;
    }

    private void refresh() {
        boolean ready = pending != menu.sequence();
        int regularState = menu.auctionQuote(regularRow).state();
        int themeState = menu.auctionQuote(themeRow).state();
        if (themeState != PICK_THEME) choosing = false;
        boolean ordinary = menu.rows.get(openRow).name().equals("普通场");
        regular.setSelected(!choosing && ordinary);
        regular.active = ready && (choosing || regularState == STARTABLE);
        theme.setSelected(choosing || !ordinary);
        theme.active = ready && (themeState == RESUME_THEME || themeState == PICK_THEME && !options.isEmpty());
        if (themeState == LOCKED) {
            theme.setTooltip(Tooltip.create(Component.literal("需 " + SupplyRules.townLabel(menu.auctionQuote(themeRow).next()))));
        } else if (themeState == THEME_ELSEWHERE) {
            String detail = menu.rows.get(themeRow).detail();
            theme.setTooltip(Tooltip.create(Component.literal(detail.isEmpty() ? "本月专场设在另一座城。" : detail)));
        } else if (themeState != THEME_ELSEWHERE) theme.setTooltip(null);
        active.visible = menu.auctionQuote(activeRow).state() == STARTABLE;
        active.active = ready && active.visible;

        featured = featuredLot();
        var quote = featured < 0 ? null : menu.auctionQuote(featured);
        boolean live = quote != null && quote.state() == LIVE;
        boolean targetable = quote != null && quote.state() == STARTABLE;
        main.visible = !choosing && (live || targetable);
        main.setMessage(Component.literal(live ? quote.next() > 0 ? "出价 " + quote.next() : "已到报价上限" : "只拍这件"));
        boolean locked = featured >= 0 && menu.rows.get(featured).requiredTier() > menu.supplyTier();
        if (locked && main.visible) main.setMessage(Component.literal("未解锁"));
        main.active = ready && !locked && (live ? quote.next() > 0 && quote.leader() != YOU : targetable);
        skip.visible = !choosing && quote != null && (live || quote.state() == PREVIEW);
        skip.active = skip.visible;
        startAll.visible = !choosing && menu.auctionQuote(openRow).state() == STARTABLE;
        startAll.active = ready && startAll.visible;
        claim.active = ready && menu.auctionQuote(claimRow).state() == CLAIMABLE;

        for (int i = 0; i < schoolButtons.size(); i++) {
            var button = schoolButtons.get(i);
            int index = schoolPage * SCHOOLS_PER_PAGE + i;
            button.visible = choosing && index < options.size();
            button.active = ready && button.visible;
            if (button.visible) {
                int row = options.get(index);
                button.setSelected(row == school);
                button.setMessage(Component.literal(menu.rows.get(row).name()));
            }
        }
        choose.visible = choosing;
        choose.active = ready && choosing && school >= 0;
        previous.visible = next.visible = choosing && options.size() > SCHOOLS_PER_PAGE;
        previous.active = schoolPage > 0;
        next.active = (schoolPage + 1) * SCHOOLS_PER_PAGE < options.size();
    }

    @Override
    protected void renderBg(GuiGraphics g, float delta, int mouseX, int mouseY) {
        CultivationInkTheme.paper(g, leftPos, topPos, imageWidth, imageHeight);
        CultivationInkTheme.title(g, PanelFonts.get(), title.getString(), leftPos + MARGIN, topPos + 10, imageWidth - 61);
        rule(g, 51, MARGIN, imageWidth - MARGIN);
        if (choosing) {
            text(g, "选择本月专场的功法流派", MARGIN, 58, imageWidth - 24, INK);
            text(g, "每人每修仙月可选一次，确认后在本城查看拍品。", MARGIN, 75, imageWidth - 24, MUTED);
        } else {
            drawFeatured(g);
            drawList(g, hoveredLot(mouseX, mouseY));
        }
        drawFooter(g);
    }

    private void drawFeatured(GuiGraphics g) {
        int width = DIVIDER - MARGIN - 8;
        String catalogue = menu.rows.get(openRow).name();
        text(g, catalogue.equals("普通场") ? "拍品详情" : catalogue, MARGIN, 57, width, INK);
        if (featured < 0) {
            text(g, "从右侧选择拍品。", MARGIN, 72, width, MUTED);
            return;
        }
        var row = menu.rows.get(featured);
        var quote = menu.auctionQuote(featured);
        String timing = switch (quote.state()) {
            case LIVE -> "竞价剩 " + quote.seconds() + " 秒";
            case PREVIEW -> quote.seconds() + " 秒后开拍";
            case STARTABLE -> "";
            case SOLD -> "已成交";
            case PASSED -> "无人出价";
            default -> "待拍";
        };
        if (row.requiredTier() > menu.supplyTier() && quote.state() != SOLD && quote.state() != PASSED)
            timing = "需 " + SupplyRules.townLabel(row.requiredTier());
        if (!timing.isEmpty()) text(g, timing, MARGIN, 72, width, quote.state() == LIVE ? JADE : MUTED);
        text(g, row.name(), MARGIN, 88, width, INK);
        int iconX = leftPos + MARGIN, iconY = topPos + 104;
        g.fill(iconX, iconY, iconX + 32, iconY + 32, 0x33BCB89E);
        g.renderOutline(iconX, iconY, 32, 32, RULE);
        g.pose().pushPose();
        g.pose().translate(iconX, iconY, 0);
        g.pose().scale(2, 2, 1);
        g.renderItem(icons.get(featured), 0, 0);
        g.pose().popPose();

        var font = PanelFonts.get();
        var details = font.split(CultivationInkTheme.book(row.detail()), width - 38);
        for (int i = 0; i < Math.min(3, details.size()); i++) {
            g.drawString(font, details.get(i), leftPos + 50, topPos + 106 + i * 11, MUTED, false);
        }
        String price = quote.price() == 0 ? "起拍 " + row.cost() : bidder(quote.leader()) + " " + quote.price();
        text(g, price, MARGIN, 142, width, INK);
        if (quote.state() == PREVIEW && !menu.bidders().isEmpty()) {
            text(g, "受邀竞拍  " + String.join("、", menu.bidders()), MARGIN, 172, width, MUTED);
        }
    }

    private void drawList(GuiGraphics g, int hover) {
        g.vLine(leftPos + DIVIDER, topPos + 55, topPos + 204, RULE);
        text(g, "本场拍品（" + openRow + " 件）", LIST_X, 57, imageWidth - LIST_X - MARGIN, INK);
        for (int index = 0; index < openRow; index++) {
            int y = LIST_Y + index * ROW_HEIGHT;
            var quote = menu.auctionQuote(index);
            if (index == featured || index == hover) {
                g.fill(leftPos + LIST_X, topPos + y, leftPos + imageWidth - MARGIN, topPos + y + 16, 0x307E9167);
                if (index == featured) g.fill(leftPos + LIST_X, topPos + y, leftPos + LIST_X + 2, topPos + y + 16, JADE);
            }
            g.renderItem(icons.get(index), leftPos + LIST_X + 3, topPos + y);
            String status = switch (quote.state()) {
                case PREVIEW -> "即将开拍";
                case LIVE -> "竞价中";
                case SOLD -> "已成交";
                case PASSED -> "流拍";
                default -> Integer.toString(menu.rows.get(index).cost());
            };
            boolean locked = menu.rows.get(index).requiredTier() > menu.supplyTier()
                    && quote.state() != SOLD && quote.state() != PASSED;
            if (locked) status = "需 " + menu.rows.get(index).requiredTier() + " 档";
            int end = imageWidth - MARGIN - 3;
            int statusWidth = PanelFonts.get().width(status);
            text(g, menu.rows.get(index).name(), LIST_X + 21, y + 3, end - statusWidth - LIST_X - 26, locked ? MUTED : INK);
            text(g, status, end - statusWidth, y + 3, statusWidth, quote.state() == LIVE ? JADE : MUTED);
            if (index + 1 < openRow) rule(g, y + 16, LIST_X, imageWidth - MARGIN);
        }
    }

    private void drawFooter(GuiGraphics g) {
        rule(g, FOOTER_Y, MARGIN, imageWidth - MARGIN);
        String status = switch (menu.status()) {
            case "supply_locked" -> "商行信誉未达要求。";
            case "bid_placed" -> "已出价，灵石由拍卖厅保管。";
            case "claimed" -> "已领取。";
            case "inventory_full" -> "背包空间不足。";
            case "missing_items" -> "灵石不足。";
            case "not_ready" -> "当前没有待领款物。";
            case "stale" -> "拍卖状态已变化，请查看清单。";
            case "busy" -> "操作过快，请稍候。";
            case "unavailable" -> "本城暂时无法办理。";
            case "auction_in_progress" -> "本城正在举行另一场竞拍。";
            case "theme_used" -> "本月已经选过专场。";
            default -> "";
        };
        int color = status.isEmpty() ? MUTED : switch (menu.status()) {
            case "ok", "auction_started" -> MUTED;
            case "bid_placed", "claimed" -> JADE;
            default -> RED;
        };
        if (status.isEmpty() && menu.auctionQuote(themeRow).state() == THEME_ELSEWHERE) {
            status = menu.rows.get(themeRow).detail();
        }
        if (status.isEmpty()) status = "报价以下品灵石计";
        text(g, status, MARGIN, 216, imageWidth - 113, color);
    }

    private String bidder(int leader) {
        if (leader == YOU) return "你的出价";
        if (leader == OTHER_PLAYER) return "玩家出价";
        int index = leader - NPC;
        return index >= 0 && index < menu.bidders().size() ? menu.bidders().get(index) + "出价" : "修士出价";
    }

    private int hoveredLot(double mouseX, double mouseY) {
        double y = mouseY - topPos - LIST_Y;
        if (choosing || mouseX < leftPos + LIST_X || mouseX >= leftPos + imageWidth - MARGIN
                || y < 0 || y >= openRow * ROW_HEIGHT) return -1;
        return (int) y / ROW_HEIGHT;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int row = hoveredLot(mouseX, mouseY);
        if (button == 0 && row >= 0) {
            selected = row;
            refresh();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void text(GuiGraphics g, String text, int x, int y, int width, int color) {
        CultivationInkTheme.text(g, PanelFonts.get(), text, leftPos + x, topPos + y, width, color);
    }

    private void rule(GuiGraphics g, int y, int from, int to) {
        g.fill(leftPos + from, topPos + y, leftPos + to, topPos + y + 1, RULE);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) { }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        refresh();
        super.render(g, mouseX, mouseY, delta);
        int index = hoveredLot(mouseX, mouseY);
        if (!choosing && featured >= 0 && mouseX >= leftPos + MARGIN && mouseX < leftPos + DIVIDER
                && mouseY >= topPos + 86 && mouseY < topPos + 137)
            TechniquePreview.show(g, menu.rows.get(featured).techniques(), mouseX, mouseY);
        if (index >= 0) {
            var row = menu.rows.get(index);
            if (TechniquePreview.show(g, row.techniques(), mouseX, mouseY)) return;
            g.renderTooltip(PanelFonts.get(), List.of(CultivationInkTheme.book(row.name()),
                    CultivationInkTheme.book(row.detail())), Optional.empty(), mouseX, mouseY);
        }
    }
}
