package com.example.yuanxian.client.commerce;

import com.example.yuanxian.drops.BeastMaterialRules;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.item.BasicBreathingManualItem;
import com.example.yuanxian.item.ModDataComponents;
import com.example.yuanxian.sim.commerce.CommerceRules;
import com.example.yuanxian.sim.commerce.ProductionOrders;
import com.example.yuanxian.sim.commerce.SupplyRules;
import com.example.yuanxian.sim.runtime.commerce.CommerceIntentPayload;
import com.example.yuanxian.sim.runtime.commerce.CommerceInventory;
import com.example.yuanxian.sim.runtime.commerce.CommerceMenu;
import com.example.yuanxian.sim.runtime.commerce.CommerceMenus;
import com.example.yuanxian.sim.runtime.commerce.Merchant;
import com.example.yuanxian.sim.runtime.economy.EconomyMenu;
import com.example.yuanxian.spiritstone.SpiritStoneSources;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** 药铺、铁匠铺和客栈的买卖。客户端只送出选中的货物和数量，价钱与库存由服务器核对。 */
public final class CommerceScreen extends TradeScreen<CommerceMenu> {
    private enum Page { BUY, SELL, ORDER, SPECIAL }

    private Page page = Page.BUY;
    private boolean everything;
    private String realm = "", element = "";
    private final int[] choices = new int[ProductionOrders.MAX_ORDERS];
    private ItemStack coin = ItemStack.EMPTY;

    public CommerceScreen(CommerceMenu menu, Inventory inventory, Component title) { super(menu, inventory, title); }

    @Override int sequence() { return menu.sequence(); }
    @Override String view() { return page + "/" + everything; }
    @Override Merchant merchant() { return menu.merchant(); }
    @Override String sign() { return menu.smith() ? "铁匠铺" : menu.workshopAvailable() ? "药铺" : "客栈"; }

    @Override List<Tab> tabs() {
        var tabs = new ArrayList<Tab>();
        tab(tabs, "买入", 0, Page.BUY);
        if (menu.offers().stream().anyMatch(offer -> offer.kind().equals("sell"))) tab(tabs, "卖出", 0, Page.SELL);
        int waiting = 0;
        for (int i = 0; i < menu.orders().size(); i++) if (menu.orderDays(i) > 0) waiting++;
        if (!menu.orders().isEmpty()) tab(tabs, "订单", waiting, Page.ORDER);
        if (!menu.supply().isEmpty()) tab(tabs, "特供", 0, Page.SPECIAL);
        return tabs;
    }

    private void tab(List<Tab> tabs, String name, int badge, Page target) {
        tabs.add(new Tab(name, badge, page == target, () -> {
            page = target;
            everything = false;
            realm = element = "";
            restart();
        }));
    }

    @Override Tab extra() {
        if (!menu.workshopAvailable()) return null;
        return new Tab(menu.smith() ? "工坊委托" : "药铺货单", 0, false, () -> {
            if (minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 0);
        });
    }

    @Override String empty() { return page == Page.SELL && !everything ? "背包里没有本店收购的货物" : "眼下没有货"; }

    // 收购筛选

    @Override boolean footer() { return page != Page.BUY && page != Page.ORDER; }

    @Override String footnote() {
        if (page != Page.SPECIAL) return "";
        int tier = menu.supplyTier();
        var tiers = SupplyRules.get().townTiers();
        String next = tier + 1 < tiers.size() ? " / " + tiers.get(tier + 1).points() : "";
        return "商行 " + tier + " 档 · 信誉 " + menu.supplyPoints() + next;
    }

    @Override void footerButtons(int x, int y, int width) {
        if (page != Page.SELL) return;
        boolean beasts = everything && menu.offers().stream().anyMatch(offer -> BeastMaterialRules.bundled().find(offer.item()).isPresent());
        boolean cores = beasts && category().equals(TradeGood.CORE);
        int filters = cores ? 2 : beasts ? 1 : 0;
        int first = filters == 0 ? Math.min(width, 92) : (width - filters * 3) / (filters + 1);
        footerButton(x, y, first, everything ? "只看背包" : "查看全部收购价", () -> {
            everything = !everything;
            realm = element = "";
            restart();
        });
        if (beasts) footerButton(x + first + 3, y, first, "境界 " + (realm.isEmpty() ? "全部" : realmName(realm)), () -> {
            realm = next(BeastMaterialRules.bundled().variants().stream().map(v -> v.realm()).distinct().toList(), realm);
            restart();
        });
        if (cores) footerButton(x + 2 * (first + 3), y, first, "五行 " + (element.isEmpty() ? "全部" : elementName(element)), () -> {
            element = next(BeastMaterialRules.bundled().elements(), element);
            restart();
        });
    }

    private static String next(List<String> values, String now) {
        int at = values.indexOf(now) + 1;
        return at < values.size() ? values.get(at) : "";
    }
    private static String realmName(String id) {
        return Component.translatable("world_sim.realm." + id.substring(id.indexOf(':') + 1)).getString();
    }
    private static String elementName(String id) {
        return Component.translatable("cultivation.element.yuanxian." + id).getString();
    }

    private boolean filtered(CommerceRules.Offer offer) {
        var variant = BeastMaterialRules.bundled().find(offer.item());
        if (variant.isEmpty()) return !realm.isEmpty();
        var beast = variant.get();
        return !realm.isEmpty() && !beast.realm().equals(realm)
                || category().equals(TradeGood.CORE) && !element.isEmpty() && beast.family().equals("beast_core")
                        && !element.equals(beast.element());
    }

    // 货单

    @Override List<TradeGood> goods() {
        coin = new ItemStack(CommerceInventory.item(menu.currency()));
        var goods = new ArrayList<TradeGood>();
        switch (page) {
            case BUY -> {
                var low = coins(coin);
                for (int i = 0; i < menu.offers().size(); i++) {
                    if (!menu.offers().get(i).kind().equals("sell")) goods.add(buying(i, menu.offers().get(i), low));
                }
            }
            case SELL -> {
                var low = coins(coin);
                for (int i = 0; i < menu.offers().size(); i++) {
                    var offer = menu.offers().get(i);
                    if (!offer.kind().equals("sell") || filtered(offer)) continue;
                    var good = selling(i, offer, low);
                    if (everything || good.held > 0) goods.add(good);
                }
            }
            case ORDER -> {
                for (int i = 0; i < menu.orders().size(); i++) goods.add(order(i, menu.orders().get(i)));
            }
            case SPECIAL -> {
                var worth = worth();
                for (int i = 0; i < menu.supply().size(); i++) goods.add(special(i, menu.supply().get(i), worth));
            }
        }
        return goods;
    }

    private static String batch(ItemStack icon, int count) {
        return icon.getHoverName().getString() + (count > 1 ? " ×" + count : "");
    }

    private TradeGood buying(int index, CommerceRules.Offer offer, BigInteger low) {
        boolean rest = offer.kind().equals("rest");
        var icon = rest ? ItemStack.EMPTY : CommerceInventory.stack(offer);
        var good = new TradeGood("offer/" + index, index, icon, rest
                ? Component.translatable("screen.yuanxian.commerce.rest_name").getString() : batch(icon, offer.quantity()));
        if (icon.getItem() instanceof BasicBreathingManualItem)
            good.techniques = List.of(ModCultivationRegistries.BASIC_BREATHING_TECHNIQUE_ID);
        good.price = List.of(stones(coin, offer.price(), low, LOW_PURSE));
        if (rest) {
            // 能不能歇由店主答复，伤势、空房和间隔客户端都不知道。
            good.verb = "歇脚";
            return good;
        }
        good.category = TradeGood.kindOf(icon);
        good.counted = true;
        good.unit = offer.quantity() > 1 ? "份" : "件";
        good.held = carried(stack -> matches(stack, icon, offer.pillQuality()));
        int stock = menu.stock(index), needed = menu.reputationRequired(index);
        good.cap = stock < 0 ? menu.maxQuantity() : Math.min(stock, menu.maxQuantity());
        good.handy = Math.min(good.affordable(), Math.max(1, room(icon) / Math.max(1, offer.quantity())));
        if (stock > 0) {
            good.fact("店里还有", stock + " " + good.unit);
            good.note = "余 " + stock;
        }
        if (menu.reputation() < needed) {
            good.refuse("需江湖声望 " + needed, "需声望 " + needed);
            good.goal = new TradeGood.Goal("江湖声望", menu.reputation(), needed);
        } else if (stock == 0) good.refuse("已售罄", "售罄");
        else if (stock == CommerceMenu.LIMITED) good.refuse("已达个人限购", "已限购");
        return good;
    }

    private TradeGood selling(int index, CommerceRules.Offer offer, BigInteger low) {
        var icon = CommerceInventory.stack(offer);
        var good = new TradeGood("offer/" + index, index, icon, batch(icon, offer.quantity()));
        BeastMaterialRules.bundled().find(offer.item()).ifPresent(beast -> good.color = 0xff000000 | beast.color());
        good.price = List.of(stones(coin, offer.price(), low, LOW_PURSE));
        good.category = TradeGood.kindOf(icon);
        good.gain = good.counted = true;
        good.verb = "卖出";
        good.unit = offer.quantity() > 1 ? "份" : "件";
        good.held = carried(stack -> matches(stack, icon, offer.pillQuality()));
        int stock = menu.stock(index), lots = Math.min(good.held / Math.max(1, offer.quantity()), menu.maxQuantity());
        good.cap = good.handy = stock < 0 ? lots : Math.min(lots, stock);
        good.over = "最多卖";
        // 回收价按大额灵石付，零头才付下品。
        if (stock == -1) good.total = count -> payout((long) offer.price() * count, low);
        if (stock > 0) good.fact("本店还收", stock + " " + good.unit);
        if (menu.reputation() < menu.reputationRequired(index)) {
            good.refuse("需江湖声望 " + menu.reputationRequired(index), "需声望 " + menu.reputationRequired(index));
        } else if (stock == 0) good.refuse("本店已收满", "已收满");
        else if (lots == 0) good.refuse("背包里没有", "");
        else good.note = "可卖 " + good.cap;
        return good;
    }

    private List<TradeGood.Cost> payout(long price, BigInteger low) {
        if (price < 1 || price > Integer.MAX_VALUE) return List.of(stones(coin, price, low, LOW_PURSE));
        return CommerceInventory.recyclingPayout(menu.currency(), (int) price).stream()
                .map(part -> stones(new ItemStack(CommerceInventory.item(part.item())), part.count(), low, LOW_PURSE)).toList();
    }

    /** 与服务器结算时相同：只认报价的成色，其余数据要一致。 */
    private static boolean matches(ItemStack stack, ItemStack type, int quality) {
        if (!stack.is(type.getItem())) return false;
        var quoted = ModDataComponents.PILL_QUALITY.get();
        if (quality == 1 && Objects.equals(stack.get(quoted), 1)) {
            stack = stack.copy();
            stack.remove(quoted);
        }
        return ItemStack.isSameItemSameComponents(stack, type);
    }

    private TradeGood order(int index, ProductionOrders.Order order) {
        var chosen = order.choices().get(choices[index]);
        var icon = new ItemStack(CommerceInventory.item(chosen.getFirst().item()));
        boolean set = order.kind().equals("set");
        var good = new TradeGood("order/" + order.slot() + "/" + order.round(), index, icon,
                set ? "同套护甲四件" : icon.getHoverName().getString());
        good.gain = true;
        good.exact = false;
        good.verb = "交货";
        good.unit = set ? "套" : "件";
        good.held = chosen.stream().mapToInt(piece -> {
            var item = CommerceInventory.item(piece.item());
            return carried(stack -> stack.is(item) && CommerceInventory.orderGrade(stack, order.kind()) != 0);
        }).min().orElse(0);
        long low = chosen.stream().mapToLong(piece -> piece.prices().getFirst()).sum() * order.quantity() / ProductionOrders.PRICE_SCALE;
        long high = chosen.stream().mapToLong(piece -> piece.prices().getLast()).sum() * order.quantity() / ProductionOrders.PRICE_SCALE;
        int days = menu.orderDays(index);
        good.sub = (low == high ? Long.toString(low) : low + "–" + high) + " 灵石";
        good.corner = days > 0 ? "余 " + days + " 日" : "";
        good.note = good.held + " / " + order.quantity();
        good.fact("需要", order.quantity() + " " + good.unit);
        if (days > 0) good.fact("期限", "余 " + days + " 日");
        if (low == high) good.fact("货款", low + " 灵石");
        else {
            good.fact("下品货款", low + " 灵石");
            good.fact("极品货款", high + " 灵石");
        }
        if (set) good.text = chosen.stream().map(piece -> CommerceInventory.item(piece.item()).getDescription().getString())
                .collect(Collectors.joining("、"));
        if (order.choices().size() > 1 && days > 0) good.swap = "换一款（" + (choices[index] + 1) + " / " + order.choices().size() + "）";
        if (days < 0) good.refuse("已交付", "已交付");
        else if (days == 0) good.refuse("已截止", "已截止");
        else if (good.held < order.quantity()) {
            good.refusal = "还缺 " + (order.quantity() - good.held) + " " + good.unit;
        } else {
            var stones = coins(coin);
            var plan = CommerceInventory.planOrder(SpiritStoneSources.open(minecraft.player).copies(), menu.currency(), order, choices[index], 36);
            if (plan.price() > 0) good.total = count -> payout(plan.price(), stones);
        }
        return good;
    }

    @Override void swap(TradeGood good) {
        choices[good.index] = (choices[good.index] + 1) % menu.orders().get(good.index).choices().size();
    }

    private TradeGood special(int index, SupplyRules.Offer offer, BigInteger worth) {
        var icon = CommerceMenu.supplyStack(offer.goods());
        String name = icon.getHoverName().getString();
        if (offer.goods().aptitude() != null) name = offer.goods().aptitudeTier() + " 阶" + name;
        var good = new TradeGood("special/" + index, index, icon, name);
        var price = stones(coin, offer.goods().price(), worth, ALL_PURSE);
        int tier = menu.supplyTier();
        String core = offer.requiredCore(tier);
        if (core == null) good.price = List.of(price);
        else {
            int owned = carried(stack -> CommerceInventory.coreValue(stack, core) > 0);
            good.price = List.of(price, new TradeGood.Cost(ItemStack.EMPTY, realmName(core) + "妖丹",
                    BigInteger.ONE, BigInteger.valueOf(owned), "背包"));
        }
        good.category = TradeGood.kindOf(icon);
        good.over = "最多购";
        good.held = carried(stack -> ItemStack.isSameItemSameComponents(stack, icon));
        int left = menu.supplyRemaining(index);
        good.counted = left > 1;
        good.cap = Math.min(left, menu.maxQuantity());
        good.handy = Math.min(good.affordable(), Math.max(1, room(icon)));
        var battle = offer.battle();
        if (battle != null && tier < offer.tier()) {
            good.fact("江湖声望", menu.reputation() + " / " + battle.reputation());
            good.fact(core == null ? "或商行信誉" : "免交妖丹", "商行 " + offer.tier() + " 档");
        }
        if (!offer.accessible(tier, menu.reputation())) {
            if (battle == null) good.refuse("需商行信誉 " + offer.tier() + " 档", "需 " + offer.tier() + " 档");
            else good.refuse("需商行 " + offer.tier() + " 档或声望 " + battle.reputation(), "声望 " + battle.reputation() + " 或 " + offer.tier() + " 档");
            good.goal = new TradeGood.Goal("商行信誉", menu.supplyPoints(), SupplyRules.get().townTiers().get(offer.tier()).points());
        } else if (left == 0) good.refuse("已达限购", "已限购");
        else {
            good.fact(offer.goods().once() ? "每人限购" : SupplyRules.get().quotaDays() + " 日内还可购", left + " 件");
            good.note = "可购 " + left;
        }
        return good;
    }

    @Override void submit(TradeGood good, int count) {
        int offer = switch (page) {
            case BUY, SELL -> good.index;
            case ORDER -> menu.offers().size() + good.index;
            case SPECIAL -> menu.offers().size() + menu.orders().size() + good.index;
        };
        PacketDistributor.sendToServer(new CommerceIntentPayload(menu.containerId, menu.token(), menu.sequence(), offer,
                page == Page.ORDER ? choices[good.index] + 1 : count));
    }

    private static String gained(List<TradeGood.Cost> stones) {
        return stones.stream().map(cost -> cost.amount() + " " + cost.coin().getHoverName().getString().replace("灵石", ""))
                .collect(Collectors.joining("、", "得 ", "灵石"));
    }

    @Override Note outcome(Deal deal) {
        return switch (menu.status()) {
            case "bought" -> new Note("已放入背包 ×" + deal.count(), false);
            case "sold", "order_delivered" -> new Note(gained(deal.good().due(deal.count())), false);
            case "rested" -> new Note("已歇脚恢复", false);
            case "out_of_stock" -> new Note("库存不足", true);
            case "cannot_buy" -> new Note("本店收不下这么多", true);
            case "insufficient_funds" -> new Note("灵石不足", true);
            case "missing_items" -> new Note("背包里的货不够", true);
            case "inventory_full" -> new Note("背包装不下", true);
            case "rest_cooldown" -> new Note("刚歇过，请稍后再来", true);
            case "no_recovery" -> new Note("眼下无需恢复", true);
            case "no_room" -> new Note("暂时没有空客房", true);
            case "stale" -> new Note("库存已变化，请重试", true);
            case "busy" -> new Note("请稍候再试", true);
            case "off_duty" -> new Note("店主不在岗", true);
            case "paused" -> new Note("交易暂停", true);
            case "treasury_full" -> new Note("店里账房已满", true);
            case "hostile" -> new Note("对方不愿与你往来", true);
            case "reputation_low" -> new Note("江湖声望不足", true);
            case "purchase_limit" -> new Note("已达个人限购数量", true);
            case "supply_locked" -> new Note("未达到购买条件", true);
            case "missing_core" -> new Note("背包里缺少对应境界的妖丹", true);
            case "order_filled" -> new Note("这张订单已交付", true);
            case "order_expired" -> new Note("这张订单已截止", true);
            default -> new Note("眼下办不了", true);
        };
    }

    @EventBusSubscriber(modid="yuanxian",bus=EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
    public static final class Registration {
        private Registration() { }
        @SubscribeEvent
        public static void screens(RegisterMenuScreensEvent event) {
            event.register(CommerceMenus.SHOP.get(), CommerceScreen::new);
            event.register(CommerceMenus.MARKET.get(), MarketScreen::new);
            event.register(CommerceMenus.BAG.get(), SpiritStoneBagScreen::new);
            event.<EconomyMenu, AbstractContainerScreen<EconomyMenu>>register(CommerceMenus.ECONOMY.get(),
                    (menu, inventory, title) -> menu.auction()
                            ? new TianhengAuctionScreen(menu, inventory, title)
                            : new EconomyScreen(menu, inventory, title));
        }
    }
}
