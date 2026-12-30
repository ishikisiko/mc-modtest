package com.example.yuanxian.combat.session;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.combat.CombatMode;
import com.example.yuanxian.combat.CombatService;
import com.example.yuanxian.combat.definition.AttackMoveDefinition;
import com.example.yuanxian.combat.definition.BasicCombat;
import com.example.yuanxian.combat.definition.FinisherStep;
import com.example.yuanxian.combat.definition.StepDefinition;
import com.example.yuanxian.combat.definition.CombatStyleDefinition;
import com.example.yuanxian.combat.definition.CombatStyles;
import com.example.yuanxian.combat.art.ArtDefinition;
import com.example.yuanxian.combat.elemental.ElementalCombos;
import com.example.yuanxian.combat.network.CombatAttackStartPayload;
import com.example.yuanxian.combat.network.CombatAttackStopPayload;
import com.example.yuanxian.combat.runtime.BasicCombatGeometry;
import com.example.yuanxian.combat.runtime.CombatAim;
import com.example.yuanxian.combat.runtime.AirMovement;
import com.example.yuanxian.combat.runtime.CombatTargetLock;
import com.example.yuanxian.combat.runtime.CombatDamageService;
import com.example.yuanxian.combat.runtime.CombatCaster;
import com.example.yuanxian.combat.runtime.CombatTargets;
import com.example.yuanxian.combat.runtime.CombatDebugService;
import com.example.yuanxian.combat.runtime.CombatDodgeService;
import com.example.yuanxian.combat.runtime.CombatGuardService;
import com.example.yuanxian.combat.runtime.CombatFeedbackService;
import com.example.yuanxian.combat.runtime.CombatHitResolver;
import com.example.yuanxian.combat.runtime.CombatStepService;
import com.example.yuanxian.cultivation.meditation.MeditationManager;
import com.example.yuanxian.cultivation.meditation.MeditationStopReason;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import com.example.yuanxian.entity.npc.NpcEntity;
import com.example.yuanxian.entity.npc.NpcCombatRuntime;
import com.example.yuanxian.combat.runtime.CombatReactionService;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class CombatSessionManager {
    private static final Map<UUID, CombatSession> SESSIONS = new HashMap<>();
    private static final Map<UUID, Long> BLOCKED_UNTIL_TICKS = new HashMap<>();
    private static final Map<UUID, Long> LAST_INTENT_TICKS = new HashMap<>();
    private static final Map<UUID, StepRecord> STEP_SWEEPS = new HashMap<>();

    /** Transient MOVEMENT_SPEED modifier that commits the body to an action. */
    public static final ResourceLocation COMMIT_MODIFIER_ID =
            ResourceLocation.fromNamespaceAndPath(YuanxianMod.MOD_ID, "combat_commit");
    /** Anticipation and strike (start through activeEnd): movement x0.25. */
    static final double STRIKE_COMMITMENT = -0.75;
    /** Recovery until chainTick (or the end of a move that cannot chain): movement x0.6. */
    static final double RECOVERY_COMMITMENT = -0.4;

    private CombatSessionManager() {
    }

    public static void reserveRecovery(ServerPlayer player, int ticks) {
        BLOCKED_UNTIL_TICKS.merge(player.getUUID(), player.serverLevel().getGameTime() + ticks, Math::max);
    }

    /** Instant artifact actions reserve the same combat authority and recovery as keyed attacks. */
    public static boolean handleLegacyArtifact(ServerPlayer player,java.util.function.BooleanSupplier action,int recoveryTicks) {
        if(eligibilityFailure(player,null,true)!=null||CombatDodgeService.isDodging(player)||hudBusy(player)
                ||CombatReactionService.isStaggered(player)||recoveryTicks<1||recoveryTicks>100)return false;
        long tick=player.serverLevel().getGameTime();
        if(!CombatTimingPolicy.allowsIntent(LAST_INTENT_TICKS.get(player.getUUID()),tick,2))return false;
        if(!action.getAsBoolean())return false;
        LAST_INTENT_TICKS.put(player.getUUID(),tick);
        reserveRecovery(player, recoveryTicks);
        com.example.yuanxian.legacy.LegacyBeastEntity.observeAttack(player);
        return true;
    }

    public static boolean handleAttackIntent(ServerPlayer player) {
        return handleAttackIntent(player, FinisherStep.NONE);
    }

    public static boolean handleAttackIntent(ServerPlayer player, FinisherStep step) {
        if (AirMovement.busy(player)) return false;
        if (CombatGuardService.blocksAttack(player) || CombatReactionService.isStunned(player)) return false;
        if (com.example.yuanxian.legacy.LegacyRuntime.weaponAway(player)) return false;
        if (CombatArtActions.bufferHand(player, step)) return true;
        if (CombatSkillActions.has(player) || CombatArtActions.has(player)) {
            sendRejection(player);
            return false;
        }
        // No attack inside a dodge's invulnerable window; once it closes, dodge-into-attack is fine.
        if (CombatDodgeService.isDodging(player) && !AirMovement.pursuing(player)) {
            sendRejection(player);
            return false;
        }
        long tick = player.serverLevel().getGameTime();
        if (MeditationManager.status(player).state().active()) {
            MeditationManager.requestStop(player, MeditationStopReason.ATTACKED);
            interrupt(player, CombatStopReason.CULTIVATION_STARTED, true);
            sendRejection(player);
            return false;
        }
        var tier = BasicCombat.tier(player);
        Optional<CombatStyleDefinition> style = BasicCombat.style(player.getMainHandItem(), tier);
        if (style.isEmpty() && ElementalCombos.canHold(player.getMainHandItem())) {
            return ElementalCombos.selected(CombatCaster.profile(player), CombatService.getPreference(player).handArt())
                    .flatMap(ArtDefinition::find).map(art -> startArt(player, art, true, step)).orElse(false);
        }
        CombatStopReason failure = eligibilityFailure(player, null);
        if (failure == null) {
            failure = weaponFailure(style, SESSIONS.get(player.getUUID()));
        }
        if (failure != null || style.isEmpty() || !CombatTimingPolicy.recoveryComplete(
                tick, BLOCKED_UNTIL_TICKS.getOrDefault(player.getUUID(), Long.MIN_VALUE))) {
            sendRejection(player);
            return false;
        }
        Long lastIntent = LAST_INTENT_TICKS.get(player.getUUID());
        if (!CombatTimingPolicy.allowsIntent(
                lastIntent, tick, style.get().minimumIntentIntervalTicks())) {
            sendRejection(player);
            return false;
        }
        var current = SESSIONS.get(player.getUUID());
        if ((current == null || !current.hasActiveAction()) && AirMovement.attack(player, style.get())) {
            LAST_INTENT_TICKS.put(player.getUUID(), tick);
            resetBasicCombo(player);
            return true;
        }
        if (CombatDodgeService.isDodging(player)) return false;
        return acceptBasic(player, style.get(), tick, tier, step);
    }

    public static boolean handleAttackIntent(NpcEntity npc) {
        return attack(npc, NpcBasicPlan.find(npc, npc.getTarget(), npc.position(), false), false);
    }

    static int nextBasicIndex(NpcEntity npc, CombatStyleDefinition held) {
        CombatSession s = SESSIONS.get(npc.getUUID());
        if (s == null) return 0;
        if (s.hasActiveAction()) {
            if (s.isExternal() || !s.style().equals(held)) return -1;
            return (s.currentMoveIndex() + 1) % held.moves().size();
        }
        return !held.equals(s.style()) || npc.level().getGameTime() > s.comboDeadline() ? 0 : s.nextMoveIndex();
    }

    public static boolean attack(NpcEntity npc, NpcBasicPlan plan, boolean airOpener) {
        if (plan == null || npc.getTarget() == null) return false;
        if (CombatGuardService.blocksAttack(npc)) return false;
        if (!NpcCombatRuntime.canAct(npc) || CombatReactionService.isStaggered(npc) || CombatDodgeService.isDodging(npc)
                || CombatSkillActions.has(npc) || CombatArtActions.has(npc)) return false;
        var tier = BasicCombat.tier(npc);
        var style = BasicCombat.style(npc.getMainHandItem(), tier);
        long tick = npc.level().getGameTime();
        if (style.isEmpty() || !CombatTimingPolicy.recoveryComplete(tick,
                BLOCKED_UNTIL_TICKS.getOrDefault(npc.getUUID(), Long.MIN_VALUE))
                || !CombatTimingPolicy.allowsIntent(LAST_INTENT_TICKS.get(npc.getUUID()), tick,
                    style.get().minimumIntentIntervalTicks())) return false;
        if (tier != plan.tier() || !style.get().equals(plan.style())) return false;
        var session = SESSIONS.get(npc.getUUID());
        boolean buffering = session != null && session.hasActiveAction();
        if (airOpener) {
            if (buffering || plan.index() != 0 || !BasicCombat.projected(plan.style())) return false;
            if (session != null) session.resetCombo(CombatStopReason.COMPLETED);
        } else if (plan.index() != nextBasicIndex(npc, plan.style())) return false;
        if (!buffering) plan.face(npc);
        boolean accepted = acceptBasic(npc, style.get(), tick, tier, plan.step());
        if (accepted && buffering) session.npcBufferedTarget(npc.getTarget().getUUID());
        return accepted;
    }

    private static boolean acceptBasic(LivingEntity actor, CombatStyleDefinition style, long tick,
                                       BasicCombat.Tier tier, FinisherStep step) {
        CombatSession session = SESSIONS.computeIfAbsent(
                actor.getUUID(), ignored -> new CombatSession(style));
        // Between actions the session follows the held weapon; during one, eligibility has already
        // rejected a weapon of another style.
        if (!session.hasActiveAction()) {
            session.useStyle(style);
            session.basicTier(tier);
        }
        session.requestSpeed(Math.clamp(com.example.yuanxian.forging.FoundryEquipment.speed(actor.getMainHandItem()),0.5,2));
        ResourceLocation weaponId = BuiltInRegistries.ITEM.getKey(actor.getMainHandItem().getItem());
        ResourceLocation worldId = actor.level().dimension().location();
        CombatSession.IntentResult result = session.acceptIntent(
                tick, weaponId, worldId, actor.getYRot(), step);
        if (result.decision() == CombatSession.IntentDecision.REJECTED_TIMING
                || result.decision() == CombatSession.IntentDecision.REJECTED_BUFFER_FULL) {
            if (actor instanceof ServerPlayer player) sendRejection(player);
            return false;
        }
        // Only accepted or buffered intents count toward the minimum interval, so a click the
        // session rejected never blocks the next, valid click.
        LAST_INTENT_TICKS.put(actor.getUUID(), tick);
        result.start().ifPresent(start -> beginAction(actor, start));
        return true;
    }

    /** Two bounded advanced-art slots share the same authoritative action ownership. */
    public static boolean handleArtIntent(ServerPlayer player, int slot) {
        if (!CombatArtActions.intentDue(player, slot)) return false;
        return CombatStyles.bundled().weapon(player.getMainHandItem()).flatMap(w -> w.family())
                .flatMap(f -> com.example.yuanxian.combat.art.ArtDefinition.forSlot(f,slot))
                .map(a -> startArt(player,a)).orElse(false);
    }

    /** Bound keys carry only a slot; SkillBindingService resolves its saved skill on the server. */
    public static boolean handleArtIntent(ServerPlayer player, ResourceLocation id) {
        if (!CombatArtActions.intentDue(player,0))return false;
        return com.example.yuanxian.combat.art.ArtDefinition.find(id).map(a -> startArt(player,a)).orElse(false);
    }
    public static boolean handleArtIntent(NpcEntity npc, ResourceLocation id) {
        if(CombatReactionService.isStaggered(npc))return false;
        if (!CombatArtActions.intentDue(npc,0)) return false;
        return com.example.yuanxian.combat.art.ArtDefinition.find(id).map(art -> startArt(npc,art)).orElse(false);
    }

    private static CombatStopReason casterFailure(LivingEntity actor, CombatSession session, boolean unrestricted) {
        if (actor instanceof ServerPlayer player) return eligibilityFailure(player,session,unrestricted);
        if (!(actor instanceof NpcEntity npc) || !NpcCombatRuntime.canAct(npc) || npc.isPassenger()
                || npc.isUsingItem() || CombatReactionService.isStunned(npc)) return CombatStopReason.DISALLOWED;
        if (session != null && session.hasActiveAction() && !session.worldId().equals(npc.level().dimension().location()))
            return CombatStopReason.DIMENSION_CHANGED;
        return unrestricted ? null : weaponFailure(CombatStyles.bundled().styleFor(npc.getMainHandItem()),session);
    }
    private static void interruptCaster(LivingEntity actor, CombatStopReason reason, boolean recovery) {
        if(actor instanceof ServerPlayer p)interrupt(p,reason,recovery);
        else if(actor instanceof NpcEntity npc)interruptNpc(npc,reason,recovery);
    }

    private static boolean startArt(LivingEntity player, ArtDefinition art) {
        return startArt(player, art, false, FinisherStep.NONE);
    }

    private static boolean startArt(LivingEntity player, ArtDefinition art, boolean hand, FinisherStep step) {
        if (player instanceof ServerPlayer user && AirMovement.castingBlocked(user)) return false;
        if (CombatGuardService.blocksAttack(player)) return false;
        boolean unrestricted=art.elementType().isPresent()||art.family().equals("legacy");
        if ((player instanceof ServerPlayer user && com.example.yuanxian.legacy.LegacyRuntime.weaponAway(user))&&!art.family().equals("legacy"))return false;
        if (casterFailure(player, null, unrestricted) != null || CombatDodgeService.isDodging(player)) return false;
        long tick = CombatCaster.level(player).getGameTime();
        CombatSession session = SESSIONS.get(player.getUUID());
        if (CombatSkillActions.has(player) || CombatArtActions.has(player)
                || (session != null && session.hasActiveAction())
                || !CombatTimingPolicy.recoveryComplete(tick,
                    BLOCKED_UNTIL_TICKS.getOrDefault(player.getUUID(), Long.MIN_VALUE))) return false;
        CombatStyleDefinition style = unrestricted ? CombatStyles.bundled().move(art.phases().getFirst().moveId()).orElseThrow().style()
                : CombatStyles.bundled().styleFor(player.getMainHandItem()).orElseThrow();
        if (!CombatTimingPolicy.allowsIntent(LAST_INTENT_TICKS.get(player.getUUID()), tick,
                style.minimumIntentIntervalTicks())) return false;
        session = SESSIONS.computeIfAbsent(player.getUUID(), ignored -> new CombatSession(style));
        session.useStyle(style);
        if (art.goldenCore().isPresent() && GoldenCoreActions.recastReady(player, art)) {
            if (!GoldenCoreActions.recast(player, session, art)) return false;
            LAST_INTENT_TICKS.put(player.getUUID(), tick);
            return true;
        }
        if (art.earlyRealm().isPresent() && EarlyRealmEffects.recastReady(player, art)) {
            if (!EarlyRealmEffects.recast(player, art)) return false;
            LAST_INTENT_TICKS.put(player.getUUID(), tick);
            return true;
        }
        if (art.ascendant().isPresent() && AscendantFields.recastReady(player, art)) {
            if (!AscendantFields.recast(player, session, art)) return false;
            LAST_INTENT_TICKS.put(player.getUUID(), tick);
            return true;
        }
        Optional<CombatSession.StartEvent> start = hand ? CombatArtActions.startHand(player,session,art,step)
                : CombatArtActions.start(player, session, art);
        if (start.isEmpty()) return false;
        if (!hand && art.elementType().isPresent() && player instanceof ServerPlayer user) com.example.yuanxian.wilderness.ExpeditionCombat.cast(user);
        LAST_INTENT_TICKS.put(player.getUUID(), tick);
        beginAction(player, start.get());
        return true;
    }

    public static boolean handleChargeIntent(LivingEntity player) { return handleChargeIntent(player,null); }
    public static boolean handleChargeIntent(LivingEntity player,net.minecraft.resources.ResourceLocation technique) {
        if (player instanceof ServerPlayer user && AirMovement.castingBlocked(user)) return false;
        if (CombatGuardService.blocksAttack(player)) return false;
        if(player instanceof NpcEntity npc && CombatReactionService.isStaggered(npc))return false;
        if((player instanceof ServerPlayer user && com.example.yuanxian.legacy.LegacyRuntime.weaponAway(user)))return false;
        var choice=technique==null?CombatSkillActions.choice(player):CombatSkillActions.choice(player,technique);
        if(choice.isEmpty())return CombatSkillActions.reject(player,"NO_TECHNIQUE");
        long tick = CombatCaster.level(player).getGameTime();
        if (casterFailure(player, null, false) != null || CombatDodgeService.isDodging(player)) {
            return CombatSkillActions.reject(player, "STATE");
        }
        CombatSession session = SESSIONS.get(player.getUUID());
        if (CombatSkillActions.has(player) || CombatArtActions.has(player) || (session != null && session.hasActiveAction())
                || !CombatTimingPolicy.recoveryComplete(tick,
                BLOCKED_UNTIL_TICKS.getOrDefault(player.getUUID(), Long.MIN_VALUE))) {
            return CombatSkillActions.reject(player, "BUSY");
        }
        CombatStyleDefinition style = CombatStyles.bundled().styleFor(player.getMainHandItem()).orElseThrow();
        Long last = LAST_INTENT_TICKS.get(player.getUUID());
        if (!CombatTimingPolicy.allowsIntent(last, tick, style.minimumIntentIntervalTicks())) {
            return CombatSkillActions.reject(player, "BUSY");
        }
        session = SESSIONS.computeIfAbsent(player.getUUID(), ignored -> new CombatSession(style));
        session.useStyle(style);
        boolean accepted = CombatSkillActions.start(player, session, choice);
        if (accepted) LAST_INTENT_TICKS.put(player.getUUID(), tick);
        return accepted;
    }

    public static boolean handleReleaseIntent(LivingEntity player) {
        CombatSession session = SESSIONS.get(player.getUUID());
        if (session == null || !CombatSkillActions.charging(player)) return false;
        if (casterFailure(player, session, false) != null || !CombatSkillActions.valid(player)) {
            interruptCaster(player, CombatStopReason.CHARGE_CANCELLED, false);
            return false;
        }
        if (CombatDodgeService.isDodging(player)) {
            CombatSkillActions.charge(player).requestRelease();
            return true;
        }
        Optional<CombatSession.StartEvent> start = CombatSkillActions.release(player, session);
        start.ifPresent(value -> beginAction(player, value));
        return start.isPresent();
    }

    /** Menu/focus cancellation is input intent only: it cannot cancel or refund a released action. */
    public static boolean handleChargeCancelIntent(ServerPlayer player) {
        if (!CombatSkillActions.charging(player)) return false;
        interrupt(player, CombatStopReason.CHARGE_CANCELLED, false);
        return true;
    }

    public static void confirmGuard(LivingEntity actor, net.minecraft.world.damagesource.DamageSource source) {
        if (actor instanceof ServerPlayer || actor instanceof NpcEntity) CombatArtActions.confirmGuard(actor, source);
    }

    public static int windup(LivingEntity actor) {
        var session = SESSIONS.get(actor.getUUID());
        return session != null && session.hasActiveAction() ? session.currentMove().activeStartTick()
                : CombatSkillActions.chargeTicks(actor);
    }

    public static boolean strikeNear(LivingEntity actor, LivingEntity target, int ticks) {
        if (CombatDodgeService.isDodging(actor)) return false;
        var session = SESSIONS.get(actor.getUUID());
        if (session == null || !session.hasActiveAction()) return false;
        var move = session.currentMove();
        int frame = session.actionTick(actor.level().getGameTime());
        if (!session.isExternal()) return frame <= move.activeEndTick() && frame + ticks >= move.activeStartTick()
                && NpcBasicPlan.threatens(session, actor.position(), target.getBoundingBox());
        if (actor.distanceToSqr(target) > Math.pow(move.range() + target.getBbWidth(), 2)) return false;
        for (int t = frame; t <= frame + ticks; t++) if (CombatArtActions.striking(actor, t)) return true;
        return false;
    }

    public static boolean basicThreat(LivingEntity source, net.minecraft.world.phys.AABB box) {
        var action = SESSIONS.get(source.getUUID());
        return action != null && action.hasActiveAction() && !action.isExternal()
                && NpcBasicPlan.threatens(action, source.position(), box);
    }

    public static boolean braced(LivingEntity actor) {
        var charge = CombatSkillActions.charge(actor);
        if (charge != null) return charge.braced();
        var session = SESSIONS.get(actor.getUUID());
        return session != null && session.hasActiveAction() && session.heartContact() != null
                && session.heartContact().braced()
                && session.actionTick(actor.level().getGameTime()) < session.currentMove().activeStartTick();
    }

    public static boolean breakAction(LivingEntity actor, net.minecraft.world.damagesource.DamageSource source) {
        if (!(actor instanceof ServerPlayer || actor instanceof NpcEntity)) return true;
        if (AscendantWards.preventInterrupt(actor, source)) return false;
        interruptCaster(actor, CombatStopReason.DISALLOWED, false);
        return true;
    }

    public static void tick(MinecraftServer server) {
        com.example.yuanxian.legacy.LegacyRuntime.tick(server);
        NpcCombatRuntime.tick(server);
        com.example.yuanxian.cultivation.fate.SwordObsessionRuntime.tick(server);
        com.example.yuanxian.combat.runtime.DerivedSwordWaves.tick(server);
        CombatSkillActions.tickWaves(server);
        MasteryVariants.tick(server);
        com.example.yuanxian.combat.runtime.SwordArmorBreak.tick(server);
        com.example.yuanxian.combat.elemental.ElementalEffects.tick(server);
        ElementalFields.tick(server.overworld().getGameTime());
        for (UUID playerId : SESSIONS.keySet().toArray(UUID[]::new)) {
            ServerPlayer player = server.getPlayerList().getPlayer(playerId);
            if (player == null) {
                NpcEntity npc = NpcCombatRuntime.find(playerId);
                if (npc != null) tickNpc(npc);
                else removeRuntime(playerId, true);
                continue;
            }
            CombatSession session = SESSIONS.get(playerId);
            CombatStopReason failure = eligibilityFailure(player, session);
            if (failure == null && (!CombatSkillActions.valid(player) || !CombatArtActions.valid(player)))
                failure = CombatStopReason.WEAPON_CHANGED;
            if (failure != null) {
                interrupt(player, failure, preservesRecovery(failure));
                continue;
            }

            if (holdForDodge(player, session)) continue;
            CombatSkillActions.tickCharge(player);
            long tick = player.serverLevel().getGameTime();
            CombatSession.TickResult transition = advanceAction(player, session, tick);
            transition.stop().ifPresent(stop -> broadcastStop(player, stop.revision(), stop.reason()));
            if (transition.start().isPresent()) {
                STEP_SWEEPS.remove(playerId);
                beginAction(player, transition.start().orElseThrow());
            } else if (transition.stop().isPresent()) {
                CombatSkillActions.stop(player, "COMPLETED");
                STEP_SWEEPS.remove(playerId);
                Optional<CombatSession.StartEvent> nextArtPhase = CombatArtActions.advance(player);
                if (nextArtPhase.isPresent()) beginAction(player, nextArtPhase.get());
                else clearCommitment(player);
            }
        }
        GoldenCoreActions.tick(server);
        EarlyRealmEffects.tick(server);
        AscendantFields.tick(server);
        MentorshipSwordFields.tick(server);
        AscendantWards.tick(server);
        CombatArtActions.prune(server.overworld().getGameTime());
        BLOCKED_UNTIL_TICKS.entrySet().removeIf(entry -> {
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            NpcEntity npc = NpcCombatRuntime.find(entry.getKey());
            return player != null ? player.level().getGameTime() >= entry.getValue()
                    : npc == null || npc.level().getGameTime() >= entry.getValue();
        });
    }

    /** One executor for basic attacks from input packets and AI intents. */
    private static CombatSession.TickResult advanceAction(LivingEntity actor, CombatSession session, long tick) {
        if (session.hasActiveAction()) {
            AttackMoveDefinition move = session.currentMove();
            session.advanceFrames(tick, actionTick -> {
                int frame = actionTick;
                updateCommitment(actor, move, actionTick);
                if (!session.isExternal() && (actor instanceof ServerPlayer || session.isFinisher())) {
                    move.step().filter(step -> step.actionTick() == frame)
                            .ifPresent(step -> basicFinisherStep(actor, session, step));
                } else {
                    move.step().filter(step -> step.actionTick() == frame).ifPresent(step -> {
                        var sweep = CombatStepService.tryStep(actor, move, step, session.facingYaw(), session);
                        sweep.ifPresent(value -> STEP_SWEEPS.put(actor.getUUID(), new StepRecord(session.revision(), value)));
                    });
                }
                CombatArtActions.handFootwork(actor, session, frame);
                // The whoosh leads the blade by one tick so it lands with the visible strike.
                if (actionTick == move.activeStartTick() - 1) {
                    CombatFeedbackService.swing(actor, move);
                }
                if (session.isExternal()) {
                    LivingEntity player=actor;
                    if (CombatArtActions.has(player)) {
                        Optional<CombatHitResolver.StepSweep> sweep = Optional.ofNullable(STEP_SWEEPS.get(actor.getUUID()))
                                .filter(record -> record.revision() == session.revision()).map(StepRecord::sweep);
                        CombatArtActions.resolve(player, session, sweep, frame);
                    }
                } else if (move.isActiveTick(actionTick)) {
                    Optional<CombatHitResolver.StepSweep> sweep = Optional.ofNullable(STEP_SWEEPS.get(actor.getUUID()))
                            .filter(record -> record.revision() == session.revision())
                            .map(StepRecord::sweep);
                    resolveBasic(actor, session, move, actionTick, sweep);
                }
            });
        }
        if (actor instanceof NpcEntity npc && session.bufferedIntent() && session.npcBufferedTarget() != null
                && session.hasActiveAction() && session.currentMove().chainsAt(session.actionTick(tick))) {
            var target = npc.getTarget();
            var valid = target != null && target.getUUID().equals(session.npcBufferedTarget())
                    && session.weaponId().equals(BuiltInRegistries.ITEM.getKey(npc.getMainHandItem().getItem()));
            var plan = valid ? NpcBasicPlan.find(npc, target, npc.position(), false) : null;
            if (plan == null || plan.step() != session.bufferedStep() || session.basicTier() != plan.tier())
                session.discardNpcBuffer();
            else plan.face(npc);
        }
        return session.tick(tick, actor.getYRot());
    }

    private static void basicFinisherStep(LivingEntity actor, CombatSession session, StepDefinition step) {
        var direction = session.finisherStep();
        if (direction == FinisherStep.FORWARD) {
            CombatStepService.basicFinisher(actor, step, session.facingYaw(), false);
        } else if (direction == FinisherStep.RETREAT) {
            var weapon = BasicCombat.weapon(session.style());
            double distance = weapon == null ? step.maximumDistance() : weapon.retreat().distance();
            CombatStepService.basicFinisher(actor, new StepDefinition(step.actionTick(), distance, step.supportDepth()),
                    session.facingYaw(), true);
        }
    }

    private static void resolveBasic(LivingEntity actor, CombatSession session, AttackMoveDefinition move,
                                     int frame, Optional<CombatHitResolver.StepSweep> sweep) {
        var weapon = BasicCombat.weapon(session.style());
        var tier = session.basicTier();
        int index = session.currentMoveIndex();
        long revision = session.revision();
        var shape = BasicCombatGeometry.shape(session.style(), tier, index, session.finisherStep());
        boolean retreat = shape.retreat();
        boolean handHeld = shape.held();
        var core = shape.core();
        if (session.swordTarget() != null) {
            var target = session.swordTarget();
            double scale = projectionScale(session, move);
            if (CombatTargetLock.visible(actor, CombatTargets.owner(target), move.range() * scale)
                    && !target.isRemoved() && target.level() == actor.level()) {
                var aim = BasicCombatGeometry.swordAim(move, actor.position(), CombatTargetLock.point(target),
                        session.facingYaw(), session.airborne(), scale);
                session.facingYaw(aim.yaw());
                session.attackPitch(aim.pitch());
                core = BasicCombatGeometry.scale(move.hitbox(), aim.scale());
            }
        }
        int targets = retreat && handHeld ? Math.max(move.maximumTargets(), 2) : move.maximumTargets();
        var direct = CombatHitResolver.resolve(actor, session, core, frame, sweep, targets, !retreat);
        List<CombatHitResolver.TargetContact> hits = new ArrayList<>();
        double fraction = retreat && handHeld ? weapon.retreat().damage() : 1;
        settleBasic(actor, session, move, direct, fraction, hits);
        if (weapon != null && tier != BasicCombat.Tier.BASIC
                && session.hasActiveAction() && session.revision() == revision) {
            if (shape.outer() != null) {
                var ranged = CombatHitResolver.resolve(actor, session, shape.outer(), frame, sweep, targets, false);
                settleBasic(actor, session, move, ranged, weapon.projectionDamage().get(index), hits);
                BasicCombatGeometry.show(actor, ranged, tier, retreat);
            }
            if (!handHeld) BasicCombatGeometry.show(actor, direct, tier, retreat);
        } else if (retreat) {
            BasicCombatGeometry.show(actor, direct, tier, true);
        }
        if (frame == move.activeStartTick() && session.hasActiveAction() && session.revision() == revision)
            com.example.yuanxian.cultivation.fate.MusterRuntime.volley(actor, session);
        CombatFeedbackService.hit(actor, move, revision, hits);
        if (actor instanceof ServerPlayer player) CombatDebugService.render(player, direct, hits);
    }

    private static void settleBasic(LivingEntity actor, CombatSession session, AttackMoveDefinition move,
                                    CombatHitResolver.Resolution resolution, double fraction,
                                    List<CombatHitResolver.TargetContact> hits) {
        for (var contact : resolution.contacts()) {
            if (!session.hasActiveAction()) break;
            if (!session.markAttempted(CombatTargets.hitId(contact.target()))) continue;
            var damage = fraction == 1 ? CombatDamageService.apply(actor, contact.target(), move, session)
                    : CombatDamageService.applyMitigated(actor, contact.target(), move, session, fraction);
            if (damage.successful()) hits.add(contact);
            if (damage.actualDamage() > 0) AscendantFields.swordHit(actor, contact.target());
        }
    }

    public static void resetBasicCombo(ServerPlayer player) {
        var session = SESSIONS.get(player.getUUID());
        if (session != null && !session.hasActiveAction()) session.resetCombo(CombatStopReason.COMPLETED);
    }

    private static void tickNpc(NpcEntity npc) {
        if (!NpcCombatRuntime.canTick(npc)) return;
        CombatSession session = SESSIONS.get(npc.getUUID());
        long tick = npc.level().getGameTime();
        if (!NpcCombatRuntime.canAct(npc) || casterFailure(npc,session,CombatArtActions.unrestricted(npc)) != null
                || !CombatArtActions.valid(npc) || !CombatSkillActions.valid(npc)) {
            interruptNpc(npc, CombatStopReason.DISALLOWED, true); return;
        }
        if (CombatReactionService.isStunned(npc)) {
            interruptNpc(npc, CombatStopReason.DISALLOWED, true); return;
        }
        if (holdForDodge(npc, session)) {
            npc.syncCombat(session, tick, true);
            return;
        }
        if (CombatReactionService.isFrozen(npc)) {
            session.pauseOneTick();
            var charge = CombatSkillActions.charge(npc);
            if (charge != null) charge.pauseOneTick();
            npc.syncCombat(session, tick, true);
            return;
        }
        CombatSkillActions.tickCharge(npc);
        if (session.hasActiveAction()) {
            npc.getNavigation().stop();
            npc.setYRot(session.facingYaw());
            npc.setYBodyRot(session.facingYaw());
            npc.setYHeadRot(session.facingYaw());
            if (!session.isExternal() && session.finisherStep() == FinisherStep.NONE) npc.tactics().follow(session.facingYaw());
        }
        CombatSession.TickResult transition = advanceAction(npc, session, tick);
        transition.stop().ifPresent(stop -> broadcastStop(npc, stop.revision(), stop.reason()));
        if (transition.start().isPresent()) {
            STEP_SWEEPS.remove(npc.getUUID());
            beginAction(npc, transition.start().get());
        } else if (transition.stop().isPresent()) {
            CombatSkillActions.stop(npc,"COMPLETED");
            STEP_SWEEPS.remove(npc.getUUID());
            var next=CombatArtActions.advance(npc);
            if(next.isPresent())beginAction(npc,next.get());else clearCommitment(npc);
        }
        npc.syncCombat(session, tick, false);
        NpcCombatRuntime.checkpoint(npc);
    }

    public static boolean hasAction(NpcEntity npc) {
        CombatSession s = SESSIONS.get(npc.getUUID()); return s != null && s.hasActiveAction();
    }
    public static boolean busy(NpcEntity npc) {
        return CombatGuardService.blocksAttack(npc) || hasAction(npc) || CombatSkillActions.has(npc) || CombatArtActions.has(npc)
                || npc.level().getGameTime() < BLOCKED_UNTIL_TICKS.getOrDefault(npc.getUUID(),Long.MIN_VALUE);
    }
    public static boolean charging(NpcEntity npc) { return CombatSkillActions.charging(npc); }
    public static long recoveryUntil(NpcEntity npc) {
        CombatSession s = SESSIONS.get(npc.getUUID());
        return Math.max(0, Math.max(BLOCKED_UNTIL_TICKS.getOrDefault(npc.getUUID(), 0L),
                s == null ? 0 : s.actionEndTick()));
    }

    public static void restoreRecovery(NpcEntity npc, long until) {
        BLOCKED_UNTIL_TICKS.put(npc.getUUID(), until);
    }

    public static void interruptNpc(NpcEntity npc, CombatStopReason reason, boolean preserveRecovery) {
        CombatDodgeService.cancelPending(npc.getUUID());
        boolean charging=CombatSkillActions.charging(npc);
        CombatArtActions.stop(npc,reason.name()); CombatSkillActions.stop(npc,reason.name());
        CombatSession session = SESSIONS.get(npc.getUUID());
        if (session != null) {
            if(charging)session.discardPendingAction();
            if (preserveRecovery && session.hasActiveAction())
                BLOCKED_UNTIL_TICKS.merge(npc.getUUID(), session.actionEndTick(), Math::max);
            session.interrupt(reason).ifPresent(stop -> broadcastStop(npc, stop.revision(), stop.reason()));
        }
        STEP_SWEEPS.remove(npc.getUUID());
        clearCommitment(npc);
        npc.clearCombatAction();
    }

    /** A bout boundary expires its remaining fields and charges while preserving action cooldowns. */
    public static void endTournamentCombat(LivingEntity actor) {
        if (actor instanceof ServerPlayer player) interrupt(player, CombatStopReason.DISALLOWED, true);
        else if (actor instanceof NpcEntity npc) interruptNpc(npc, CombatStopReason.DISALLOWED, true);
        CombatArtActions.remove(actor.getUUID());
        CombatSkillActions.cancelFlight(actor);
        com.example.yuanxian.combat.elemental.ElementalEffects.forget(actor.getUUID());
    }

    public enum DodgeTiming { FREE, WAIT_FOR_STRIKE, PAUSE, RECOVERY, CANCEL }

    public static DodgeTiming dodgeTiming(LivingEntity actor) {
        var charge = CombatSkillActions.charge(actor);
        if (charge != null) return charge.usedDodge() ? DodgeTiming.CANCEL : DodgeTiming.PAUSE;
        var session = SESSIONS.get(actor.getUUID());
        if (session == null || !session.hasActiveAction()) return DodgeTiming.FREE;
        long tick = actor.level().getGameTime();
        int frame = session.actionTick(tick);
        if (CombatArtActions.traveling(actor)) return DodgeTiming.CANCEL;
        if (session.isExternal()) {
            if (CombatArtActions.striking(actor, frame)) {
                if (session.resolvedFrame() < frame || CombatArtActions.striking(actor, frame + 1))
                    return DodgeTiming.WAIT_FOR_STRIKE;
                frame++;
            }
            if (!CombatArtActions.hasFollowup(actor, frame))
                return CombatArtActions.handAttack(actor) ? DodgeTiming.RECOVERY : DodgeTiming.CANCEL;
        } else {
            if (session.resolvedFrame() >= session.currentMove().activeEndTick() || dodgeCancelAllowed(session, tick))
                return DodgeTiming.RECOVERY;
            if (session.currentMove().isActiveTick(frame)) return DodgeTiming.WAIT_FOR_STRIKE;
        }
        return session.heartContact() != null && !session.heartContact().usedDodge() ? DodgeTiming.PAUSE : DodgeTiming.CANCEL;
    }

    /** 费用与可用性检查通过后才改动战斗会话。暂停期间不重复调用施放入口。 */
    public static void startDodge(LivingEntity actor, DodgeTiming timing) {
        var session = SESSIONS.get(actor.getUUID());
        STEP_SWEEPS.remove(actor.getUUID());
        switch (timing) {
            case FREE -> { }
            case WAIT_FOR_STRIKE -> throw new IllegalStateException("命中帧尚未结束");
            case CANCEL -> interruptCaster(actor, CombatStopReason.DODGED, false);
            case RECOVERY -> {
                if (session.isExternal()) CombatArtActions.finishHand(actor);
                var stop = session.dodgeRecovery(actor.level().getGameTime());
                broadcastStop(actor, stop.revision(), stop.reason());
                clearCommitment(actor);
                if (actor instanceof NpcEntity npc) npc.clearCombatAction();
            }
            case PAUSE -> {
                var charge = CombatSkillActions.charge(actor);
                if (charge != null) charge.dodge();
                else session.heartContact().dodge();
                session.pauseForDodge();
                clearCommitment(actor);
            }
        }
    }

    public static void brace(LivingEntity actor) {
        var charge = CombatSkillActions.charge(actor);
        if (charge != null) charge.brace();
        else {
            var session = SESSIONS.get(actor.getUUID());
            if (session != null && session.pausedForDodge() && session.heartContact() != null)
                session.heartContact().brace();
        }
    }

    public static void cancelForDefense(LivingEntity actor) {
        interruptCaster(actor, CombatStopReason.DODGED, false);
    }

    private static boolean holdForDodge(LivingEntity actor, CombatSession session) {
        if (CombatDodgeService.isDodging(actor)) {
            session.pauseOneTick();
            var charge = CombatSkillActions.charge(actor);
            if (charge != null) charge.pauseOneTick();
            return true;
        }
        if (session.pausedForDodge()) {
            session.resumeAfterDodge();
            CombatArtActions.resumeAfterDodge(actor);
            var charge = CombatSkillActions.charge(actor);
            if (charge != null) setCommitment(actor, charge.skill().movementMultiplier() - 1);
        }
        return false;
    }

    /** 普攻最后一个有效命中帧之后，才能提前终止收招并保留下一式。 */
    static boolean dodgeCancelAllowed(CombatSession session, long serverTick) {
        if (session == null || !session.hasActiveAction()) {
            return true;
        }
        return session.actionTick(serverTick) > session.currentMove().activeEndTick();
    }

    public static void interrupt(
            ServerPlayer player,
            CombatStopReason reason,
            boolean preserveRecovery) {
        CombatDodgeService.cancelPending(player.getUUID());
        boolean cancelledCharge = CombatSkillActions.charging(player);
        if(reason==CombatStopReason.MODE_CHANGED || reason==CombatStopReason.DEATH || reason==CombatStopReason.DIMENSION_CHANGED) {
            com.example.yuanxian.combat.elemental.ElementalEffects.forget(player.getUUID());
            ElementalFields.forget(player.getUUID());
            CombatSkillActions.cancelFlight(player);
            MentorshipSwordFields.forget(player.getUUID());
            MasteryVariants.forget(player.getUUID());
        }
        CombatArtActions.stop(player, reason.name());
        CombatSkillActions.stop(player, reason.name());
        CombatSession session = SESSIONS.get(player.getUUID());
        if (session == null) {
            clearCommitment(player);
            return;
        }
        if (cancelledCharge) session.discardPendingAction();
        session.interrupt(reason).ifPresent(stop -> {
            if (preserveRecovery) {
                BLOCKED_UNTIL_TICKS.merge(
                        player.getUUID(), stop.originalEndTick(), Math::max);
            }
            broadcastStop(player, stop.revision(), reason);
        });
        STEP_SWEEPS.remove(player.getUUID());
        clearCommitment(player);
    }

    /**
     * Removes the action movement commitment. Safe to call at any time; every stop path
     * (completion without a chain, interrupt, death, logout, dimension change, respawn) calls it.
     */
    public static void clearCommitment(LivingEntity player) {
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            speed.removeModifier(COMMIT_MODIFIER_ID);
        }
    }

    /** Commitment for one action tick: strike weight until activeEnd, lighter until chainTick. */
    static double commitmentAt(AttackMoveDefinition move, int actionTick) {
        if (actionTick <= move.activeEndTick()) {
            return STRIKE_COMMITMENT;
        }
        return move.chainsAt(actionTick) ? 0.0 : RECOVERY_COMMITMENT;
    }

    private static void updateCommitment(LivingEntity player, AttackMoveDefinition move, int actionTick) {
        if (CombatSkillActions.has(player)) return; // 挥剑不再套用近战减速
        var session = SESSIONS.get(player.getUUID());
        boolean hand = CombatArtActions.handAttack(player);
        boolean basic = session != null && !session.isExternal();
        double amount = player instanceof ServerPlayer && (hand || basic)
                ? BasicCombat.movement(hand ? BasicCombat.tier(player) : session.basicTier(), hand,
                        hand ? CombatArtActions.handFinisher(player) : session.isFinisher(), move, actionTick)
                : CombatArtActions.elemental(player)
                ? com.example.yuanxian.combat.elemental.ElementalRules.number("cast_movement_multiplier",.1,1)-1 : commitmentAt(move, actionTick);
        if (amount == 0.0) {
            clearCommitment(player);
            return;
        }
        setCommitment(player, amount);
    }

    static void setCommitment(LivingEntity player, double amount) {
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) {
            return;
        }
        AttributeModifier current = speed.getModifier(COMMIT_MODIFIER_ID);
        if (current != null && current.amount() == amount) {
            return;
        }
        speed.addOrUpdateTransientModifier(new AttributeModifier(
                COMMIT_MODIFIER_ID, amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    /**
     * Server side of a started action: the body and head snap to the view yaw the action faces,
     * sprinting ends (as vanilla melee does), and movement is committed.
     */
    private static void beginAction(LivingEntity player, CombatSession.StartEvent start) {
        var session = SESSIONS.get(player.getUUID());
        if (session != null && !session.isExternal()) {
            var move = start.move();
            var weapon = BasicCombat.weapon(session.style());
            double reach = weapon == null ? move.range() : weapon.reach(move, session.currentMoveIndex(), session.basicTier());
            var locked = CombatTargetLock.preferred(player, session, reach);
            boolean airborne = AirMovement.airborne(player);
            session.heartContact().recordAirSneak(airborne && AirMovement.sneaking(player));
            boolean detached = BasicCombat.detachedSword(session.style()) && player instanceof ServerPlayer;
            if ((airborne || detached && move.id().getPath().equals("immortal_sword_03_fall"))
                    && locked == null && !CombatTargetLock.hasSelection(player)) {
                locked = CombatTargetLock.candidates(player, player.getEyePosition(), player.getLookAngle(), reach,
                        com.example.yuanxian.combat.runtime.AirMovementRules.get().aim().halfAngle())
                        .stream().filter(target -> CombatHitResolver.legalTarget(player, target, session)).findFirst().orElse(null);
            }
            session.basicAim(airborne, detached ? locked : null);
            var direction = locked == null ? player.getLookAngle()
                    : CombatTargetLock.point(locked).subtract(player.position().add(0, 1.05, 0));
            float yaw = CombatAim.yaw(direction, start.facingYaw());
            session.facingYaw(yaw);
            session.attackPitch(airborne ? CombatAim.pitch(direction)
                    : BasicCombatGeometry.pitch(session.style(), move, direction, locked != null));
            start = new CombatSession.StartEvent(move, start.startTick(), start.revision(),
                    start.weaponId(), start.worldId(), yaw, start.speed());
        }
        if(player instanceof ServerPlayer p)com.example.yuanxian.legacy.LegacyBeastEntity.observeAttack(p);
        player.setYBodyRot(start.facingYaw());
        player.setYHeadRot(start.facingYaw());
        boolean freeMovement = player instanceof ServerPlayer
                && (session != null && !session.isExternal() || CombatArtActions.handAttack(player));
        if (!freeMovement) player.setSprinting(false);
        if (CombatSkillActions.has(player)) clearCommitment(player);
        else updateCommitment(player, start.move(), 0);
        if (player instanceof NpcEntity npc) {
            npc.syncCombat(SESSIONS.get(npc.getUUID()), npc.level().getGameTime(), false);
            NpcCombatRuntime.checkpoint(npc);
        }
        broadcastStart(player, start);
    }

    public static void removeRuntime(UUID playerId, boolean discardRecovery) {
        CombatDodgeService.cancelPending(playerId);
        com.example.yuanxian.combat.runtime.SwordArmorBreak.forget(playerId);
        com.example.yuanxian.combat.elemental.ElementalEffects.forget(playerId);
        com.example.yuanxian.combat.runtime.CombatDisciplines.forget(playerId);
        com.example.yuanxian.combat.runtime.CombatHotbarService.forget(playerId);
        CombatSkillActions.remove(playerId);
        CombatArtActions.remove(playerId);
        SESSIONS.remove(playerId);
        STEP_SWEEPS.remove(playerId);
        LAST_INTENT_TICKS.remove(playerId);
        if (discardRecovery) {
            BLOCKED_UNTIL_TICKS.remove(playerId);
        }
        CombatDebugService.clear(playerId);
    }

    public static boolean hudBusy(ServerPlayer player) {
        var session=SESSIONS.get(player.getUUID());
        return AirMovement.busy(player) || CombatGuardService.blocksAttack(player) || CombatReactionService.isStunned(player)
                || CombatSkillActions.has(player) || CombatArtActions.has(player)
                || (session!=null && session.hasActiveAction())
                || player.serverLevel().getGameTime()<BLOCKED_UNTIL_TICKS.getOrDefault(player.getUUID(),Long.MIN_VALUE);
    }

    public static boolean basicAttack(ServerPlayer player) {
        var session = SESSIONS.get(player.getUUID());
        return session != null && session.hasActiveAction() && (!session.isExternal() || CombatArtActions.handAttack(player));
    }

    public static Object masteryContact(LivingEntity attacker) {
        var session = SESSIONS.get(attacker.getUUID());
        return session == null ? null : session.heartContact();
    }

    public static long currentRevision(UUID playerId) {
        CombatSession session = SESSIONS.get(playerId);
        return session == null ? 0L : session.revision();
    }

    public static void clearAll(MinecraftServer server, CombatStopReason reason) {
        com.example.yuanxian.legacy.LegacyRuntime.clearAll();
        for (UUID playerId : SESSIONS.keySet().toArray(UUID[]::new)) {
            ServerPlayer player = server.getPlayerList().getPlayer(playerId);
            if (player != null) {
                interrupt(player, reason, false);
            }
        }
        com.example.yuanxian.combat.runtime.CombatDisciplines.clear();
        com.example.yuanxian.combat.runtime.CombatTraitStates.clear();
        com.example.yuanxian.combat.runtime.CombatHotbarService.clear();
        CombatSkillActions.clear();
        CombatArtActions.clear();
        com.example.yuanxian.combat.runtime.SwordArmorBreak.clear();
        com.example.yuanxian.combat.elemental.ElementalEffects.clear();
        SESSIONS.clear();
        BLOCKED_UNTIL_TICKS.clear();
        LAST_INTENT_TICKS.clear();
        STEP_SWEEPS.clear();
        CombatDebugService.clearAll();
    }

    private static CombatStopReason eligibilityFailure(
            ServerPlayer player,
            CombatSession session) {
        boolean betweenCasts = session != null && session.matchesHand(player.getMainHandItem(),
                CombatCaster.slot(player), player.serverLevel().getGameTime());
        return eligibilityFailure(player,session,betweenCasts || CombatArtActions.unrestricted(player));
    }

    private static CombatStopReason eligibilityFailure(ServerPlayer player,CombatSession session,boolean elemental) {
        if (CombatReactionService.isStunned(player)) return CombatStopReason.DISALLOWED;
        if (com.example.yuanxian.cultivation.fate.PhoenixRuntime.active(player)) return CombatStopReason.DISALLOWED;
        if (!player.isAlive() || player.isRemoved()) {
            return CombatStopReason.DEATH;
        }
        if (player.isSpectator() || player.isSleeping() || player.isUsingItem()) {
            return CombatStopReason.DISALLOWED;
        }
        if (player.isPassenger()) {
            return CombatStopReason.MOUNTED;
        }
        if (CombatService.getMode(player) != CombatMode.CULTIVATION) {
            return CombatStopReason.MODE_CHANGED;
        }
        CombatStopReason weaponFailure = elemental ? null : weaponFailure(
                CombatStyles.bundled().styleFor(player.getMainHandItem()), session);
        if (weaponFailure != null) {
            return weaponFailure;
        }
        if (MeditationManager.status(player).state().active()) {
            return CombatStopReason.CULTIVATION_STARTED;
        }
        if (session != null && session.hasActiveAction()
                && !player.level().dimension().location().equals(session.worldId())) {
            return CombatStopReason.DIMENSION_CHANGED;
        }
        return null;
    }

    /**
     * WEAPON_CHANGED when the held item is not a registered weapon, or when an action is running
     * with another style than the held weapon's. Two weapons of one style are interchangeable.
     */
    static CombatStopReason weaponFailure(Optional<CombatStyleDefinition> heldStyle, CombatSession session) {
        if (heldStyle.isEmpty()) {
            return CombatStopReason.WEAPON_CHANGED;
        }
        if (session != null && session.hasActiveAction() && !BasicCombat.matches(heldStyle.get(), session.style())) {
            return CombatStopReason.WEAPON_CHANGED;
        }
        return null;
    }

    private static boolean preservesRecovery(CombatStopReason reason) {
        return reason != CombatStopReason.DEATH
                && reason != CombatStopReason.LOGOUT
                && reason != CombatStopReason.DIMENSION_CHANGED
                && reason != CombatStopReason.SERVER_STOPPING;
    }

    public static double projectionScale(CombatSession session, AttackMoveDefinition move) {
        return session.isExternal() ? 1 : BasicCombatGeometry.scaleFor(
                session.style(), move, session.basicTier(), session.finisherStep());
    }

    private static void broadcastStart(LivingEntity player, CombatSession.StartEvent start) {
        var session = SESSIONS.get(player.getUUID());
        boolean basic = session != null && !session.isExternal();
        boolean freeMovement = basic || CombatArtActions.handAttack(player);
        float pitch = basic ? session.attackPitch() : 0;
        float projection = basic ? (float) projectionScale(session, start.move()) : 1;
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(
                player,
                new CombatAttackStartPayload(
                        player.getId(),
                        start.move().id(),
                        start.startTick(),
                        start.revision(),
                        start.facingYaw(), start.speed(), pitch, projection, freeMovement,
                        basic && session.swordTarget() != null ? session.swordTarget().getId() : -1,
                        basic ? session.airborne() : CombatArtActions.airborne(player)));
    }

    private static void broadcastStop(
            LivingEntity player,
            long revision,
            CombatStopReason reason) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(
                player,
                new CombatAttackStopPayload(player.getId(), revision, reason));
    }

    private static void sendRejection(ServerPlayer player) {
        PacketDistributor.sendToPlayer(
                player,
                new CombatAttackStopPayload(
                        player.getId(), currentRevision(player.getUUID()), CombatStopReason.REJECTED));
    }

    private record StepRecord(long revision, CombatHitResolver.StepSweep sweep) {
    }
}
