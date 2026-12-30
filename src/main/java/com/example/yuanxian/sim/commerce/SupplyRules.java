package com.example.yuanxian.sim.commerce;

import com.example.yuanxian.sim.data.SimResources;
import com.example.yuanxian.aptitude.AptitudeRules;
import com.example.yuanxian.drops.BeastMaterialRules;
import com.google.gson.FieldNamingPolicy;
import com.google.gson.GsonBuilder;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Authored supply thresholds, catalogue and commercial terms. */
public record SupplyRules(List<Tier> townTiers, Points townOrderPoints,
                          Map<String, BattleRoute> townBreakthroughs,
                          Map<String, List<Map<String, List<Goods>>>> townSpecialGoods,
                          Books bookCommissions, Map<String, List<Tier>> sectTiers,
                          Procurement sectProcurement, Map<String, List<Shelf>> sectLinlangTiers,
                          Map<String, SectTraining> sectTraining,
                          Map<String, List<List<Goods>>> sectRegionalGoods, Map<String, Map<String, List<Integer>>> sectGuestManuals,
                          Map<String, List<String>> tribute, List<String> coreVolumes, int quotaDays,
                          Map<String, HallPerks> sectHallPerks, int hallDiscountPercent, int hallEarlyPercent,
                          Map<String, Map<String, Integer>> equipmentWeights, Barter sectBarter,
                          List<Map<String, Integer>> sectMaterialPrices, Map<String, HallManual> schoolHallManuals) {
    public static final int MAX_TOWN_OFFERS = 64;
    public static final List<String> REALMS = List.of("qi_refining", "foundation_establishment", "golden_core",
            "nascent_soul", "spirit_transformation");
    public record Tier(int realm, int quality, int points, String name) { }
    public record Points(List<Integer> realm, List<Integer> quality, Map<String, Integer> base, List<Integer> refill) { }
    public record Books(List<Integer> search, List<Integer> named, List<Integer> heaven, List<Integer> legacy,
                        List<Integer> art, int deposit, List<String> legacyIds) {
        public List<Integer> terms(String mode) {
            return switch (mode) {
                case "search" -> search;
                case "named" -> named;
                case "heaven" -> heaven;
                case "legacy" -> legacy;
                case "art" -> art;
                default -> throw new IllegalArgumentException("unavailable");
            };
        }
    }
    public record Procurement(List<Integer> branch, List<Integer> headquarters, List<Integer> main,
                              int payment, int resourceRate, int standingValue, int playerPercent) {
        public List<Integer> terms(String tier) {
            return switch (tier) {
                case "branch" -> branch;
                case "headquarters" -> headquarters;
                case "main" -> main;
                default -> throw new IllegalArgumentException("unavailable");
            };
        }
    }
    public record Goods(String item, int quality, int limit, boolean once, int price, int contribution,
                        String aptitude, int aptitudeTier) {
        public Goods(String item, int quality, int limit, boolean once, int price, int contribution) {
            this(item, quality, limit, once, price, contribution, null, 0);
        }
        public String trainingKind() {
            return switch (item) {
                case "yuanxian:aptitude_treatise" -> "book";
                case "yuanxian:aptitude_fruit" -> "fruit";
                case "yuanxian:research_notes" -> "research";
                default -> "";
            };
        }
        public String stockKey() {
            if (aptitude != null) return item + "/" + aptitude + "/" + aptitudeTier;
            return quality == 0 ? item : item + "#" + quality;
        }
        private boolean validTraining() {
            if (trainingKind().isEmpty()) return aptitude == null && aptitudeTier == 0;
            var rules = AptitudeRules.get();
            if (aptitude == null || aptitudeTier < 1 || aptitudeTier > rules.growth("item_tiers") || quality != 0) return false;
            return switch (trainingKind()) {
                case "book" -> rules.weapons().contains(aptitude) || rules.crafts().contains(aptitude);
                case "fruit" -> rules.elements().contains(aptitude);
                case "research" -> rules.crafts().contains(aptitude);
                default -> false;
            };
        }
        void validate(ProductionOrderRules orders) {
            if (!item.matches("yuanxian:[a-z0-9_]+") || quality < 0 || quality > 4 || limit < 1 || limit > 32
                    || price < 1 || price > CommerceRules.MAX_PRICE || contribution < 1 || once && limit != 1 || !validTraining()
                    || orders.pills().containsKey(item) != (quality > 0))
                throw new IllegalArgumentException("Invalid supply goods " + this);
            if (orders.materials().containsKey(item) || orders.equipment().containsKey(item) || orders.pills().containsKey(item)) {
                long orderPrice = orders.prices(item).get(Math.max(1, quality) - 1);
                // Order invoices can round up to a whole stone.
                if ((long) price * ProductionOrders.PRICE_SCALE <= orderPrice + ProductionOrders.PRICE_SCALE - 1)
                    throw new IllegalArgumentException("Supply price below safe retail floor " + this);
            }
        }
    }
    public record Shelf(List<Goods> goods, int regional) { }
    public record SectTraining(int guestTier, int inner, int elder) { }
    public record HallManual(String technique, String name, int cost) { }
    public record HallPerks(int discountTier, int extraTier, int earlyTier, int earlyVolume, int lastTier) { }
    public record Barter(Goods goods, String item, int count, int tier) { }
    public record BattleRoute(int reputation, String coreRealm) { }
    public record Offer(int tier, Goods goods, int limit, BattleRoute battle) {
        public Offer(int tier, Goods goods, int limit) { this(tier, goods, limit, null); }
        public String townQuotaKey() {
            return goods.aptitude() == null ? goods.item() : goods.stockKey();
        }
        /** The rolling allowance can change as the player fills orders in this menu. */
        public boolean sameListing(Offer other) {
            return other != null && tier == other.tier && goods.equals(other.goods)
                    && java.util.Objects.equals(battle, other.battle);
        }
        public boolean accessible(int playerTier, int reputation) {
            return playerTier >= tier || battle != null && reputation >= battle.reputation();
        }
        public String requiredCore(int playerTier) {
            return playerTier >= tier || battle == null ? null : battle.coreRealm();
        }
    }

    private static final class Bundled {
        private static final SupplyRules RULES = load();
    }
    public static SupplyRules get() {
        var trade = SimResources.trade();
        return trade == null ? Bundled.RULES : trade.supply();
    }

    private static SupplyRules load() {
        try (var in = new InputStreamReader(SimResources.open(
                "/data/yuanxian/world_sim/supply_unlocks.json"), StandardCharsets.UTF_8)) {
            return parse(in, ProductionOrderRules.get());
        } catch (Exception error) {
            throw new IllegalStateException("无法加载供货规则", error);
        }
    }

    public static SupplyRules parse(java.io.Reader input, ProductionOrderRules orders) {
        var rules = new GsonBuilder().setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES)
                .create().fromJson(input, SupplyRules.class);
        rules.validate(orders);
        return rules;
    }

    private void validate(ProductionOrderRules orders) {
        if (townTiers.size() != 21 || townTiers.getFirst().points() != 0 || townSpecialGoods.size() != 8
                || quotaDays != 7)
            throw new IllegalArgumentException("Invalid town supply rules");
        validateTiers(townTiers);
        for (int realm = 0; realm < REALMS.size(); realm++)
            for (int quality = 1; quality <= 4; quality++) index(townTiers, realm, quality, 0);
        townBreakthroughs.forEach((item, route) -> {
            if (!orders.pills().containsKey(item) || route.reputation() <= 0
                    || route.coreRealm() != null && BeastMaterialRules.bundled().variants().stream()
                    .noneMatch(v -> v.family().equals("beast_core") && v.realm().equals(route.coreRealm())))
                throw new IllegalArgumentException("Invalid town breakthrough route " + item);
        });
        townSpecialGoods.forEach((region, shelves) -> {
            if (ProductionOrderRules.realm(region) < 0 || shelves.size() != 4)
                throw new IllegalArgumentException("Invalid supply region " + region);
            for (var shelf : shelves) {
                if (!shelf.keySet().equals(java.util.Set.of("herbalist", "smith")))
                    throw new IllegalArgumentException("Invalid supply shelf " + region);
            }
            for (String role : List.of("herbalist", "smith")) {
                var offers = townOffers(region, role, 0);
                if (offers.size() > MAX_TOWN_OFFERS)
                    throw new IllegalArgumentException("Town supply exceeds menu limit " + region + "/" + role);
                for (var offer : offers) {
                    var item = offer.goods();
                    if (BeastMaterialRules.bundled().find(item.item()).filter(v -> v.price() >= item.price()).isPresent())
                        throw new IllegalArgumentException("Town supply below recycling price " + item.item());
                }
            }
        });
        sectTiers.forEach((id, tiers) -> {
            validateTiers(tiers);
            var training = sectTraining.get(id);
            if (training == null || training.guestTier() < 1 || training.guestTier() > tiers.size()
                    || training.inner() < 1 || training.elder() < training.inner()
                    || training.elder() > AptitudeRules.get().growth("item_tiers"))
                throw new IllegalArgumentException("宗门资质奖励或客卿档位无效：" + id);
            var terms = sectProcurement.terms(id);
            if (tiers.size() != switch (id) { case "branch" -> 4; case "headquarters" -> 8; default -> 12; }
                    || terms.size() != 6 || terms.stream().anyMatch(n -> n <= 0)
                    || sectLinlangTiers.get(id).size() != tiers.size())
                throw new IllegalArgumentException("Invalid sect supply tier " + id);
        });
        if (sectMaterialPrices.size() != REALMS.size() || sectMaterialPrices.stream().anyMatch(Map::isEmpty))
            throw new IllegalArgumentException("Invalid sect material assortment");
        allGoods().forEach(item -> item.validate(orders));
    }

    public List<Goods> allGoods() {
        var result = new ArrayList<Goods>();
        townSpecialGoods.values().forEach(city -> city.forEach(shelf -> shelf.values().forEach(result::addAll)));
        sectLinlangTiers.values().forEach(shelves -> shelves.forEach(shelf -> result.addAll(shelf.goods())));
        sectRegionalGoods.values().forEach(groups -> groups.forEach(result::addAll));
        result.add(sectBarter.goods());
        return List.copyOf(result);
    }

    private static void validateTiers(List<Tier> tiers) {
        var seen = new HashSet<String>();
        int previous = -1;
        for (var tier : tiers) {
            if (tier.points() <= previous || !seen.add(tier.realm() + ":" + tier.quality()))
                throw new IllegalArgumentException("Invalid supply tier " + tier);
            previous = tier.points();
        }
    }

    public static int tierOf(int realm, int quality) { return index(get().townTiers(), realm, quality, 0); }
    public static int sectTierOf(String sect, int realm, int quality) {
        return index(get().sectTiers().get(sect), realm, quality, 1);
    }
    private static int index(List<Tier> tiers, int realm, int quality, int offset) {
        for (int i = 0; i < tiers.size(); i++) {
            var tier = tiers.get(i);
            if (tier.realm() == realm && tier.quality() == quality) return i + offset;
        }
        throw new IllegalArgumentException("Invalid supply specification " + realm + ":" + quality);
    }

    public static int townTier(int points) { return attained(get().townTiers(), points, 0); }
    public static int sectTier(String sect, int points) { return attained(get().sectTiers().get(sect), points, 1); }
    private static int attained(List<Tier> tiers, int points, int offset) {
        int result = 0;
        for (int i = 0; i < tiers.size() && tiers.get(i).points() <= points; i++) result = i + offset;
        return result;
    }
    public static String townLabel(int tier) {
        return tier + " 档 · " + get().townTiers().get(tier).name();
    }

    public List<Offer> townOffers(String region, String role, int playerTier) {
        int realm = ProductionOrderRules.realm(region);
        if (realm < 0 || !List.of("herbalist", "smith").contains(role)) return List.of();
        var result = new ArrayList<Offer>();
        for (int quality = 1; quality <= 4; quality++) {
            int tier = index(townTiers, realm, quality, 0);
            for (var goods : townSpecialGoods.get(region).get(quality - 1).get(role)) {
                int limit = goods.limit();
                var route = townBreakthroughs.get(goods.item());
                if (route == null && goods.aptitude() == null && !goods.once()
                        && (playerTier == 20 || realm < 4 && playerTier >= index(townTiers, realm + 1, 4, 0)))
                    limit *= 2;
                result.add(new Offer(tier, goods, limit, goods.quality() == 1 ? route : null));
            }
        }
        return List.copyOf(result);
    }

    public boolean restrictedSectGoods(Goods goods) {
        return goods.aptitude() != null || townBreakthroughs.containsKey(goods.item())
                || goods.item().startsWith("yuanxian:formula_");
    }

    public List<Offer> sectOffers(String sect, String region, int playerTier) {
        return sectOffers(sect, region, playerTier, true);
    }

    public List<Offer> sectOffers(String sect, String region, int playerTier, boolean member) {
        var result = new ArrayList<Offer>();
        var specs = sectTiers.get(sect);
        for (int i = 0; i < specs.size(); i++) {
            var spec = specs.get(i);
            int tier = i + 1;
            var goods = new LinkedHashMap<String, Goods>();
            var shelf = sectLinlangTiers.get(sect).get(i);
            shelf.goods().forEach(g -> goods.put(g.stockKey(), g));
            if (shelf.regional() > 0) for (String source : regionsFor(spec.realm(), region)) {
                var group = sectRegionalGoods.get(source).get(shelf.regional() - 1);
                group.forEach(g -> goods.putIfAbsent(g.stockKey(), g));
            }
            for (var g : goods.values()) {
                boolean restricted = restrictedSectGoods(g);
                int required = restricted && !member ? Math.max(tier, sectTraining.get(sect).guestTier()) : tier;
                boolean extra = !restricted && !g.once() && (playerTier >= 7 && tier <= 6 || playerTier == 12);
                result.add(new Offer(required, g, extra ? g.limit() * 2 : g.limit()));
            }
        }
        return List.copyOf(result);
    }

    private List<String> regionsFor(int realm, String home) {
        if (ProductionOrderRules.realm(home) == realm) return List.of(home);
        return townSpecialGoods.keySet().stream().filter(r -> ProductionOrderRules.realm(r) == realm).sorted().toList();
    }
}
