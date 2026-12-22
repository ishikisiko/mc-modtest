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
    @Test void allBudgetsAllLocksHaveSixUniqueCandidatesAndLegalTriple() {
        Random random = new Random(90210);
        for (int budget = 3; budget <= 18; budget++) for (String lock : defs.keySet()) for (int n = 0; n < 20; n++) {
            var ids = FateSelection.roll(defs, lock, budget, FateRules.bundled(), random);
            assertEquals(6, ids.size()); assertEquals(6, new HashSet<>(ids).size()); assertTrue(ids.contains(lock));
            assertTrue(FateSelection.hasTriple(ids, defs, budget));
        }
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
                assertTrue(definition.eligible(root(2500, 2500, 2500, 2500)));
                pool.put("yuanxian:" + id, definition);
            }
        }
        Set<String> seen = new HashSet<>();
        Random random = new Random(73019);
        for (int n = 0; n < 100; n++) {
            var choices = FateSelection.roll(pool, "", 8, FateRules.bundled(), random);
            assertTrue(FateSelection.hasTriple(choices, pool, 8));
            seen.addAll(choices);
        }
        assertTrue(seen.containsAll(pool.keySet()));
        assertEquals("", FateSelection.validate(List.of("yuanxian:flawless_dao_heart",
                "yuanxian:robust", "yuanxian:bright"), pool, 8, true));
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

        var candidates = List.of(SacredHeart.FATE, "yuanxian:robust", "yuanxian:bright",
                "yuanxian:lightfoot", "yuanxian:beast_hunter", "yuanxian:unyielding");
        var draft = FateState.empty().choice(candidates, "", List.of(), false, 1);
        var pool = new TreeMap<>(defs);
        pool.put(SacredHeart.FATE, fate);
        var confirmed = FateSelection.transition(draft, 2, draft.revision(), 1, pool, 8, FateRules.bundled(), new Random(1));
        var skipped = FateSelection.transition(draft, 2, draft.revision(), 0, pool, 8, FateRules.bundled(), new Random(1));
        var basic = ModCultivationRegistries.BASIC_BREATHING_TECHNIQUE_ID;
        var profile = CultivationProfile.defaultProfile()
                .withSpiritualRoot(new SpiritualRoot(Map.of(ModCultivationRegistries.FIRE_ELEMENT_ID, 90)))
                .learnTechnique(basic, TechniqueCategory.CORE);
        assertTrue(fate.eligible(profile.spiritualRoot()));
        assertSame(profile, SacredHeart.inherit(registries, profile, draft));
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
    @Test void eligibilityRespectsPurityAndRootCount() {
        var def = new FateDefinition("name", "desc", 5, 6, "body", true, Map.of(),
                Optional.of(ResourceLocation.parse("yuanxian:fire")), 8000, 3);
        assertFalse(def.eligible(Optional.empty()));
        assertTrue(def.eligible(root(8000, 1000, 1000, 0)));
        assertFalse(def.eligible(root(7900, 1100, 1000, 0)));
        assertFalse(def.eligible(root(8000, 500, 500, 1000)));
    }
    private static Optional<SpiritualRoot> root(int fire, int a, int b, int c) {
        return Optional.of(new SpiritualRoot(Map.of(ResourceLocation.parse("yuanxian:fire"), fire,
                ResourceLocation.parse("yuanxian:wood"), a, ResourceLocation.parse("yuanxian:water"), b,
                ResourceLocation.parse("yuanxian:earth"), c)));
    }
    private static FateState roll() { return FateSelection.transition(FateState.empty(), 0, 0, 0, defs, 8, FateRules.bundled(), new Random(1)); }
    @Test void steleInitializesOnlyAbsentDraftAndPreservesLockedOrConfirmedChoices() {
        var draft = FateSelection.initializeDraft(FateState.empty(), defs, 8, FateRules.bundled(), new Random(1));
        assertEquals(1, draft.rolls());
        assertEquals(6, draft.candidates().size());
        var locked = FateSelection.transition(draft, 1, draft.revision(), 0, defs, 8, FateRules.bundled(), new Random());
        var confirmed = FateSelection.transition(locked, 2, locked.revision(), validMask(locked, 8), defs, 8, FateRules.bundled(), new Random());
        for (var state : List.of(draft, locked, confirmed))
            assertSame(state, FateSelection.initializeDraft(state, Map.of(), 3, FateRules.bundled(), new Random(99)));
    }
    private static int validMask(FateState state, int budget) {
        for (int mask = 0; mask < 64; mask++) if (Integer.bitCount(mask) == 3
                && FateSelection.validate(FateSelection.mask(state.candidates(), mask), defs, budget, true).isEmpty()) return mask;
        throw new AssertionError("No triple");
    }
    @Test void confirmationRejectsStaleMasksAndMutationAfterBinding() {
        var s = roll();
        assertThrows(IllegalArgumentException.class, () -> FateSelection.transition(s, 2, 0, 7, defs, 8, FateRules.bundled(), new Random()));
        for (int bad : new int[]{-1, 15, 64, 127, 255}) assertThrows(IllegalArgumentException.class,
                () -> FateSelection.transition(s, 2, s.revision(), bad, defs, 8, FateRules.bundled(), new Random()));
        var done = FateSelection.transition(s, 2, s.revision(), validMask(s, 8), defs, 8, FateRules.bundled(), new Random());
        assertTrue(done.confirmed()); assertEquals(3, done.selected().size());
        for (int action = 0; action < 3; action++) {
            int a = action;
            assertThrows(IllegalArgumentException.class, () -> FateSelection.transition(done, a, done.revision(), 0, defs, 18, FateRules.bundled(), new Random()));
        }
    }
    @Test void singleLockAndServerBudgetAreIndependent() {
        var s = roll();
        var locked = FateSelection.transition(s, 1, s.revision(), 0, defs, 8, FateRules.bundled(), new Random());
        assertThrows(IllegalArgumentException.class, () -> FateSelection.transition(locked, 1, locked.revision(), 1, defs, 8, FateRules.bundled(), new Random()));
        var next = FateSelection.transition(locked, 0, locked.revision(), 0, defs, 3, FateRules.bundled(), new Random(2));
        assertTrue(next.candidates().contains(locked.locked())); assertTrue(FateSelection.hasTriple(next.candidates(), defs, 3));
        assertEquals("budget", FateSelection.validate(List.of("yuanxian:burning_star", "yuanxian:robust", "yuanxian:bright"), defs, 3, true));
        assertThrows(IllegalArgumentException.class, () -> FateSelection.transition(s, 99, s.revision(), 0, defs, 8, FateRules.bundled(), new Random()));
    }
    @Test void multipleHighTierFatesConfirmWhenBudgetAndGroupsAllow() {
        Map<String, FateDefinition> pool = new TreeMap<>(defs);
        for (int tier = 3; tier <= 5; tier++) {
            pool.put("test:high_" + tier, new FateDefinition("name", "description", tier, tier + 1,
                    "high_group_" + tier, true, Map.of("gain", .1), Optional.empty(), 0, 5));
        }
        List<String> candidates = List.of("test:high_3", "test:high_4", "test:high_5",
                "yuanxian:robust", "yuanxian:lightfoot", "yuanxian:bright");
        FateState draft = FateState.empty().choice(candidates, "", List.of(), false, 1);
        var twoHigh = FateSelection.transition(draft, 2, draft.revision(), 11, pool, 10,
                FateRules.bundled(), new Random(1));
        assertTrue(twoHigh.confirmed());
        assertEquals(List.of("test:high_3", "test:high_4", "yuanxian:robust"), twoHigh.selected());
        var threeHigh = FateSelection.transition(draft, 2, draft.revision(), 7, pool, 15,
                FateRules.bundled(), new Random(1));
        assertTrue(threeHigh.confirmed());
        assertEquals(candidates.subList(0, 3), threeHigh.selected());
        assertEquals("budget", assertThrows(IllegalArgumentException.class, () ->
                FateSelection.transition(draft, 2, draft.revision(), 7, pool, 14,
                        FateRules.bundled(), new Random(1))).getMessage());
        for (int n = 0; n <= 2; n++) {
            var partial = FateSelection.transition(draft, 2, draft.revision(), (1 << n) - 1, pool, 18,
                    FateRules.bundled(), new Random(1));
            assertTrue(partial.confirmed());
            assertEquals(candidates.subList(0, n), partial.selected());
        }
        var sameGroup = new TreeMap<>(pool);
        sameGroup.put("test:high_4", new FateDefinition("name", "description", 4, 5,
                "high_group_3", true, Map.of("gain", .1), Optional.empty(), 0, 5));
        assertEquals("exclusive", assertThrows(IllegalArgumentException.class, () ->
                FateSelection.transition(draft, 2, draft.revision(), 7, sameGroup, 18,
                        FateRules.bundled(), new Random(1))).getMessage());
    }
    @Test void serializationRetainsDraftConfirmedAndCooldownState() {
        var draft = roll();
        var done = FateSelection.transition(draft, 2, draft.revision(), validMask(draft, 8), defs, 8, FateRules.bundled(), new Random())
                .timers(9000, 80, .06, 8000);
        for (var state : List.of(FateState.empty(), draft, done)) {
            var json = FateState.CODEC.encodeStart(JsonOps.INSTANCE, state).getOrThrow();
            assertEquals(state, FateState.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
        }
    }
    @Test void recoveryIsNonlethalStrictThresholdAndPersistedCooldown() {
        var d = defs.get("yuanxian:alchemist_descendant");
        var empty = FateState.empty();
        var state = new FateState(1, 1, List.of("yuanxian:robust", "yuanxian:bright", "yuanxian:alchemist_descendant"), "",
                List.of("yuanxian:robust", "yuanxian:bright", "yuanxian:alchemist_descendant"), true, 0, 0, 0, 0);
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
            var intent = new FateIntentPayload((byte) 2, 50, (byte) 7, 9);
            // 协议 95 的空流派占 1 字节，开局武器索引占 1 字节。
            FateIntentPayload.STREAM_CODEC.encode(buffer, intent); assertEquals(6, buffer.readableBytes());
            assertEquals(intent, FateIntentPayload.STREAM_CODEC.decode(buffer));
            var weaponChoice = new FateIntentPayload((byte) 2, 50, (byte) 7, 9, "", (byte) 1);
            FateIntentPayload.STREAM_CODEC.encode(buffer, weaponChoice);
            assertEquals(6, buffer.readableBytes());
            assertEquals(weaponChoice, FateIntentPayload.STREAM_CODEC.decode(buffer));
            assertThrows(IllegalArgumentException.class,
                    () -> new FateIntentPayload((byte) 2, 50, (byte) 7, 9, "", (byte) 127));
            var open = new AwakeningOpenPayload(new BlockPos(-32, 80, 64), 9);
            AwakeningOpenPayload.STREAM_CODEC.encode(buffer, open);
            assertEquals(open, AwakeningOpenPayload.STREAM_CODEC.decode(buffer));
            var close = new AwakeningClosePayload(9);
            AwakeningClosePayload.STREAM_CODEC.encode(buffer, close);
            assertEquals(close, AwakeningClosePayload.STREAM_CODEC.decode(buffer));
            var snapshot = new CultivationSnapshotPayload(CultivationProfile.defaultProfile(), roll(), 12);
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
