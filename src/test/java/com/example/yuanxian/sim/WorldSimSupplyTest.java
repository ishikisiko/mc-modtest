package com.example.yuanxian.sim;

import static com.example.yuanxian.sim.WorldSimCommerceTest.A;
import static com.example.yuanxian.sim.WorldSimCommerceTest.B;
import static com.example.yuanxian.sim.WorldSimCommerceTest.SEED;
import static org.junit.jupiter.api.Assertions.*;

import com.example.yuanxian.sim.commerce.ProductionOrders;
import com.example.yuanxian.sim.commerce.ProductionOrderRules;
import com.example.yuanxian.sim.commerce.SupplyRules;
import com.example.yuanxian.sim.commerce.TownSupplyEngine;
import com.example.yuanxian.sim.economy.SectSupplyEngine.Qualifications;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class WorldSimSupplyTest {
    private static WorldSim world() { return SimFixtures.genesis(SEED, "small", 24); }
    private static WorldSim restore(byte[] bytes) { return WorldSim.fromBytes(bytes, SimFixtures.graph(SEED), SimFixtures.data()); }
    private static WorldSim editPlayer(WorldSim sim, String id, java.util.function.Consumer<com.google.gson.JsonObject> edit) {
        var json = JsonParser.parseString(new String(sim.toBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
        for (var element : json.getAsJsonArray("player_members")) {
            var player = element.getAsJsonObject();
            if (player.get("player").getAsString().equals(id)) {
                edit.accept(player);
                return restore(json.toString().getBytes(StandardCharsets.UTF_8));
            }
        }
        throw new AssertionError("Missing player fixture");
    }

    @Test void allTwentySpecificationsUseTheAuthoredCrossRealmSequence() {
        int[][] expected = {{1, 2, 3, 5}, {4, 6, 7, 9}, {8, 10, 11, 13}, {12, 14, 15, 17}, {16, 18, 19, 20}};
        for (int realm = 0; realm < expected.length; realm++) {
            for (int quality = 1; quality <= 4; quality++) {
                int tier = expected[realm][quality - 1];
                assertEquals(tier, SupplyRules.tierOf(realm, quality));
                int required = SupplyRules.get().townTiers().get(tier).points();
                assertEquals(tier, SupplyRules.townTier(required));
                assertEquals(tier - 1, SupplyRules.townTier(required - 1));
            }
        }
        assertEquals(4, SupplyRules.sectTierOf("headquarters", 2, 1));
        assertEquals(5, SupplyRules.sectTierOf("headquarters", 1, 4));
        assertEquals(12, SupplyRules.sectTierOf("main", 4, 4));
    }

    @Test void aMixedBatchConsumesTheLowGradeCapacityFirstAndNeverReducesPoints() {
        String id = "yuanxian:pill_huiling";
        var good = new ProductionOrders.Good(id, ProductionOrderRules.get().prices(id));
        var order = new ProductionOrders.Order(2, 1, 0, 2, "pill", 0, 8, List.of(List.of(good)), false);
        assertEquals(135, TownSupplyEngine.score(77, order, Map.of(id, 3, id + "#4", 5)));
        assertEquals(80, TownSupplyEngine.score(77, order, Map.of(id, 8)));
        assertEquals(920, TownSupplyEngine.score(916, order, Map.of(id, 2, id + "#4", 6)));
        assertEquals(1100, TownSupplyEngine.score(1100, order, Map.of(id, 8)));
    }

    @Test void supplyRowsArePriceCheckedAndHigherProvincesKeepTheirOwnThreshold() {
        var rules = SupplyRules.get();
        for (var goods : rules.allGoods()) {
            var order = ProductionOrderRules.get();
            com.example.yuanxian.drops.BeastMaterialRules.bundled().find(goods.item()).ifPresent(
                    material -> assertTrue(goods.price() > material.price(), goods.item()));
            if (order.pills().containsKey(goods.item()) || order.materials().containsKey(goods.item())) {
                assertTrue((long) goods.price() * ProductionOrders.PRICE_SCALE > order.prices(goods.item())
                        .get(Math.max(1, goods.quality()) - 1), goods.item());
            }
        }
        assertTrue(rules.townOffers("zhongzhou", "herbalist", 5).stream().allMatch(offer -> offer.tier() > 5));
        assertTrue(rules.townOffers("lingyue", "herbalist", 5).stream().anyMatch(offer -> offer.tier() == 4));
        assertTrue(rules.townOffers("lingyue", "herbalist", 5).stream().anyMatch(offer -> offer.tier() == 6));
    }

    @Test void identicalTownGoodsShareTheRollingQuotaAcrossSuppliers() {
        var rules = SupplyRules.get();
        var low = rules.townOffers("donghuang", "herbalist", 10).stream()
                .filter(o -> o.goods().item().equals("yuanxian:ningyuan_fruit_low")).findFirst().orElseThrow();
        var north = rules.townOffers("beiyuan", "herbalist", 10).stream()
                .filter(o -> o.goods().item().equals(low.goods().item())).findFirst().orElseThrow();
        assertEquals(6, low.limit());
        assertEquals(4, north.limit());
        var member = new com.example.yuanxian.sim.model.PlayerMember();
        assertTrue(TownSupplyEngine.purchase(member, low.goods().item(), low, 3, 4, () -> true));
        assertEquals(0, TownSupplyEngine.remaining(member, north.goods().item(), north, 9));
        assertEquals(4, TownSupplyEngine.remaining(member, north.goods().item(), north, 10));
        assertFalse(TownSupplyEngine.purchase(member, north.goods().item(), north, 9, 1, () -> fail("quota checked after debit")));
        assertFalse(TownSupplyEngine.purchase(member, north.goods().item(), north, 10, 1, () -> false));
        assertEquals(4, TownSupplyEngine.remaining(member, north.goods().item(), north, 10));
    }

    @Test void everyProvinceOffersTheRightBreakthroughRoutesAndTrainingVariantsEvenAtMaxStanding() {
        var rules = SupplyRules.get();
        var routes = List.of(
                Map.of("stage_qi", 1, "zhuji", 3),
                Map.of("stage_foundation", 4, "zhuji", 4, "ningjin", 7),
                Map.of("stage_golden", 8, "ningjin", 8),
                Map.of("stage_nascent", 12, "ningying", 12),
                Map.of("stage_spirit", 16, "huashen", 16));
        var thresholds = Map.of("stage_qi", 40, "zhuji", 120, "stage_foundation", 180, "ningjin", 320,
                "stage_golden", 420, "ningying", 700, "stage_nascent", 700, "huashen", 1100, "stage_spirit", 1100);
        var cores = Map.of("ningjin", "yuanxian:foundation_establishment", "ningying", "yuanxian:golden_core",
                "huashen", "yuanxian:nascent_soul");
        for (String region : rules.townSpecialGoods().keySet()) {
            int realm = ProductionOrderRules.realm(region);
            var available = new java.util.HashMap<String, Integer>();
            var training = new java.util.HashSet<String>();
            for (String role : List.of("herbalist", "smith")) {
                var offers = rules.townOffers(region, role, 20);
                assertTrue(offers.size() <= SupplyRules.MAX_TOWN_OFFERS);
                for (var offer : offers) {
                    var goods = offer.goods();
                    if (goods.aptitude() != null) {
                        assertEquals(SupplyRules.tierOf(realm, 3), offer.tier(), region);
                        assertEquals(Math.min(4, realm + 1), goods.aptitudeTier());
                        assertEquals(1, offer.limit());
                        assertFalse(goods.once());
                        assertTrue(training.add(offer.townQuotaKey()), goods.stockKey());
                    }
                    if (!rules.townBreakthroughs().containsKey(goods.item())) continue;
                    String id = goods.item().substring("yuanxian:pill_".length());
                    assertTrue(routes.get(realm).containsKey(id), region + "/" + id);
                    assertEquals(id.equals("stage_qi") ? 2 : 1, offer.limit());
                    assertFalse(goods.once());
                    assertTrue(offer.accessible(offer.tier(), 0));
                    assertNull(offer.requiredCore(offer.tier()));
                    if (goods.quality() > 1) {
                        assertFalse(offer.accessible(offer.tier() - 1, Integer.MAX_VALUE));
                        continue;
                    }
                    assertNull(available.put(id, offer.tier()));
                    int reputation = thresholds.get(id);
                    assertFalse(offer.accessible(offer.tier() - 1, reputation - 1));
                    assertTrue(offer.accessible(0, reputation));
                    assertEquals(cores.get(id), offer.requiredCore(0));
                }
            }
            assertEquals(routes.get(realm), available, region);
            assertEquals(14, training.size(), region);
        }
    }

    @Test void onlyTheOriginCanSettleABookOrderAndTheClaimSurvivesRestart() {
        var sim = world();
        var receipt = new TownSupplyEngine.BookOrder("donghuang_city", 9, "named", 12,
                List.of("yuanxian:jianqi_jue"), List.of(12));
        assertFalse(sim.placeTownBookOrder(A, receipt, 3, () -> fail("locked")));
        var initial = sim.toBytes();
        assertFalse(sim.placeTownBookOrder(A, receipt, 0, () -> false));
        assertArrayEquals(initial, sim.toBytes());
        assertTrue(sim.placeTownBookOrder(A, receipt, 0, () -> true));
        sim = restore(sim.toBytes());
        assertEquals(receipt, sim.townBookOrder(A).orElseThrow());
        assertFalse(sim.placeTownBookOrder(A, receipt, 0, () -> fail("existing order")));
        assertFalse(sim.settleTownBookOrder(A, "other_city", receipt, 0, 9, () -> fail("wrong city")));
        assertFalse(sim.settleTownBookOrder(A, receipt.site(), receipt, 0, 8, () -> fail("too early")));
        assertFalse(sim.settleTownBookOrder(A, receipt.site(), receipt, 0, 9, () -> false));
        assertTrue(sim.settleTownBookOrder(A, receipt.site(), receipt, 0, 9, () -> true));
        sim = restore(sim.toBytes());
        assertTrue(sim.townBookOrder(A).isEmpty());
        assertFalse(sim.placeTownBookOrder(A, receipt, 0, () -> fail("one copy per manual")));
    }

    @Test void procurementBatchesAreAtomicSharedAndConstrainedPerPlayerAndMonth() {
        var sim = world();
        int sect = sim.sects(false).getFirst().id();
        sim.settleSectMonth(2);
        var order = sim.sectProcurement(sect).orders().get(1);
        var input = Map.of(order.item() + "#2", order.personal());
        var initial = sim.toBytes();
        assertFalse(sim.deliverSectProcurement(A, sect, 2, 1, input, () -> false));
        assertArrayEquals(initial, sim.toBytes());
        assertTrue(sim.deliverSectProcurement(A, sect, 2, 1, input, () -> true));
        sim = restore(sim.toBytes());
        assertEquals(order.personal(), sim.sectProcurement(sect).orders().get(1).filled());
        assertEquals(0, sim.sectProcurement(sect).orders().get(1).remaining(A));
        assertFalse(sim.deliverSectProcurement(A, sect, 2, 1, input, () -> fail("personal cap")));
        assertTrue(sim.deliverSectProcurement(B, sect, 2, 1, input, () -> true));
        assertEquals(order.total(), sim.sectProcurement(sect).orders().get(1).filled());
        assertTrue(sim.sectSupplyAccount(A, sect).points() > 0);
        assertEquals(0, sim.sectSupplyAccount(A, sect).contribution());
        var sectView = sim.sect(sect).orElseThrow();
        assertTrue(sectView.resources() <= SimFixtures.data().rules().sects().resourceCapPerMember() * Math.max(1, sectView.memberCount()));
        sim.settleSectMonth(3);
        assertEquals(0, sim.sectProcurement(sect).orders().get(1).filled());
        assertFalse(sim.deliverSectProcurement(A, sect, 2, 1, input, () -> fail("old month")));
    }

    @Test void sectTrainingAndPillsKeepTheirQuotaAtMaximumReputation() {
        var rules = SupplyRules.get();
        var levels = Map.of("branch", List.of(1), "headquarters", List.of(2, 3), "main", List.of(3, 4));
        var unlocks = Map.of(
                "branch", Map.of("stage_qi", 1, "zhuji", 3),
                "headquarters", Map.of("stage_foundation", 1, "zhuji", 2, "stage_golden", 4, "ningjin", 7),
                "main", Map.of("ningying", 4, "stage_nascent", 4, "huashen", 8, "stage_spirit", 8));
        levels.forEach((band, allowed) -> {
            int top = rules.sectTiers().get(band).size();
            var members = rules.sectOffers(band, "donghuang", top, true);
            var guests = rules.sectOffers(band, "donghuang", top, false);
            unlocks.get(band).forEach((pill, required) -> assertEquals(required.intValue(), members.stream()
                    .filter(o -> o.goods().item().equals("yuanxian:pill_" + pill))
                    .mapToInt(SupplyRules.Offer::tier).min().orElseThrow()));
            var training = members.stream().filter(o -> o.goods().aptitude() != null).toList();
            assertEquals(allowed, training.stream().map(o -> o.goods().aptitudeTier()).distinct().toList());
            assertEquals(14 * allowed.size(), training.stream().map(o -> o.goods().stockKey()).distinct().count());
            for (int index = 0; index < members.size(); index++) {
                var offer = members.get(index);
                var goods = offer.goods();
                if (!rules.restrictedSectGoods(goods)) continue;
                assertEquals(goods.item().equals("yuanxian:pill_stage_qi") ? 2 : 1, offer.limit());
                assertEquals(goods, guests.get(index).goods());
                assertEquals(Math.max(offer.tier(), rules.sectTraining().get(band).guestTier()), guests.get(index).tier());
            }
        });
    }

    @Test void sectQuotaIsSharedByPillGradesButSeparateForTrainingTopics() {
        var sim = world();
        int sect = sim.sects(false).stream().filter(s -> s.tierId().equals("main")).findFirst().orElseThrow().id();
        var q = new PlayerQualification("golden_core", 0, true, 3000);
        sim.joinSect(A, "甲", sect, q, true);
        sim = editPlayer(sim, A, row -> {
            row.getAsJsonObject("sect_supply_rep").addProperty(Integer.toString(sect), 23_500);
            row.getAsJsonObject("sect_contributions").addProperty(Integer.toString(sect), 100);
        });
        var offers = sim.sectSupplyOffers(A, sect);
        var pills = offers.stream().filter(o -> o.goods().item().equals("yuanxian:pill_ningying")).toList();
        var books = offers.stream().filter(o -> o.goods().trainingKind().equals("book")).toList();
        int first = offers.indexOf(pills.getFirst());
        assertFalse(sim.buySectSupply(B, sect, first, 1, 1, () -> fail("外客信誉不足")));
        assertFalse(sim.buySectSupply(A, sect, first, 1, 1, () -> false));
        assertEquals(100, sim.sectSupplyAccount(A, sect).contribution());
        assertTrue(sim.buySectSupply(A, sect, first, 1, 1, () -> true));
        assertEquals(100 - pills.getFirst().goods().contribution(), sim.sectSupplyAccount(A, sect).contribution());
        assertFalse(sim.buySectSupply(A, sect, offers.indexOf(pills.getLast()), 7, 1, () -> fail("不可跨品级重购")));
        assertTrue(sim.buySectSupply(A, sect, offers.indexOf(books.getFirst()), 1, 1, () -> true));
        var loaded = restore(sim.toBytes());
        assertEquals(0, loaded.sectSupplyRemaining(A, sect, books.getFirst(), 7));
        assertEquals(1, loaded.sectSupplyRemaining(A, sect, books.get(1), 7));
        assertEquals(1, loaded.sectSupplyRemaining(A, sect, pills.getLast(), 8));
    }

    @Test void leavingHalvesSupplyAndKeepsMeritInTheOriginalSect() {
        var sim = world();
        var original = sim.sects(false).getFirst();
        int other = sim.sects(false).stream().filter(s -> s.id() != original.id()).findFirst().orElseThrow().id();
        var qualification = new PlayerQualification("qi_refining", 0, true, 3000);
        sim.joinSect(A, "甲", original.id(), qualification, true);
        sim = editPlayer(sim, A, player -> {
            player.getAsJsonObject("sect_contributions").addProperty(Integer.toString(original.id()), 55);
            player.getAsJsonObject("sect_supply_rep").addProperty(Integer.toString(original.id()), 500);
        });
        var previous = sim.sectSupplyAccount(A, original.id());
        sim.leaveSect(A, "甲");
        var left = sim.sectSupplyAccount(A, original.id());
        assertEquals(250, left.points());
        assertEquals(previous.standing() - 40, left.standing());
        assertEquals(0, left.contribution());
        sim.joinSect(A, "甲", other, qualification, true);
        assertEquals(0, sim.playerMember(A).orElseThrow().contribution());
        sim.joinSect(A, "甲", original.id(), qualification, true);
        assertEquals(55, sim.playerMember(A).orElseThrow().contribution());
    }
    @Test void coreInheritanceRequiresTierStandingRealmLineageTributeAndAnUnclaimedReceipt() {
        var sim = world();
        var sect = sim.sects(false).stream().filter(s -> s.tierId().equals("main")).findFirst().orElseThrow();
        var json = JsonParser.parseString(new String(sim.toBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
        for (var element : json.getAsJsonArray("sects")) {
            var row = element.getAsJsonObject();
            if (row.get("id").getAsInt() == sect.id()) {
                row.addProperty("heritage", "taibai_jianmai");
                row.remove("heritage_root");
            }
        }
        sim = restore(json.toString().getBytes(StandardCharsets.UTF_8));
        var guest = sim.sectGuestManuals(sect.id()).stream()
                .filter(g -> g.technique().equals("yuanxian:taibai_jianjing")).findFirst().orElseThrow();
        assertEquals(12, guest.tier());
        assertEquals(85, guest.standing());
        assertTrue(guest.tribute());
        assertTrue(guest.realmRequired());
        var qualified = new Qualifications(true, true, true);
        assertFalse(sim.claimGuestManual(A, sect.id(), guest, qualified, () -> fail("low reputation")));
        sim.placeTownBookOrder(A, new TownSupplyEngine.BookOrder("test_city", 7, "named", 1,
                List.of("yuanxian:jianqi_jue"), List.of(1)), 0, () -> true);
        sim = editPlayer(sim, A, row -> row.getAsJsonObject("sect_supply_rep").addProperty(Integer.toString(sect.id()), 23_500));
        assertFalse(sim.claimGuestManual(A, sect.id(), guest, qualified, () -> fail("low standing")));
        sim = editPlayer(sim, A, row -> {
            var standing = new com.google.gson.JsonObject();
            standing.addProperty("sect", sect.id());
            standing.addProperty("value", 85);
            row.getAsJsonArray("standings").add(standing);
        });
        for (var blocked : List.of(new Qualifications(false, true, true), new Qualifications(true, false, true),
                new Qualifications(true, true, false)))
            assertFalse(sim.claimGuestManual(A, sect.id(), guest, blocked, () -> fail("gate must run before debit")));
        byte[] before = sim.toBytes();
        assertFalse(sim.claimGuestManual(A, sect.id(), guest, qualified, () -> false));
        assertArrayEquals(before, sim.toBytes());
        assertTrue(sim.claimGuestManual(A, sect.id(), guest, qualified, () -> true));
        sim = restore(sim.toBytes());
        assertFalse(sim.claimGuestManual(A, sect.id(), guest, qualified, () -> fail("one copy")));
    }
}
