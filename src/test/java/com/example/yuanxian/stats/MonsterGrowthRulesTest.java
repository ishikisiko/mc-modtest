package com.example.yuanxian.stats;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MonsterGrowthRulesTest {
    private final StatsRules rules = StatsRules.bundled();

    private static MonsterGrowthRules.Growth growth(String id, String realm, int stage) {
        return MonsterGrowthRules.growth("yuanxian:" + id, new RealmKey(realm, stage)).orElseThrow();
    }

    private static JsonObject read(String path) throws Exception {
        try (var stream = MonsterGrowthRulesTest.class.getResourceAsStream(path)) {
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test void everyBeastHasACurveExceptHumanoids() throws Exception {
        Set<String> missing = new HashSet<>();
        for (var row : read("/data/yuanxian/beast/index.json").getAsJsonArray("beasts")) {
            String id = row.isJsonObject() ? row.getAsJsonObject().get("id").getAsString() : row.getAsString();
            if (!id.contains(":")) id = "yuanxian:" + id;
            if (MonsterGrowthRules.growth(id, new RealmKey("golden_core", 0)).isEmpty())
                missing.add(id.substring(id.indexOf(':') + 1));
        }
        assertEquals(Set.of("ash_talismanist", "han_fushan", "lu_tingzhou", "wen_jiansu"), missing);
    }

    @Test void vanillaMonstersKeepTheirOwnRule() {
        assertTrue(MonsterGrowthRules.growth("minecraft:zombie", new RealmKey("nascent_soul", 1)).isEmpty());
    }

    @Test void firstQiStageMatchesTheFormerAddition() {
        var body = CultivationStatsRules.bundled().at(new RealmKey("qi_refining", 0), 0, 0);
        var reference = CultivationStatsRules.bundled().reference();
        for (String id : new String[]{"demon_wolf", "redplate_lizard", "windridge_frost_wolf", "donghai_corpse", "bone_archer"}) {
            var start = growth(id, "qi_refining", 0);
            assertEquals(body.health() - reference.health(), start.health(), id);
            assertEquals(body.attack() - reference.attack(), start.attack(), id);
            assertEquals(body.defense(), start.defense(), id);
        }
    }

    @Test void speciesLeanTheWayTheirCurveSays() {
        var shell = growth("redplate_lizard", "nascent_soul", 1);
        var predator = growth("demon_wolf", "nascent_soul", 1);
        var raider = growth("windridge_frost_wolf", "nascent_soul", 1);
        var giant = growth("ochre_tusk_boar", "nascent_soul", 1);
        assertTrue(shell.defense() > predator.defense() && predator.defense() > raider.defense());
        assertTrue(raider.attack() > predator.attack() && predator.attack() > shell.attack());
        assertTrue(giant.health() > predator.health() && predator.health() > raider.health());
    }

    @Test void elitesMultiplyOnlyTheirGrowth() {
        var elite = MonsterGrowthRules.get().elite();
        var plain = growth("demon_wolf", "golden_core", 1);
        var scorpion = growth("hook_jaw_scorpion", "golden_core", 1);
        assertEquals(plain.health() * elite.health(), scorpion.health(), 1e-9);
        assertEquals(plain.attack() * elite.attack(), scorpion.attack(), 1e-9);
        assertEquals(plain.defense() * elite.defense(), scorpion.defense(), 1e-9);
    }

    @Test void eliteGuardUsesTheSpeciesCurveWithoutChangingAnOrdinaryOrInnatelyEliteBeast() {
        var realm = new RealmKey("golden_core", 2);
        var elite = MonsterGrowthRules.get().elite();
        for (var id : Set.of("yuanxian:thornback_badger", "yuanxian:pine_smoke_fox")) {
            var plain = MonsterGrowthRules.growth(id, realm).orElseThrow();
            var guard = MonsterGrowthRules.growth(id, realm, true).orElseThrow();
            assertEquals(plain.health() * elite.health(), guard.health(), 1e-9);
            assertEquals(plain.attack() * elite.attack(), guard.attack(), 1e-9);
            assertEquals(plain.defense() * elite.defense(), guard.defense(), 1e-9);
            assertEquals(plain, MonsterGrowthRules.growth(id, realm, false).orElseThrow());
        }
        for (var id : elite.entities())
            assertEquals(MonsterGrowthRules.growth("yuanxian:" + id, realm),
                    MonsterGrowthRules.growth("yuanxian:" + id, realm, true));
    }

    @Test void derivedStatsKeepTheSpeciesBaseAndTheHealthCeiling() {
        var wolf = growth("demon_wolf", "nascent_soul", 1);
        var body = RealmStats.monster(rules, wolf, 70, 4);
        assertEquals(70 + wolf.health(), body.health());
        assertEquals(4 + wolf.attack(), body.attack());
        assertEquals(wolf.defense(), body.defense());
        var ape = RealmStats.monster(rules, growth("stele_ape", "spirit_transformation", 2), 620, 20);
        assertEquals(rules.limits().maxHealth(), ape.health());
    }

    @Test void brokenTablesAreRejected() throws Exception {
        var falling = read(MonsterGrowthRules.RESOURCE);
        falling.getAsJsonObject("health").getAsJsonObject("slow").getAsJsonArray("golden_core")
                .set(1, JsonParser.parseString("1"));
        assertThrows(RuntimeException.class, () -> MonsterGrowthRules.parse(new StringReader(falling.toString())));
        var shortTable = read(MonsterGrowthRules.RESOURCE);
        shortTable.getAsJsonObject("attack").getAsJsonObject("fast").getAsJsonArray("qi_refining").remove(8);
        assertThrows(RuntimeException.class, () -> MonsterGrowthRules.parse(new StringReader(shortTable.toString())));
        var duplicate = read(MonsterGrowthRules.RESOURCE);
        duplicate.getAsJsonObject("curves").getAsJsonObject("giant").getAsJsonArray("entities").add("demon_wolf");
        assertThrows(RuntimeException.class, () -> MonsterGrowthRules.parse(new StringReader(duplicate.toString())));
        var unknown = read(MonsterGrowthRules.RESOURCE);
        unknown.getAsJsonObject("curves").getAsJsonObject("giant").addProperty("attack", "missing");
        assertThrows(RuntimeException.class, () -> MonsterGrowthRules.parse(new StringReader(unknown.toString())));
    }
}
