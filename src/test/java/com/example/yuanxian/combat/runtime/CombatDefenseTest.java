package com.example.yuanxian.combat.runtime;

import com.example.yuanxian.combat.art.ArtDefinition;
import com.example.yuanxian.combat.definition.CombatStyles;
import com.example.yuanxian.combat.session.CombatSession;
import com.example.yuanxian.cultivation.data.TechniqueEffects;
import com.example.yuanxian.cultivation.fate.WindStepState;
import com.example.yuanxian.entity.beast.BeastDefinitions;
import com.example.yuanxian.equipment.immortal.ArmorSetRules;
import com.example.yuanxian.stats.RealmKey;
import com.example.yuanxian.stats.StatsRules;
import com.example.yuanxian.tempering.BodyTempering;
import java.util.stream.Collectors;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CombatDefenseTest {
    @Test void poiseTablesCoverTheActualRuntimeCatalogues() {
        var rules = PoiseRules.get();
        var entities = BeastDefinitions.bundled().all().stream()
                .map(beast -> beast.entity().getPath()).collect(Collectors.toSet());
        assertEquals(entities, rules.tiers().values().stream().flatMap(t -> t.entities().stream()).collect(Collectors.toSet()));
        var techniques = ArtDefinition.all().stream().map(art -> art.id().getPath()).collect(Collectors.toSet());
        techniques.add("jianqi_jue");
        assertEquals(techniques, rules.techniques().keySet());
    }

    @Test void normalComboWearsPoiseDownWhileHeavyArtsBreakIt() {
        var rules = PoiseRules.get();
        int capacity = rules.tier(ResourceLocation.parse("yuanxian:donghuang_corpse")).capacity();
        assertEquals(5, swordHits(rules, capacity));
        assertEquals(8, swordHits(rules, rules.tier(ResourceLocation.parse("yuanxian:windridge_frost_wolf")).capacity()));
        assertEquals(10, swordHits(rules, rules.tier(ResourceLocation.parse("yuanxian:demon_wolf")).capacity()));
        assertEquals(36, swordHits(rules, rules.tiers().get("boss").capacity()));

        var meter = new PoiseMeter();
        assertTrue(meter.hit(20, rules.techniques().get("tiejian_kao"), capacity, 14, rules));
        assertFalse(meter.hit(73, 40, capacity, 14, rules));
        assertTrue(meter.hit(74, 24, capacity, 14, rules));

        var heavy = new PoiseMeter();
        assertFalse(heavy.hit(0, 25, capacity * rules.heavyFactor(), 14, rules));
        assertFalse(heavy.hit(40, 5, capacity, 14, rules));
    }

    @Test void poiseGrowsByRealmOnBothSides() {
        var rules = PoiseRules.get();
        assertEquals(StatsRules.bundled().realms().stream().collect(Collectors.toMap(
                realm -> ResourceLocation.parse(realm.id()).getPath(), realm -> realm.stages())),
                rules.growth().entrySet().stream().collect(Collectors.toMap(e -> e.getKey(), e -> e.getValue().size())));
        int[] expected = {5, 9, 18, 35, 68};
        String[] realms = {"qi_refining", "foundation_establishment", "golden_core", "nascent_soul", "spirit_transformation"};
        double attacker = rules.growth(new RealmKey("qi_refining", 4));
        for (int n = 0; n < realms.length; n++) {
            double corpse = 24 * rules.growth(new RealmKey(realms[n], n == 0 ? 4 : 1));
            assertEquals(expected[n], swordHits(rules, corpse / attacker), realms[n]);
        }
        // 同境界时双方系数相同，恰好削满也应失衡。
        for (var realm : StatsRules.bundled().realms()) for (int stage = 0; stage < realm.stages(); stage++) {
            double factor = rules.growth(new RealmKey(realm.id(), stage));
            var meter = new PoiseMeter();
            assertFalse(meter.hit(0, 8 * factor, 24 * factor, 14, rules));
            assertFalse(meter.hit(1, 8 * factor, 24 * factor, 14, rules));
            assertTrue(meter.hit(2, 8 * factor, 24 * factor, 14, rules));
        }
    }

    @Test void zixiaoAndBoneBothScaleTheRealmBase() {
        var rules = PoiseRules.get();
        var realm = new RealmKey("golden_core", 1);
        double bone = new BodyTempering(0, 9, 0, 0).poise();
        double set = ArmorSetRules.get(ArmorSetRules.Kind.ZIXIAO).two();
        assertEquals(.2, set);
        assertEquals(144, rules.playerCapacity(realm, 0, set).total(), 1e-6);
        assertEquals(156, rules.playerCapacity(realm, bone, 0).total(), 1e-6);
        var combined = rules.playerCapacity(realm, bone, set);
        assertEquals(120, combined.base());
        assertEquals(180, combined.total(), 1e-6);
        assertEquals(270, combined.total() * rules.heavyFactor(), 1e-6);
    }

    @Test void xuanjiProtectsOnlyTheBracedHitAndKeepsTheOriginalGuard() {
        var braced = new DamageContainer(null, 20);
        var nested = new DamageContainer(null, 20);
        var xuanji = ArmorSetRules.Kind.XUANJI.source();
        CombatGuardService.preventPoiseLoss(braced, xuanji);
        assertNull(CombatGuardService.takeReceipt(nested));
        assertEquals(new CombatGuardService.Receipt(0, xuanji), CombatGuardService.takeReceipt(braced));
        assertNull(CombatGuardService.takeReceipt(braced));

        var guard = ResourceLocation.parse("yuanxian:qingmu_yi");
        CombatGuardService.preventPoiseLoss(nested, guard);
        CombatGuardService.preventPoiseLoss(nested, xuanji);
        assertEquals(new CombatGuardService.Receipt(0, guard), CombatGuardService.takeReceipt(nested));
    }

    private static int swordHits(PoiseRules rules, double capacity) {
        var moves = CombatStyles.bundled().style(ResourceLocation.parse("yuanxian:basic_sword")).orElseThrow().moves();
        var meter = new PoiseMeter();
        for (int n = 0; ; n++) {
            if (meter.hit(n * 12L, rules.basic(moves.get(n % moves.size()).reaction().hitstunTicks()), capacity, 14, rules))
                return n + 1;
        }
    }

    @Test void multiplePulsesShareTheCastLimitPerTargetAndOnlyThisCastGetsDragonStep() {
        var action = new CombatSession.HeartContact(ResourceLocation.parse("yuanxian:tiangang_jiandian"));
        var rules = PoiseRules.get();
        double cap = rules.castLimit(8);
        assertEquals(16, cap);
        assertEquals(40, rules.castLimit(24));
        action.brace();
        for (int n = 0; n < 2; n++) assertEquals(16, action.claimPoise(1, 8, cap));
        assertEquals(0, action.claimPoise(1, 8, cap));
        assertEquals(16, action.claimPoise(2, 8, cap));
        assertEquals(8, new CombatSession.HeartContact(null).claimPoise(1, 8, cap));
    }

    @Test void perfectWindowAndBonusAirDodgeAreSingleUse() {
        var state = new CombatDodgeService.DodgeState(10, 17, 17, 34, ResourceLocation.parse("yuanxian:taxue_wuhen"));
        assertTrue(state.perfectWindow(10));
        assertTrue(state.perfectWindow(13));
        assertFalse(state.perfectWindow(14));
        state.perfect = true;
        assertFalse(state.perfectWindow(13));

        var first = WindStepState.EMPTY.landed().dodged(true, 10, 30);
        assertFalse(first.canAirDodge(12));
        var bonus = first.avoidedInAir();
        assertTrue(bonus.canAirDodge(12));
        var second = bonus.dodged(true, 16, 30).avoidedInAir();
        assertFalse(second.canAirDodge(50));
        assertTrue(second.landed().canAirDodge(50));
    }

    @Test void heavyBlowsPierceTheGuardCapButTheBodyLimitUsesMaximumHealth() {
        var guard = new TechniqueEffects.Guard(.45, .2, .55, false, false, "spear", 1, 0);
        var regular = CombatGuardService.resolve(guard, 20, 100, 30, true, false, false, false, 1);
        assertEquals(9, regular.prevented());
        assertEquals(5, regular.cost());
        assertEquals(.5, regular.poiseScale());
        var parry = CombatGuardService.resolve(guard, 50, 100, 30, true, true, false, false, 1);
        assertEquals(30, parry.prevented());
        assertEquals(1, parry.poiseScale());
        var body = CombatGuardService.resolve(guard, 100, 120, 30, true, false, true, false, 1);
        assertEquals(88, body.prevented());
        assertEquals(0, body.cost());
    }
}
