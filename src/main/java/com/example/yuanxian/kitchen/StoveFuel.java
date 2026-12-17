package com.example.yuanxian.kitchen;

import com.example.yuanxian.spiritstone.SpiritStoneDenominations;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** 木炭和各阶灵料分别记剩余份数，灵火由所有高阶菜共用。 */
final class StoveFuel {
    private final int[] batches = new int[FoodTier.MAX];
    private int fire;

    int fire() { return fire; }
    int remaining(int tier) { return batches[tier - 1]; }

    static int stonesNeeded(int cost, int balance, int units) {
        return balance >= cost ? 0 : Math.ceilDiv(cost - balance, units);
    }

    boolean ready(int tier, ItemStack fuel) {
        var heat = KitchenRules.get().heat(tier);
        if (heat.usesCharcoal()) return remaining(tier) > 0 || fuel.is(Items.CHARCOAL);
        if (fire >= heat.fireCost()) return true;
        int value = heat.units(fuel);
        return value > 0 && fuel.getCount() >= stonesNeeded(heat.fireCost(), fire, value);
    }

    /** 在同一次服务端出锅检查后调用。 */
    void spend(int tier, ItemStack fuel, ItemStack catalyst) {
        var rules = KitchenRules.get();
        var heat = rules.heat(tier);
        if (remaining(tier) == 0) {
            if (heat.usesCharcoal()) {
                fuel.shrink(1);
                batches[tier - 1] = rules.charcoalBatches;
            } else {
                catalyst.shrink(1);
                batches[tier - 1] = rules.catalystBatches;
            }
        }
        batches[tier - 1]--;
        if (heat.usesCharcoal()) return;
        if (fire < heat.fireCost()) {
            // 只在出锅时补足差额。下品恰好按点消耗，不会形成可带到五阶的余火。
            int value = heat.units(fuel);
            int needed = stonesNeeded(heat.fireCost(), fire, value);
            fuel.shrink(needed);
            fire += needed * value;
        }
        fire -= heat.fireCost();
    }

    void save(CompoundTag tag) {
        tag.putIntArray("batches", batches.clone());
        tag.putInt("fire", fire);
    }

    void load(CompoundTag tag) {
        var rules = KitchenRules.get();
        int[] stored = tag.getIntArray("batches");
        for (int i = 0; i < batches.length; i++) {
            int limit = i == 0 ? rules.charcoalBatches : rules.catalystBatches;
            batches[i] = i < stored.length ? Math.clamp(stored[i], 0, limit - 1) : 0;
        }
        int max = SpiritStoneDenominations.get().tiers().getLast().units().intValueExact();
        fire = Math.clamp(tag.getInt("fire"), 0, max - 1);
    }
}
