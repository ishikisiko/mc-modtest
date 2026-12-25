package com.example.yuanxian.item;

import com.example.yuanxian.cultivation.CultivationProfile;
import com.example.yuanxian.cultivation.CultivationRecovery;
import com.example.yuanxian.cultivation.CultivationStats;
import com.example.yuanxian.cultivation.SpiritualRoot;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.data.RealmDefinition;
import com.example.yuanxian.item.RealmPicker.Choice;
import com.example.yuanxian.item.RealmPicker.Option;
import com.example.yuanxian.network.RealmPickerPayload;
import com.example.yuanxian.stats.StatsRules;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.Lifecycle;
import io.netty.buffer.Unpooled;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.neoforged.fml.loading.LoadingModList;
import net.neoforged.neoforge.network.connection.ConnectionType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RealmPickerTest {
    private static RegistryAccess registries;
    private static List<Option> options;

    @BeforeAll static void loadRealms() throws IOException {
        if (LoadingModList.get() == null) {
            LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        }
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var registry = new MappedRegistry<>(ModCultivationRegistries.REALMS, Lifecycle.stable());
        var data = Path.of("src/main/resources/data/yuanxian/yuanxian/realm");
        for (var realm : StatsRules.bundled().realms().reversed()) {
            var id = ResourceLocation.parse(realm.id());
            var json = JsonParser.parseString(Files.readString(data.resolve(id.getPath() + ".json")));
            Registry.registerForHolder(registry, id, RealmDefinition.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
        }
        registry.freeze();
        registries = new RegistryAccess.ImmutableRegistryAccess(List.of(registry));
        options = RealmPicker.options(registries);
    }

    private static Option stage(String id) {
        return options.stream().filter(option -> option.stage().id().getPath().equals(id)).findFirst().orElseThrow();
    }

    private static CultivationProfile awakened() {
        return CultivationProfile.DEFAULT.withSpiritualRootAndStage(ModCultivationRegistries.MORTAL_REALM_ID,
                        ModCultivationRegistries.MORTAL_QI_SENSED_STAGE_ID,
                        new SpiritualRoot(Map.of(ModCultivationRegistries.FIRE_ELEMENT_ID, 80)))
                .learnTechnique(ModCultivationRegistries.BASIC_BREATHING_TECHNIQUE_ID)
                .withLifespanConsumedTicks(1500).withCultivationProgress(340).withStability(125);
    }

    @Test void everyPlayerStageUsesOnlyTheBreakthroughChoicesItHasReached() {
        assertEquals(StatsRules.bundled().playerAliases().size(), options.size());
        assertEquals(0, RealmPicker.current(options, CultivationProfile.DEFAULT).slot());
        for (var target : options) {
            var choice = new Choice(target.slot(), 4, 3, 2, 1).through(target.order());
            assertEquals(!target.unawakened(), choice.validFor(target));
            if (target.unawakened()) continue;
            var next = RealmPicker.edit(awakened(), target, choice);
            assertEquals(choice, RealmPicker.current(options, next));
            assertTrue(CultivationStats.find(next).isPresent());
            assertEquals(target.order() == 3, next.memory().intact());
        }
    }

    @Test void editingQualityWithinOneStageKeepsTrainingAndDoesNotRestoreASpentSoul() {
        var target = stage("nascent_middle");
        var original = RealmPicker.edit(awakened(), target, new Choice(target.slot(), 1, 1, 1, 0));
        original = original.withMemory(original.memory().shatter().reform(45, 100));
        var next = RealmPicker.edit(original, target, new Choice(target.slot(), 4, 2, 3, 0));
        assertTrue(CultivationStats.base(next).health() > CultivationStats.base(original).health());
        assertEquals(3, next.memory().nascentQuality());
        assertEquals(45, next.memory().reformation());
        assertFalse(next.memory().intact());
        assertEquals(original.cultivationProgress(), next.cultivationProgress());
        assertEquals(original.stability(), next.stability());
        assertEquals(original.spiritualRoot(), next.spiritualRoot());
        assertEquals(original.learnedTechniques(), next.learnedTechniques());
        assertEquals(original.lifespanConsumedTicks(), next.lifespanConsumedTicks());
    }

    @Test void newSpiritRoutesSetTheSeedAndDroppingRealmsKeepsTheRecoveryRecord() {
        var spirit = stage("spirit_middle");
        var lower = stage("qi_refining_1");
        for (int grade = 1; grade <= 3; grade++) {
            var choice = new Choice(spirit.slot(), 4, 3, 2, grade);
            var next = CultivationRecovery.remember(registries, RealmPicker.edit(awakened(), spirit, choice));
            assertEquals(grade == 3, next.memory().seedLost());
            assertFalse(next.memory().intact());
            assertEquals(grade, next.memory().spiritQuality());
            var full = next.withCultivationProgress(spirit.stage().cultivationCap().orElseThrow())
                    .withStability(spirit.stage().stabilityCap().orElseThrow());
            var dropped = RealmPicker.edit(full, lower, new Choice(lower.slot(), 0, 0, 0, 0));
            assertEquals(lower.stage().cultivationCap().orElseThrow().longValue(), dropped.cultivationProgress());
            assertEquals(lower.stage().stabilityCap().orElseThrow().intValue(), dropped.stability());
            assertEquals(full.memory(), dropped.memory());
            assertEquals(4, dropped.foundationQuality());
            assertEquals(3, dropped.goldenCoreQuality());
            assertTrue(CultivationRecovery.canRestore(registries, dropped));
            assertEquals(dropped, CultivationProfile.CODEC.parse(JsonOps.INSTANCE,
                    CultivationProfile.CODEC.encodeStart(JsonOps.INSTANCE, dropped).getOrThrow()).getOrThrow());
        }
    }

    @Test void rejectsMissingFutureOrOutOfRangeGradesAndStaleSelections() {
        var original = awakened();
        var expected = RealmPicker.current(options, original);
        var target = stage("golden_late");
        int slot = target.slot();
        for (var bad : List.of(new Choice(-1, 0, 0, 0, 0), new Choice(options.size(), 0, 0, 0, 0),
                new Choice(0, 0, 0, 0, 0), new Choice(slot, 0, 2, 0, 0), new Choice(slot, 5, 1, 0, 0),
                new Choice(slot, 1, 4, 0, 0), new Choice(slot, 4, 1, 2, 0), new Choice(slot, 1, 3, 0, 1))) {
            assertNotNull(RealmPicker.rejection(options, original, new RealmPickerPayload(expected, bad)));
        }
        var request = new RealmPickerPayload(expected, new Choice(slot, 4, 2, 0, 0));
        assertNull(RealmPicker.rejection(options, original.withCurrentSpiritualPower(15), request));
        var applied = RealmPicker.edit(original, target, request.selection());
        assertNotNull(RealmPicker.rejection(options, applied, request));
        var retune = new RealmPickerPayload(request.selection(), new Choice(slot, 4, 3, 0, 0));
        assertNull(RealmPicker.rejection(options, applied, retune));
        assertNotNull(RealmPicker.rejection(options, applied.withFoundationQuality(2), retune));
    }

    @Test void requestAndPrivateFeedbackRoundTrip() {
        var request = new RealmPickerPayload(RealmPicker.current(options, awakened()),
                new Choice(stage("spirit_late").slot(), 4, 3, 2, 1));
        var feedback = new RealmPickerPayload.Feedback(request.selection(), "已应用修改。");
        var bytes = new RegistryFriendlyByteBuf(Unpooled.buffer(), registries, ConnectionType.NEOFORGE);
        try {
            RealmPickerPayload.STREAM_CODEC.encode(bytes, request);
            RealmPickerPayload.Feedback.STREAM_CODEC.encode(bytes, feedback);
            assertEquals(request, RealmPickerPayload.STREAM_CODEC.decode(bytes));
            assertEquals(feedback, RealmPickerPayload.Feedback.STREAM_CODEC.decode(bytes));
            assertEquals(0, bytes.readableBytes());
        } finally {
            bytes.release();
        }
    }
}
