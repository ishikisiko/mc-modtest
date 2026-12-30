package com.example.yuanxian.sim.commerce;

import com.example.yuanxian.sim.engine.SimContext;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.SplittableRandom;
import java.util.TreeMap;

/** A provincial order retains its requirements and price even after a content reload. */
public final class ProductionOrders {
    public static final int BASE_ORDERS = 8;
    public static final int MAX_ORDERS = 10;
    public static final int PRICE_SCALE = 10_000;
    public record Good(String item, List<Integer> prices) {
        public Good {
            prices = List.copyOf(prices);
            if (!item.matches("[a-z0-9_.-]+:[a-z0-9_./-]{1,128}") || prices.size() != 4
                    || prices.stream().anyMatch(v -> v < 1)) throw new IllegalArgumentException("Invalid order good");
        }
    }
    public record Order(int slot, int round, long day, long expires, String kind, int realm,
                        int quantity, List<List<Good>> choices, boolean filled) {
        public Order {
            choices = choices.stream().map(List::copyOf).toList();
            if (slot < 0 || slot >= MAX_ORDERS || round < 1 || day < 0 || expires <= day
                    || realm < 0 || realm > 4 || quantity < 1 || quantity > 8 || choices.isEmpty()
                    || choices.size() > 4 || choices.stream().anyMatch(choice -> choice.size() != (kind.equals("set") ? 4 : 1))
                    || !(kind.equals("material") || kind.equals("pill") || kind.equals("set")
                        || ProductionOrderRules.ARMOR.contains(kind) || ProductionOrderRules.WEAPONS.contains(kind))) {
                throw new IllegalArgumentException("Invalid production order");
            }
        }
        public String role() { return slot == 6 || slot == 7 || slot == 9 ? "smith" : "herbalist"; }
        public Order deliver() { return new Order(slot, round, day, expires, kind, realm, quantity, choices, true); }
    }
    public record Purchase(List<Long> expiries) {
        public Purchase {
            expiries = List.copyOf(expiries);
            if (expiries.isEmpty() || expiries.size() > 64 || expiries.stream().anyMatch(day -> day < 1))
                throw new IllegalArgumentException("Invalid medicine purchase receipt");
        }
        public int used(long day) { return (int) expiries.stream().filter(until -> until > day).count(); }
    }

    private ProductionOrders() { }

    public static long day(SimContext ctx) {
        return Math.floorDiv(Math.max(0, ctx.state.life.clockTicks), Math.max(1, ctx.state.life.ticksPerDay));
    }

    public static List<Order> view(SimContext ctx, String site, String role) {
        var market = ctx.state.commerce.markets.get(site);
        return market == null ? List.of() : market.orders.values().stream().filter(o -> o.role().equals(role)).toList();
    }

    public static boolean refresh(SimContext ctx) {
        if (ctx.state.scheduler.paused() || ctx.data.commerceRules().offers().isEmpty()) return false;
        boolean changed = false;
        long day = day(ctx);
        var rules = ProductionOrderRules.get();
        changed |= ctx.state.commerce.pillPurchases.values().removeIf(purchase -> purchase.used(day) == 0);
        for (var entry : ctx.state.commerce.markets.entrySet()) {
            int realm = ProductionOrderRules.realm(ctx.state.life.sites.get(entry.getKey()).regionId());
            if (realm < 0) continue;
            var market = entry.getValue();
            int rank = market.prosperity.rank(day);
            int capacity = BASE_ORDERS + com.example.yuanxian.tide.TideRules.get().extraOrders().get(rank);
            for (int slot = 0; slot < MAX_ORDERS; slot++) {
                var old = market.orders.get(slot);
                long renew = old == null ? 0 : old.filled() ? market.pillRefillDays.getOrDefault(slot, old.expires()) : old.expires();
                if (renew > day || slot == 1 && realm == 0 || slot == 5 && realm < 2) continue;
                if (slot >= capacity) {
                    changed |= market.orders.remove(slot) != null;
                    market.pillRefillDays.remove(slot);
                    continue;
                }
                int round = old == null ? 1 : old.round() + 1;
                var order = select(rules, market, ctx.state.seed ^ entry.getKey().hashCode(), day, realm, slot, round);
                if (order != null) {
                    market.orders.put(slot, order);
                    market.pillRefillDays.remove(slot);
                    changed = true;
                } else if (old != null && old.expires() <= day) {
                    market.orders.remove(slot);
                    market.pillRefillDays.remove(slot);
                    changed = true;
                }
            }
        }
        return changed;
    }

    private static Order select(ProductionOrderRules book, CommerceState.Market market,
                                long seed, long day, int realm, int slot, int round) {
        Random random = new Random(seed + slot * 31_327L + round * 62_989L + day);
        if (slot < 6 || slot == 8) {
            var used = new HashSet<String>();
            boolean difficult = false;
            for (var order : market.orders.values()) {
                if (order.slot() == slot || order.role().equals("smith") || order.filled() || order.expires() <= day) continue;
                used.add(order.choices().getFirst().getFirst().item());
                difficult |= order.kind().equals("pill") && order.expires() - order.day() == 5;
            }
            if (slot < 2) {
                var materials = book.materials().keySet().stream().filter(id -> !used.contains(id)).sorted().toList();
                if (materials.isEmpty()) return null;
                return single(book, materials.get(random.nextInt(materials.size())), day, slot, round, realm, "material", 8, 2);
            }
            final boolean longOrderAvailable = !difficult;
            var eligible = book.pills().entrySet().stream()
                    .filter(e -> e.getValue().realm() == realm || realm >= 3 && e.getValue().realm() == 2 && e.getValue().kind().equals("regular"))
                    .filter(e -> !used.contains(e.getKey()))
                    .filter(e -> longOrderAvailable || book.terms(e.getValue()).days() < 5)
                    .sorted(Map.Entry.comparingByKey()).toList();
            if (slot < 4) {
                var basic = eligible.stream().filter(e -> e.getValue().kind().equals("regular")).toList();
                if (!basic.isEmpty()) eligible = basic;
            }
            if (eligible.isEmpty()) return null;
            var picked = eligible.get(random.nextInt(eligible.size()));
            var terms = book.terms(picked.getValue());
            return single(book, picked.getKey(), day, slot, round, picked.getValue().realm(), "pill", terms.quantity(), terms.days());
        }
        boolean special = round % book.specialEvery() == 0;
        String kind = slot != 7 ? ProductionOrderRules.WEAPONS.get(random.nextInt(3))
                : ProductionOrderRules.ARMOR.get(random.nextInt(4));
        var sets = new TreeMap<String, Map<String, String>>();
        var candidates = new ArrayList<String>();
        book.equipment().entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> {
            var item = entry.getValue();
            if (item.realm() != realm) return;
            if (item.kind().equals(kind)) candidates.add(entry.getKey());
            if (slot == 7 && special && !item.set().isBlank())
                sets.computeIfAbsent(item.set(), key -> new TreeMap<>()).put(item.kind(), entry.getKey());
        });
        if (slot == 7 && special) {
            var choices = sets.values().stream().filter(set -> set.keySet().containsAll(ProductionOrderRules.ARMOR)).limit(4)
                    .map(set -> ProductionOrderRules.ARMOR.stream().map(set::get).map(id -> good(book, id)).toList()).toList();
            if (!choices.isEmpty()) return new Order(slot, round, day, day + 7 + realm, "set", realm, 1, choices, false);
        }
        if (candidates.isEmpty()) return null;
        Collections.shuffle(candidates, random);
        if (slot == 6 && special && candidates.size() > 1) {
            // A commission prefers higher-input recipes within the selected kind.
            candidates.sort(Comparator.comparingInt((String item) -> book.equipment().get(item).base()).reversed());
        }
        int count = slot == 6 && special ? 1 : book.maxChoices();
        var choices = candidates.stream().limit(count).map(id -> List.of(good(book, id))).toList();
        return new Order(slot, round, day, day + 4 + realm, kind, realm, 1, choices, false);
    }

    private static Order single(ProductionOrderRules book, String item, long day, int slot, int round,
                                int realm, String kind, int quantity, int days) {
        return new Order(slot, round, day, day + days, kind, realm, quantity, List.of(List.of(good(book, item))), false);
    }

    private static Good good(ProductionOrderRules book, String item) { return new Good(item, book.prices(item)); }

    public record Bonus(String kind, String aptitude, int tier) { }

    /** 同一城的同一张单只抽一次，换人、换交付选项或腾出背包后重试都沿用该次结果。 */
    public static Optional<Bonus> bonus(long seed, String site, Order order, Map<String, Integer> received) {
        if (order.filled() || !validDelivery(order, received)) return Optional.empty();
        String aptitude = switch (TownSupplyEngine.orderKind(order)) {
            case "opening", "battle", "advanced" -> "alchemy";
            case "set", "special" -> "forging";
            default -> null;
        };
        if (aptitude == null) return Optional.empty();
        int quality = received.keySet().stream().mapToInt(CommerceRules::stockQuality).min().orElseThrow();
        var rules = ProductionOrderRules.get().aptitudeBonus();
        var roll = new SplittableRandom(seed ^ ((long) site.hashCode() << 32)
                ^ Long.rotateLeft(order.day(), 17) ^ ((long) order.round() << 4) ^ order.slot());
        if (roll.nextInt(100) >= rules.chanceByQuality().get(quality - 1)) return Optional.empty();
        String kind = roll.nextInt(100) < rules.researchPercent() ? "research" : "book";
        return Optional.of(new Bonus(kind, aptitude, Math.min(4, order.realm() + 1)));
    }

    public static boolean commit(SimContext ctx, int person, long epoch, String player, Order order,
                                 Map<String, Integer> received, java.util.function.BooleanSupplier inventoryCommit) {
        var resident = ctx.state.life.residents.get(person);
        if (resident == null || !resident.role.equals(order.role()) || resident.epoch != epoch || !resident.embodied
                || ctx.state.scheduler.paused() || !com.example.yuanxian.sim.life.LifeEngine.merchantDaytime(ctx)
                || !resident.activity.equals("work") || !resident.phase.equals("working")
                || !resident.targetId.equals(resident.workId) || ctx.state.combat.engaged.contains(person)
                || CommerceEngine.hostile(ctx, person, player) || order.filled() || day(ctx) >= order.expires()) return false;
        var market = ctx.state.commerce.markets.get(resident.siteId);
        if (market == null || !order.equals(market.orders.get(order.slot()))
                || market.revision == Long.MAX_VALUE || market.transactions == Long.MAX_VALUE
                || !"available".equals(ctx.state.life.availability.get(
                        com.example.yuanxian.sim.life.LifeState.placeKey(resident.siteId, resident.workId)))
                || !validDelivery(order, received)) return false;
        int points = TownSupplyEngine.score(TownSupplyEngine.points(ctx, player), order, received);
        String kind = TownSupplyEngine.orderKind(order);
        int refill = order.slot() < 6 ? 1 : SupplyRules.get().townOrderPoints().refill()
                .get(kind.equals("special") || kind.equals("set") ? 1 : 0);
        if (!inventoryCommit.getAsBoolean()) return false;
        var member = TownSupplyEngine.ensure(ctx, player);
        member.townSupplyRep = points;
        market.orders.put(order.slot(), order.deliver());
        market.pillRefillDays.put(order.slot(), day(ctx) + refill);
        received.forEach((item, count) -> market.orderIntake.merge(item, BigInteger.valueOf(count), BigInteger::add));
        market.revision++;
        market.transactions++;
        if (resident.siteId.startsWith("capital_")) {
            var rules = com.example.yuanxian.tide.TideRules.get();
            market.prosperity = market.prosperity.develop(rules.orderGrowth());
            String reserve = order.role().equals("smith") ? "military" : order.kind().equals("pill") ? "medicine" : "building";
            if (market.prosperity.reserve(reserve) < rules.reserveCap())
                TownProsperity.changeReserve(market, reserve, 1, () -> true);
        }
        return true;
    }

    private static boolean validDelivery(Order order, Map<String, Integer> received) {
        var counts = new TreeMap<String, Integer>();
        for (var entry : received.entrySet()) {
            if (entry.getValue() <= 0 || entry.getValue() > order.quantity()) return false;
            if (!entry.getKey().matches("[a-z0-9_.-]+:[a-z0-9_./-]+(#[1-4])?")) return false;
            if (order.kind().equals("material") && CommerceRules.stockQuality(entry.getKey()) != 1) return false;
            counts.merge(CommerceRules.stockItem(entry.getKey()), entry.getValue(), Integer::sum);
        }
        return order.choices().stream().anyMatch(choice -> choice.size() == counts.size()
                && choice.stream().allMatch(good -> counts.getOrDefault(good.item(), 0) == order.quantity()));
    }
}
