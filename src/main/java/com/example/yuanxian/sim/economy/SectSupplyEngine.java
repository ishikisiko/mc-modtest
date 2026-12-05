package com.example.yuanxian.sim.economy;

import com.example.yuanxian.sim.commerce.CommerceRules;
import com.example.yuanxian.sim.commerce.ProductionOrderRules;
import com.example.yuanxian.sim.commerce.ProductionOrders;
import com.example.yuanxian.sim.commerce.SupplyRules;
import com.example.yuanxian.sim.commerce.TownSupplyEngine;
import com.example.yuanxian.sim.engine.SimContext;
import com.example.yuanxian.sim.model.PlayerMember;
import com.example.yuanxian.sim.model.Sect;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.function.BooleanSupplier;

public final class SectSupplyEngine {
    public record MonthCredit(long month, int points) {
        public MonthCredit {
            if (month < 0 || points < 0) throw new IllegalArgumentException("月度宗门贡献无效");
        }
    }
    public record Order(String item, String kind, int realm, int total, int personal,
                        List<Integer> prices, Map<String, Integer> delivered) {
        public Order {
            prices = List.copyOf(prices);
            delivered = java.util.Collections.unmodifiableMap(new TreeMap<>(delivered));
            if (item.isBlank() || realm < 0 || realm > 4 || total < 1 || personal < 1 || personal > total
                    || prices.size() != 4 || prices.stream().anyMatch(value -> value < 1)
                    || delivered.values().stream().anyMatch(n -> n < 1 || n > personal)
                    || delivered.values().stream().mapToLong(Integer::longValue).sum() > total)
                throw new IllegalArgumentException("宗门采购单无效");
        }
        public int filled() { return delivered.values().stream().mapToInt(Integer::intValue).sum(); }
        public int remaining(String player) { return Math.min(total - filled(), personal - delivered.getOrDefault(player, 0)); }
        Order deliver(String player, int count) {
            var updated = new TreeMap<>(delivered);
            updated.merge(player, count, Integer::sum);
            return new Order(item, kind, realm, total, personal, prices, updated);
        }
    }
    public record Procurement(long month, List<Order> orders) {
        public Procurement {
            orders = List.copyOf(orders);
            if (month < 0 || orders.size() != 3) throw new IllegalArgumentException("宗门采购月份无效");
        }
    }
    public record Account(String band, int tier, int points, int standing, int contribution, boolean member, boolean hostile) { }
    public record Guest(String technique, int tier, int standing, int percent, boolean tribute, boolean realmRequired) { }
    public record Qualifications(boolean realm, boolean previous, boolean tribute) {
        public boolean qualifies(Guest guest) {
            return (!guest.realmRequired() || realm && previous) && (!guest.tribute() || tribute);
        }
    }

    private SectSupplyEngine() { }

    public static Account account(SimContext ctx, String owner, int sectId) {
        var sect = ctx.sect(sectId);
        var player = ctx.state.playerMembers.get(owner);
        int standing = player == null ? 0 : player.standings.getOrDefault(sectId, 0);
        int points = player == null ? 0 : player.sectSupplyRep.getOrDefault(sectId, 0);
        var grievances = ctx.state.combat.sectGrievances.get(sectId);
        boolean member = player != null && player.sectId == sectId;
        boolean hostile = sect == null || !sect.active() || standing < -50
                || grievances != null && grievances.containsKey(owner);
        return new Account(sect == null ? "" : sect.tierId, sect == null ? 0 : SupplyRules.sectTier(sect.tierId, points), points, standing,
                member ? player.contribution() : 0, member, hostile);
    }

    public static Procurement procurement(SimContext ctx, int sectId) {
        var sect = ctx.sect(sectId);
        if (sect == null || !sect.active() || ctx.state.sectStipendMonth < 0) return null;
        long month = ctx.state.sectStipendMonth;
        return sect.procurement != null && sect.procurement.month() >= month ? sect.procurement : select(ctx, sect, month);
    }

    public static boolean refresh(SimContext ctx) {
        if (ctx.state.scheduler.paused() || ctx.state.sectStipendMonth < 0) return false;
        boolean changed = false;
        for (var sect : ctx.state.sects.values()) {
            if (sect.active() && (sect.procurement == null || sect.procurement.month() < ctx.state.sectStipendMonth)) {
                sect.procurement = select(ctx, sect, ctx.state.sectStipendMonth);
                changed = true;
            }
        }
        return changed;
    }

    private static Procurement select(SimContext ctx, Sect sect, long month) {
        var config = SupplyRules.get();
        var terms = config.sectProcurement().terms(sect.tierId);
        var realms = config.sectTiers().get(sect.tierId).stream().map(SupplyRules.Tier::realm).distinct().toList();
        var production = ProductionOrderRules.get();
        var random = new Random(ctx.state.seed ^ sect.id * 31_327L ^ month * 62_989L);
        int offset = Math.floorMod(month + sect.id, realms.size());
        int pillRealm = realms.get(offset);
        int equipmentRealm = realms.get((offset + 1) % realms.size());
        int specialRealm = realms.get((offset + 2) % realms.size());
        var pills = production.pills().entrySet().stream()
                .filter(e -> e.getValue().realm() == pillRealm).toList();
        var regular = pills.stream().filter(e -> e.getValue().kind().equals("regular")
                || e.getValue().kind().equals("opening")).toList();
        var pill = pick(regular, random);
        var equipment = production.equipment().entrySet().stream()
                .filter(e -> e.getValue().realm() == equipmentRealm).toList();
        var root = ctx.heritageSource(sect);
        var weights = config.equipmentWeights().getOrDefault(root.heritageId, Map.of());
        var weighted = equipment.stream().flatMap(entry -> java.util.stream.IntStream
                .range(0, weights.getOrDefault(entry.getValue().kind(), 1)).mapToObj(i -> entry)).toList();
        var equip = pick(weighted, random);
        var specialties = production.pills().entrySet().stream().filter(e -> e.getValue().realm() == specialRealm
                && List.of("battle", "advanced", "opening").contains(e.getValue().kind())).toList();
        Order special;
        if (random.nextInt(3) == 0) {
            var material = pick(config.sectMaterialPrices().get(specialRealm).entrySet().stream().toList(), random);
            int unitPrice = material.getValue() * config.sectProcurement().payment() * 100;
            int count = terms.get(3);
            special = new Order(material.getKey(), "material", specialRealm, count,
                    count * config.sectProcurement().playerPercent() / 100,
                    List.of(unitPrice, unitPrice, unitPrice, unitPrice), Map.of());
        } else {
            var pillOffer = pick(specialties, random);
            special = order(pillOffer.getKey(), pillOffer.getValue().kind(), specialRealm, terms.get(2));
        }
        return new Procurement(month, List.of(
                order(pill.getKey(), pill.getValue().kind(), pillRealm, terms.get(0)),
                order(equip.getKey(), "equipment", equipmentRealm, terms.get(1)), special));
    }

    private static <T> Map.Entry<String, T> pick(List<Map.Entry<String, T>> pool, Random random) {
        var sorted = pool.stream().sorted(Map.Entry.comparingByKey()).toList();
        return sorted.get(random.nextInt(sorted.size()));
    }

    private static Order order(String item, String kind, int realm, int count) {
        var config = SupplyRules.get().sectProcurement();
        var terms = ProductionOrderRules.get();
        int retailRate = kind.equals("equipment") ? terms.equipmentOrderRate() : terms.pharmacyOrderRate();
        var prices = terms.prices(item).stream().map(price -> Math.toIntExact((long) price * config.payment() / retailRate)).toList();
        return new Order(item, kind, realm, count, count * config.playerPercent() / 100, prices, Map.of());
    }

    public static int payout(Order order, Map<String, Integer> received) {
        long total = 0;
        for (var entry : received.entrySet()) {
            int quality = CommerceRules.stockQuality(entry.getKey());
            total += (long) order.prices().get(quality - 1) * entry.getValue();
        }
        return Math.toIntExact(total / ProductionOrders.PRICE_SCALE);
    }

    public static boolean deliver(SimContext ctx, String owner, int sectId, long month, int slot,
                                  Map<String, Integer> received, BooleanSupplier commit) {
        var account = account(ctx, owner, sectId);
        var current = procurement(ctx, sectId);
        if (ctx.state.scheduler.paused() || account.hostile() || current == null || current.month() != month
                || slot < 0 || slot >= current.orders().size()) return false;
        var order = current.orders().get(slot);
        int count = 0;
        for (var entry : received.entrySet()) {
            if (!entry.getKey().matches("[a-z0-9_.-]+:[a-z0-9_./-]+(#[1-4])?")
                    || !CommerceRules.stockItem(entry.getKey()).equals(order.item())
                    || order.kind().equals("material") && CommerceRules.stockQuality(entry.getKey()) != 1
                    || entry.getValue() < 1 || entry.getValue() > order.personal()) return false;
            count += entry.getValue();
        }
        if (count < 1 || count > order.remaining(owner)) return false;
        var sect = ctx.sect(sectId);
        var config = SupplyRules.get();
        var terms = config.sectProcurement().terms(sect.tierId);
        int units = order.kind().equals("equipment") ? 1 : order.kind().equals("material") ? 8
                : ProductionOrderRules.get().terms(ProductionOrderRules.get().pills().get(order.item())).quantity();
        int points = TownSupplyEngine.score(account.points(), config.sectTiers().get(sect.tierId),
                order.realm(), order.kind(), units, received);
        var existing = ctx.state.playerMembers.get(owner);
        var credit = existing == null ? null : existing.sectMonthlyContrib.get(sectId);
        int credited = credit != null && credit.month() >= month ? credit.points() : 0;
        int merit = Math.min(Math.max(0, terms.get(4) - credited), points / terms.get(5) - account.points() / terms.get(5));
        merit = Math.min(merit, Integer.MAX_VALUE - account.contribution());
        int payment = payout(order, received);
        var orders = new java.util.ArrayList<>(current.orders());
        orders.set(slot, order.deliver(owner, count));
        var replacement = new Procurement(month, orders);
        double cap = ctx.rules.sects().resourceCapPerMember() * Math.max(1, ctx.members(sectId).size());
        if (!commit.getAsBoolean()) return false;
        var player = TownSupplyEngine.ensure(ctx, owner);
        player.sectSupplyRep.put(sectId, points);
        player.standings.put(sectId, Math.min(100, account.standing()
                + Math.clamp(payment / config.sectProcurement().standingValue(), 1, 5)));
        if (account.member() && merit > 0) {
            player.setContribution(account.contribution() + merit);
            player.sectMonthlyContrib.put(sectId, new MonthCredit(month, credited + merit));
        }
        sect.procurement = replacement;
        sect.resources = Math.min(cap, sect.resources + payment * (config.sectProcurement().resourceRate() / 100.0));
        return true;
    }

    public static List<Guest> manuals(SimContext ctx, int sectId) {
        var sect = ctx.sect(sectId);
        if (sect == null || !sect.active()) return List.of();
        var rules = SupplyRules.get().sectGuestManuals().get(sect.tierId);
        var root = ctx.heritageSource(sect);
        var heritage = ctx.data.heritage(root.heritageId);
        var manuals = new LinkedHashMap<String, Guest>();
        for (String id : ctx.rules.player().scriptureHall().publicTechniques())
            if (ctx.data.heritageOfTechnique(id) == null) add(manuals, id, rules.get("public"), false, false);
        if (heritage == null) {
            add(manuals, root.basicTechniqueId, rules.get("basic"), false, false);
            add(manuals, root.signatureTechniqueId, rules.get("signature"), false, true);
        } else {
            var chain = heritage.techniques();
            for (int i = 0; i < chain.size(); i++) {
                var terms = rules.get(i == 0 ? "basic" : "volume" + (i + 1));
                boolean finalVolume = SupplyRules.get().coreVolumes().contains(chain.get(i)) && rules.containsKey("final");
                if (finalVolume) terms = rules.get("final");
                if (terms != null) add(manuals, chain.get(i), terms, finalVolume, i >= 1);
            }
        }
        return List.copyOf(manuals.values());
    }

    private static void add(Map<String, Guest> manuals, String id, List<Integer> terms, boolean tribute, boolean realm) {
        if (!id.isBlank()) manuals.put("yuanxian:" + id, new Guest("yuanxian:" + id, terms.get(0), terms.get(1), terms.get(2), tribute, realm));
    }
}
