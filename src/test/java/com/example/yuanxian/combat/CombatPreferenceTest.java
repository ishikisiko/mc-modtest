package com.example.yuanxian.combat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.Test;

class CombatPreferenceTest {
    @Test
    void defaultsToCultivationAndTogglesImmutably() {
        CombatPreference original = CombatPreference.defaultPreference();
        CombatPreference toggled = original.toggled();

        assertEquals(CombatMode.CULTIVATION, original.combatMode());
        assertEquals(CombatMode.VANILLA, toggled.combatMode());
        assertEquals(CombatMode.CULTIVATION, toggled.toggled().combatMode());
    }

    @Test
    void attachmentIdIsStable() {
        // CombatAttachments registers the attachment under this path; the class needs a live registry.
        assertEquals("combat_preference", CombatPreference.ATTACHMENT_PATH);
    }

    @Test
    void codecPersistsOnlyTheNamedMode() {
        CombatPreference preference = new CombatPreference(CombatMode.CULTIVATION);
        JsonObject encoded = CombatPreference.CODEC.encodeStart(JsonOps.INSTANCE, preference)
                .getOrThrow()
                .getAsJsonObject();

        assertEquals(1, encoded.size());
        assertEquals("cultivation", encoded.get("combat_mode").getAsString());
        assertEquals(
                preference,
                CombatPreference.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow());
        assertTrue(CombatMode.CODEC.parse(JsonOps.INSTANCE, new com.google.gson.JsonPrimitive("invalid"))
                .error().isPresent());
        assertTrue(CombatMode.CODEC.parse(JsonOps.INSTANCE, new com.google.gson.JsonPrimitive("VANILLA"))
                .error().isPresent());
    }
}
