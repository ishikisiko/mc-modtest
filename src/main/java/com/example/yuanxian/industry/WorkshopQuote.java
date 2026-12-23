package com.example.yuanxian.industry;

import com.example.yuanxian.forging.ForgingCosts;
import com.example.yuanxian.forging.ForgingIngredients;
import com.example.yuanxian.forging.MaterialGrades;
import com.example.yuanxian.sim.commerce.ProductionOrderRules;
import com.example.yuanxian.spiritstone.SpiritStoneStorage;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** One immutable invoice. The planner subtracts intermediate goods before expanding their ingredients. */
record WorkshopQuote(IndustrialRecipe product, int batches, int quality, boolean suit, boolean managed,
                     LinePlanner.Plan plan, int materials, int power, int labor, int finishing, int seconds) {
    private static final TradeRates RATES = TradeRates.RATES;

    int total() { return materials + power + labor + finishing; }
    int quantity() { return suit ? 4 : product.count() * batches; }
    int credit() { return managed ? 0 : labor * RATES.historyCreditPercent() / 100; }

    static boolean available(IndustrialRecipe recipe) {
        return !recipe.route().equals("return") && !recipe.station().equals("alchemy");
    }

    private static boolean usable(ItemStack stack) {
        return !stack.isEmpty() && !stack.has(DataComponents.BLOCK_ENTITY_DATA) && !stack.has(DataComponents.CUSTOM_NAME)
                && !stack.isDamageableItem() && !SpiritStoneStorage.isBag(stack) && !MachineBuffer.protectedCore(stack)
                && !IndustryRules.id(stack).endsWith("_spirit_stone");
    }

    private static Map<String,Integer> stock(List<ItemStack> inventory) {
        var result = new LinkedHashMap<String,Integer>();
        for (var stack : inventory) {
            if (!usable(stack)) continue;
            result.merge(IndustryRules.id(stack), stack.getCount(), Integer::sum);
            for (String tag : MachineBuffer.tags()) if (ForgingIngredients.matches(tag, stack))
                result.merge(tag, stack.getCount(), Integer::sum);
        }
        return result;
    }

    List<ItemStack> withdraw(List<ItemStack> inventory) {
        if (plan.supplied().isEmpty()) return List.of();
        var eligible = inventory.stream().map(s -> usable(s) ? s : ItemStack.EMPTY).toList();
        var reservation = ForgingCosts.reserve(eligible, plan.supplied()).orElse(null);
        if (reservation == null) return null;
        for (int i = 0; i < inventory.size(); i++)
            if (!eligible.get(i).isEmpty()) inventory.set(i, reservation.remaining().get(i));
        return reservation.consumed();
    }

    static WorkshopQuote create(IndustrialRecipe step, int batches, int quality, boolean suit,
                                boolean managed, List<ItemStack> contributions) {
        if (!available(step) || batches < 1 || batches > 16 || quality < 1 || quality > 4
                || step.equipment() && batches != 1 || !step.equipment() && quality != 1) return null;
        var targets = suit ? IndustryRules.suit(step) : List.of(step);
        if (suit && targets.size() != 4) return null;
        var requests = targets.stream().map(product -> new LinePlanner.Request(product, product.count() * batches)).toList();
        var plan = IndustryRules.planner().plan(requests, stock(contributions), LinePlanner.Route.DEEP);
        if (!RATES.rawPrices().keySet().containsAll(plan.missing().keySet())) return null;
        int price = RATES.cost(plan.missing());
        int power = Math.ceilDiv(plan.energy(), IndustryRules.config().energyPerStone());
        int duration = 0, labor = 0, seals = 0;
        for (var entry : plan.batches().entrySet()) {
            var process = entry.getKey();
            int count = entry.getValue();
            if (process.station().equals("talisman")) seals += count;
            duration += count * process.seconds();
            if (!process.equipment()) labor += RATES.laborPerBatch().get(process.realm()) * count;
        }
        power += Math.ceilDiv(seals, IndustryRules.config().talismanYield());
        int finishing = 0;
        if (step.equipment()) {
            var material = IndustryRules.equipment(step).definition().infusionMaterial();
            int rank = MaterialGrades.forIngot(material).rank();
            int assembly = targets.size() * RATES.equipmentLabor().get(step.realm());
            int standard = TradeRates.percent(assembly, RATES.gradeLabor().get(rank - 1));
            int qualityRate = ProductionOrderRules.get().equipmentQuality().get(quality - 1);
            finishing = TradeRates.percent(standard, qualityRate) - (managed ? standard : 0);
            duration = TradeRates.percent(duration, qualityRate);
        }
        if (managed) {
            int net = price + power;
            labor = TradeRates.percent(net, RATES.carePercent());
            price += TradeRates.percent(price, RATES.purchasePercent());
        }
        return new WorkshopQuote(step, batches, quality, suit, managed, plan, price, power, labor, finishing, duration);
    }

    List<ItemStack> produce(ServerPlayer player, int withheld) {
        var result = new ArrayList<ItemStack>();
        for (var recipe : suit ? IndustryRules.suit(product) : List.of(product)) {
            for (int n = 0; n < batches; n++) {
                var stack = IndustryOutputs.result(recipe, player, quality).getFirst();
                if (!managed && recipe.equipment())
                    CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putBoolean("YxCommission", true));
                int share = Math.min(withheld, stack.getCount());
                stack.shrink(share);
                withheld -= share;
                if (!stack.isEmpty()) result.add(stack);
            }
        }
        // Every whole batch was paid for; send the exact remainders and container returns to its owner once.
        for (var entry : plan.surplus().entrySet()) {
            var stack = IndustryRules.stack(entry.getKey(), 1);
            for (int left = entry.getValue(); left > 0; left -= stack.getMaxStackSize())
                result.add(stack.copyWithCount(Math.min(left, stack.getMaxStackSize())));
        }
        return result;
    }
}
