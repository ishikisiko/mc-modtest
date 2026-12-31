package com.example.yuanxian.orchard;

import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class OrchardRulesTest {
    @Test void bundledRulesMatchTheAuthoredTuning() throws Exception {
        var root=JsonParser.parseString(Files.readString(Path.of("src/main/resources/data/yuanxian/orchard/rules.json"))).getAsJsonObject();
        assertEquals(OrchardRules.get(),OrchardRules.parse(root));
        for (var tier : OrchardRules.get().tiers()) {
            assertTrue(tier.growthRoll(true) < tier.growthRoll(false));
        }
    }

    @Test void higherTiersAreRarerAndRequireAnEligibleProvince() {
        var rules = OrchardRules.get();
        assertEquals(1, rules.wildTier("", 0));
        assertEquals(1, rules.wildTier("yuanxian:qi_refining", 0));
        assertEquals(2, rules.wildTier("yuanxian:foundation_establishment", 0));
        assertEquals(3, rules.wildTier("yuanxian:golden_core", 0));
        var provinces = com.example.yuanxian.wilderness.WildernessRules.bundled().regions().values();
        for (var province : provinces) {
            var ceiling = province.beast().max().realmId();
            var odds = rules.byCeiling().get(ceiling);
            assertNotNull(odds);
            assertEquals(1, rules.wildTier(ceiling, odds.third() + odds.second()));
            if (odds.second() > 0) assertEquals(2, rules.wildTier(ceiling, odds.third()));
        }
        assertEquals("yuanxian:demon_wolf", rules.tier(1).guardian());
        assertNotEquals(rules.tier(2).guardian(), rules.tier(3).guardian());
        assertThrows(IllegalArgumentException.class, () -> new OrchardRules.Odds(.1, .5));
    }

    @Test void noWildTierCanBeConfiguredWithoutAGuardian() {
        for (var tier : OrchardRules.get().tiers()) assertFalse(tier.guardian().isBlank());
        var root = OrchardRules.read("rules");
        root.getAsJsonArray("tiers").get(0).getAsJsonObject().remove("guardian");
        assertThrows(IllegalArgumentException.class, () -> OrchardRules.parse(root));
    }

    @Test void onlyUpperTierTreesHaveEnlargedEliteGuardsWithSkins() {
        var rules = OrchardRules.get();
        assertTrue(rules.tier(1).eliteScale().isEmpty());
        for (int number : new int[]{2, 3}) {
            var tier = rules.tier(number);
            assertTrue(tier.eliteScale().orElseThrow() > 1);
            String id = tier.guardian().split(":")[1];
            assertNotNull(getClass().getResource("/assets/yuanxian/textures/entity/" + id + "/" + id + "_elite.png"));
            var root = OrchardRules.read("rules");
            root.getAsJsonArray("tiers").get(number - 1).getAsJsonObject().remove("elite_scale");
            assertThrows(IllegalArgumentException.class, () -> OrchardRules.parse(root));
        }
        var root = OrchardRules.read("rules");
        root.getAsJsonArray("tiers").get(0).getAsJsonObject().addProperty("elite_scale", 1.2);
        assertThrows(IllegalArgumentException.class, () -> OrchardRules.parse(root));
    }

    @Test void guardsPatrolUnderTheCanopyButCanChaseFarther() {
        var guard = OrchardRules.get().guard();
        assertTrue(guard.patrolRadius() >= guard.spawnInner());
        assertTrue(guard.patrolRadius() < guard.leashRadius());
        var root = OrchardRules.read("rules");
        root.getAsJsonObject("guard").addProperty("patrol_radius", guard.leashRadius() + 1);
        assertThrows(IllegalArgumentException.class, () -> OrchardRules.parse(root));
    }

    @Test void wildMaturityDependsOnTreeTierAndNotOnSaplingBonemeal() {
        var rules = OrchardRules.get();
        assertEquals(0.3, rules.tier(1).wildMatureChance());
        assertEquals(0.0, rules.tier(2).wildMatureChance());
        assertEquals(0.0, rules.tier(3).wildMatureChance());
        assertEquals(0.45f, rules.tier(1).bonemealChance());
        assertEquals(0.30f, rules.tier(2).bonemealChance());
        assertEquals(0.20f, rules.tier(3).bonemealChance());
        double meanTicks = 2 * rules.fruitChanceTicks() * 4096 / 3.0;
        assertTrue(meanTicks >= 24000 && meanTicks <= 48000);
        var raw = OrchardRules.read("rules");
        raw.getAsJsonArray("tiers").get(1).getAsJsonObject().addProperty("mature_fruit_chance", -0.1);
        assertThrows(IllegalArgumentException.class, () -> OrchardRules.parse(raw));
    }

    @Test void everyTierAndGradeHasItsOwnHarvest() {
        var rules = OrchardRules.get();
        var raw = OrchardRules.read("rules");
        var tiers = raw.getAsJsonArray("tiers");
        for (int index = 0; index < tiers.size(); index++) {
            var tier = rules.tier(index + 1);
            var source = tiers.get(index).getAsJsonObject();
            assertEquals(source.get("low_item").getAsString(), tier.fruit(false));
            assertEquals(source.get("high_item").getAsString(), tier.fruit(true));
        }
        tiers.get(2).getAsJsonObject().addProperty("high_item", rules.tier(1).highItem());
        assertThrows(IllegalArgumentException.class, () -> OrchardRules.parse(raw));
    }

    @Test void malformedGrowthBoundsFailInsteadOfBecomingInfiniteGrowth() throws Exception {
        var root=JsonParser.parseString(Files.readString(Path.of("src/main/resources/data/yuanxian/orchard/rules.json"))).getAsJsonObject();
        root.getAsJsonObject("growth").addProperty("fruit_tick_chance",0);
        assertThrows(IllegalArgumentException.class,()->OrchardRules.parse(root));
        root.getAsJsonObject("growth").addProperty("fruit_tick_chance",2.5);
        assertThrows(IllegalArgumentException.class,()->OrchardRules.parse(root));
    }
}
