package com.example.yuanxian.forging.array;

import com.example.yuanxian.forging.WorkshopRules;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DingCraftingTest {
    @Test void baseDingIncludesTheLowRealmRecipesAndKeepsTheGuiyanCore() {
        var recipes = DingCrafting.recipes();
        assertEquals(WorkshopRules.get().crafts().size(), recipes.size());
        var low = recipes.stream().filter(recipe -> recipe.tier() == ForgingArrayRules.Tier.BASE).toList();
        assertTrue(low.stream().anyMatch(recipe -> recipe.definition().qualityTier().equals("yuanxian:foundation_establishment")));
        assertTrue(low.stream().noneMatch(recipe -> DingCrafting.requiresDing(recipe.craft().recipe())));
        var extra = low.stream().filter(recipe -> recipe.ingredients().size() > 1).toList();
        assertEquals(1, extra.size());
        assertEquals("guiyan_sword", extra.getFirst().craft().recipe());
        assertEquals(Map.of("minecraft:iron_ingot", 1, "yuanxian:sword_spirit_core", 1), extra.getFirst().ingredients());
        assertFalse(extra.getFirst().supportsInfusion());
        assertEquals(0, DingCrafting.cost(recipes.indexOf(extra.getFirst()), 1));
    }
}
