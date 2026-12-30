package com.example.yuanxian.sim.runtime.commerce;

import com.example.yuanxian.player.StarterGear;
import com.example.yuanxian.drops.BeastMaterialRules;
import com.example.yuanxian.sim.commerce.CommerceRules;
import com.example.yuanxian.sim.commerce.ProductionOrders;
import com.example.yuanxian.sim.runtime.player.MentorCopies;
import com.example.yuanxian.spiritstone.SpiritStoneDenominations;
import com.example.yuanxian.spiritstone.SpiritStoneStorage;
import java.math.BigInteger;
import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.component.DataComponentType;
import com.example.yuanxian.item.ModDataComponents;

/** Copy-plan-commit: a full backpack can never consume money or lose a sold item. */
public final class CommerceInventory {
    public record Plan(String result,List<ItemStack> items) { public boolean ready(){return result.equals("ok");} }
    public record Payout(String item, int count) { }
    public record OrderPlan(String result, List<ItemStack> items, Map<String, Integer> received, int price) {
        public boolean ready() { return result.equals("ok"); }
    }
    private CommerceInventory() { }
    public static Item item(String id) {
        ResourceLocation key=ResourceLocation.parse(id);
        if(id.equals("minecraft:air")||!BuiltInRegistries.ITEM.containsKey(key))throw new IllegalArgumentException("Unknown commerce item "+id);
        return BuiltInRegistries.ITEM.get(key);
    }
    /** Only loose cores of the requested realm; spend the least valuable ones first. */
    public static int coreValue(ItemStack stack, String realm) {
        if (stack.isEmpty() || orderGrade(stack, "material") == 0) return 0;
        return BeastMaterialRules.bundled().find(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString())
                .filter(v -> v.family().equals("beast_core") && v.realm().equals(realm))
                .map(BeastMaterialRules.Variant::price).orElse(0);
    }
    static boolean takeCores(List<ItemStack> copies, String realm, int count) {
        var cores = copies.subList(0, 36).stream().filter(stack -> coreValue(stack, realm) > 0)
                .sorted(Comparator.comparingInt(stack -> coreValue(stack, realm))).toList();
        for (var stack : cores) {
            int take = Math.min(count, stack.getCount());
            stack.shrink(take);
            count -= take;
            if (count == 0) return true;
        }
        return false;
    }
    public static Plan plan(List<ItemStack> original,String currency,CommerceRules.Offer offer) {
        return plan(original,currency,offer,1);
    }
    public static Plan plan(List<ItemStack> original,String currency,CommerceRules.Offer offer,int quantity) {
        return plan(original,currency,offer,quantity,original.size());
    }
    public static Plan plan(List<ItemStack> original,String currency,CommerceRules.Offer offer,int quantity,int storageSlots) {
        return plan(original,currency,offer,quantity,storageSlots,offer.pillQuality()>0?ModDataComponents.PILL_QUALITY.get():null);
    }
    static Plan plan(List<ItemStack> original,String currency,CommerceRules.Offer offer,int quantity,int storageSlots,DataComponentType<Integer> qualityType) {
        if(storageSlots<0||storageSlots>original.size())throw new IllegalArgumentException("Inventory output slots");
        if(quantity<1||quantity>CommerceIntentPayload.MAX_QUANTITY||offer.kind().equals("rest")&&quantity!=1)
            return new Plan("invalid_quantity",List.of());
        int price=Math.multiplyExact(offer.price(),quantity),count=Math.multiplyExact(offer.quantity(),quantity);
        List<ItemStack> copies=original.stream().map(ItemStack::copy).collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        ItemStack money=new ItemStack(item(currency));
        if(offer.kind().equals("sell")) {
            if(!remove(copies.subList(0,storageSlots),stack(offer,qualityType),count,offer.pillQuality(),qualityType))return new Plan("missing_items",List.of());
            if(offer.recycling()) {
                for(var payout:recyclingPayout(currency,price)) {
                    if(!insert(copies,new ItemStack(item(payout.item())),payout.count(),storageSlots,false))
                        return new Plan("inventory_full",List.of());
                }
            } else if(!insert(copies,money,price,storageSlots))return new Plan("inventory_full",List.of());
        } else {
            if(!SpiritStoneStorage.remove(copies,SpiritStoneStorage.ordinary(money),price))return new Plan("insufficient_funds",List.of());
            if(offer.kind().equals("buy")&&!insert(copies,stack(offer,qualityType),count,storageSlots))
                return new Plan("inventory_full",List.of());
        }
        return new Plan("ok",List.copyOf(copies));
    }
    /** Convert the entire quote, with the same exact denominations used by the exchange command. */
    public static List<Payout> recyclingPayout(String currency, int price) {
        var denominations=SpiritStoneDenominations.get();
        if(!denominations.tiers().getFirst().item().toString().equals(currency))
            return List.of(new Payout(currency,price));
        return denominations.decompose(BigInteger.valueOf(price)).entrySet().stream()
                .map(e->new Payout(denominations.tier(e.getKey()).item().toString(),e.getValue().intValueExact()))
                .toList();
    }
    public static OrderPlan planOrder(List<ItemStack> original, String currency, ProductionOrders.Order order,
                                      int choice, int storageSlots) {
        if (choice < 0 || choice >= order.choices().size() || storageSlots < 0 || storageSlots > original.size())
            return failedOrder("invalid_quantity");
        var copies = original.stream().map(ItemStack::copy).collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        var received = new TreeMap<String, Integer>();
        long sum = 0;
        for (var good : order.choices().get(choice)) {
            var item = item(good.item());
            int missing = order.quantity();
            for (int grade = 1; grade <= 4 && missing > 0; grade++) {
                for (int index = 0; index < storageSlots && missing > 0; index++) {
                    var stack = copies.get(index);
                    if (!stack.is(item) || orderGrade(stack, order.kind()) != grade) continue;
                    int units = Math.min(stack.getCount(), missing);
                    stack.shrink(units);
                    missing -= units;
                    sum += (long) units * good.prices().get(grade - 1);
                    received.merge(good.item() + (grade == 1 ? "" : "#" + grade), units, Integer::sum);
                }
            }
            if (missing != 0) return failedOrder("missing_items");
        }
        int price = Math.toIntExact(sum / ProductionOrders.PRICE_SCALE);
        for (var payout : recyclingPayout(currency, price)) {
            if (!insert(copies, new ItemStack(item(payout.item())), payout.count(), storageSlots, false))
                return new OrderPlan("inventory_full", List.of(), Map.of(), price);
        }
        return new OrderPlan("ok", List.copyOf(copies), Map.copyOf(received), price);
    }

    private static OrderPlan failedOrder(String result) { return new OrderPlan(result, List.of(), Map.of(), 0); }

    public static int orderGrade(ItemStack stack, String kind) {
        if (MentorCopies.bound(stack)) return 0;
        if (stack.getOrDefault(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                net.minecraft.world.item.component.CustomData.EMPTY).contains("YxCommission")) return 0;
        return switch (kind) {
            case "material" -> 1;
            case "pill" -> stack.getOrDefault(ModDataComponents.PILL_QUALITY.get(), 1);
            default -> stack.getDamageValue() == 0 && !StarterGear.isIssued(stack)
                    ? com.example.yuanxian.forging.ForgingQualityDisplay.quality(stack) : 0;
        };
    }
    public static ItemStack stack(CommerceRules.Offer offer) {
        return stack(offer,offer.pillQuality()>0?ModDataComponents.PILL_QUALITY.get():null);
    }
    static ItemStack stack(CommerceRules.Offer offer,DataComponentType<Integer> qualityType) {
        var result=new ItemStack(item(offer.item()));
        if(offer.pillQuality()>1)result.set(qualityType,offer.pillQuality());
        return result;
    }
    private static boolean remove(List<ItemStack> inventory,ItemStack type,int count,int quality,DataComponentType<Integer> qualityType) {
        for(int i=0;i<inventory.size()&&count>0;i++) {
            var s=inventory.get(i);
            // Only the explicitly quoted quality is accepted; every other component still matches.
            ItemStack candidate=s;
            if(quality==1&&Objects.equals(s.get(qualityType),1)) {
                candidate=s.copy();candidate.remove(qualityType);
            }
            if(!s.isEmpty()&&ItemStack.isSameItemSameComponents(candidate,type)) {
                int take=Math.min(count,s.getCount());s.shrink(take);count-=take;
                if(s.isEmpty())inventory.set(i,ItemStack.EMPTY);
            }
        }
        return count==0;
    }
    public static BigInteger balance(List<ItemStack> inventory,String currency) {
        ItemStack type=new ItemStack(item(currency));
        return inventory.stream().map(stack->SpiritStoneStorage.count(
                stack,SpiritStoneStorage.ordinary(type))).reduce(BigInteger.ZERO,BigInteger::add);
    }
    private static boolean insert(List<ItemStack> inventory,ItemStack type,int count,int storageSlots) {
        return insert(inventory,type,count,storageSlots,true);
    }
    private static boolean insert(List<ItemStack> inventory,ItemStack type,int count,int storageSlots,boolean requireAutomatic) {
        int remaining=SpiritStoneStorage.insertBags(inventory,type,count,requireAutomatic);
        return SpiritStoneStorage.insertLoose(inventory,type,remaining,storageSlots)==0;
    }
}
