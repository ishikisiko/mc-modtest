package com.example.yuanxian.client.combat;

import com.example.yuanxian.combat.art.ArtDefinition;
import com.example.yuanxian.cultivation.growth.TechniqueVariantData;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ArtHotbarIconsTest {
    private static ResourceLocation sprite(String name) {
        return ResourceLocation.parse("yuanxian:textures/gui/advanced_arts/" + name + ".png");
    }

    @Test void allNonElementalWeaponAndLegacySlotsHaveARealSprite() {
        for (var art : ArtDefinition.all()) {
            if (art.elementType().isPresent()) continue;
            var available = new HashSet<ResourceLocation>();
            var own = sprite(art.id().getPath());
            available.add(own);
            TechniqueVariantData.route(art.id()).ifPresent(route ->
                    available.add(sprite(route.family() + "_" + route.form())));
            available.removeIf(id -> getClass().getResource("/assets/yuanxian/" + id.getPath()) == null);
            var texture = CombatHotbarHud.artIcon(art.id(), available);
            assertTrue(texture.isPresent(), art.id()::toString);
            if (available.contains(own)) assertEquals(own, texture.get());
        }
    }

    @Test void zhaochenPrefersCustomArtworkAndNeverRequestsAMissingSprite() {
        var id = ResourceLocation.parse("yuanxian:zhaochen_jian");
        var own = sprite("zhaochen_jian");
        var shared = sprite("sword_direct");
        assertEquals(shared, CombatHotbarHud.artIcon(id, Set.of(shared)).orElseThrow());
        assertEquals(own, CombatHotbarHud.artIcon(id, Set.of(own, shared)).orElseThrow());
        assertTrue(CombatHotbarHud.artIcon(id, Set.of()).isEmpty());
    }
}
