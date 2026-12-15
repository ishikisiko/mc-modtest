package com.example.yuanxian.cultivation.meditation;

import com.example.yuanxian.cultivation.CultivationProfile;
import com.example.yuanxian.cultivation.CultivationRecovery;
import com.example.yuanxian.cultivation.SpiritualRoot;
import com.example.yuanxian.cultivation.data.AdvancementDefinition;
import com.example.yuanxian.cultivation.data.AdvancementKind;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.data.RealmDefinition;
import com.example.yuanxian.cultivation.data.RealmStageDefinition;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.Lifecycle;
import net.minecraft.SharedConstants;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.server.Bootstrap;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AdvancementProfileTransitionTest {
    @BeforeAll static void bootstrap() {
        if (LoadingModList.get() == null) LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void deterministicSuccessResetsStageProgressAndPreservesAllUnrelatedFields() {
        CultivationProfile current = sensedProfile()
                .withCultivationProgress(1000)
                .withStability(501);
        AdvancementContext context = ordinaryContext();

        CultivationProfile replacement = AdvancementProfileTransition.successReplacement(
                current, context);

        assertEquals(ModCultivationRegistries.QI_REFINING_REALM_ID, replacement.realmId());
        assertEquals(ModCultivationRegistries.QI_REFINING_1_STAGE_ID, replacement.stageId());
        assertEquals(0, replacement.cultivationProgress());
        assertEquals(250, replacement.stability());
        assertEquals(current.currentSpiritualPower(), replacement.currentSpiritualPower());
        assertEquals(current.spiritualAffinity(), replacement.spiritualAffinity());
        assertEquals(current.lifespanConsumedTicks(), replacement.lifespanConsumedTicks());
        assertEquals(current.meditationQiReserve(), replacement.meditationQiReserve());
        assertEquals(current.spiritualRoot(), replacement.spiritualRoot());
        assertEquals(current.learnedTechniques(), replacement.learnedTechniques());
    }

    @Test
    void ordinaryInterruptionIsFreeAndBottleneckLossClampsAtZero() {
        CultivationProfile ordinary = sensedProfile().withCultivationProgress(1000).withStability(500);
        assertSame(
                ordinary,
                AdvancementProfileTransition.interruptionPenaltyReplacement(
                        ordinary, ordinaryContext()));

        CultivationProfile bottleneck = sensedProfile()
                .withRealmAndStage(
                        ModCultivationRegistries.QI_REFINING_REALM_ID,
                        ModCultivationRegistries.QI_REFINING_3_STAGE_ID)
                .withCultivationProgress(1_300)
                .withStability(3);
        AdvancementContext bottleneckContext = new AdvancementContext(
                ModCultivationRegistries.QI_REFINING_REALM_ID,
                ModCultivationRegistries.QI_REFINING_3_STAGE_ID,
                1_300,
                new AdvancementDefinition(
                        ModCultivationRegistries.QI_REFINING_REALM_ID,
                        ModCultivationRegistries.QI_REFINING_4_STAGE_ID,
                        AdvancementKind.BOTTLENECK,
                        200,
                        650,
                        325,
                        5));

        CultivationProfile penalized = AdvancementProfileTransition
                .interruptionPenaltyReplacement(bottleneck, bottleneckContext);
        assertEquals(0, penalized.stability());
        assertEquals(bottleneck.cultivationProgress(), penalized.cultivationProgress());
    }

    @Test
    void successFailsClosedWhenSourceOrGatesNoLongerMatch() {
        AdvancementContext context = ordinaryContext();

        assertThrows(IllegalArgumentException.class, () ->
                AdvancementProfileTransition.successReplacement(
                        sensedProfile().withCultivationProgress(999).withStability(500), context));
        assertThrows(IllegalArgumentException.class, () ->
                AdvancementProfileTransition.successReplacement(
                        sensedProfile().withCultivationProgress(1000).withStability(499), context));
        assertThrows(IllegalArgumentException.class, () ->
                AdvancementProfileTransition.successReplacement(
                        sensedProfile()
                                .withRealmAndStage(
                                        ModCultivationRegistries.QI_REFINING_REALM_ID,
                                        ModCultivationRegistries.QI_REFINING_1_STAGE_ID)
                                .withCultivationProgress(1000)
                                .withStability(500),
                        context));
    }

    @Test
    void sameRealmQiNeedsBothFullBarsAndAStepWithoutAPill() {
        var realm = ModCultivationRegistries.QI_REFINING_REALM_ID;
        var source = ModCultivationRegistries.QI_REFINING_1_STAGE_ID;
        var target = ModCultivationRegistries.QI_REFINING_2_STAGE_ID;
        var advance = new AdvancementDefinition(realm, target, AdvancementKind.ORDINARY, 100, 500, 250, 0);
        var step = new AdvancementContext(realm, source, 1000, advance);
        var full = sensedProfile().withRealmAndStage(realm, source).withCultivationProgress(1000).withStability(600);
        assertTrue(AdvancementProfileTransition.automaticStage(step));
        assertTrue(AdvancementProfileTransition.full(full, step, 600));
        assertFalse(AdvancementProfileTransition.full(full.withStability(599), step, 600));
        assertFalse(AdvancementProfileTransition.full(full.withCultivationProgress(999), step, 600));
        assertEquals(target, AdvancementProfileTransition.successReplacement(full, step).stageId());
        var pill = new AdvancementDefinition(realm, target, AdvancementKind.ORDINARY, 100, 500, 250, 0,
                java.util.Optional.of(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("yuanxian", "kaimai_dan")));
        assertFalse(AdvancementProfileTransition.automaticStage(new AdvancementContext(realm, source, 1000, pill)));
        assertFalse(AdvancementProfileTransition.automaticStage(ordinaryContext()));
    }

    @Test
    void qiOneCanAdvanceWithAnAlreadyFullProfileOrAfterTheFinalConsolidationBatch() throws IOException {
        var access = qiRegistry();
        var source = qiStage(access, 0);
        long cap = source.cultivationCap().orElseThrow();
        int stable = source.stabilityCap().orElseThrow();
        var current = sensedProfile().withRealmAndStage(ModCultivationRegistries.QI_REFINING_REALM_ID, source.id())
                .withCultivationProgress(cap).withStability(stable - 1);
        assertTrue(AdvancementProfileTransition.automaticReplacement(access, current, source).isEmpty());
        assertTrue(AdvancementProfileTransition.automaticReplacement(access,
                current.withCultivationProgress(cap - 1).withStability(stable), source).isEmpty());

        var full = current.withStability(stable);
        var settled = BasicBreathingSettlement.plan(current, cap, MeditationMode.SPIRIT,
                new BasicBreathingSettlement.Accrual(0, BasicBreathingSettlement.Remainders.ZERO), false);
        assertEquals(full, settled.replacement());
        assertFalse(settled.consumeSpiritStones());
        var advanced = AdvancementProfileTransition.automaticReplacement(access, full, source).orElseThrow();
        assertEquals(advanced, AdvancementProfileTransition.automaticReplacement(access, settled.replacement(), source).orElseThrow());
        assertEquals(qiStage(access, 1).id(), advanced.stageId());
        assertEquals(0, advanced.cultivationProgress());
        assertEquals(stable / 2, advanced.stability());
        assertTrue(AdvancementProfileTransition.automaticReplacement(access, advanced, qiStage(access, 1)).isEmpty());
    }

    @Test
    void deathFromQiThreeAllowsAutomaticRestorationFromQiOneWithoutOverridingPillGates() throws IOException {
        var access = qiRegistry();
        var realm = ModCultivationRegistries.QI_REFINING_REALM_ID;
        var source = qiStage(access, 0);
        var dropped = CultivationRecovery.death(access, sensedProfile().withRealmAndStage(realm, qiStage(access, 2).id()));
        assertEquals(source.id(), dropped.stageId());
        assertTrue(CultivationRecovery.canRestore(access, dropped));
        assertTrue(AdvancementProfileTransition.automaticReplacement(access, dropped, source).isEmpty());

        var capped = dropped.withCultivationProgress(source.cultivationCap().orElseThrow());
        var restored = AdvancementProfileTransition.automaticReplacement(access, capped, source).orElseThrow();
        assertEquals(qiStage(access, 1).id(), restored.stageId());
        assertEquals(dropped.memory(), restored.memory());
        assertEquals(0, restored.cultivationProgress());
        assertEquals(0, restored.stability());
        assertEquals(restored, AdvancementProfileTransition.automaticReplacement(access,
                capped.withStability(source.stabilityCap().orElseThrow()), source).orElseThrow());

        for (int index : List.of(2, 5, 8)) { // 开脉丹及筑基入口
            var gated = qiStage(access, index);
            var full = sensedProfile().withRealmAndStage(realm, gated.id())
                    .withCultivationProgress(gated.cultivationCap().orElseThrow())
                    .withStability(gated.stabilityCap().orElseThrow());
            assertTrue(AdvancementProfileTransition.automaticReplacement(access, full, gated).isEmpty());
        }
    }

    private static RegistryAccess qiRegistry() throws IOException {
        var registry = new MappedRegistry<>(ModCultivationRegistries.REALMS, Lifecycle.stable());
        var qi = ModCultivationRegistries.QI_REFINING_REALM_ID;
        try (var file = Files.newBufferedReader(Path.of("src/main/resources/data/yuanxian/yuanxian/realm/qi_refining.json"))) {
            Registry.registerForHolder(registry, qi, RealmDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(file)).getOrThrow());
        }
        registry.freeze();
        return new RegistryAccess.ImmutableRegistryAccess(List.of(registry));
    }

    private static RealmStageDefinition qiStage(RegistryAccess registry, int index) {
        return registry.registryOrThrow(ModCultivationRegistries.REALMS)
                .get(ModCultivationRegistries.QI_REFINING_REALM_ID).stages().get(index);
    }

    private static AdvancementContext ordinaryContext() {
        return new AdvancementContext(
                ModCultivationRegistries.MORTAL_REALM_ID,
                ModCultivationRegistries.MORTAL_QI_SENSED_STAGE_ID,
                1000,
                new AdvancementDefinition(
                        ModCultivationRegistries.QI_REFINING_REALM_ID,
                        ModCultivationRegistries.QI_REFINING_1_STAGE_ID,
                        AdvancementKind.ORDINARY,
                        100,
                        500,
                        250,
                        0));
    }

    private static CultivationProfile sensedProfile() {
        return CultivationProfile.defaultProfile()
                .withRealmAndStage(
                        ModCultivationRegistries.MORTAL_REALM_ID,
                        ModCultivationRegistries.MORTAL_QI_SENSED_STAGE_ID)
                .withCurrentSpiritualPower(77)
                .withSpiritualAffinity(47)
                .withLifespanConsumedTicks(1_234)
                .withMeditationQiReserve(55)
                .withSpiritualRoot(new SpiritualRoot(Map.of(
                        ModCultivationRegistries.FIRE_ELEMENT_ID, 10_000)))
                .learnTechnique(ModCultivationRegistries.BASIC_BREATHING_TECHNIQUE_ID)
                .withTechniqueMastery(
                        ModCultivationRegistries.BASIC_BREATHING_TECHNIQUE_ID, 99);
    }
}
