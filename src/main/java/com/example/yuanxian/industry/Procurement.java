package com.example.yuanxian.industry;

import com.example.yuanxian.forging.ForgingIngredients;
import com.example.yuanxian.golem.GolemInventory;
import com.example.yuanxian.sim.runtime.WorldSimRuntime;
import com.example.yuanxian.spiritstone.SpiritStoneSources;
import java.util.List;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** A bounded allowance, not a second wallet. Never part of a copied work order or blueprint. */
final class Procurement {
    private static final TradeRates RATES = TradeRates.RATES;
    private String site = "";
    int limit;
    int remaining;

    void stop() {
        site = "";
        limit = remaining = 0;
    }

    boolean authorize(ServerPlayer owner, int unit, int total) {
        String store = WorkshopLedger.get(owner.serverLevel()).supplier(owner.getUUID());
        if (store.isEmpty() || unit < 1 || unit > 999 || total < 1 || total > RATES.budgetCap()) return false;
        site = store;
        limit = unit;
        remaining = total;
        return true;
    }

    CompoundTag save() {
        var tag = new CompoundTag();
        tag.putString("Shop", site);
        tag.putInt("Limit", limit);
        tag.putInt("Budget", remaining);
        return tag;
    }

    void load(CompoundTag tag) {
        site = tag.getString("Shop");
        limit = Math.clamp(tag.getInt("Limit"), 0, 999);
        remaining = Math.clamp(tag.getInt("Budget"), 0, RATES.budgetCap());
    }

    private static ItemStack goods(String id) {
        if (!id.startsWith("#")) return IndustryRules.stack(id, 1);
        return ForgingIngredients.display(id, List.of());
    }

    MachineEntity.State deliver(ServerPlayer owner, MachineBuffer buffer, Map<String,Integer> needs) {
        if (remaining <= 0 || needs.isEmpty() || site.isEmpty()) return null;
        if (owner == null || !owner.isAlive() || owner.isSpectator()) return MachineEntity.State.OWNER;
        var sim = WorldSimRuntime.sim().orElse(null);
        if (sim == null || sim.commerce(site).isEmpty()) return MachineEntity.State.PURCHASE;
        var market = WorkshopLedger.get(owner.serverLevel()).account(site, owner.getUUID());
        var failure = MachineEntity.State.PURCHASE;
        for (var e : needs.entrySet()) {
            String id = e.getKey();
            // Only actual leaf materials have a quote. Never buy a finished product to fill a missing station.
            if (!RATES.rawPrices().containsKey(id)) continue;
            var stack = goods(id);
            if (!ForgingIngredients.matches(id, stack) || MachineBuffer.protectedCore(stack)) continue;
            int price = TradeRates.percent(RATES.rawPrices().get(id), 100 + RATES.purchasePercent());
            if (price > limit) { failure = MachineEntity.State.PRICE; continue; }
            int count = Math.min(Math.min(e.getValue(), market.remaining(id)), Math.min(stack.getMaxStackSize(), remaining / price));
            if (count < 1) {
                if (remaining < price) failure = MachineEntity.State.BUDGET;
                continue;
            }
            var proposal = GolemInventory.copy(buffer);
            stack.setCount(count);
            if (!MachineBuffer.fits(proposal, List.of(stack), false)) return MachineEntity.State.BUFFER;
            var access = SpiritStoneSources.open(owner);
            int sum = price * count;
            if (!WorkshopLedger.charge(access, access.copies(), sum).isEmpty()) return MachineEntity.State.PAYMENT;
            market.debit(Map.of(id, count));
            remaining -= sum;
            GolemInventory.commit(buffer, proposal);
            return MachineEntity.State.PURCHASE;
        }
        return failure;
    }
}
