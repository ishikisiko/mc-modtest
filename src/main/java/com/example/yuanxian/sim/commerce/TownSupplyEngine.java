package com.example.yuanxian.sim.commerce;

import com.example.yuanxian.sim.engine.SimContext;
import com.example.yuanxian.sim.model.PlayerMember;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

public final class TownSupplyEngine {
    public record BookOrder(String site, long readyDay, String mode, int paid, List<String> manuals,
                            List<Integer> prices) {
        public BookOrder {
            manuals = List.copyOf(manuals);
            prices = List.copyOf(prices);
            if (site.isBlank() || readyDay < 0 || paid < 1 || manuals.isEmpty() || manuals.size() > 3
                    || manuals.size() != prices.size() || prices.stream().anyMatch(price -> price < paid)
                    || !List.of("search", "named", "heaven", "legacy", "art").contains(mode)
                    || !mode.equals("search") && (manuals.size() != 1 || paid != prices.getFirst()))
                throw new IllegalArgumentException("寻书回执无效");
        }
    }

    private TownSupplyEngine() { }

    public static PlayerMember ensure(SimContext ctx, String player) {
        return ctx.state.playerMembers.computeIfAbsent(player, id -> {
            var member = new PlayerMember();
            member.playerId = id;
            return member;
        });
    }

    public static int points(SimContext ctx, String player) {
        var member = ctx.state.playerMembers.get(player);
        return member == null ? 0 : member.townSupplyRep;
    }

    public static String orderKind(ProductionOrders.Order order) {
        return switch (order.kind()) {
            case "material", "set" -> order.kind();
            case "pill" -> ProductionOrderRules.get().pills().get(order.choices().getFirst().getFirst().item()).kind();
            default -> order.slot() == 6 && order.round() % ProductionOrderRules.get().specialEvery() == 0
                    ? "special" : "equipment";
        };
    }

    public static int score(int current, ProductionOrders.Order order, Map<String, Integer> received) {
        var rules = SupplyRules.get();
        String kind = orderKind(order);
        if (kind.equals("material")) {
            int cap = rules.townTiers().get(1).points();
            return current >= cap ? current : Math.min(cap, current + rules.townOrderPoints().base().get(kind));
        }
        return score(current, rules.townTiers(), order.realm(), kind, order.quantity()
                * order.choices().getFirst().size(), received);
    }

    public static int score(int current, List<SupplyRules.Tier> tiers, int realm,
                            String kind, int units, Map<String, Integer> received) {
        var points = SupplyRules.get().townOrderPoints();
        var byQuality = new int[5];
        for (var entry : received.entrySet()) byQuality[Math.max(1, CommerceRules.stockQuality(entry.getKey()))] += entry.getValue();
        for (int quality = 1; quality <= 4; quality++) {
            if (byQuality[quality] == 0) continue;
            int q = quality;
            int cap = tiers.stream().filter(t -> t.realm() == realm && t.quality() == q)
                    .findFirst().orElseThrow().points();
            int perUnit = Math.max(1, (int) ((long) points.base().get(kind) * points.realm().get(realm)
                    * points.quality().get(quality - 1) / (10_000L * units)));
            if (current < cap) current = Math.min(cap, current + perUnit * byQuality[quality]);
        }
        return current;
    }

    public static int remaining(PlayerMember member, String key, SupplyRules.Offer offer, long day) {
        if (member == null) return offer.limit();
        if (offer.goods().once()) return member.onceSupplyGoods.contains(key) ? 0 : 1;
        var used = member.supplyQuotas.get(key);
        return used == null ? offer.limit() : Math.max(0, offer.limit() - used.used(day));
    }

    public static boolean purchase(PlayerMember member, String quotaKey, SupplyRules.Offer offer, long day,
                                   int count, BooleanSupplier commit) {
        int window = SupplyRules.get().quotaDays();
        if (day < 0 || day > Long.MAX_VALUE - window || count < 1 || count > remaining(member, quotaKey, offer, day))
            return false;
        if (offer.goods().once()) {
            if (!commit.getAsBoolean()) return false;
            member.onceSupplyGoods.add(quotaKey);
        } else {
            var previous = member.supplyQuotas.get(quotaKey);
            var expiries = new ArrayList<Long>();
            if (previous != null) previous.expiries().stream().filter(e -> e > day).forEach(expiries::add);
            for (int i = 0; i < count; i++) expiries.add(day + window);
            var receipt = new ProductionOrders.Purchase(expiries);
            if (!commit.getAsBoolean()) return false;
            member.supplyQuotas.values().removeIf(purchase -> purchase.used(day) == 0);
            member.supplyQuotas.put(quotaKey, receipt);
        }
        return true;
    }
}
