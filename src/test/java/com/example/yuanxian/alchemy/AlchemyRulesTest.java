package com.example.yuanxian.alchemy;

import com.example.yuanxian.alchemy.array.AlchemyArrayRules.Tier;
import com.example.yuanxian.cultivation.crafting.CraftingQualityRules;
import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AlchemyRulesTest {
    private String source() throws IOException {
        try (var stream = getClass().getResourceAsStream(AlchemyRules.RESOURCE)) {
            assertNotNull(stream); return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
    private void rejects(Consumer<JsonObject> mutation) throws IOException {
        JsonObject json = JsonParser.parseString(source()).getAsJsonObject(); mutation.accept(json);
        assertThrows(IllegalArgumentException.class, () -> AlchemyRules.parse(new StringReader(json.toString())));
    }
    @Test void bundledRecipesAreImmutableAndUnorderedButRequireFormulaAndBothHerbs() {
        AlchemyRules rules = AlchemyRules.get();
        assertSame(rules, AlchemyRules.get()); assertEquals(29, rules.recipes().size());
        for (var recipe : rules.recipes().stream().filter(r -> r.ingredients().size()==2).toList()) {
            assertTrue(recipe.matches(recipe.formula(), recipe.ingredients().get(0), recipe.ingredients().get(1)));
            assertTrue(recipe.matches(recipe.formula(), recipe.ingredients().get(1), recipe.ingredients().get(0)));
            assertFalse(recipe.matches(recipe.formula(), recipe.ingredients().get(0), recipe.ingredients().get(0)));
            assertFalse(recipe.matches("", recipe.ingredients().get(0), recipe.ingredients().get(1)));
            assertEquals(recipe, rules.recipeForFormula(recipe.formula()).orElseThrow());
            assertThrows(UnsupportedOperationException.class, () -> recipe.ingredients().clear());
        }
        for (var recipe : rules.recipes().stream().filter(r -> r.ingredients().size()==3).toList()) {
            assertFalse(recipe.matches(recipe.formula(), recipe.ingredients().get(0), recipe.ingredients().get(1)), "third ingredient cannot be omitted");
            assertEquals(recipe, rules.recipeForFormula(recipe.formula()).orElseThrow());
        }
        assertThrows(UnsupportedOperationException.class, () -> rules.recipes().clear());
    }
    @Test void rejectsUnknownMissingDuplicateFractionalAndMisTypedData() throws Exception {
        rejects(j -> j.addProperty("extra", 1)); rejects(j -> j.remove("effects"));
        rejects(j -> j.addProperty("use_ticks", true)); rejects(j -> j.addProperty("use_ticks", "32"));
        rejects(j -> j.addProperty("use_ticks", 1.2)); rejects(j -> j.addProperty("cooldown_ticks", 0));
        assertThrows(IllegalArgumentException.class, () -> AlchemyRules.parse(new StringReader(source().replaceFirst("\\{", "{\"version\":1,"))));
        assertThrows(IllegalArgumentException.class, () -> AlchemyRules.parse(new StringReader(source() + "{}")));
    }
    @Test void rejectsRecipeAliasesInvalidSlotsAndBounds() throws IOException {
        rejects(j -> j.getAsJsonArray("recipes").get(0).getAsJsonObject().addProperty("duration_ticks", 32768));
        rejects(j -> j.getAsJsonArray("recipes").get(0).getAsJsonObject().addProperty("output_count", 17));
        rejects(j -> j.getAsJsonArray("recipes").get(0).getAsJsonObject().addProperty("fuel_count", -1));
        rejects(j -> j.getAsJsonArray("recipes").get(0).getAsJsonObject().addProperty("formula", "yuanxian:formula_yangyuan"));
        rejects(j -> j.getAsJsonArray("recipes").get(0).getAsJsonObject().getAsJsonArray("ingredients").set(0, new JsonPrimitive("minecraft:dirt")));
        rejects(j -> j.getAsJsonObject("effects").getAsJsonObject("huiling").getAsJsonArray("amounts").get(0).getAsJsonArray().set(0, new JsonPrimitive(1.1)));
        rejects(j -> j.getAsJsonObject("effects").getAsJsonObject("ningshen").getAsJsonArray("amounts").remove(2));
        rejects(j -> j.getAsJsonObject("effects").getAsJsonObject("yangyuan").addProperty("interval_ticks", 999999));
    }
    @Test void qualityStrengthsRemainIndependentOfTheProductionDistribution() {
        var rules=AlchemyRules.get();
        assertEquals(1.0,rules.qualityMultiplier(1));assertEquals(1.25,rules.qualityMultiplier(2));
        assertEquals(1.5,rules.qualityMultiplier(3));assertEquals(2.0,rules.qualityMultiplier(4));
        for(int invalid:new int[]{Integer.MIN_VALUE,0,5,Integer.MAX_VALUE})
            assertThrows(IllegalArgumentException.class,()->rules.qualityMultiplier(invalid));
        assertEquals(0,rules.recipe("huiling").orElseThrow().difficulty());
        assertEquals(3,rules.recipe("zhuji_low").orElseThrow().difficulty());
    }

    @Test void variantsKeepTheBaseHerbsAndShareTheMedicineFamily() {
        var rules = AlchemyRules.get();
        for (String base : new String[] {"huiling", "yangyuan", "ningshen"}) {
            var original = rules.recipe(base).orElseThrow();
            for (int tier = 2; tier <= 3; tier++) {
                String variant = base + "_" + tier;
                var recipe = rules.recipe(variant).orElseThrow();
                assertEquals(base, AlchemyRules.medicineFamily(variant));
                assertEquals(tier, AlchemyRules.medicineTier(variant));
                assertEquals(original.ingredients(), recipe.ingredients().subList(0, 2));
                assertEquals(tier == 2 ? "yuanxian:red_furnace_vine" : "yuanxian:star_dew_grass", recipe.thirdIngredient());
                assertTrue(recipe.requiredAptitude() > original.requiredAptitude());
            }
        }
    }

    @Test void everyFormulaChecksItsFurnaceBeforeDrawing() {
        var expected = java.util.Map.of(
                Tier.NONE, "huiling yangyuan ningshen pozhang dingshen humai yuyan qingshen qingzhang stage_qi zhuji_low zhuji_middle",
                Tier.BRONZE, "huiling_2 yangyuan_2 ningshen_2 zhuji_high buji_middle buji_high stage_foundation",
                Tier.RETURN_FLAME, "huiling_3 yangyuan_3 ningshen_3 ningjin stage_golden",
                Tier.CONDENSING, "ningying xuying stage_nascent huashen stage_spirit");
        var brewer = java.util.UUID.randomUUID();
        for (var recipe : AlchemyRules.get().recipes()) {
            assertTrue(java.util.List.of(expected.get(recipe.minimumFurnace()).split(" ")).contains(recipe.id()), recipe.id());
            for (var furnace : Tier.values()) {
                if (!furnace.supports(recipe.minimumFurnace())) {
                    assertThrows(IllegalArgumentException.class, () -> AlchemyBatch.create(brewer, recipe,
                            500, CraftingQualityRules.Modifier.NORMAL, furnace, () -> fail("must not roll")));
                } else {
                    var batch = AlchemyBatch.create(brewer, recipe, recipe.requiredAptitude(),
                            CraftingQualityRules.Modifier.NORMAL, furnace, () -> 0);
                    assertTrue(recipe.acceptsBatch(batch), recipe.id());
                }
            }
        }
    }

    @Test void breakthroughOddsAtEntryIncludeOnlyTheActualFurnaceBonus() {
        var quality = CraftingQualityRules.get();
        var specialPills = java.util.Set.of("yuanxian:pill_zhuji", "yuanxian:pill_buji", "yuanxian:pill_ningjin",
                "yuanxian:pill_ningying", "yuanxian:pill_xuying", "yuanxian:pill_huashen");
        for (var recipe : AlchemyRules.get().recipes()) {
            if (!recipe.stageBreakthrough() && !specialPills.contains(recipe.output())) continue;
            if (!recipe.id().equals("stage_qi"))
                assertTrue(recipe.durationTicks() >= 2400 && recipe.durationTicks() <= 4800, recipe.id());
            double previous = 0;
            for (var furnace : Tier.values()) {
                if (!furnace.supports(recipe.minimumFurnace())) continue;
                var modifier = recipe.modifier(CraftingQualityRules.Modifier.NORMAL, furnace);
                double success = 1 - quality.probabilities(recipe.requiredAptitude(), recipe.qualityTier(),
                        recipe.difficulty(), modifier).getFirst();
                assertTrue(success >= .60 && success <= .75 && success > previous, recipe.id() + " " + success);
                previous = success;
            }
        }
    }

    @Test void researchCanRecoverEveryRemovedFormulaAndChecksEffectiveAptitude() {
        var rules = AlchemyRules.get();
        var known = new LearnedFormulas(java.util.Set.of("huiling", "yangyuan", "ningshen", "stage_qi"));
        for (int score : new int[]{10, 50, 90, 100, 120, 150, 160, 170, 175, 185, 200, 210, 220, 300}) {
            while (true) {
                var target = rules.researchTarget(score, known);
                if (target.isEmpty()) break;
                var recipe = target.get();
                assertEquals(score, recipe.requiredAptitude(), recipe.id());
                known = known.learn(recipe.id());
            }
        }
        assertEquals(rules.recipes().size(), known.recipes().size());
    }

    @Test void rejectsUnknownTiersDifficultyBoundsAndUnsafeMultipliers() throws IOException {
        rejects(j->j.addProperty("version",2));
        rejects(j->j.getAsJsonArray("recipes").get(0).getAsJsonObject().remove("minimum_furnace"));
        rejects(j->j.getAsJsonArray("recipes").get(0).getAsJsonObject().addProperty("minimum_furnace","missing"));
        rejects(j->j.getAsJsonArray("recipes").get(0).getAsJsonObject().addProperty("quality_cap",5));
        rejects(j->j.getAsJsonArray("recipes").get(0).getAsJsonObject().addProperty("quality_tier","yuanxian:missing"));
        for(JsonElement invalid:new JsonElement[]{new JsonPrimitive(-1),new JsonPrimitive(4),new JsonPrimitive(1.5),new JsonPrimitive("1"),new JsonPrimitive(true),JsonNull.INSTANCE})
            rejects(j->j.getAsJsonArray("recipes").get(0).getAsJsonObject().add("difficulty",invalid));
        rejects(j->j.getAsJsonObject("quality").add("weights_by_cap",new JsonArray()));
        rejects(j->j.getAsJsonObject("quality").getAsJsonArray("strength_multipliers").set(0,new JsonPrimitive(1.1)));
        rejects(j->j.getAsJsonObject("quality").getAsJsonArray("strength_multipliers").set(2,new JsonPrimitive(1.25)));
        rejects(j->j.getAsJsonObject("quality").getAsJsonArray("strength_multipliers").set(3,new JsonPrimitive(17)));
    }


}
