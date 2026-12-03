package com.example.yuanxian.enchanting;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.Test;

final class EnchantingTest {
    @Test void collectionRemembersTheHighestLevelAfterPrintingLastCopy() {
        var ledger = new CompoundTag();
        String rune = "minecraft:efficiency";
        assertTrue(EnchantingDevice.adjust(ledger, rune, RuneStorage.points(2) * 2, 2));
        assertEquals(4, EnchantingDevice.points(ledger, rune));
        assertEquals(2, EnchantingDevice.recorded(ledger, rune));
        assertTrue(EnchantingDevice.adjust(ledger, rune, RuneStorage.points(3), 3));
        assertTrue(EnchantingDevice.adjust(ledger, rune, -8, 0));
        assertEquals(0, EnchantingDevice.points(ledger, rune));
        assertEquals(3, EnchantingDevice.recorded(ledger, rune));
        assertFalse(EnchantingDevice.adjust(ledger, rune, -1, 0));
        assertFalse(EnchantingDevice.adjust(ledger, rune, EnchantingRules.RULES.point_capacity() + 1, 3));
    }

    @Test void placingTheLibraryFromAnyFrontUsesTheSameRelativeBlueprint() {
        assertEquals(345, EnchantingStructure.LIBRARY.size());
        assertEquals(131, EnchantingStructure.SEAL.size());
        for (Direction front : Direction.Plane.HORIZONTAL) {
            var control = new BlockPos(23, 74, -17);
            var center = EnchantingStructure.libraryCenter(control, front);
            assertEquals(control, EnchantingStructure.offset(center, front, 0, 1, 5));
            assertEquals(center.relative(front.getCounterClockWise(), 2),
                    EnchantingStructure.offset(center, front, 2, 0, 0));
        }
    }
    @Test void casketBlueprintMatchesTheThreeConstructionLayers() {
        var cells = EnchantingStructure.SEAL;
        assertEquals(91, cells.stream().filter(cell -> cell.part().equals("seal_tile")).count());
        assertEquals(11, cells.stream().filter(cell -> cell.part().equals("seal_pivot")).count());
        assertEquals(29, cells.stream().filter(cell -> cell.part().equals("minecraft:deepslate_brick_slab")).count());
        assertTrue(cells.stream().allMatch(cell -> Math.abs(cell.x()) <= 6 && Math.abs(cell.z()) <= 6
                && cell.y() >= -1 && cell.y() <= 1));
        assertEquals(cells.size(), cells.stream().map(cell -> new BlockPos(cell.x(), cell.y(), cell.z())).distinct().count());
        for (var front : Direction.Plane.HORIZONTAL) for (var cell : cells) {
            var center = new BlockPos(17, 74, 17);
            var own = EnchantingStructure.offset(center, front, cell.x(), cell.y(), cell.z());
            assertEquals(center, EnchantingStructure.offset(own, front, -cell.x(), -cell.y(), -cell.z()));
        }
    }

    @Test void sealPriceUsesTheInclusiveBoundariesThroughOneHundred() {
        var rules = SealRules.RULES;
        var low = new SealRules.Price(15, 3, SealRules.Grade.LOW);
        var middle = new SealRules.Price(30, 30, SealRules.Grade.LOW);
        var high = new SealRules.Price(100, 1, SealRules.Grade.MEDIUM);
        assertEquals(low, rules.price(0));
        assertEquals(low, rules.price(15));
        assertEquals(middle, rules.price(16));
        assertEquals(middle, rules.price(30));
        assertEquals(high, rules.price(31));
        assertEquals(high, rules.price(50));
        assertEquals(high, rules.price(51));
        assertEquals(high, rules.price(100));
    }

    @Test void copperRetainsItsStrengthAndXuantieCanReachOneHundred() {
        var rules = SealRules.RULES;
        var copper = SealProjection.SLOTS.stream().map(slot -> slot.role().equals("front") ? "copper" : "empty").toList();
        var xuantie = SealProjection.SLOTS.stream().map(slot -> slot.role().equals("front") ? "xuantie" : "empty").toList();
        assertEquals(64, rules.strength(4, copper));
        assertEquals(75, rules.strength(15, copper));
        assertEquals(100, rules.strength(4, xuantie));
        assertEquals(100, rules.strength(15, xuantie));
        assertEquals(17, rules.strength(4, List.of("copper", "crystal", "xuantie")));
        assertTrue(SealDisc.keys().contains("xuantie"));
        assertEquals("front", SealDisc.TYPES.get("xuantie").role());
        assertEquals("增加 5 点阵力。", SealDisc.TYPES.get("copper").description());
        assertEquals("增加 8 点阵力。", SealDisc.TYPES.get("xuantie").description());
    }

    @Test void everyExtendedEnchantmentReachesItsNewMaximumAtOneHundred() {
        if (LoadingModList.get() == null) {
            LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        }
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var enchantments = VanillaRegistries.createLookup().lookupOrThrow(Registries.ENCHANTMENT);
        var maximums = Map.of("efficiency", 10, "sharpness", 10, "power", 10, "protection", 9,
                "unbreaking", 8, "fortune", 7, "looting", 7);
        maximums.forEach((id, maximum) -> {
            var rune = enchantments.getOrThrow(ResourceKey.create(Registries.ENCHANTMENT,
                    ResourceLocation.withDefaultNamespace(id)));
            var rules = SealRules.RULES;
            assertEquals(maximum - 3, rules.level(rune, 59), id);
            assertEquals(maximum - 2, rules.level(rune, 60), id);
            assertEquals(maximum - 2, rules.level(rune, 79), id);
            assertEquals(maximum - 1, rules.level(rune, 80), id);
            assertEquals(maximum - 1, rules.level(rune, 99), id);
            assertEquals(maximum.intValue(), rules.level(rune, 100), id);
            assertTrue(RuneStorage.supported(rune, maximum), id);
            assertFalse(RuneStorage.supported(rune, maximum + 1), id);
        });
        var fortune = enchantments.getOrThrow(Enchantments.FORTUNE);
        assertEquals(3, EnchantingRules.RULES.maxLevel(fortune, 15));
        var book = RuneStorage.write(new ItemStack(Items.BOOK), Map.of(fortune, 7));
        assertEquals(7, RuneStorage.effects(book).get(fortune));
        assertEquals(64, RuneStorage.points(7));
    }

    @Test void sealRunesOpenAtTwentyPointIntervalsAndCanBeStoredAtFive() {
        if (LoadingModList.get() == null) LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var enchantments = VanillaRegistries.createLookup().lookupOrThrow(Registries.ENCHANTMENT);
        var fixture = enchantments.getOrThrow(Enchantments.EFFICIENCY).value();
        var runes = new MappedRegistry<>(Registries.ENCHANTMENT, com.mojang.serialization.Lifecycle.stable());
        assertEquals(20, SealRune.values().length);
        for (var rune : SealRune.values()) {
            var definition = new Enchantment(Component.literal(rune.name()), fixture.definition(), fixture.exclusiveSet(), fixture.effects());
            var holder = Registry.registerForHolder(runes, rune.id(), definition);
            assertTrue(SealRules.drawable(holder, false));
            assertFalse(RuneStorage.drawable(holder));
            for (int level = 1; level <= 5; level++) {
                assertEquals(level - 1, SealRules.RULES.level(holder, 20 * level - 1), rune.name());
                assertEquals(level, SealRules.RULES.level(holder, 20 * level), rune.name());
            }
            assertTrue(RuneStorage.supported(holder, 5));
            assertFalse(RuneStorage.supported(holder, 6));
            var book = RuneStorage.write(new ItemStack(Items.BOOK), Map.of(holder, 5));
            assertEquals(5, RuneStorage.effects(book).get(holder));
        }
        assertEquals(40, SealRune.ZHENGFENG.amount(5));
        assertEquals(100, SealRune.FENGCAI.amount(5));
        assertEquals(25, SealRune.CUISHU.amount(5));
        assertEquals(96, SealRune.GUIKU.amount(5));

        var holder = runes.getHolderOrThrow(ResourceKey.create(Registries.ENCHANTMENT, SealRune.JINGGONG.id()));
        var tool = RuneStorage.write(new ItemStack(Items.DIAMOND_PICKAXE), Map.of(holder, 5));
        assertEquals(1, SealRune.toolExperience(tool, 1));
        assertEquals(2, SealRune.toolExperience(tool.copy(), 1));
    }

    @Test void frontAndRearDiscsControlTheirOwnDrawsAndTreasureRaisesRisk() {
        var rules = SealRules.RULES;
        var discs = new java.util.ArrayList<>(java.util.Collections.nCopies(16, "empty"));
        discs.set(0, "crystal");
        discs.set(1, "crystal");
        discs.set(2, "crystal");
        discs.set(3, "crystal");
        discs.set(4, "pairing");
        discs.set(6, "mineral");
        discs.set(7, "treasure");
        discs.set(8, "repair");
        discs.set(9, "risky");
        var first = rules.selection(discs, true, true);
        var next = rules.selection(discs, false, true);
        assertEquals(6, first.slots());
        assertEquals(1, first.pairing());
        assertEquals("mineral", first.direction());
        assertEquals(3, next.slots());
        assertEquals(0, next.pairing());
        assertEquals("repair", next.direction());
        assertEquals(5, rules.risk(rules.selection(discs, true, false)));
        assertEquals(20, rules.risk(first));
        assertEquals(35, rules.risk(next));
        discs.set(9, "plain");
        assertFalse(rules.selection(discs, false, true).treasure());
        assertNotEquals(SealRules.signature(50, true, discs), SealRules.signature(50, false, discs));
    }
}
