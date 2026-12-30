package com.example.yuanxian.entity.npc;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class WildFactionTest {
    @Test void threeWayHostilityDoesNotExtendToOtherCultivators() {
        for (var faction : WildFaction.values()) {
            assertFalse(faction.targets(null));
            assertFalse(faction.targets(faction));
        }
        assertTrue(WildFaction.ROGUE.targets(WildFaction.EVIL));
        assertTrue(WildFaction.EVIL.targets(WildFaction.ROGUE));
        assertTrue(WildFaction.ROGUE.targets(WildFaction.REAVER));
        assertTrue(WildFaction.REAVER.targets(WildFaction.ROGUE));
        assertTrue(WildFaction.EVIL.targets(WildFaction.REAVER));
        assertTrue(WildFaction.REAVER.targets(WildFaction.EVIL));
    }

    @Test void onlyBanditsAndEvilCultivatorsHuntPlayers() {
        assertFalse(WildFaction.ROGUE.huntsPlayers());
        assertTrue(WildFaction.EVIL.huntsPlayers());
        assertTrue(WildFaction.REAVER.huntsPlayers());
    }

    @Test void onlyWildRoguesHuntMonsters() {
        assertTrue(WildFaction.ROGUE.huntsMonsters());
        assertFalse(WildFaction.EVIL.huntsMonsters());
        assertFalse(WildFaction.REAVER.huntsMonsters());
    }
}
