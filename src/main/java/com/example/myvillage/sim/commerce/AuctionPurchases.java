package com.example.myvillage.sim.commerce;

import com.example.myvillage.sim.engine.NpcHeartTraining;
import com.example.myvillage.sim.engine.SimContext;
import com.example.myvillage.sim.model.Person;
import com.example.myvillage.sim.profession.ProfessionEngine;
import java.math.BigInteger;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** The ledger half of a purchase. Bids and their escrow are saved together with this ledger. */
public final class AuctionPurchases {
    public enum Kind {
        MANUAL(""), HERB("herbalist"), METAL("smith");

        private final String shop;
        Kind(String shop) { this.shop = shop; }
    }

    public record Purchase(String site, int person, Kind kind, String item, int count) { }
    public record Denomination(String grade, BigInteger units) { }

    private AuctionPurchases() { }

    public static boolean canBid(SimContext ctx, Purchase purchase) {
        var resident = ctx.state.life.residents.get(purchase.person());
        if (resident == null || !resident.siteId.equals(purchase.site())
                || ctx.state.combat.engaged.contains(purchase.person()) || !canReceive(ctx, purchase)) return false;
        return switch (purchase.kind()) {
            case MANUAL -> true;
            case HERB -> resident.role.equals("alchemist") && ProfessionEngine.view(ctx, resident.personId)
                    .filter(worker -> ctx.data.professionRules().recipes().stream().anyMatch(recipe ->
                            recipe.minimumLevel() <= worker.alchemyLevel()
                                    && recipe.ingredients().containsKey(purchase.item()))).isPresent();
            case METAL -> resident.role.equals("smith");
        };
    }

    public static Map<String, BigInteger> balance(SimContext ctx, Purchase purchase) {
        if (purchase.kind() == Kind.MANUAL) {
            var person = ctx.state.persons.get(purchase.person());
            return person == null ? Map.of() : person.stipend.balance();
        }
        var market = ctx.state.commerce.markets.get(purchase.site());
        BigInteger amount = market == null ? BigInteger.ZERO
                : market.shopStones.getOrDefault(purchase.kind().shop, BigInteger.ZERO);
        return amount.signum() == 0 ? Map.of() : Map.of("low", amount);
    }

    public static boolean hold(SimContext ctx, Purchase purchase, int price, List<Denomination> denominations) {
        if (price < 1 || !canBid(ctx, purchase)) return false;
        var paid = debit(balance(ctx, purchase), BigInteger.valueOf(price), denominations);
        if (paid == null) return false;
        if (purchase.kind() == Kind.MANUAL) ctx.state.persons.get(purchase.person()).stipend.replace(paid);
        else ctx.state.commerce.markets.get(purchase.site()).shopStones
                .put(purchase.kind().shop, paid.getOrDefault("low", BigInteger.ZERO));
        return true;
    }

    /** Uses small stones first and breaks only the larger stone needed to make change. */
    static Map<String, BigInteger> debit(Map<String, BigInteger> balance, BigInteger price,
                                        List<Denomination> denominations) {
        var after = new TreeMap<>(balance);
        BigInteger remaining = price;
        for (var tier : denominations) {
            var units = tier.units();
            var held = after.getOrDefault(tier.grade(), BigInteger.ZERO);
            var used = remaining.add(units).subtract(BigInteger.ONE).divide(units).min(held);
            if (used.signum() == 0) continue;
            after.put(tier.grade(), held.subtract(used));
            remaining = remaining.subtract(used.multiply(units));
            if (remaining.signum() <= 0) break;
        }
        if (remaining.signum() > 0) return null;
        BigInteger change = remaining.negate();
        for (var tier : denominations.reversed()) {
            if (change.signum() == 0) break;
            var split = change.divideAndRemainder(tier.units());
            if (split[0].signum() > 0) after.merge(tier.grade(), split[0], BigInteger::add);
            change = split[1];
        }
        after.values().removeIf(amount -> amount.signum() == 0);
        return after;
    }

    public static void refund(SimContext ctx, Purchase purchase, int price) {
        if (price < 1) throw new IllegalArgumentException("invalid auction refund");
        var amount = BigInteger.valueOf(price);
        if (purchase.kind() == Kind.MANUAL) {
            var person = ctx.state.persons.get(purchase.person());
            if (person != null) person.stipend.credit("low", amount);
        } else {
            var market = ctx.state.commerce.markets.get(purchase.site());
            if (market != null) market.shopStones.merge(purchase.kind().shop, amount, BigInteger::add);
        }
    }

    private static boolean canReceive(SimContext ctx, Purchase purchase) {
        if (purchase.count() < 1) return false;
        var market = ctx.state.commerce.markets.get(purchase.site());
        return switch (purchase.kind()) {
            case MANUAL -> {
                var person = ctx.state.persons.get(purchase.person());
                yield purchase.count() == 1 && person != null
                        && person.purchasedManuals.size() < Person.PURCHASED_MANUAL_LIMIT
                        && !person.purchasedManuals.containsKey(purchase.item());
            }
            case HERB -> {
                var supply = ctx.state.life.supplies.get(purchase.site());
                yield market != null && supply != null && ctx.data.professionRules().herbs().contains(purchase.item())
                        && purchase.count() <= ProfessionEngine.stockCapacity(ctx, purchase.site()) - supply.stock;
            }
            case METAL -> market != null && market.revision < Long.MAX_VALUE
                    && ctx.data.commerceRules().offers().stream().anyMatch(offer ->
                            offer.role().equals(purchase.kind().shop) && offer.kind().equals("buy")
                                    && offer.stockKey().equals(purchase.item())
                                    && purchase.count() <= offer.capacity() - market.items.getOrDefault(purchase.item(), 0));
        };
    }

    public static boolean deliver(SimContext ctx, Purchase purchase) {
        if (!canReceive(ctx, purchase)) return false;
        switch (purchase.kind()) {
            case MANUAL -> ctx.state.persons.get(purchase.person()).purchasedManuals.put(purchase.item(), false);
            case HERB -> {
                var supply = ctx.state.life.supplies.get(purchase.site());
                supply.herbStock.merge(purchase.item(), purchase.count(), Integer::sum);
                supply.stock += purchase.count();
            }
            case METAL -> {
                var market = ctx.state.commerce.markets.get(purchase.site());
                market.items.merge(purchase.item(), purchase.count(), Integer::sum);
                market.revision++;
            }
        }
        return true;
    }

    /** Study one owned manual during daily settlement, including after a work day. */
    public static void study(SimContext ctx, Person person) {
        for (var manual : person.purchasedManuals.entrySet()) {
            if (manual.getValue()) continue;
            if (manual.getKey().startsWith("yuanxian:")) {
                var id = manual.getKey().substring("yuanxian:".length());
                if (ctx.data.npcHearts().get(id) != null) {
                    NpcHeartTraining.found(ctx, person, id);
                    NpcHeartTraining.study(ctx, person);
                    if (!person.hearts.learned().contains(id)) continue;
                }
            }
            manual.setValue(true);
            return;
        }
    }
}
