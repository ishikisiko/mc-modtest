package com.example.yuanxian.cultivation.meditation;

import com.example.yuanxian.alchemy.AlchemyRules;
import com.example.yuanxian.alchemy.array.AlchemyArrayRules;
import com.example.yuanxian.cultivation.data.AdvancementDefinition;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class StageBreakthroughPillTest {
    @Test
    void authoredPillRequirementSurvivesTheRegistryCodec() throws Exception {
        try (var input = getClass().getResourceAsStream("/data/yuanxian/yuanxian/realm/qi_refining.json");
                var reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
            var stages = JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("stages");
            var rule = AdvancementDefinition.CODEC.parse(JsonOps.INSTANCE,
                    stages.get(2).getAsJsonObject().get("advancement")).getOrThrow();
            var pill = ResourceLocation.parse("yuanxian:pill_stage_qi");
            assertEquals(rule, AdvancementDefinition.CODEC.parse(JsonOps.INSTANCE,
                    AdvancementDefinition.CODEC.encodeStart(JsonOps.INSTANCE, rule).getOrThrow()).getOrThrow());
            for (int quality = 1; quality <= 4; quality++) {
                assertTrue(rule.acceptsBreakthroughPill(pill, quality));
            }
            assertFalse(rule.acceptsBreakthroughPill(pill, 0));
            assertFalse(rule.acceptsBreakthroughPill(ResourceLocation.parse("yuanxian:pill_stage_foundation"), 4));
            assertFalse(rule.acceptsBreakthroughPill(ResourceLocation.parse("yuanxian:pill_zhuji"), 1));
            assertEquals(200, rule.durationTicks());
            assertEquals(5, rule.interruptionStabilityLoss());
        }
    }

    @Test
    void eachDoseHasAnExplicitRecipeAndAutomationTier() {
        var expected = Map.of(
                "stage_qi", AlchemyArrayRules.Tier.BRONZE,
                "stage_foundation", AlchemyArrayRules.Tier.BRONZE,
                "stage_golden", AlchemyArrayRules.Tier.RETURN_FLAME,
                "stage_nascent", AlchemyArrayRules.Tier.CONDENSING,
                "stage_spirit", AlchemyArrayRules.Tier.CONDENSING);
        var recipes = AlchemyRules.get().recipes().stream().filter(AlchemyRules.Recipe::stageBreakthrough).toList();
        assertEquals(5, recipes.size());
        for (var recipe : recipes) {
            assertEquals("yuanxian:pill_" + recipe.id(), recipe.output());
            assertEquals(3, recipe.ingredients().size());
            assertEquals(expected.get(recipe.id()), AlchemyArrayRules.get().tier(recipe.id()));
        }
        assertEquals(0, AlchemyRules.get().recipe("stage_qi").orElseThrow().requiredAptitude());
    }
}
