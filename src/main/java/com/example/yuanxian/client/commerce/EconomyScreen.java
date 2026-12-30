package com.example.yuanxian.client.commerce;

import com.example.yuanxian.item.ModDataComponents;
import com.example.yuanxian.item.TechniqueManualItem;
import com.example.yuanxian.sim.commerce.ProductionOrderRules;
import com.example.yuanxian.sim.commerce.ProductionOrders;
import com.example.yuanxian.sim.commerce.SupplyRules;
import com.example.yuanxian.sim.runtime.commerce.CommerceInventory;
import com.example.yuanxian.sim.runtime.economy.EconomyIntentPayload;
import com.example.yuanxian.sim.runtime.economy.EconomyMenu;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/** 琳琅阁、宗门采买、客卿传法与江湖榜。报价、限额和奖励都取自服务器送来的货单。 */
public final class EconomyScreen extends TradeScreen<EconomyMenu> {
    private static final String NAV = "nav/", BOOK = "book/", CLAIM = "claim/", PROCURE = "proc/", SHELF = "shelf/",
            GUEST = "guest/", EXPEDITION = "expedition/", REWARD = " 奖励：";
    private static final Pattern ARRIVAL = Pattern.compile("(.*) (\\d+ 日)到货");
    private static final List<String> MANUAL_FACTS = List.of("境界", "品阶", "类别", "流派");

    private final String site, sign;
    private ItemStack low = ItemStack.EMPTY;
    private BigInteger worth = BigInteger.ZERO;

    public EconomyScreen(EconomyMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        String name = title.getString();
        int split = name.lastIndexOf(" · ");
        site = split < 0 ? "" : name.substring(0, split);
        sign = split < 0 ? name : name.substring(split + 3);
    }

    private boolean board() { return !menu.townStore() && !menu.sectSupply(); }
    @Override int sequence() { return menu.sequence(); }
    @Override String view() { return menu.marketView; }
    @Override String sign() { return sign; }
    @Override String empty() { return "眼下没有可办理的项目"; }

    @Override List<String> aside() {
        var lines = new ArrayList<String>();
        if (!site.isEmpty()) lines.add(site);
        if (board()) lines.add("声望 " + menu.reputation());
        if (menu.sectSupply()) {
            lines.add(menu.sectSupplyLabel().split(" · ")[0]);
            lines.add("交情 " + menu.standing());
            if (menu.ownSect()) lines.add("贡献 " + menu.contribution());
        }
        return lines;
    }

    @Override boolean footer() { return !board(); }

    @Override String footnote() {
        if (board()) return "";
        int target = menu.supplyTarget(menu.supplyTier() + 1);
        return (menu.townStore() ? "商行 " + menu.supplyTier() + " 档 · 信誉 " : "供货信誉 ") + menu.supplyPoints()
                + (target > 0 ? " / " + target : "");
    }

    @Override List<Tab> tabs() {
        var tabs = new ArrayList<Tab>();
        for (int i = 0; i < menu.rows.size(); i++) {
            var row = menu.rows.get(i);
            if (!tab(row)) continue;
            int index = i;
            String target = row.id().substring(NAV.length());
            tabs.add(new Tab(row.name(), 0, menu.marketView.equals(target) || menu.marketView.startsWith(target + "/"), () -> {
                if (begin()) send(index, 0);
            }));
        }
        return tabs;
    }

    private static boolean tab(EconomyMenu.Row row) { return row.id().startsWith(NAV) && row.count() == 0; }

    private void send(int row, int count) {
        PacketDistributor.sendToServer(new EconomyIntentPayload(menu.containerId, menu.token, menu.sequence(), row, count));
    }

    @Override void submit(TradeGood good, int count) { send(good.index, good.counted ? count : 0); }

    @Override List<TradeGood> goods() {
        low = lowStone();
        worth = worth();
        var goods = new ArrayList<TradeGood>();
        for (int i = 0; i < menu.rows.size(); i++) {
            var row = menu.rows.get(i);
            if (!tab(row)) goods.add(good(i, row));
        }
        return goods;
    }

    static ItemStack icon(EconomyMenu.Row row, RegistryAccess registries) {
        if (row.item().equals("minecraft:air")) return ItemStack.EMPTY;
        if (row.id().startsWith(SHELF)) {
            var fields = row.id().split("/");
            if (fields.length == 5)
                return com.example.yuanxian.aptitude.AptitudeContent.create(fields[2], fields[3], Integer.parseInt(fields[4]));
        }
        if (row.techniques().size() == 1) {
            var manual = TechniqueManualItem.manualFor(registries, row.techniques().getFirst());
            if (!manual.isEmpty()) return manual;
        }
        var stack = new ItemStack(CommerceInventory.item(row.item()));
        if (row.quality() > 0) stack.set(ModDataComponents.PILL_QUALITY.get(), row.quality());
        return stack;
    }

    private List<TradeGood.Cost> charge(int cost) {
        if (cost < 1) return List.of();
        return List.of(menu.ownSect() ? new TradeGood.Cost(ItemStack.EMPTY, "贡献", BigInteger.valueOf(cost),
                BigInteger.valueOf(menu.contribution()), "宗门贡献") : stones(low, cost, worth, ALL_PURSE));
    }

    private TradeGood good(int index, EconomyMenu.Row row) {
        String id = row.id();
        var good = new TradeGood(id, index, icon(row, minecraft.player.registryAccess()), row.name());
        good.techniques = row.techniques();
        good.exact = false;
        if (id.startsWith(PROCURE)) procurement(good, row);
        else if (id.startsWith(SHELF) || id.equals("barter")) shelf(good, row);
        else if (id.startsWith(GUEST)) {
            good.price = List.of(stones(low, row.cost(), worth, ALL_PURSE));
            good.category = "功法";
            good.verb = "求取";
            good.text = row.detail();
            if (!locked(good, row) && row.count() == 0) good.refuse("条件未到", "条件未到");
        } else if (id.startsWith(NAV)) {
            good.verb = "查看";
            good.sub = good.text = row.detail();
        } else if (id.equals("info")) {
            good.sub = row.detail();
            good.refusal = row.detail();
        } else if (id.equals("cancel")) {
            good.verb = "取消寻访";
            good.sub = good.text = row.detail();
        } else if (id.startsWith(CLAIM)) {
            good.price = List.of(stones(low, row.cost(), worth, ALL_PURSE));
            good.priceLabel = "尾款";
            good.verb = "领书";
            good.note = row.detail();
        } else if (id.startsWith(BOOK)) book(good, row);
        else if (menu.townStore()) {
            good.price = charge(row.cost());
            good.verb = "购买";
            manual(good, row.detail());
            locked(good, row);
        } else if (id.startsWith(EXPEDITION)) {
            good.category = "远征";
            good.verb = "办理远征";
            good.sub = "1 至 4 人";
            good.text = row.detail();
        } else task(good, index, row);
        return good;
    }

    private boolean locked(TradeGood good, EconomyMenu.Row row) {
        int tier = row.requiredTier();
        if (tier <= menu.supplyTier()) return false;
        good.refuse("需 " + (menu.townStore() ? SupplyRules.townLabel(tier) : tier + " 档"), "需 " + tier + " 档");
        int target = menu.supplyTarget(tier);
        if (target > 0) good.goal = new TradeGood.Goal(menu.townStore() ? "商行信誉" : "供货信誉", menu.supplyPoints(), target);
        return true;
    }

    /** 秘籍说明依次是境界、品阶、类别和流派，入门心法没有境界。 */
    private static void manual(TradeGood good, String detail) {
        var parts = detail.split(" · ");
        int skip = parts.length < 3 ? 1 : 0;
        good.category = skip == 1 ? "入门" : parts[0];
        good.note = String.join(" · ", Arrays.asList(parts).subList(1 - skip, parts.length));
        for (int i = 0; i < parts.length && i + skip < MANUAL_FACTS.size(); i++) good.fact(MANUAL_FACTS.get(i + skip), parts[i]);
    }

    private void book(TradeGood good, EconomyMenu.Row row) {
        good.price = charge(row.cost());
        good.verb = "下单";
        var parts = ARRIVAL.matcher(row.detail());
        String about = row.detail(), days = "";
        if (parts.matches()) {
            about = parts.group(1);
            days = parts.group(2);
        }
        // 品类寻访把条件写在名称里，说明里是付款办法。其余订购的说明就是秘籍条件。
        boolean search = !about.contains(" · ");
        manual(good, search ? row.name() : about);
        if (search) {
            good.priceLabel = "定金";
            good.text = about;
            good.note = days + "到货";
        }
        good.fact("到货", days + "后");
        locked(good, row);
    }

    private void shelf(TradeGood good, EconomyMenu.Row row) {
        boolean barter = row.id().equals("barter");
        good.exact = true;
        good.category = TradeGood.kindOf(good.icon);
        good.held = carried(stack -> ItemStack.isSameItemSameComponents(stack, good.icon));
        good.verb = barter ? "换取" : menu.ownSect() ? "兑换" : "购买";
        good.over = "最多购";
        good.cap = row.count();
        if (barter) good.sub = good.text = row.detail();
        else {
            good.price = charge(row.cost());
            good.counted = true;
            good.handy = Math.min(good.affordable(), Math.max(1, room(good.icon)));
        }
        if (locked(good, row)) return;
        if (menu.standing() < 0) good.refuse("需交情达到 0", "交情未到");
        else if (row.count() == 0) good.refuse("已达限购", "已限购");
        else {
            good.note = "可购 " + row.count();
            good.fact("还可购", row.count() + " 件");
            if (!barter) return;
            var rule = SupplyRules.get().sectBarter();
            var material = CommerceInventory.item(rule.item());
            int lacking = rule.count() - carried(stack -> stack.is(material) && CommerceInventory.orderGrade(stack, "material") != 0);
            if (lacking > 0) good.refusal = "还缺 " + lacking + " 份材料";
        }
    }

    private void procurement(TradeGood good, EconomyMenu.Row row) {
        var rules = ProductionOrderRules.get();
        String kind = rules.pills().containsKey(row.item()) ? "pill" : rules.equipment().containsKey(row.item()) ? "equipment" : "material";
        good.category = TradeGood.kindOf(good.icon);
        good.gain = good.counted = true;
        good.verb = "交付";
        good.over = "最多交";
        good.held = carried(stack -> stack.is(good.icon.getItem()) && CommerceInventory.orderGrade(stack, kind) != 0);
        good.cap = good.handy = Math.min(good.held, row.count());
        for (String piece : row.detail().split("，")) {
            int split = piece.lastIndexOf(' ');
            if (split < 0) continue;
            good.fact(piece.substring(0, split), piece.substring(split + 1));
            if (piece.startsWith("每件")) good.sub = piece;
        }
        if (row.cost() > 0) {
            good.total = count -> List.of(stones(low, (long) row.cost() * count / ProductionOrders.PRICE_SCALE, worth, ALL_PURSE));
        }
        if (row.count() == 0) good.refuse("本月已收满", "已收满");
        else {
            good.note = "可交 " + row.count();
            if (good.held == 0) good.refusal = "背包里没有";
        }
    }

    private void task(TradeGood good, int index, EconomyMenu.Row row) {
        int split = row.detail().indexOf(REWARD);
        String reward = split < 0 ? "" : row.detail().substring(split + REWARD.length()).replaceAll("。$", "");
        good.category = "事务";
        good.sub = reward;
        good.text = (split < 0 ? row.detail() : row.detail().substring(0, split)) + (reward.isEmpty() ? "" : "\n奖励：" + reward);
        boolean supply = !good.icon.isEmpty();
        if (supply) {
            good.exact = true;
            good.held = carried(stack -> ItemStack.isSameItemSameComponents(stack, good.icon));
        }
        if (!menu.activeTask()) {
            good.verb = "接取事务";
            if (!menu.canAccept()) good.refuse("今日事务已领过", "");
            return;
        }
        if (menu.activeRow() != index) {
            good.refuse(menu.activeRow() < 0 ? "先办完别城的事务" : "先办完手上的事务", "");
            return;
        }
        int done = supply ? good.held : menu.progress();
        good.verb = "交付事务";
        good.corner = "已接取";
        good.goal = new TradeGood.Goal("进度", Math.min(done, row.count()), row.count());
        if (done < row.count()) good.refusal = supply ? "还缺 " + (row.count() - done) + " 件" : "尚未完成";
    }

    @Override Note outcome(Deal deal) {
        String id = deal.good().id, status = menu.status();
        // 办理远征不改动事务，状态会被“今日已领过”盖住，具体答复都在聊天栏。
        if (id.startsWith(EXPEDITION) && (status.equals("ok") || status.equals("task_done_today"))) {
            return new Note("答复写在聊天栏", false);
        }
        return switch (status) {
            case "ok" -> null;
            case "purchased" -> new Note("已放入背包", false);
            case "exchanged" -> new Note("已放入背包 ×" + deal.count(), false);
            case "claimed" -> new Note("秘籍已放入背包", false);
            case "accepted" -> new Note("已接下事务", false);
            case "completed" -> new Note(board() ? "已交付，奖励到账" : "宗门已收货，灵石到账", false);
            case "book_ordered" -> new Note("已下单，到期来取", false);
            case "book_cancelled" -> new Note("已退还半数定金", false);
            case "missing_items" -> new Note(id.startsWith(PROCURE) || id.equals("barter") || board() ? "背包里的货不够" : "灵石不足", true);
            case "insufficient_contribution" -> new Note("宗门贡献不足", true);
            case "inventory_full" -> new Note("背包装不下", true);
            case "supply_locked" -> new Note("供货档位未到", true);
            case "supply_limit" -> new Note("已达限额", true);
            case "supply_hostile" -> new Note("该宗门不愿与你往来", true);
            case "supply_standing" -> new Note("交情未到", true);
            case "manual_requirements" -> new Note("境界或前置功法未到", true);
            case "tribute_missing" -> new Note("背包里缺少极品贡品", true);
            case "already_known" -> new Note("你已习得这本功法", true);
            case "not_ready" -> new Note("事务尚未完成", true);
            case "task_done_today" -> new Note("今日事务已领过", true);
            case "task_active" -> new Note("先办完手上的事务", true);
            case "wrong_board" -> new Note("请回接取的江湖榜交付", true);
            case "stale" -> new Note("货单已更新，请重试", true);
            case "busy" -> new Note("请稍候再试", true);
            default -> new Note("眼下办不了", true);
        };
    }
}
