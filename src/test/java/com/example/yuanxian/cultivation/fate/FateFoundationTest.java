package com.example.yuanxian.cultivation.fate;

import static org.junit.jupiter.api.Assertions.*;
import com.example.yuanxian.aptitude.AptitudeLearning;
import com.example.yuanxian.aptitude.AptitudeRules;
import com.example.yuanxian.cultivation.SpiritualRoot;
import com.example.yuanxian.cultivation.CultivationProfile;
import com.example.yuanxian.cultivation.TechniqueProgress;
import com.example.yuanxian.cultivation.data.HeartMethod;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.data.TechniqueCategory;
import com.example.yuanxian.cultivation.data.TechniqueDefinition;
import com.example.yuanxian.cultivation.network.CultivationSnapshotPayload;
import com.example.yuanxian.cultivation.network.FateIntentPayload;
import com.example.yuanxian.cultivation.network.AwakeningOpenPayload;
import com.example.yuanxian.cultivation.network.AwakeningClosePayload;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.Lifecycle;
import io.netty.buffer.Unpooled;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import net.minecraft.SharedConstants;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.neoforged.neoforge.network.connection.ConnectionType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class FateFoundationTest {
    private static final String[] IDS = {"robust", "lightfoot", "bright", "fire_affinity", "alchemist_descendant", "beast_hunter", "unyielding", "burning_star"};
    private static Map<String, FateDefinition> defs;
    @BeforeAll static void setup() throws Exception {
        if (net.neoforged.fml.loading.LoadingModList.get() == null)
            net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion(); Bootstrap.bootStrap();
        Map<String, FateDefinition> values = new TreeMap<>();
        for (String id : IDS) try (var in = FateFoundationTest.class.getResourceAsStream("/data/yuanxian/yuanxian/innate_fate/" + id + ".json")) {
            assertNotNull(in); values.put("yuanxian:" + id, FateDefinition.CODEC.parse(JsonOps.INSTANCE,
                    JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))).getOrThrow());
        }
        defs = Map.copyOf(values);
    }
    @Test void allEnabledFatesAreAvailableWithoutARoll() {
        for (var entry : defs.entrySet()) {
            var ids = List.of(entry.getKey());
            assertEquals(ids, FateSelection.transition(FateState.empty(), 0, ids, defs, 8).selected());
        }
        assertEquals(4, FateRules.bundled().requestTicks());
    }
    @Test void completedHighTierFatesDecodeAndRemainSelectable() throws Exception {
        Map<String, FateDefinition> pool = new TreeMap<>(defs);
        for (String id : List.of("earth_spirit_body", "water_spirit_body", "flawless_dao_heart")) {
            try (var in = FateFoundationTest.class.getResourceAsStream("/data/yuanxian/yuanxian/innate_fate/" + id + ".json")) {
                assertNotNull(in);
                var document = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
                assertFalse(document.has("placeholder") && document.get("placeholder").getAsBoolean());
                var definition = FateDefinition.CODEC.parse(JsonOps.INSTANCE, document).getOrThrow();
                String primary = switch (id) {
                    case "earth_spirit_body" -> "reflect_chance";
                    case "water_spirit_body" -> "dissolve_chance";
                    default -> "harm_immunity";
                };
                assertTrue(definition.effect(primary) > 0);
                assertTrue(definition.active(root(2500, 2500, 2500, 2500)));
                pool.put("yuanxian:" + id, definition);
            }
        }
        assertEquals("", FateSelection.validate(List.of("yuanxian:flawless_dao_heart",
                "yuanxian:robust", "yuanxian:bright"), pool, 8));
    }
    @Test void sacredEarthGrantsTheHeartBeforeQiRefiningAndPreservesExistingTraining() throws Exception {
        var data = Path.of("src/main/resources/data/yuanxian/yuanxian");
        var fate = FateDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(
                Files.readString(data.resolve("innate_fate/sacred_earth_embryo.json")))).getOrThrow();
        var heart = TechniqueDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(
                Files.readString(data.resolve("technique/sacred_earth_heart.json")))).getOrThrow();
        var id = FateReworkRules.HEART_ID;
        var fates = new MappedRegistry<>(ModCultivationRegistries.INNATE_FATES, Lifecycle.stable());
        Registry.registerForHolder(fates, ResourceLocation.parse(SacredHeart.FATE), fate);
        fates.freeze();
        var techniques = new MappedRegistry<>(ModCultivationRegistries.TECHNIQUES, Lifecycle.stable());
        Registry.registerForHolder(techniques, id, heart);
        techniques.freeze();
        var registries = new RegistryAccess.ImmutableRegistryAccess(List.of(fates, techniques));

        var pool = new TreeMap<>(defs);
        pool.put(SacredHeart.FATE, fate);
        var confirmed = FateSelection.transition(FateState.empty(), 0, List.of(SacredHeart.FATE), pool, 8);
        var skipped = FateSelection.transition(FateState.empty(), 0, List.of(), pool, 8);
        var basic = ModCultivationRegistries.BASIC_BREATHING_TECHNIQUE_ID;
        var profile = CultivationProfile.defaultProfile()
                .withSpiritualRoot(new SpiritualRoot(Map.of(ModCultivationRegistries.FIRE_ELEMENT_ID, 90)))
                .learnTechnique(basic, TechniqueCategory.CORE);
        assertTrue(fate.active(profile.spiritualRoot()));
        assertSame(profile, SacredHeart.inherit(registries, profile, FateState.empty()));
        assertSame(profile, SacredHeart.inherit(registries, profile, skipped));
        var missingHeart = new RegistryAccess.ImmutableRegistryAccess(List.of(fates));
        assertThrows(IllegalArgumentException.class, () -> SacredHeart.inherit(missingHeart, profile, confirmed));

        int highestStart = AptitudeRules.get().rootRange(1)[1];
        var ordinary = TechniqueDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(
                Files.readString(data.resolve("technique/qing_tian_bu_dong_jing.json")))).getOrThrow();
        var shortfall = AptitudeLearning.shortfall(registries, ordinary, element -> highestStart).orElseThrow();
        assertEquals("earth", shortfall.id());
        assertEquals(shortfall, AptitudeLearning.shortfall(registries, heart, element -> highestStart).orElseThrow());
        var inherited = SacredHeart.inherit(registries, profile, confirmed);
        assertEquals(TechniqueProgress.ZERO, inherited.learnedTechniques().get(id));
        assertEquals(Optional.of(basic), inherited.activeCoreTechnique());
        assertTrue(inherited.equippedHeart(HeartMethod.Slot.DEFENSE).isEmpty());
        assertNull(SacredHeart.stage(inherited));

        var advanced = profile.withRealmAndStage(ModCultivationRegistries.QI_REFINING_REALM_ID,
                ModCultivationRegistries.QI_REFINING_1_STAGE_ID);
        var restored = SacredHeart.inherit(registries, advanced, confirmed);
        assertNotNull(SacredHeart.stage(restored));
        var trained = restored.withTechniqueMastery(id, 123).withCombatHeart(HeartMethod.Slot.DEFENSE, id);
        assertSame(trained, SacredHeart.inherit(registries, trained, confirmed));
    }
    @Test void playersNeedAwakeningButDoNotFilterTheCatalogueByRootCount() {
        var def = new FateDefinition("name", "desc", 5, 6, "body", true, Map.of(),
                Optional.of(ResourceLocation.parse("yuanxian:fire")), 8000, 3);
        assertFalse(def.active(Optional.empty()));
        assertTrue(def.active(root(8000, 1000, 1000, 0)));
        assertTrue(def.active(root(7900, 1100, 1000, 0)));
        assertTrue(def.active(root(8000, 500, 500, 1000)));
    }
    private static Optional<SpiritualRoot> root(int fire, int a, int b, int c) {
        return Optional.of(new SpiritualRoot(Map.of(ResourceLocation.parse("yuanxian:fire"), fire,
                ResourceLocation.parse("yuanxian:wood"), a, ResourceLocation.parse("yuanxian:water"), b,
                ResourceLocation.parse("yuanxian:earth"), c)));
    }
    private static List<String> ordinary(int count) {
        return java.util.stream.IntStream.range(0, count).mapToObj(i -> "test:fate_" + i).toList();
    }
    @Test void eachBudgetAllowsThatManyOnePointEntriesAndRejectsTheNext() {
        var pool = new TreeMap<String, FateDefinition>();
        for (String id : ordinary(19)) pool.put(id, defs.get("yuanxian:robust"));
        for (int budget = 3; budget <= 18; budget++) {
            var choices = ordinary(budget);
            var state = FateSelection.transition(FateState.empty(), 0, choices, pool, budget);
            assertTrue(state.confirmed());
            assertEquals(choices, state.selected());
            assertEquals("budget", FateSelection.validate(ordinary(budget + 1), pool, budget));
        }
    }
    @Test void confirmationRejectsStaleUnknownDisabledOrDuplicateEntriesAndCannotBeReplayed() {
        var fresh = FateState.empty().resetChoices();
        var picks = List.of("yuanxian:robust");
        assertEquals("stale", assertThrows(IllegalArgumentException.class,
                () -> FateSelection.transition(fresh, 0, picks, defs, 8)).getMessage());
        assertEquals("unavailable", FateSelection.validate(List.of("unknown:fate"), defs, 8));
        var disabled = new FateDefinition("name", "description", 0, 1, "group", false,
                Map.of("gain", .1), Optional.empty(), 0, 5);
        assertEquals("unavailable", FateSelection.validate(picks, Map.of(picks.getFirst(), disabled), 8));
        assertEquals("count", FateSelection.validate(List.of("yuanxian:bright", "yuanxian:bright"), defs, 8));
        var done = FateSelection.transition(fresh, fresh.revision(), picks, defs, 8);
        assertEquals("confirmed", assertThrows(IllegalArgumentException.class,
                () -> FateSelection.transition(done, done.revision(), List.of(), defs, 18)).getMessage());
    }
    @Test void sameGroupHighTierFatesAndOrdinaryFatesMixFreelyWithinBudget() {
        Map<String, FateDefinition> pool = new TreeMap<>(defs);
        for (int tier = 3; tier <= 5; tier++)
            pool.put("test:high_" + tier, new FateDefinition("name", "description", tier, tier + 1,
                    "high_group", true, Map.of("gain", .1), Optional.empty(), 0, 5));
        List<String> choices = List.of("test:high_3", "test:high_4", "test:high_5",
                "yuanxian:robust", "yuanxian:lightfoot", "yuanxian:bright");
        for (int n = 0; n <= choices.size(); n++) {
            var picks = choices.subList(0, n);
            var result = FateSelection.transition(FateState.empty(), 0, picks, pool, 18);
            assertTrue(result.confirmed());
            assertEquals(picks, result.selected());
        }
        assertEquals("budget", assertThrows(IllegalArgumentException.class, () ->
                FateSelection.transition(FateState.empty(), 0, choices, pool, 17)).getMessage());
    }
    @Test void serializationRetainsAllSelectionsAndCooldownsWithoutADraft() {
        var done = FateState.empty().confirm(ordinary(18)).timers(9000, 80, .06, 8000);
        for (var state : List.of(FateState.empty(), done, done.afterDeath(), done.resetChoices())) {
            var json = FateState.CODEC.encodeStart(JsonOps.INSTANCE, state).getOrThrow();
            assertFalse(json.getAsJsonObject().has("candidates"));
            assertEquals(state, FateState.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
        }
        assertEquals(18, done.afterDeath().selected().size());
        assertTrue(done.resetChoices().selected().isEmpty());
    }
    @Test void recoveryIsNonlethalStrictThresholdAndPersistedCooldown() {
        var d = defs.get("yuanxian:alchemist_descendant");
        var empty = FateState.empty();
        var state = empty.confirm(List.of("yuanxian:robust", "yuanxian:bright", "yuanxian:alchemist_descendant"));
        assertEquals(empty, FateEffects.beginRecovery(empty, 100, 1, 20, .35, .3, 100, 1200));
        assertEquals(state, FateEffects.beginRecovery(state, 100, 0, 20, .35, .3, 100, 1200));
        assertEquals(state, FateEffects.beginRecovery(state, 100, 7, 20, .35, .3, 100, 1200));
        var start = FateEffects.beginRecovery(state, 100, 6, 20, d.effect("recovery_threshold"), d.effect("recovery_fraction"),
                (int) d.effect("recovery_ticks"), (int) d.effect("recovery_cooldown"));
        assertEquals(1300, start.recoveryReadyAt()); assertEquals(6, start.healingPerTick() * start.healingTicks(), 1e-9);
        var afterDeath = start.timers(start.recoveryReadyAt(), 0, 0, start.hunterReadyAt());
        assertEquals(afterDeath, FateEffects.beginRecovery(afterDeath, 1299, 1, 20, .35, .3, 100, 1200));
        assertEquals(100, FateEffects.beginRecovery(afterDeath, 1300, 1, 20, .35, .3, 100, 1200).healingTicks());
    }
    @Test void damageBonusesAddOnceAndKillRecoveryIsBoundedToCapFraction() {
        assertEquals(1, FateEffects.damageFactor(0, 0, 0));
        assertEquals(1.6, FateEffects.damageFactor(.3, .15, .15), 1e-12);
        assertEquals(8, FateEffects.recoveredPower(100, .08)); assertEquals(0, FateEffects.recoveredPower(0, .08));
        assertNotEquals(defs.get("yuanxian:unyielding").effect("low_threshold"), defs.get("yuanxian:burning_star").effect("low_speed_threshold"));
    }
    @Test void actualNetworkCodecsCarryOnlyIntentAndOwningSnapshot() {
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY, ConnectionType.NEOFORGE);
        try {
            for (int count : List.of(0, 4, 8, 18)) {
                var intent = new FateIntentPayload(50, ordinary(count), 9, "", (byte) -1);
                FateIntentPayload.STREAM_CODEC.encode(buffer, intent);
                assertEquals(intent, FateIntentPayload.STREAM_CODEC.decode(buffer));
            }
            var weaponChoice = new FateIntentPayload(50, List.of(FateReworkRules.GIFT_ID), 9, "", (byte) 1);
            FateIntentPayload.STREAM_CODEC.encode(buffer, weaponChoice);
            assertEquals(weaponChoice, FateIntentPayload.STREAM_CODEC.decode(buffer));
            assertThrows(IllegalArgumentException.class,
                    () -> new FateIntentPayload(50, List.of(), 9, "", (byte) 127));
            assertThrows(IllegalArgumentException.class,
                    () -> new FateIntentPayload(50, ordinary(19), 9, "", (byte) -1));
            assertThrows(IllegalArgumentException.class,
                    () -> new FateIntentPayload(50, List.of("a".repeat(129)), 9, "", (byte) -1));
            var open = new AwakeningOpenPayload(new BlockPos(-32, 80, 64), 9);
            AwakeningOpenPayload.STREAM_CODEC.encode(buffer, open);
            assertEquals(open, AwakeningOpenPayload.STREAM_CODEC.decode(buffer));
            var close = new AwakeningClosePayload(9);
            AwakeningClosePayload.STREAM_CODEC.encode(buffer, close);
            assertEquals(close, AwakeningClosePayload.STREAM_CODEC.decode(buffer));
            var snapshot = new CultivationSnapshotPayload(CultivationProfile.defaultProfile(), FateState.empty().confirm(ordinary(12)), 12);
            CultivationSnapshotPayload.STREAM_CODEC.encode(buffer, snapshot);
            assertEquals(snapshot, CultivationSnapshotPayload.STREAM_CODEC.decode(buffer)); assertEquals(0, buffer.readableBytes());
        } finally { buffer.release(); }
    }
    @Test void swordObsessionDefinitionIsCompleteAndCodecPreservesItsWaveReference() throws Exception {
        try (var in = FateFoundationTest.class.getResourceAsStream("/data/yuanxian/yuanxian/innate_fate/sword_obsession.json")) {
            assertNotNull(in);
            var definition = FateDefinition.CODEC.parse(JsonOps.INSTANCE,
                    JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))).getOrThrow();
            assertEquals(.08, definition.effect("sword_stack_bonus"));
            assertEquals(5, definition.effect("sword_max_stacks"));
            assertEquals(100, definition.effect("sword_timeout_ticks"));
            assertEquals("yuanxian:sword_obsession_wave", definition.derivedSkill().orElseThrow().toString());
            assertEquals(definition, FateDefinition.CODEC.parse(JsonOps.INSTANCE,
                    FateDefinition.CODEC.encodeStart(JsonOps.INSTANCE, definition).getOrThrow()).getOrThrow());
        }
        assertThrows(IllegalArgumentException.class, () -> new FateDefinition("a", "b", 3, 4, "g", true,
                Map.of("sword_stack_bonus", .08, "sword_max_stacks", 5.0, "sword_timeout_ticks", 100.0),
                Optional.empty(), 0, 5));
        assertThrows(IllegalArgumentException.class, () -> new FateDefinition("a", "b", 3, 4, "g", true,
                Map.of("sword_max_stacks", 5.5), Optional.empty(), 0, 5));
    }

    @Test void invalidDataDoesNotEnableUnknownEffects() {
        assertThrows(IllegalArgumentException.class, () -> new FateDefinition("a", "b", 0, 1, "g", true, Map.of("unknown_effect", 1.0), Optional.empty(), 0, 5));
        assertThrows(IllegalArgumentException.class, () -> new FateDefinition("a", "b", 0, 1, "g", true, Map.of("health", Double.NaN), Optional.empty(), 0, 5));
        assertThrows(IllegalArgumentException.class, () -> new FateDefinition("a", "b", 0, 1, "g", true, Map.of("recovery_fraction", .3), Optional.empty(), 0, 5));
    }
}
