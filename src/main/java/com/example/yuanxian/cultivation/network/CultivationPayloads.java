package com.example.yuanxian.cultivation.network;

import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.cultivation.tribulation.SpiritTrial;
import com.example.yuanxian.cultivation.time.CultivationTimeRuntime;
import com.example.yuanxian.cultivation.meditation.MeditationManager;
import com.example.yuanxian.cultivation.meditation.MeditationMode;
import com.example.yuanxian.cultivation.meditation.MeditationStopReason;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class CultivationPayloads {
    private CultivationPayloads() {
    }

    public static void register(PayloadRegistrar registrar) {
        registrar.playToClient(SpiritTrialStatusPayload.TYPE, SpiritTrialStatusPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> SpiritTrialStatusPayload.receive(payload)));
        registrar.playToServer(SpiritTrialIntentPayload.TYPE, SpiritTrialIntentPayload.STREAM_CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) context.enqueueWork(() -> SpiritTrial.intent(player, payload));
        });
        registrar.playToClient(NascentStatusPayload.TYPE, NascentStatusPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> NascentStatusPayload.receive(payload)));
        registrar.playToServer(TechniqueGrowthIntentPayload.TYPE, TechniqueGrowthIntentPayload.STREAM_CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) context.enqueueWork(() ->
                    com.example.yuanxian.cultivation.growth.TechniqueGrowthRuntime.intent(player, payload.technique(), payload.action(), payload.revision()));
        });
        registrar.playToServer(FateIntentPayload.TYPE, FateIntentPayload.STREAM_CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) context.enqueueWork(() ->
                    com.example.yuanxian.cultivation.fate.FateService.intent(player, Byte.toUnsignedInt(payload.action()),
                            payload.revision(), Byte.toUnsignedInt(payload.value()), payload.sessionToken(),payload.school(),payload.weapon()));
        });
        registrar.playToClient(AwakeningOpenPayload.TYPE, AwakeningOpenPayload.STREAM_CODEC, (payload, context) ->
                context.enqueueWork(() -> AwakeningScreenReceiver.receive(payload)));
        registrar.playToServer(AwakeningClosePayload.TYPE, AwakeningClosePayload.STREAM_CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) context.enqueueWork(() ->
                    com.example.yuanxian.cultivation.fate.SteleAwakeningSessions.close(player, payload.sessionToken()));
        });
        CultivationTimeRuntime.installStatusListener((player, status) ->
                PacketDistributor.sendToPlayer(player, CultivationTimeSnapshotPayload.fromStatus(status)));
        MeditationManager.installStatusListener((player, status) -> {
            PacketDistributor.sendToPlayer(player, MeditationStatusPayload.fromStatus(status));
            com.example.yuanxian.cultivation.meditation.MeditationVisuals.changed(player, status);
        });
        registrar.playToClient(MeditationPosePayload.TYPE, MeditationPosePayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> MeditationPoseReceiver.receive(payload)));
        registrar.playToClient(
                CultivationSnapshotPayload.TYPE,
                CultivationSnapshotPayload.STREAM_CODEC,
                CultivationPayloads::handleSnapshot);
        registrar.playToClient(
                CultivationTimeSnapshotPayload.TYPE,
                CultivationTimeSnapshotPayload.STREAM_CODEC,
                CultivationPayloads::handleTimeSnapshot);
        registrar.playToClient(
                MeditationStatusPayload.TYPE,
                MeditationStatusPayload.STREAM_CODEC,
                CultivationPayloads::handleMeditationStatus);
        registrar.playToServer(
                MeditationIntentPayload.TYPE,
                MeditationIntentPayload.STREAM_CODEC,
                CultivationPayloads::handleMeditationIntent);
        registrar.playToServer(
                CoreTechniqueSwitchPayload.TYPE,
                CoreTechniqueSwitchPayload.STREAM_CODEC,
                CultivationPayloads::handleCoreTechniqueSwitch);
    }

    private static void handleSnapshot(
            CultivationSnapshotPayload payload,
            IPayloadContext context) {
        context.enqueueWork(() -> CultivationSnapshotReceiver.receive(payload));
    }

    private static void handleTimeSnapshot(
            CultivationTimeSnapshotPayload payload,
            IPayloadContext context) {
        context.enqueueWork(() -> CultivationTimeSnapshotReceiver.receive(payload));
    }

    private static void handleMeditationStatus(
            MeditationStatusPayload payload,
            IPayloadContext context) {
        context.enqueueWork(() -> MeditationStatusReceiver.receive(payload.status()));
    }

    private static void handleMeditationIntent(
            MeditationIntentPayload payload,
            IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)) {
            return;
        }
        context.enqueueWork(() -> {
            switch (payload.action()) {
                case START_NORMAL -> MeditationManager.requestStart(player, MeditationMode.NORMAL);
                case START_SPIRIT -> MeditationManager.requestStart(player, MeditationMode.SPIRIT);
                case STOP -> MeditationManager.requestStop(player, MeditationStopReason.REQUESTED);
                case START_BREAKTHROUGH -> MeditationManager.requestAdvancement(player);
                case TRIAL_FOUNDATION_HEAVEN -> com.example.yuanxian.cultivation.tribulation.TribulationManager.start(player, com.example.yuanxian.cultivation.tribulation.TribulationKind.HEAVEN);
                case TRIAL_GOLDEN_LOW -> com.example.yuanxian.cultivation.tribulation.TribulationManager.start(player, com.example.yuanxian.cultivation.tribulation.TribulationKind.GOLDEN_LOW);
                case TRIAL_GOLDEN_MIDDLE -> com.example.yuanxian.cultivation.tribulation.TribulationManager.start(player, com.example.yuanxian.cultivation.tribulation.TribulationKind.GOLDEN_MIDDLE);
                case TRIAL_GOLDEN_HIGH -> com.example.yuanxian.cultivation.tribulation.TribulationManager.start(player, com.example.yuanxian.cultivation.tribulation.TribulationKind.GOLDEN_HIGH);
                case NASCENT_REFINE -> com.example.yuanxian.cultivation.nascent.NascentTrial.refine(player);
                case NASCENT_DUEL -> com.example.yuanxian.cultivation.nascent.NascentTrial.duel(player);
                case NASCENT_REFORM -> MeditationManager.requestStart(player, MeditationMode.REFORM);
                case SPIRIT_LOW -> SpiritTrial.start(player, SpiritTrial.Route.LOW);
                case SPIRIT_MIDDLE -> SpiritTrial.start(player, SpiritTrial.Route.MIDDLE);
                case SPIRIT_HIGH -> SpiritTrial.start(player, SpiritTrial.Route.HIGH);
                case AWAKEN, RESUME_FATES -> com.example.yuanxian.cultivation.fate.SteleAwakeningSessions
                        .openFromPanel(player, payload.action() == MeditationIntentAction.AWAKEN);
            }
        });
    }

    /** Only asks the service; learned, category, lineage and progress loss are decided there. */
    private static void handleCoreTechniqueSwitch(
            CoreTechniqueSwitchPayload payload,
            IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)) {
            return;
        }
        context.enqueueWork(() -> {
            if (!player.isAlive() || player.isSpectator()) return;
            var result = CultivationService.switchCoreTechnique(player, payload.techniqueId());
            if (!result.success()) player.sendSystemMessage(net.minecraft.network.chat.Component.literal(result.message()));
        });
    }
}
