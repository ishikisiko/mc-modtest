package com.example.yuanxian.cultivation.fate;

import static org.junit.jupiter.api.Assertions.*;
import com.example.yuanxian.aptitude.AptitudeState;
import com.example.yuanxian.aptitude.AptitudeValues;
import com.example.yuanxian.cultivation.SpiritualRoot;
import com.example.yuanxian.cultivation.fate.MartialLegacy.Form;
import com.example.yuanxian.cultivation.fate.MartialLegacy.Warrior;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.loading.LoadingModList;
import net.neoforged.neoforge.network.connection.ConnectionType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class MartialFateTest {
    @BeforeAll static void setup() {
        if (LoadingModList.get() == null) LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static FateDefinition read(String path) throws Exception {
        try (var input = MartialFateTest.class.getResourceAsStream("/data/yuanxian/yuanxian/innate_fate/" + path + ".json")) {
            assertNotNull(input);
            var json = JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8));
            return FateDefinition.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        }
    }

    @Test void sixAuthoredFatesUseTheCorrectPoolAndAptitude() throws Exception {
        var spear = List.of("piercing_spear", "hold_the_pass", "general_star");
        var fist = List.of("innate_strength", "martial_courage", "beast_forms");
        for (int i = 0; i < 3; i++) {
            for (var ids : List.of(spear, fist)) {
                var fate = read(ids.get(i));
                assertEquals(i + 4, fate.cost());
                assertEquals(i < 2, fate.npcEligible());
                assertEquals(10 * (i + 1), fate.effect(ids == spear ? "spear_aptitude_points" : "fist_aptitude_points"));
            }
        }
        assertThrows(IllegalArgumentException.class, () -> MartialFate.validate(Map.of("fist_launch_range", 5d)));
        assertThrows(IllegalArgumentException.class, () -> MartialFate.validate(Map.of("beast_forms", .5d)));
        assertEquals(8, read("heavy_hand").cost() + read("innate_strength").cost());
    }

    @Test void oneTimeAwardsStackWithoutGrantingTransferablePractice() throws Exception {
        var fire = ResourceLocation.parse("yuanxian:fire");
        var root = new SpiritualRoot(Map.of(fire, 70));
        var state = AptitudeState.EMPTY.withScores(new AptitudeValues(Map.of("fist", 25, "sword", 17, "spear", 10)));
        var traits = List.of(read("fire_affinity"), read("phoenix_body"));
        var award = FatePointGrant.settle(root, state, traits);
        assertEquals(Map.of(fire, 105), award.root().points());
        assertEquals(award, FatePointGrant.settle(award.root(), award.state(), traits));
        var fist = FatePointGrant.settle(root, state, List.of(read("innate_strength")));
        assertEquals(35, fist.state().scores().get("fist"));
        assertEquals(0, fist.state().trained("fist", 35));
        var trained = fist.state().withScores(fist.state().scores().with("fist", 40)).withTrained("fist", 5);
        var reset = FatePointGrant.settle(root, trained, List.of());
        assertEquals(30, reset.state().scores().get("fist"));
        assertEquals(5, reset.state().trained("fist", 30));
        assertEquals(17, reset.state().scores().get("sword"));
        var spear = FatePointGrant.settle(root, reset.state(), List.of(read("general_star")));
        assertEquals(40, spear.state().scores().get("spear"));
    }

    @Test void missingAndZeroElementsStartAtZeroAndKeepLaterTrainingOnReset() throws Exception {
        var metal = ResourceLocation.parse("yuanxian:metal");
        var fire = ResourceLocation.parse("yuanxian:fire");
        var state = AptitudeState.EMPTY.withScores(AptitudeValues.EMPTY);
        var traits = List.of(read("fire_affinity"), read("phoenix_body"));
        var single = new SpiritualRoot(Map.of(metal, 91));
        for (var initial : List.of(single, single.with(fire, 0))) {
            var grant = FatePointGrant.settle(initial, state, traits);
            assertEquals(Map.of(metal, 91, fire, 35), grant.root().points());
            assertEquals(35, FatePointGrant.credited(grant.state(), "fire"));
            assertEquals(0, grant.state().trained("fire", 35));
            assertEquals(grant, FatePointGrant.settle(grant.root(), grant.state(), traits));

            var trained = grant.state().withTrained("fire", 5);
            var reset = FatePointGrant.settle(grant.root().with(fire, 40), trained, List.of());
            assertEquals(Map.of(metal, 91, fire, 5), reset.root().points());
            assertEquals(5, reset.state().trained("fire", 5));
            assertEquals(0, FatePointGrant.credited(reset.state(), "fire"));
        }
    }

    @Test void fourNewAffinitiesCanFillEveryMissingElementInOneSelection() throws Exception {
        var metal = ResourceLocation.parse("yuanxian:metal");
        var root = new SpiritualRoot(Map.of(metal, 95));
        var selected = List.of(read("wood_affinity"), read("water_affinity"), read("fire_affinity"), read("earth_affinity"));
        var grant = FatePointGrant.settle(root, AptitudeState.EMPTY.withScores(AptitudeValues.EMPTY), selected);
        assertEquals(5, grant.root().points().size());
        assertEquals(95, grant.root().points().get(metal));
        for (String key : List.of("wood", "water", "fire", "earth")) {
            assertEquals(5, grant.root().points().get(ResourceLocation.parse("yuanxian:" + key)));
            assertEquals(5, FatePointGrant.credited(grant.state(), key));
        }
    }

    @Test void spearLineRequiresActualCrossingWithinDrawnSegment() {
        Vec3 side = new Vec3(1, 0, 0), normal = new Vec3(0, 0, 1);
        Vec3 start = new Vec3(0, 1, 3), near = new Vec3(1, 1, 2), far = new Vec3(1, 1, 4);
        assertTrue(SpearFates.crosses(near, far, start, normal, side, 2, .3, .9));
        assertTrue(SpearFates.crosses(far, near, start, normal, side, 2, .3, .9));
        assertFalse(SpearFates.crosses(start, start, start, normal, side, 2, .3, .9));
        assertFalse(SpearFates.crosses(near, near.add(2, 0, 0), start, normal, side, 2, .3, .9));
        assertFalse(SpearFates.crosses(near, far, start, normal, side, .5, .3, .9));
        assertFalse(SpearFates.crosses(near.add(0, 2, 0), far.add(0, 2, 0), start, normal, side, 2, .3, .9));
    }

    @Test void counterWindowAndThrowUseTheConfiguredTimingAndTravel() throws Exception {
        int ticks = (int) read("martial_courage").effect("fist_parry_ticks");
        assertTrue(FistFates.inWindow(10, 14, ticks));
        assertFalse(FistFates.inWindow(10, 15, ticks));
        assertFalse(FistFates.inWindow(10, 9, ticks));
        double distance = read("innate_strength").effect("fist_launch_range");
        assertEquals(0, FistFates.arc(0, distance));
        assertEquals(1, FistFates.arc(distance / 2, distance));
        assertEquals(0, FistFates.arc(distance, distance));
    }

    @Test void recordedGearIsIndependentAndOnlyTheFirstKillAtEachRealmCounts() {
        var item = new ItemStack(Items.TRIDENT);
        var gear = List.of(item, new ItemStack(Items.IRON_HELMET), ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY);
        var warrior = new Warrior(0, gear);
        var legacy = MartialLegacy.EMPTY.record(warrior).claimed().learn(Form.APE);
        item.setCount(0);
        warrior.equipment().getFirst().setCount(0);
        assertTrue(warrior.equipment().getFirst().is(Items.TRIDENT));
        assertFalse(legacy.canRecord(-1, 4));
        assertFalse(legacy.canRecord(0, 4));
        assertFalse(legacy.canRecord(2, 1));
        assertTrue(legacy.canRecord(1, 1));
        assertTrue(legacy.canRecord(4, 4));
        assertFalse(legacy.canRecord(5, 5));
        assertSame(legacy, legacy.record(warrior));
        assertSame(legacy, legacy.select(Form.TIGER));
        assertSame(legacy, legacy.learn(Form.APE));
        assertEquals(Form.WOLF, legacy.select(Form.WOLF).selected());
        var ops = RegistryOps.create(JsonOps.INSTANCE, RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
        var extra = FateExtras.EMPTY.withMartial(legacy).choose(1).redeemed().withVictory(1, "试剑");
        var save = FateExtras.CODEC.encodeStart(ops, extra).getOrThrow();
        var restored = FateExtras.CODEC.parse(ops, save).getOrThrow().martial();
        assertEquals(Form.APE, restored.selected());
        assertTrue(restored.received());
        assertEquals(1, restored.stages());
        assertTrue(restored.warriors().getFirst().equipment().get(1).is(Items.IRON_HELMET));
    }

    @Test void formationUsesDistinctPositionsAndSendsOriginalGear() {
        var rules = MartialRules.get();
        var spots = new java.util.HashSet<Vec3>();
        for (int i = 0; i < MartialLegacy.STAGES; i++)
            assertTrue(spots.add(MusterRuntime.offset(i, new Vec3(1, 0, 0), new Vec3(0, 0, 1), rules)));
        var registry = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), registry, ConnectionType.NEOFORGE);
        try {
            var owner = UUID.randomUUID();
            var state = new MartialNetwork.Status(owner, true, 3, 5, Form.APE);
            MartialNetwork.Status.CODEC.encode(buf, state);
            assertEquals(state, MartialNetwork.Status.CODEC.decode(buf));
            var request = new MartialNetwork.Select(Form.APE);
            MartialNetwork.Select.CODEC.encode(buf, request);
            assertEquals(request, MartialNetwork.Select.CODEC.decode(buf));
            var gear = List.of(new ItemStack(Items.TRIDENT), ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY);
            var echo = new MartialNetwork.Shadow(Vec3.ZERO, new Warrior(1, gear));
            var squad = new MartialNetwork.Formation(owner, List.of(echo), 80, 90, -8, true);
            MartialNetwork.Formation.CODEC.encode(buf, squad);
            var restored = MartialNetwork.Formation.CODEC.decode(buf);
            assertEquals(80, restored.remaining());
            assertTrue(restored.shadows().getFirst().warrior().equipment().getFirst().is(Items.TRIDENT));
            assertTrue(restored.strike());
            assertEquals(0, buf.readableBytes());
        } finally { buf.release(); }
    }
}
