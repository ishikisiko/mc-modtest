package com.example.yuanxian.combat.network;

import com.example.yuanxian.combat.CombatService;
import com.example.yuanxian.combat.runtime.CombatDodgeService;
import com.example.yuanxian.combat.session.CombatSessionManager;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class CombatPayloads {
    private CombatPayloads() {
    }

    public static void register(PayloadRegistrar registrar) {
        registrar.playToServer(AirInput.TYPE, AirInput.STREAM_CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player)
                context.enqueueWork(() -> com.example.yuanxian.combat.runtime.AirMovement.input(player, payload.flags()));
        });
        registrar.playToClient(AirState.TYPE, AirState.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> AirState.receive(payload)));
        registrar.playToServer(DefenseInput.TYPE, DefenseInput.STREAM_CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) context.enqueueWork(() -> payload.handle(player));
        });
        registrar.playToClient(DefenseState.TYPE, DefenseState.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> DefenseState.receive(payload)));
        registrar.playToClient(ObservationState.TYPE, ObservationState.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> ObservationState.receive(payload)));
        registrar.playToClient(PoiseState.TYPE, PoiseState.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> PoiseState.receive(payload)));
        registrar.playToClient(DamageNumber.TYPE, DamageNumber.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> DamageNumber.receive(payload)));
        registrar.playToServer(CombatTargetIntent.TYPE, CombatTargetIntent.STREAM_CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                context.enqueueWork(() -> com.example.yuanxian.combat.runtime.CombatTargetLock.intent(player, payload.selection()));
            }
        });
        registrar.playToClient(CombatTargetState.TYPE, CombatTargetState.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> CombatTargetState.receive(payload)));
        registrar.playToServer(SkillBindingPayload.TYPE,SkillBindingPayload.STREAM_CODEC,(p,c)->c.enqueueWork(()->{
            if(c.player() instanceof ServerPlayer player)com.example.yuanxian.combat.runtime.SkillBindingService.edit(player,p);
        }));
        registrar.playToServer(BoundSkillIntentPayload.TYPE,BoundSkillIntentPayload.STREAM_CODEC,(p,c)->c.enqueueWork(()->{
            if(c.player() instanceof ServerPlayer player)com.example.yuanxian.combat.runtime.SkillBindingService.cast(player,p);
        }));
        registrar.playToClient(SkillBindingsSnapshotPayload.TYPE,SkillBindingsSnapshotPayload.STREAM_CODEC,
                (p,c)->c.enqueueWork(()->SkillBindingsReceiver.receive(p)));
        registrar.playToClient(CombatHotbarPayload.TYPE,CombatHotbarPayload.STREAM_CODEC,
                (payload,context)->context.enqueueWork(()->CombatHotbarReceiver.receive(payload)));
        registrar.playToServer(CombatChargeIntentPayload.TYPE, CombatChargeIntentPayload.STREAM_CODEC,
                (payload, context) -> {
                    if (context.player() instanceof ServerPlayer player) {
                        context.enqueueWork(() -> CombatSessionManager.handleChargeIntent(player));
                    }
                });
        registrar.playToServer(CombatReleaseIntentPayload.TYPE, CombatReleaseIntentPayload.STREAM_CODEC,
                (payload, context) -> {
                    if (context.player() instanceof ServerPlayer player) {
                        context.enqueueWork(() -> CombatSessionManager.handleReleaseIntent(player));
                    }
                });
        registrar.playToServer(CombatCancelChargeIntentPayload.TYPE, CombatCancelChargeIntentPayload.STREAM_CODEC,
                (payload, context) -> {
                    if (context.player() instanceof ServerPlayer player) {
                        context.enqueueWork(() -> CombatSessionManager.handleChargeCancelIntent(player));
                    }
                });
        registrar.playToClient(CombatSkillStatePayload.TYPE, CombatSkillStatePayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> CombatSkillReceiver.receive(payload)));
        registrar.playToServer(
                CombatModeTogglePayload.TYPE,
                CombatModeTogglePayload.STREAM_CODEC,
                CombatPayloads::handleModeToggle);
        registrar.playToServer(
                SwordAttackIntentPayload.TYPE,
                SwordAttackIntentPayload.STREAM_CODEC,
                CombatPayloads::handleAttackIntent);
        registrar.playToClient(
                CombatModeSnapshotPayload.TYPE,
                CombatModeSnapshotPayload.STREAM_CODEC,
                CombatPayloads::handleModeSnapshot);
        registrar.playToClient(
                CombatAttackStartPayload.TYPE,
                CombatAttackStartPayload.STREAM_CODEC,
                CombatPayloads::handleAttackStart);
        registrar.playToClient(
                CombatAttackStopPayload.TYPE,
                CombatAttackStopPayload.STREAM_CODEC,
                CombatPayloads::handleAttackStop);
        registrar.playToClient(
                CombatHitConfirmPayload.TYPE,
                CombatHitConfirmPayload.STREAM_CODEC,
                CombatPayloads::handleHitConfirm);
        registrar.playToClient(
                CombatImpactPayload.TYPE,
                CombatImpactPayload.STREAM_CODEC,
                CombatPayloads::handleImpact);
        registrar.playToServer(
                CombatDodgeIntentPayload.TYPE,
                CombatDodgeIntentPayload.STREAM_CODEC,
                CombatPayloads::handleDodgeIntent);
        registrar.playToClient(
                CombatDodgeStartPayload.TYPE,
                CombatDodgeStartPayload.STREAM_CODEC,
                CombatPayloads::handleDodgeStart);
    }

    private static void handleDodgeIntent(
            CombatDodgeIntentPayload payload,
            IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) {
            context.enqueueWork(() -> CombatDodgeService.handleIntent(player, payload.direction()));
        }
    }

    private static void handleDodgeStart(
            CombatDodgeStartPayload payload,
            IPayloadContext context) {
        context.enqueueWork(() -> CombatDodgeReceiver.receiveStart(payload));
    }

    private static void handleModeToggle(
            CombatModeTogglePayload payload,
            IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) {
            context.enqueueWork(() -> CombatService.toggleMode(player));
        }
    }

    private static void handleAttackIntent(
            SwordAttackIntentPayload payload,
            IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) {
            context.enqueueWork(() -> CombatSessionManager.handleAttackIntent(player, payload.step()));
        }
    }

    private static void handleModeSnapshot(
            CombatModeSnapshotPayload payload,
            IPayloadContext context) {
        context.enqueueWork(() -> CombatModeSnapshotReceiver.receive(payload));
    }

    private static void handleAttackStart(
            CombatAttackStartPayload payload,
            IPayloadContext context) {
        context.enqueueWork(() -> CombatAttackReceiver.receiveStart(payload));
    }

    private static void handleAttackStop(
            CombatAttackStopPayload payload,
            IPayloadContext context) {
        context.enqueueWork(() -> CombatAttackReceiver.receiveStop(payload));
    }

    private static void handleHitConfirm(
            CombatHitConfirmPayload payload,
            IPayloadContext context) {
        context.enqueueWork(() -> CombatAttackReceiver.receiveHit(payload));
    }

    private static void handleImpact(
            CombatImpactPayload payload,
            IPayloadContext context) {
        context.enqueueWork(() -> CombatAttackReceiver.receiveImpact(payload));
    }
}
