package com.example.yuanxian.industry;

import com.example.yuanxian.arrayterminal.ArrayBlueprint.Cell;
import com.example.yuanxian.forging.MaterialGrades;
import com.example.yuanxian.sim.runtime.economy.EconomyInventory;
import com.example.yuanxian.spiritstone.SpiritStoneSources;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** The ticket identifies a single paid bill in SavedData. Copying or losing the paper never copies machinery. */
final class WorkshopContracts {
    private static final TradeRates RATES = TradeRates.RATES;
    private WorkshopContracts() {}

    record Bid(WorkshopLayout layout, List<String> hardware, int value, int allowance, int installation,
               int credit, int unit, int demand) {
        int cash(boolean finance) {
            int due = finance ? TradeRates.percent(value, RATES.depositPercent()) : value;
            return installation - credit + Math.max(0, due - allowance);
        }
        int debt() { return cash(false) - cash(true); }
    }

    static WorkshopLayout layout(WorkshopLedger.Account account) {
        var mode = account.line().getBoolean("Segment") ? LinePlanner.Route.MANUAL : LinePlanner.Route.DEEP;
        return WorkshopLayout.forProduct(account.installed(), mode);
    }

    static Bid price(WorkshopLedger.Account account, IndustrialRecipe step, List<ItemStack> offered, boolean segment) {
        var route = segment ? LinePlanner.Route.MANUAL : LinePlanner.Route.DEEP;
        var layout = WorkshopLayout.forProduct(step, route);
        var hardware = new ArrayList<String>();
        int allowance = 0;
        for (var entry : layout.stations().entrySet()) {
            if (entry.getValue() > 0 || entry.getKey().equals("mining")) continue;
            String id = IndustryRules.stationBlock(entry.getKey(), 0);
            var plain = IndustryRules.stack(id, 1);
            if (offered.stream().anyMatch(s -> ItemStack.isSameItemSameComponents(plain, s))) {
                hardware.add(id);
                allowance += IndustryRules.config().machinePrices().get(entry.getKey());
            }
        }
        int value = layout.value();
        int fee = TradeRates.percent(value, RATES.stationFeePercent());
        int credit = Math.min(fee, account.credit());
        int unit = 0;
        if (!segment && MaterialGrades.forIngot(step.product()) != null && step.count() >= IndustryRules.config().deliveryShare()) {
            var sample = WorkshopQuote.create(step, 1, 1, false, false, List.of());
            if (sample != null) unit = Math.max(1, (sample.materials() + sample.power()) / step.count());
        }
        int loan = Math.max(0, value - Math.max(allowance, TradeRates.percent(value, RATES.depositPercent())));
        return new Bid(layout, List.copyOf(hardware), value, allowance, fee, credit, unit, unit == 0 ? 0 : Math.ceilDiv(loan, unit));
    }

    static String buy(ServerPlayer player, WorkshopLedger.Account account, IndustrialRecipe step, Bid bid,
                      boolean finance, boolean segment) {
        if (account.owned() || account.pending()) return "请先结清本店的工单和产线";
        String demand = "Demand:" + step.product();
        if (finance && (bid.unit() == 0 || bid.debt() == 0 || bid.demand() > account.remaining(demand)))
            return "本期收购余量不足以抵款";
        var access = SpiritStoneSources.open(player);
        var inventory = access.copies();
        var contributed = new ArrayList<ItemStack>();
        for (String id : bid.hardware()) {
            var stack = IndustryRules.stack(id, 1);
            if (!EconomyInventory.remove(inventory.subList(0, 36), stack, 1)) return "自带设备已变动";
            contributed.add(stack);
        }
        var line = new CompoundTag();
        line.putUUID("Id", UUID.randomUUID());
        line.putString("Recipe", step.id());
        line.putBoolean("Segment", segment);
        line.putInt("Debt", finance ? bid.debt() : 0);
        line.putInt("Unit", bid.unit());
        line.put("Contributed", WorkshopLedger.saveItems(player, contributed));
        String error = WorkshopLedger.charge(access, inventory, bid.cash(finance));
        if (!error.isEmpty()) return error;
        if (finance) account.debit(Map.of(demand, bid.demand()));
        account.data.put("Line", line);
        account.data.putInt("Credit", account.credit() - bid.credit());
        account.changed();
        return "";
    }

    static String settle(ServerPlayer player, WorkshopLedger.Account account, boolean exit) {
        if (account.debt() <= 0 || account.pending()) return "请先领完在制工单";
        var access = SpiritStoneSources.open(player);
        var inventory = access.copies();
        if (exit) {
            var returned = WorkshopLedger.items(player, account.line(), "Contributed");
            if (!WorkshopLedger.give(inventory, returned) || !access.commit(inventory)) return "请先给自带设备留出空位";
            account.data.remove("Line");
        } else {
            String error = WorkshopLedger.charge(access, inventory, account.debt());
            if (!error.isEmpty()) return error;
            account.line().putInt("Debt", 0);
        }
        account.changed();
        return "";
    }

    static String move(ServerPlayer player, WorkshopLedger.Account account) {
        if (!account.owned() || account.debt() > 0 || account.pending()) return "先付清设备款并领完工单";
        var paper = IndustryRules.stack("yuanxian:workshop_blueprint", 1);
        WorkshopBlueprint.issue(paper, account);
        var access = SpiritStoneSources.open(player);
        var inventory = access.copies();
        if (!EconomyInventory.insert(inventory, paper, 1, false) || !access.commit(inventory)) return "请给图纸留出空位";
        account.line().putBoolean("Moving", true);
        account.changed();
        return "";
    }

    static WorkshopLedger.Account verify(ServerPlayer player, CompoundTag tag) {
        if (!tag.hasUUID("Contract") || !tag.hasUUID("Owner") || !tag.getUUID("Owner").equals(player.getUUID())) return null;
        var account = WorkshopLedger.get(player.serverLevel()).account(tag.getString("Site"), player.getUUID());
        var line = account.line();
        if (!account.moving() || account.pending() || account.debt() != 0 || !line.hasUUID("Id")
                || !line.getUUID("Id").equals(tag.getUUID("Contract")) || account.installed() == null) return null;
        return account;
    }

    static Map<Item,Integer> parts(List<Cell> cells) {
        var parts = new HashMap<Item,Integer>();
        for (var cell : cells) {
            if (cell.air() || cell.state().getBlock() instanceof MachineBlock && cell.state().getValue(MachineBlock.PART) != 0)
                continue;
            parts.merge(cell.item(), 1, Integer::sum);
        }
        return parts;
    }

    static void finish(ServerPlayer player, WorkshopLedger.Account account, Map<Item,Integer> bill, List<Cell> placed) {
        var used = parts(placed);
        account.data.remove("Line");
        account.changed();
        // Already installed parts were left untouched. Their paid equivalents belong to the customer.
        bill.forEach((item, n) -> {
            for (int left = n - used.getOrDefault(item, 0); left > 0; ) {
                var stack = item.getDefaultInstance();
                stack.setCount(Math.min(left, stack.getMaxStackSize()));
                left -= stack.getCount();
                player.getInventory().placeItemBackInInventory(stack);
            }
        });
    }
}
