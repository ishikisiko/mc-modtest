package com.example.yuanxian.client.combat;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.combat.CombatMode;
import com.example.yuanxian.combat.DodgeDirection;
import com.example.yuanxian.combat.definition.AttackMoveDefinition;
import com.example.yuanxian.combat.definition.CombatStyleDefinition;
import com.example.yuanxian.combat.definition.CombatStyles;
import com.example.yuanxian.combat.elemental.ElementalCombos;
import com.example.yuanxian.combat.network.CombatAttackReceiver;
import com.example.yuanxian.combat.network.CombatAttackStartPayload;
import com.example.yuanxian.combat.network.CombatAttackStopPayload;
import com.example.yuanxian.combat.network.CombatDodgeIntentPayload;
import com.example.yuanxian.combat.network.CombatDodgeReceiver;
import com.example.yuanxian.combat.network.CombatDodgeStartPayload;
import com.example.yuanxian.combat.network.CombatHitConfirmPayload;
import com.example.yuanxian.combat.network.CombatImpactPayload;
import com.example.yuanxian.combat.network.CombatModeSnapshotPayload;
import com.example.yuanxian.combat.network.CombatModeSnapshotReceiver;
import com.example.yuanxian.combat.network.CombatModeTogglePayload;
import com.example.yuanxian.combat.network.SwordAttackIntentPayload;
import com.example.yuanxian.combat.definition.BasicCombat;
import com.example.yuanxian.combat.definition.FinisherStep;
import com.example.yuanxian.combat.session.CombatStopReason;
import com.example.yuanxian.client.cultivation.ClientCultivationState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Optional;

@EventBusSubscriber(modid = YuanxianMod.MOD_ID, value = Dist.CLIENT)
public final class ClientCombatEvents {
    private static final Logger LOGGER = LoggerFactory.getLogger(ClientCombatEvents.class);
    private static final int CLIENT_INTENT_INTERVAL_TICKS = 2;
    private static final int PREDICTION_TIMEOUT_TICKS = 8;
    /**
     * After the server ends the move a chained prediction left, its START for the chained move
     * is sent in the same server tick; allow this many client ticks before giving up on it.
     */
    private static final int CHAIN_CONFIRM_GRACE_TICKS = 2;
    private static long lastAttackIntentTick = Long.MIN_VALUE;
    private static long lastDodgeIntentTick = Long.MIN_VALUE;

    static {
        CombatModeSnapshotReceiver.install(ClientCombatEvents::receiveModeSnapshot);
        CombatAttackReceiver.install(
                ClientCombatEvents::receiveAttackStart,
                ClientCombatEvents::receiveAttackStop,
                ClientCombatEvents::receiveHitConfirm,
                ClientCombatEvents::receiveImpact);
        CombatDodgeReceiver.install(ClientCombatEvents::receiveDodgeStart);
        ClientDefense.install();
        ClientAirMovement.install();
    }

    private ClientCombatEvents() {
    }

    @SubscribeEvent
    static void beforeTick(ClientTickEvent.Pre event) { ClientDefense.beforeKeys(Minecraft.getInstance()); }

    /**
     * Advances the {@link ClientCombatClock} at the end of each client tick in which the level ran
     * (its game time advanced in this same tick), before any other combat tick handler reads it.
     * A prediction made during the tick (key handling) and a START handled before it then read the
     * same count. A game-clock reset during a local action is logged, not played.
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void advanceCombatClock(ClientTickEvent.Post event) {
        ClientCombatClock.Reset reset = ClientCombatClock.endOfTick(Minecraft.getInstance());
        ClientDefense.tick(Minecraft.getInstance());
        ClientAirMovement.tick(Minecraft.getInstance());
        if (reset != null && (ClientCombatState.localActionActive() || ClientCombatState.predictionPending())) {
            LOGGER.info("PAL_SMOKE client_time_jump from={} to={} local={}", reset.from(), reset.to(), reset.local());
        }
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        ClientCombatTarget.keys(minecraft);
        while (ClientCombatKeyMappings.TOGGLE_COMBAT_MODE.consumeClick()) {
            if (player != null && player.isAlive() && minecraft.screen == null) {
                PacketDistributor.sendToServer(CombatModeTogglePayload.INSTANCE);
            }
        }
        while (ClientCombatKeyMappings.DODGE.consumeClick()) {
            sendDodgeIntent(minecraft, player);
        }
        ClientDefense.keys(minecraft);
        if (player == null || minecraft.level == null) {
            return;
        }
        CombatDodgeFx.clientTick(minecraft.level, ClientCombatClock.ticks());

        FirstPersonWeaponAnimator.clientTick(player);
        // Prediction, buffering and chain ticks are local ticks; server ticks are mapped on arrival.
        long tick = ClientCombatClock.ticks();
        if (ClientCombatState.chainPredictionAbandoned(tick, CHAIN_CONFIRM_GRACE_TICKS)
                || (ClientCombatState.predictionPending()
                && tick - ClientCombatState.predictionTick() > PREDICTION_TIMEOUT_TICKS)) {
            CombatAnimationController.stop(player);
            CombatWorldTrails.stop(player.getId());
            ClientCombatState.rejectPrediction();
        }
        if (minecraft.options.keyAttack.isDown() && minecraft.mouseHandler.isMouseGrabbed()
                && attackControlAvailable(minecraft, player) && !ClientCultivationState.meditation()
                        .map(status -> status.state().active()).orElse(false)) {
            attack(player,tick);
        }
        predictChainedMove(player, tick);
        playLocalCues(tick);
        if (CombatAnimationController.thirdPersonProbeHeld(player)) {
            // A development freeze probe owns the layer until released, stopped, or replaced.
            return;
        }

        Optional<CombatStyleDefinition> heldStyle = basicStyle(player);
        boolean shouldReady = !com.example.yuanxian.client.cultivation.motion.ClientMeditationMotion.displaying(player) && ClientCombatState.mode() == CombatMode.CULTIVATION
                && heldStyle.isPresent()
                && player.isAlive()
                && !ClientCombatState.predictionPending()
                && !ClientCombatState.localActionActive()
                && ClientCultivationState.meditation()
                .map(status -> !status.state().active())
                .orElse(true);
        if (shouldReady
                && !ClientCombatState.readyAnimation()
                && !CombatAnimationController.isActive(player)) {
            ResourceLocation readyIdle = heldStyle.get().readyIdleAnimation();
            if (CombatAnimationController.transition(player, readyIdle)) {
                ClientCombatState.markReadyAnimation(readyIdle);
            }
        } else if (shouldReady
                && ClientCombatState.readyAnimation()
                && !heldStyle.get().readyIdleAnimation().equals(ClientCombatState.readyIdleAnimation())) {
            // A weapon of another style took over the guard: switch to its own ready idle.
            ResourceLocation readyIdle = heldStyle.get().readyIdleAnimation();
            if (CombatAnimationController.transition(player, readyIdle)) {
                ClientCombatState.markReadyAnimation(readyIdle);
            }
        } else if (!shouldReady && ClientCombatState.readyAnimation()) {
            CombatAnimationController.stop(player);
            ClientCombatState.clearActionAnimation();
        }
    }

    /**
     * The dodge key: sends the movement input held now as an intent. The server decides whether,
     * how far and how long; nothing moves here (its impulse arrives as the vanilla motion packet).
     */
    private static void sendDodgeIntent(Minecraft minecraft, LocalPlayer player) {
        if (player == null
                || minecraft.level == null
                || !player.isAlive()
                || minecraft.screen != null
                || ClientCombatState.mode() != CombatMode.CULTIVATION
                || ClientCultivationState.meditation().map(status -> status.state().active()).orElse(false)) {
            return;
        }
        long tick = ClientCombatClock.ticks();
        if (!CombatDodgeFx.intentDue(lastDodgeIntentTick, tick)) {
            return;
        }
        lastDodgeIntentTick = tick;
        DodgeDirection direction = ClientAirMovement.direction(player);
        PacketDistributor.sendToServer(new CombatDodgeIntentPayload(direction));
    }

    @SubscribeEvent
    static void onAttackInput(InputEvent.InteractionKeyMappingTriggered event) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (!event.isAttack()
                || event.getHand() != InteractionHand.MAIN_HAND
                || !attackControlAvailable(minecraft, player)) {
            return;
        }
        if (!attack(player,ClientCombatClock.ticks())) return;
        event.setCanceled(true);
        event.setSwingHand(false);
    }

    private static Optional<CombatStyleDefinition> basicStyle(LocalPlayer player) {
        var tier = BasicCombat.tier(ClientCultivationState.latest().orElse(null), ClientSkillBindings.basicForm());
        return BasicCombat.style(player.getMainHandItem(), tier);
    }

    private static SwordAttackIntentPayload attackIntent() {
        ClientAirMovement.beforeAttack(Minecraft.getInstance().player);
        var options = Minecraft.getInstance().options;
        boolean forward = options.keyUp.isDown();
        boolean backward = options.keyDown.isDown();
        return new SwordAttackIntentPayload(forward == backward ? FinisherStep.NONE
                : forward ? FinisherStep.FORWARD : FinisherStep.RETREAT);
    }

    /** A tool or an untrained hand stays vanilla. */
    private static boolean attack(LocalPlayer player, long tick) {
        if (ClientDefense.blocksAttack(player) || ClientDefense.phased(player)) return true;
        var style = basicStyle(player);
        if (style.isPresent()) {
            if (ClientAdvancedArts.canStartBoundSkill()) attack(player,style.get(),tick);
            return true;
        }
        if (!ElementalCombos.canHold(player.getMainHandItem()) || ClientCultivationState.latest()
                .flatMap(profile -> ElementalCombos.selected(profile,ClientSkillBindings.handArt())).isEmpty()) return false;
        if (lastAttackIntentTick != Long.MIN_VALUE && tick - lastAttackIntentTick < CLIENT_INTENT_INTERVAL_TICKS
                || ClientCombatState.localDodgeProtects(tick) || ClientCombatState.predictionPending()) return true;
        lastAttackIntentTick = tick;
        PacketDistributor.sendToServer(attackIntent());
        return true;
    }

    private static boolean attackControlAvailable(Minecraft minecraft, LocalPlayer player) {
        return player != null && minecraft.level != null && player.isAlive() && !player.isSpectator()
                && !player.isUsingItem() && !player.isHandsBusy() && minecraft.screen == null
                && (ClientAdvancedArts.canStartBoundSkill() || ClientAdvancedArts.handBufferOpen())
                && ClientCombatState.mode() == CombatMode.CULTIVATION;
    }

    private static void attack(LocalPlayer player, CombatStyleDefinition style, long tick) {
        int interval = Math.max(CLIENT_INTENT_INTERVAL_TICKS, style.minimumIntentIntervalTicks());
        if (lastAttackIntentTick != Long.MIN_VALUE && tick - lastAttackIntentTick < interval
                || ClientCombatState.localDodgeProtects(tick) && !ClientAirMovement.pursuing(player)
                || ClientCombatState.predictionPending()) return;
        boolean chaining = ClientCombatState.localActionActive();
        if (chaining && (!style.equals(ClientCombatState.localStyle()) || !ClientCombatState.bufferClick(tick, style))) return;
        lastAttackIntentTick = tick;
        PacketDistributor.sendToServer(attackIntent());
        if (chaining || ClientAirMovement.awaitServer(player)
                || ClientCultivationState.meditation().map(s -> s.state().active()).orElse(false)) return;
        player.swing(InteractionHand.MAIN_HAND, false);
        int predictedIndex = ClientCombatState.preparePrediction(tick, style);
        AttackMoveDefinition move = style.move(predictedIndex);
        CombatAnimationController.play(player, move.animation().animationId(), 0.0F,
                (float) Math.clamp(com.example.yuanxian.forging.FoundryEquipment.speed(player.getMainHandItem()), 0.5, 2), true);
        CombatWorldTrails.start(player,move,0.0F,player.getYRot(),(float)Math.clamp(com.example.yuanxian.forging.FoundryEquipment.speed(player.getMainHandItem()),0.5,2));
        ClientCombatState.beginPrediction(tick);
        ClientCombatState.trackLocalAction(style,predictedIndex,tick,-1L,(float)Math.clamp(com.example.yuanxian.forging.FoundryEquipment.speed(player.getMainHandItem()),0.5,2));
    }

    /**
     * Presentation-only prediction of a chained move (the server decides it the same way): the
     * local action holds a buffered click and reached its chain tick, so the next move starts
     * now on this screen. The server's STOP for the old move and START for the new one then
     * confirm it like any other prediction, or a missing START drops it.
     */
    private static void predictChainedMove(LocalPlayer player, long tick) {
        CombatStyleDefinition style = ClientCombatState.localStyle();
        if (ClientCombatState.mode() != CombatMode.CULTIVATION
                || style == null
                || basicStyle(player).filter(style::equals).isEmpty()
                || !player.isAlive()) {
            return;
        }
        int nextIndex = ClientCombatState.chainDue(tick, style);
        if (nextIndex < 0) {
            return;
        }
        player.swing(InteractionHand.MAIN_HAND, false);
        AttackMoveDefinition move = style.move(nextIndex);
        CombatAnimationController.play(player, move.animation().animationId(), 0.0F,
                (float) Math.clamp(com.example.yuanxian.forging.FoundryEquipment.speed(player.getMainHandItem()), 0.5, 2), true);
        CombatWorldTrails.start(player,move,0.0F,player.getYRot(),(float)Math.clamp(com.example.yuanxian.forging.FoundryEquipment.speed(player.getMainHandItem()),0.5,2));
        ClientCombatState.beginChainPrediction(tick, nextIndex);
    }

    /** Camera cues on the local action's timeline: a lean as the blade starts, the step surge. */
    private static void playLocalCues(long tick) {
        Optional<AttackMoveDefinition> local = ClientCombatState.localMove();
        if (local.isEmpty()) {
            return;
        }
        AttackMoveDefinition move = local.get();
        if (ClientCombatState.reachCue(tick, Math.max(0, move.activeStartTick() - 1))) {
            CombatCameraFx.swingLean(move.camera().swingLeanDegrees());
        }
        move.step()
                .filter(step -> ClientCombatState.externalAction() && move.camera().stepFovSurge() > 0.0F)
                .filter(step -> ClientCombatState.reachCue(tick, step.actionTick()))
                .ifPresent(step -> CombatCameraFx.stepSurge(move.camera().stepFovSurge()));
        ClientCombatState.markCuesThrough(tick);
    }

    @SubscribeEvent
    static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        if (Minecraft.getInstance().player != null) {
            CombatAnimationController.stop(Minecraft.getInstance().player);
        }
        ClientCombatHotbar.clear();
        ClientSkillBindings.clear();
        ClientCombatState.clear();
        CombatWorldTrails.clear();
        CombatImpactFx.clear();
        CombatCameraFx.clear();
        CombatDodgeFx.clear();
        ClientDefense.clear();
        ClientAirMovement.clear();
        lastAttackIntentTick = Long.MIN_VALUE;
        lastDodgeIntentTick = Long.MIN_VALUE;
        ClientCombatClock.forgetGameTime();
    }

    @SubscribeEvent
    static void onPlayerClone(ClientPlayerNetworkEvent.Clone event) {
        ClientCombatHotbar.clear();
        ClientSkillBindings.clear();
        // Respawn or dimension change: a new player and level; the server restarts its session.
        CombatAnimationController.stop(event.getOldPlayer());
        ClientCombatState.clearActionAnimation();
        CombatImpactFx.forgetAttacker(event.getOldPlayer().getId());
        CombatImpactFx.forgetAttacker(event.getNewPlayer().getId());
        ClientCombatClock.forgetGameTime();
        lastAttackIntentTick = Long.MIN_VALUE;
        // A new level: its entity ids are not the old ones (the server also clears the dodge).
        CombatDodgeFx.clear();
        ClientDefense.clear();
        ClientAirMovement.clear();
        ClientCombatState.markLocalDodge(Long.MIN_VALUE);
        lastDodgeIntentTick = Long.MIN_VALUE;
    }

    private static void receiveModeSnapshot(CombatModeSnapshotPayload payload) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        boolean changed = ClientCombatState.replaceMode(payload.mode(), payload.revision());
        if (!changed || player == null) {
            return;
        }
        if (payload.mode() == CombatMode.CULTIVATION) {
            CombatAnimationController.play(
                    player, CombatAnimationController.modeEnterAnimation(player), 0.0F);
        } else {
            CombatAnimationController.stop(player);
        }
    }

    private static void receiveAttackStart(CombatAttackStartPayload payload) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null
                || !ClientCombatState.acceptActionRevision(
                payload.attackerEntityId(), payload.revision())) {
            return;
        }
        Optional<CombatStyles.MoveRef> started = CombatStyles.bundled().move(payload.moveId());
        Entity entity = minecraft.level.getEntity(payload.attackerEntityId());
        if (started.isEmpty() || !(entity instanceof AbstractClientPlayer player)) {
            return;
        }
        CombatStyleDefinition style = started.get().style();
        int moveIndex = started.get().index();
        boolean localPredictionPending = player == minecraft.player
                && ClientCombatState.predictionPending();
        // The server's start enters the local clock here, once.
        long elapsed = ClientCombatClock.elapsedSinceServer(payload.serverStartTick());
        float animationElapsed = elapsed*payload.speed() + ClientSwordQi.releaseAnimationOffset(payload.attackerEntityId(), payload.revision());
        CombatAnimationController.play(player, payload.moveId(), animationElapsed, payload.speed(), payload.freeMovement(),
                payload.airborne());
        if(!ClientAdvancedArts.elementalAction(player.getId(),payload.revision())
                && com.example.yuanxian.combat.art.RealmArtTimeline.find(payload.moveId()).isEmpty())
            CombatWorldTrails.start(player, started.get().move(), animationElapsed, payload.facingYaw(), payload.speed(),
                    payload.pitch(), payload.projection(), payload.swordTarget(), payload.airborne());
        if (player == minecraft.player) {
            if (!localPredictionPending) {
                player.swing(InteractionHand.MAIN_HAND, false);
                if (!payload.freeMovement()) player.setSprinting(false);
            }
            ClientCombatState.trackLocalAction(style,moveIndex,ClientCombatClock.localTickAgo(elapsed),payload.revision(),payload.speed());
            var skillMove = ClientSwordQi.releasedMove(player.getId(), payload.revision())
                    .or(() -> ClientAdvancedArts.startedMove(player.getId(), payload.revision()));
            skillMove.ifPresent(ClientCombatState::externalMove);
            ClientCombatState.confirmPrediction(skillMove.isPresent() ? 0 : (moveIndex + 1) % style.moves().size());
        }
    }

    private static void receiveAttackStop(CombatAttackStopPayload payload) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return;
        }
        Entity entity = minecraft.level.getEntity(payload.attackerEntityId());
        if (!(entity instanceof AbstractClientPlayer player)) {
            return;
        }
        if (payload.reason() == CombatStopReason.REJECTED && player == minecraft.player) {
            // A rejection during a chained prediction may answer an extra click rather than the
            // buffered one; the chained move is dropped only if the server's START never comes.
            if (ClientCombatState.predictionPending() && !ClientCombatState.chainPredictionPending()) {
                CombatAnimationController.stop(player);
                CombatWorldTrails.stop(player.getId());
                ClientCombatState.rejectPrediction();
            }
            return;
        }
        if (!ClientCombatState.acceptActionRevision(payload.attackerEntityId(), payload.revision())) {
            return;
        }
        if (player == minecraft.player
                && payload.reason() == CombatStopReason.COMPLETED
                && ClientCombatState.absorbChainSourceStop(payload.revision(), ClientCombatClock.ticks())) {
            // The end of the move this client already chained out of: keep the chained move.
            return;
        }
        CombatAnimationController.stop(player);
        ClientSwordQi.endSwing(player.getId(), payload.revision());
        if (payload.reason() != CombatStopReason.COMPLETED) {
            CombatWorldTrails.stop(player.getId());
        }
        if (resetsServerSession(payload.reason())) {
            // The server restarts this player's revisions: a reused one must start its stop again.
            CombatImpactFx.forgetAttacker(payload.attackerEntityId());
            ClientCombatState.resetActionRevision(payload.attackerEntityId());
            ClientSwordQi.forgetEntity(payload.attackerEntityId());
        }
        if (player == minecraft.player) {
            if (payload.reason() == CombatStopReason.COMPLETED || payload.reason() == CombatStopReason.RECOVERY_DODGE) {
                ClientCombatState.completeAction(ClientCombatClock.ticks());
            } else {
                ClientCombatState.clearActionAnimation();
            }
        }
    }

    /**
     * A dodge the server started, for the local player or one this client tracks: the local
     * player's FOV surge and lean, and everyone's afterimages for its duration. The server's
     * start enters the local clock here, once.
     */
    private static void receiveDodgeStart(CombatDodgeStartPayload payload) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return;
        }
        Entity entity = minecraft.level.getEntity(payload.entityId());
        long elapsed = ClientCombatClock.elapsedSinceServer(payload.startTick());
        long localStart = ClientCombatClock.localTickAgo(elapsed);
        if (CombatDodgeFx.remainingTicks(localStart, payload.durationTicks(), ClientCombatClock.ticks()) <= 0) {
            return;
        }
        if (entity instanceof net.minecraft.world.entity.LivingEntity living) ClientDefense.dodge(living, payload, localStart);
        if (!(entity instanceof AbstractClientPlayer player)) return;
        CombatDodgeFx.start(player.getId(), localStart, payload.durationTicks(), payload.directionYaw());
        if (player == minecraft.player) {
            ClientCombatState.markLocalDodge(localStart + payload.invulnerableTicks());
            CombatCameraFx.stepSurge(CombatDodgeFx.LOCAL_FOV_SURGE);
            CombatCameraFx.swingLean(CombatDodgeFx.leanFor(payload.directionYaw(), player.getYRot()));
        }
    }

    private static void receiveHitConfirm(CombatHitConfirmPayload payload) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player != null && payload.attackerEntityId() == player.getId()) {
            FirstPersonWeaponAnimator.confirmHit(player, payload.revision(), payload.hitCount(),
                    ClientCombatState.isCurrentAction(payload.revision()));
            CombatCameraFx.onHitConfirm(
                    ClientCombatState.localMoveFor(payload.revision()), payload.revision());
        }
    }

    /**
     * Target hit-stop, shudder and the remote attacker's animation stop. The local attacker's
     * own camera trauma comes from {@link #receiveHitConfirm} only.
     */
    private static void receiveImpact(CombatImpactPayload payload) {
        CombatImpactFx.receive(payload);
    }

    /** Stops after which the server restarts the player's revisions; a dodge (DODGED) keeps the session. */
    static boolean resetsServerSession(CombatStopReason reason) {
        return reason == CombatStopReason.DEATH
                || reason == CombatStopReason.LOGOUT
                || reason == CombatStopReason.DIMENSION_CHANGED
                || reason == CombatStopReason.SERVER_STOPPING;
    }
}
