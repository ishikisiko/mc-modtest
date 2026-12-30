package com.example.yuanxian.sim;

import com.example.yuanxian.sim.commerce.ProductionOrderRules;
import com.example.yuanxian.sim.commerce.ProductionOrders;
import com.example.yuanxian.sim.commerce.ProductionOrders.Good;
import com.example.yuanxian.sim.commerce.ProductionOrders.Order;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import static com.example.yuanxian.sim.WorldSimCommerceTest.*;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class ProductionOrderBonusTest {
    private static Good good(String id) {
        return new Good(id, ProductionOrderRules.get().prices(id));
    }

    private static Order pill(String id) {
        var rules = ProductionOrderRules.get();
        var pill = rules.pills().get(id);
        var terms = rules.terms(pill);
        return new Order(4, 1, 0, terms.days(), "pill", pill.realm(), terms.quantity(), List.of(List.of(good(id))), false);
    }

    @Test void specialPillsUseTheLowestDeliveredQualityAndNeverRerollOnRetry() {
        for (String id : List.of("yuanxian:pill_stage_qi", "yuanxian:pill_pozhang", "yuanxian:pill_ningjin")) {
            var order = pill(id);
            var mixed = Map.of(id, 1, id + "#4", order.quantity() - 1);
            var medium = Map.of(id + "#2", order.quantity());
            var awards = new HashSet<String>();
            for (long seed = 0; seed < 256; seed++) {
                assertTrue(ProductionOrders.bonus(seed, SITE, order, mixed).isEmpty());
                assertTrue(ProductionOrders.bonus(seed, SITE, order.deliver(), medium).isEmpty());
                var result = ProductionOrders.bonus(seed, SITE, order, medium);
                assertEquals(result, ProductionOrders.bonus(seed, SITE, order, medium));
                result.ifPresent(bonus -> {
                    assertEquals("alchemy", bonus.aptitude());
                    assertEquals(order.realm() + 1, bonus.tier());
                    awards.add(bonus.kind());
                });
            }
            assertEquals(java.util.Set.of("book", "research"), awards);
        }
    }

    @Test void onlyAnEntireSetOrASpecialWeaponCanGiveForgingBooks() {
        int round = ProductionOrderRules.get().specialEvery();
        String sword = "yuanxian:huashen_taixu_sword";
        var single = List.of(List.of(good(sword)));
        var regular = new Order(6, 1, 0, 8, "sword", 4, 1, single, false);
        var special = new Order(6, round, 0, 8, "sword", 4, 1, single, false);
        var armor = ProductionOrderRules.ARMOR.stream().map(slot -> good("yuanxian:huashen_taixu_" + slot)).toList();
        var set = new Order(7, round, 0, 11, "set", 4, 1, List.of(armor), false);
        var delivery = new TreeMap<String, Integer>();
        armor.forEach(piece -> delivery.put(piece.item() + "#3", 1));
        var mixed = new TreeMap<>(delivery);
        mixed.remove(armor.getFirst().item() + "#3");
        mixed.put(armor.getFirst().item(), 1);
        var weapons = new HashSet<String>();
        var sets = new HashSet<String>();
        for (long seed = 0; seed < 128; seed++) {
            assertTrue(ProductionOrders.bonus(seed, SITE, pill(PILL), Map.of(PILL + "#4", 8)).isEmpty());
            assertTrue(ProductionOrders.bonus(seed, SITE, regular, Map.of(sword + "#4", 1)).isEmpty());
            assertTrue(ProductionOrders.bonus(seed, SITE, set, mixed).isEmpty());
            ProductionOrders.bonus(seed, SITE, special, Map.of(sword + "#4", 1)).ifPresent(bonus -> {
                assertEquals(4, bonus.tier());
                weapons.add(bonus.aptitude());
            });
            ProductionOrders.bonus(seed, SITE, set, delivery).ifPresent(bonus -> {
                assertEquals(4, bonus.tier());
                sets.add(bonus.aptitude());
            });
        }
        assertEquals(java.util.Set.of("forging"), weapons);
        assertEquals(weapons, sets);
    }

    @Test void failedInventoryCommitLeavesTheOrderOpenAndOnlyOnePayoutCanCommit() {
        var fixture = new WorldSimCommerceTest();
        var sim = fixture.fresh();
        sim.refreshProductionOrders();
        var npc = fixture.worker(sim, "herbalist");
        var order = sim.productionOrders(SITE, "herbalist").stream().filter(o -> o.kind().equals("pill")).findFirst().orElseThrow();
        var delivery = Map.of(order.choices().getFirst().getFirst().item() + "#3", order.quantity());
        assertFalse(sim.deliverProductionOrder(npc.personId(), npc.epoch(), A, order, delivery, () -> false));
        assertTrue(sim.deliverProductionOrder(npc.personId(), npc.epoch(), A, order, delivery, () -> true));
        assertFalse(sim.deliverProductionOrder(npc.personId(), npc.epoch(), B, order, delivery, () -> fail("重复发放")));
    }
}
