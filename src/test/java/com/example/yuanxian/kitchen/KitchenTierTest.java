package com.example.yuanxian.kitchen;

import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class KitchenTierTest {
    @BeforeAll static void bootstrap() {
        if (LoadingModList.get() == null)
            LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test void tierCodecAndMealTablesAgree() {
        var rules = KitchenRules.get();
        assertEquals(100, rules.recoveryDelay);
        assertEquals(20, rules.recoveryInterval);
        assertEquals(0.015F, rules.recoveryFraction);
        assertEquals(List.of(40, 55, 70, 85, 100), rules.mealById.get("kitchen_dew_lamb").percentages());
        assertEquals(10, rules.meals.size());
        assertFalse(rules.preparations.stream().anyMatch(KitchenRules.Recipe::tiered));
        for (var meal : rules.meals) {
            assertTrue(meal.recipe().tiered());
            for (int tier = 1; tier <= FoodTier.MAX; tier++) {
                assertEquals(30 + 5 * (tier - 1), rules.heat(tier).duration() / 1200);
                assertEquals(tier, FoodTier.fromAmplifier(tier - 1));
                if (tier > 1) assertTrue(meal.percent(tier) > meal.percent(tier - 1), meal.id());
            }
        }
        for (int invalid : new int[]{0, 6}) {
            assertTrue(FoodTier.CODEC.encodeStart(JsonOps.INSTANCE, invalid).error().isPresent());
            var buffer = Unpooled.buffer();
            try {
                assertThrows(IllegalArgumentException.class, () -> FoodTier.STREAM_CODEC.encode(buffer, invalid));
            } finally {
                buffer.release();
            }
        }
        assertEquals(5, FoodTier.fromAmplifier(255));
    }

    @Test void fifthTierStartsWithMediumStonesAndSharesOnlyPaidRemainders() {
        var rules = KitchenRules.get();
        assertEquals(8, rules.catalystBatches);
        var materials = List.of("ningyuan_fruit_low", "red_furnace_vine", "star_dew_grass", "five_color_golden_lotus");
        for (int tier = 2; tier <= 5; tier++) {
            var heat = rules.heat(tier);
            assertEquals(materials.get(tier - 2), heat.catalyst().item().getPath());
            assertEquals(tier == 5 ? "medium_grade" : "low_grade", heat.minimumStone().id().getPath());
            assertEquals(List.of(4, 16, 50, 150).get(tier - 2), heat.fireCost());
        }
        int cost = rules.heat(5).fireCost();
        assertEquals(2, StoveFuel.stonesNeeded(cost, 0, 100));
        assertEquals(1, StoveFuel.stonesNeeded(cost, 50, 100));
        assertEquals(0, StoveFuel.stonesNeeded(cost, 150, 100));
        assertEquals(1, StoveFuel.stonesNeeded(cost, 0, 10000));
        assertEquals(0, StoveFuel.stonesNeeded(rules.heat(4).fireCost(), 50, 1));
    }

    @Test void saveKeepsUnusedCatalystsSeparateFromCharcoalAndOtherTiers() {
        var fuel = new StoveFuel();
        var data = new CompoundTag();
        data.putIntArray("batches", new int[]{0, 6, 0, 2, 3});
        data.putInt("fire", 200);
        fuel.load(data);
        var coal = new ItemStack(Items.CHARCOAL, 2);
        assertTrue(fuel.ready(1, coal));
        fuel.spend(1, coal, ItemStack.EMPTY);
        assertEquals(1, coal.getCount());
        assertTrue(fuel.ready(4, ItemStack.EMPTY));
        fuel.spend(4, ItemStack.EMPTY, ItemStack.EMPTY);
        assertTrue(fuel.ready(5, ItemStack.EMPTY));
        fuel.spend(5, ItemStack.EMPTY, ItemStack.EMPTY);
        var saved = new CompoundTag();
        fuel.save(saved);
        var restored = new StoveFuel();
        restored.load(saved);
        assertEquals(0, restored.fire());
        assertFalse(restored.ready(5, coal));
        for (int tier = 1; tier <= 5; tier++) assertEquals(List.of(7, 6, 0, 1, 2).get(tier - 1), restored.remaining(tier));
    }
}
