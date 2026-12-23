package com.example.yuanxian.industry;

import com.example.yuanxian.sim.runtime.economy.EconomyInventory;
import com.example.yuanxian.spiritstone.SpiritStoneSources;
import java.math.BigInteger;
import java.util.List;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;

/** Local cases settle at the counter. Long-distance consignments occupy one regional demand slot. */
public final class WorkshopFreight {
    public static final List<String> GOODS = List.of("yuanxian:local_medicine", "yuanxian:sealed_medicine", "yuanxian:cold_parcel");
    private static final TradeRates RATES = TradeRates.RATES;
    private static final String WAYBILL = "yuanxian:priority_waybill";
    private WorkshopFreight() {}

    public static boolean supply(ServerPlayer player, String id) {
        if (player.isCreative()) return true;
        if (!id.equals("yuanxian:defense_arms") && !id.equals("yuanxian:defense_medicine") && !id.equals("yuanxian:defense_stone")) {
            player.getMainHandItem().shrink(1);
            return true;
        }
        var access = SpiritStoneSources.open(player);
        var inventory = access.copies();
        int slot = access.indexOf(player.getMainHandItem());
        if (slot < 0) return false;
        inventory.get(slot).shrink(1);
        int reward = RATES.offer(id, IndustryRules.config().defenseMarkup());
        return EconomyInventory.returnStones(inventory, BigInteger.valueOf(reward)) && access.commit(inventory);
    }

    static int price(int kind) {
        var config = IndustryRules.config();
        return RATES.offer(GOODS.get(kind), kind == 0 ? config.proposalMarkup() : config.freightMarkup());
    }

    static String destination(String region, int choice) {
        var destinations = RATES.freightDestinations().stream().filter(r -> !r.equals(region)).toList();
        return destinations.get(Math.floorMod(choice, destinations.size()));
    }

    private static WorkshopLedger.Account counter(ServerPlayer player, String region) {
        return WorkshopLedger.get(player.serverLevel()).account("freight/" + region, player.getUUID());
    }

    private static long cycle(WorkshopLedger.Account counter, boolean local) {
        return counter.now() / (WorkshopLedger.DAY * (local ? RATES.shortOrderDays() : RATES.freightDays()));
    }

    static int remaining(WorkshopLedger.Account counter, boolean local) {
        String key = local ? "Local" : "Freight";
        if (counter.shop.getLong(key + "Round") != cycle(counter, local)) return RATES.ordersPerShop();
        return Math.max(0, RATES.ordersPerShop() - counter.shop.getInt(key + "Used"));
    }

    static int remaining(ServerPlayer player, String destination) {
        return remaining(counter(player, destination), false);
    }

    static CompoundTag current(WorkshopLedger.Account account) {
        var job = account.data.getCompound("Freight");
        if (!job.isEmpty() && !job.contains("Ready") && job.getLong("Deadline") <= account.now()) {
            account.data.remove("Freight");
            account.changed();
            return new CompoundTag();
        }
        return job;
    }

    static String accept(ServerPlayer player, WorkshopLedger.Account account, int kind, String destination) {
        if (!current(account).isEmpty()) return "请先交割上次货单";
        boolean local = kind == 0;
        var market = local ? account : counter(player, destination);
        int spaces = remaining(market, local);
        if (spaces == 0) return "本轮收货已满";
        long round = cycle(market, local);
        var ticket = new CompoundTag();
        ticket.putString("Destination", destination);
        ticket.putInt("Kind", kind);
        ticket.putInt("Price", price(kind));
        ticket.putLong("Deadline", account.now() + (long) WorkshopLedger.DAY * (local ? RATES.shortOrderDays() : RATES.freightDays()));
        String key = local ? "Local" : "Freight";
        market.shop.putLong(key + "Round", round);
        market.shop.putInt(key + "Used", RATES.ordersPerShop() - spaces + 1);
        account.data.put("Freight", ticket);
        account.changed();
        return "";
    }

    static String handIn(ServerPlayer player, WorkshopLedger.Account account, boolean rush) {
        var job = current(account);
        if (job.isEmpty()) return "货单已过期，请重新接单";
        int kind = job.getInt("Kind");
        var access = SpiritStoneSources.open(player);
        var inventory = access.copies();
        var config = IndustryRules.config();
        if (!job.contains("Ready")) {
            if (!EconomyInventory.remove(inventory, IndustryRules.stack(GOODS.get(kind), 1), 1)) return "缺少约定货物";
            if (kind != 0) {
                if (!access.commit(inventory)) return "背包已变动";
                job.putLong("Ready", account.now() + config.loadTicks());
                account.changed();
                return "";
            }
        }
        if (kind != 0 && job.getLong("Ready") > account.now()) {
            if (!rush || job.getLong("Ready") <= account.now() + config.rushTicks()) return "正在装车";
            if (!EconomyInventory.remove(inventory, IndustryRules.stack(WAYBILL, 1), 1) || !access.commit(inventory))
                return "缺少商路加急";
            job.putLong("Ready", account.now() + config.rushTicks());
            account.changed();
            return "";
        }
        if (!EconomyInventory.returnStones(inventory, BigInteger.valueOf(job.getInt("Price"))) || !access.commit(inventory))
            return "请给货款留出空位";
        if (kind != 0) {
            var market = counter(player, job.getString("Destination"));
            market.data.putInt("Allowance", market.data.getInt("Allowance") + 1);
        }
        account.data.remove("Freight");
        account.changed();
        return "";
    }

    static int allowance(ServerPlayer player, String destination) {
        return counter(player, destination).data.getInt("Allowance");
    }

    static String purchase(ServerPlayer player, String destination) {
        var market = counter(player, destination);
        int tokens = market.data.getInt("Allowance");
        String item = RATES.specialties().get(destination);
        int units = RATES.allowanceUnits();
        if (tokens < 1 || market.remaining(item) < units) return "采购额度或当地库存不足";
        var access = SpiritStoneSources.open(player);
        var inventory = access.copies();
        if (!EconomyInventory.collectStones(inventory, RATES.rawPrices().get(item) * units).equals("ok")) return "灵石不足";
        if (!EconomyInventory.insert(inventory, IndustryRules.stack(item, 1), units, false) || !access.commit(inventory))
            return "请给特产留出空位";
        market.debit(Map.of(item, units));
        market.data.putInt("Allowance", tokens - 1);
        return "";
    }
}
