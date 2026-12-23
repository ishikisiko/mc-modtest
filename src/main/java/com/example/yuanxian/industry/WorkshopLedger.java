package com.example.yuanxian.industry;

import com.example.yuanxian.sim.runtime.economy.EconomyInventory;
import com.example.yuanxian.spiritstone.SpiritStoneSources;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** The customer, stock and reserved time slots live together in the overworld, not on an NPC projection. */
final class WorkshopLedger extends SavedData {
    static final int DAY = 24000;
    private static final TradeRates RATES = TradeRates.RATES;
    private final CompoundTag shops;
    private long elapsed;

    private WorkshopLedger() { this(new CompoundTag()); }
    private WorkshopLedger(CompoundTag saved) {
        elapsed = saved.getLong("Elapsed");
        shops = saved.getCompound("Shops");
    }

    static WorkshopLedger get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(
                new Factory<>(WorkshopLedger::new, (tag, registries) -> new WorkshopLedger(tag)), "yuanxian_workshops");
    }

    static void tick(ServerTickEvent.Post event) {
        var server = event.getServer();
        if (server.getPlayerCount() == 0 || server.getTickCount() % 20 != 0) return;
        var ledger = get(server.overworld());
        if (!ledger.shops.isEmpty()) {
            ledger.elapsed += 20;
            ledger.setDirty();
        }
    }

    @Override public CompoundTag save(CompoundTag output, HolderLookup.Provider registries) {
        output.putLong("Elapsed", elapsed);
        output.put("Shops", shops.copy());
        return output;
    }

    private static CompoundTag section(CompoundTag parent, String key) {
        if (!parent.contains(key, Tag.TAG_COMPOUND)) parent.put(key, new CompoundTag());
        return parent.getCompound(key);
    }

    static ListTag saveItems(ServerPlayer player, List<ItemStack> items) {
        var contents = new ListTag();
        for (var item : items) if (!item.isEmpty()) contents.add(item.save(player.registryAccess()));
        return contents;
    }

    static List<ItemStack> items(ServerPlayer player, CompoundTag order, String key) {
        var result = new ArrayList<ItemStack>();
        for (var element : order.getList(key, Tag.TAG_COMPOUND)) {
            var stack = ItemStack.parse(player.registryAccess(), element);
            if (stack.isEmpty()) return List.of();
            result.add(stack.get());
        }
        return result;
    }

    static String charge(SpiritStoneSources.Access access, List<ItemStack> inventory, int cost) {
        String payment = EconomyInventory.collectStones(inventory, cost);
        if (!payment.equals("ok")) return payment.equals("inventory_full") ? "请给找零留出空位" : "灵石不足";
        return access.commit(inventory) ? "" : "背包已变动，请重新核价";
    }

    static boolean give(List<ItemStack> inventory, List<ItemStack> stacks) {
        for (var stack : stacks)
            if (!EconomyInventory.insert(inventory, stack, stack.getCount(), false)) return false;
        return true;
    }

    void selectSupplier(String site, UUID customer) {
        section(shops, "Suppliers").putString(customer.toString(), site);
        setDirty();
    }

    String supplier(UUID customer) { return shops.getCompound("Suppliers").getString(customer.toString()); }

    Account account(String site, UUID customer) {
        return new Account(site, customer);
    }

    final class Account {
        final String site;
        final UUID customer;
        final CompoundTag shop;
        final CompoundTag data;

        private Account(String site, UUID customer) {
            this.site = site;
            this.customer = customer;
            shop = section(shops, site);
            data = section(section(shop, "Customers"), customer.toString());
        }

        long now() { return elapsed; }
        void changed() { setDirty(); }
        int credit() { return data.getInt("Credit"); }
        boolean pending() { return data.contains("Order"); }
        CompoundTag order() { return data.getCompound("Order"); }
        boolean owned() { return data.contains("Line"); }
        CompoundTag line() { return data.getCompound("Line"); }
        int debt() { return line().getInt("Debt"); }
        boolean moving() { return line().getBoolean("Moving"); }
        IndustrialRecipe commissioned() { return IndustryRules.recipe(order().getString("Recipe")); }
        IndustrialRecipe installed() { return IndustryRules.recipe(line().getString("Recipe")); }
        boolean cancellable() { return pending() && now() < order().getLong("Start"); }
        int secondsLeft() { return (int)Math.max(0, Math.ceilDiv(order().getLong("Ready") - now(), 20)); }

        private long period() { return now() / ((long) DAY * RATES.shopRestockDays()); }

        private CompoundTag consumed() {
            if (shop.getLong("Restock") != period()) {
                shop.putLong("Restock", period());
                shop.remove("Consumed");
                changed();
            }
            return section(shop, "Consumed");
        }

        int remaining(String product) { return Math.max(0, RATES.stock(product) - consumed().getInt(product)); }

        void debit(Map<String,Integer> needs) {
            var stock = consumed();
            needs.forEach((key, n) -> stock.putInt(key, stock.getInt(key) + n));
            changed();
        }

        private int vacantLane() {
            int result = 0;
            for (int i = 1; i < RATES.ordersPerShop(); i++)
                if (shop.getLong("Lane" + i) < shop.getLong("Lane" + result)) result = i;
            return result;
        }

        long start() { return Math.max(shop.getLong("Lane" + vacantLane()), now() + RATES.shopDelay()); }

        int withholding(WorkshopQuote quote) {
            if (!quote.managed() || debt() <= 0 || installed() != quote.product()) return 0;
            int credit = line().getInt("Unit");
            return Math.min(quote.quantity() / IndustryRules.config().deliveryShare(), Math.ceilDiv(debt(), credit));
        }

        String submit(ServerPlayer player, WorkshopQuote quote) {
            if (pending()) return "请先领取上次委托";
            if (quote.managed() && (!owned() || moving() || !WorkshopContracts.layout(this).serves(quote.plan())))
                return "这条产线无法完成工单";
            for (var entry : quote.plan().missing().entrySet()) {
                if (remaining(entry.getKey()) < entry.getValue())
                    return "缺货：" + com.example.yuanxian.forging.ForgingIngredients.description(entry.getKey()).getString();
            }
            var access = SpiritStoneSources.open(player);
            var inventory = access.copies();
            var supplied = quote.withdraw(inventory);
            if (supplied == null) return "自备材料已变动";
            int withheld = withholding(quote);
            var output = quote.produce(player, withheld);
            if (output.isEmpty()) return "无法交货";
            int lane = vacantLane();
            var ticket = new CompoundTag();
            ticket.putString("Recipe", quote.product().id());
            ticket.putInt("Count", quote.quantity());
            ticket.putBoolean("Suit", quote.suit());
            ticket.putInt("Paid", quote.total());
            ticket.putInt("Credit", quote.credit());
            ticket.putInt("Repay", Math.min(debt(), withheld * line().getInt("Unit")));
            ticket.putInt("Withheld", withheld);
            ticket.putInt("Lane", lane);
            ticket.putLong("Previous", shop.getLong("Lane" + lane));
            ticket.putLong("Start", start());
            ticket.putLong("Ready", start() + 20L * quote.seconds());
            ticket.putLong("Period", period());
            ticket.put("Inputs", saveItems(player, supplied));
            ticket.put("Goods", saveItems(player, output));
            var purchased = new CompoundTag();
            quote.plan().missing().forEach(purchased::putInt);
            ticket.put("Purchased", purchased);
            String error = charge(access, inventory, quote.total());
            if (!error.isEmpty()) return error;
            debit(quote.plan().missing());
            shop.putLong("Lane" + lane, ticket.getLong("Ready"));
            data.put("Order", ticket);
            changed();
            return "";
        }

        String settle(ServerPlayer player, boolean cancel) {
            if (!pending()) return "当前没有委托";
            var order = order();
            if (cancel && !cancellable()) return "已经开工";
            if (!cancel && secondsLeft() > 0) return "尚未完工";
            var access = SpiritStoneSources.open(player);
            var inventory = access.copies();
            String key = cancel ? "Inputs" : "Goods";
            var delivery = items(player, order, key);
            if (delivery.size() != order.getList(key, Tag.TAG_COMPOUND).size()) return "请核对工单物品";
            if (cancel && !EconomyInventory.returnStones(inventory, BigInteger.valueOf(order.getInt("Paid"))))
                return "请先给退款留出空位";
            if (!give(inventory, delivery)) return "背包空间不足，货物仍在柜台";
            if (!access.commit(inventory)) return "背包已变动，请重试";
            if (cancel) {
                if (period() == order.getLong("Period")) {
                    var purchases = order.getCompound("Purchased");
                    var stock = consumed();
                    for (var id : purchases.getAllKeys())
                        stock.putInt(id, Math.max(0, stock.getInt(id) - purchases.getInt(id)));
                }
                String lane = "Lane" + order.getInt("Lane");
                if (shop.getLong(lane) == order.getLong("Ready")) shop.putLong(lane, order.getLong("Previous"));
            } else {
                data.putInt("Credit", Math.min(RATES.budgetCap(), credit() + order.getInt("Credit")));
                if (owned()) line().putInt("Debt", Math.max(0, debt() - order.getInt("Repay")));
            }
            data.remove("Order");
            changed();
            return "";
        }
    }
}
