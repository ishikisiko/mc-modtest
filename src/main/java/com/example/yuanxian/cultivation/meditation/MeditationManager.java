package com.example.yuanxian.cultivation.meditation;

import com.example.yuanxian.alchemy.PillQuality;
import com.example.yuanxian.combat.session.CombatSessionManager;
import com.example.yuanxian.combat.session.CombatStopReason;
import com.example.yuanxian.cultivation.CultivationProfile;
import com.example.yuanxian.cultivation.CultivationRecovery;
import com.example.yuanxian.cultivation.CultivationService;
import net.minecraft.network.chat.Component;
import com.example.yuanxian.cultivation.data.AdvancementDefinition;
import com.example.yuanxian.cultivation.data.AdvancementKind;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.nascent.NascentTrial;
import com.example.yuanxian.cultivation.tribulation.SpiritTrial;
import com.example.yuanxian.cultivation.data.RealmDefinition;
import com.example.yuanxian.cultivation.data.RealmStageDefinition;
import com.example.yuanxian.cultivation.data.SpiritualElementDefinition;
import com.example.yuanxian.cultivation.data.TechniqueDefinition;
import com.example.yuanxian.cultivation.study.ManualStacks;
import com.example.yuanxian.cultivation.study.StudyMessages;
import com.example.yuanxian.cultivation.study.StudyStep;
import com.example.yuanxian.cultivation.technique.CoreTechniqueFactor;
import com.example.yuanxian.cultivation.technique.HeartTechniques;
import com.example.yuanxian.cultivation.growth.TechniqueGrowthRules.Effect;
import com.example.yuanxian.cultivation.growth.TechniqueGrowth;
import com.example.yuanxian.cultivation.growth.TechniqueGrowthRuntime;
import com.example.yuanxian.cultivation.growth.TechniqueGrowthRules;
import com.example.yuanxian.cultivation.growth.TechniqueRefinement;
import com.example.yuanxian.aptitude.AptitudeRuntime;
import com.example.yuanxian.cultivation.fate.SchoolInsightRuntime;
import com.example.yuanxian.cultivation.time.CultivationServerConfig;
import com.example.yuanxian.cultivation.time.CultivationTimeMath;
import com.example.yuanxian.cultivation.time.CultivationTimeRuntime;
import com.example.yuanxian.cultivation.time.CultivationTimeStatus;
import com.example.yuanxian.item.SpiritStoneTags;
import com.example.yuanxian.sim.SimData;
import com.example.yuanxian.sim.runtime.WorldSimRuntime;
import com.example.yuanxian.sim.runtime.player.WorldSimPlayers;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Predicate;

public final class MeditationManager {
    public static final int PREPARATION_TICKS = 40;
    public static final int RECENT_DAMAGE_TICKS = 100;
    public static final int DUPLICATE_FEEDBACK_INTERVAL_TICKS = 20;
    public static final int ADVANCEMENT_FEEDBACK_INTERVAL_TICKS = 20;
    public static final double MOVEMENT_TOLERANCE = 0.01D;

    private static final Logger LOGGER = LoggerFactory.getLogger(MeditationManager.class);
    private static final Set<MeditationStopReason> PENALIZED_INTERRUPTION_REASONS = EnumSet.of(
            MeditationStopReason.REQUESTED,
            MeditationStopReason.NOT_ON_GROUND,
            MeditationStopReason.MOUNTED,
            MeditationStopReason.SWIMMING,
            MeditationStopReason.FLYING,
            MeditationStopReason.SLEEPING,
            MeditationStopReason.USING_ITEM,
            MeditationStopReason.MOVED,
            MeditationStopReason.JUMPED,
            MeditationStopReason.DAMAGED,
            MeditationStopReason.ATTACKED,
            MeditationStopReason.MINING,
            MeditationStopReason.INTERACTED,
            MeditationStopReason.GAME_MODE_CHANGED,
            MeditationStopReason.DIMENSION_CHANGED,
            MeditationStopReason.DIED,
            MeditationStopReason.LOGGED_OUT);

    private static final Map<UUID, MeditationSession> SESSIONS = new HashMap<>();
    private static final Map<UUID, Long> LAST_POSITIVE_DAMAGE_TICK = new HashMap<>();
    private static final Set<UUID> SETTLEMENTS_IN_PROGRESS = new HashSet<>();

    private static BiConsumer<ServerPlayer, MeditationStatus> statusListener = (player, status) -> {
    };
    private static long serverTick;

    private MeditationManager() {
    }

    public static MeditationStatus requestStart(ServerPlayer player, MeditationMode mode) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(mode, "mode");
        if (mode == MeditationMode.STUDY || mode == MeditationMode.PRACTICE) {
            throw new IllegalArgumentException("Study sessions start through requestStudy");
        }
        MeditationSession existing = SESSIONS.get(player.getUUID());
        if (existing != null) {
            return duplicateStatus(player, existing);
        }

        MeditationStopReason rejection = eligibilityFailure(player);
        CultivationProfile profile = CultivationService.getProfile(player);
        var resolved = resolveCurrentStage(player, profile).orElse(null);
        if (rejection == MeditationStopReason.NONE && (resolved == null || resolved.stage().stabilityCap().isEmpty())) {
            rejection = MeditationStopReason.STAGE_NOT_CULTIVATABLE;
        }
        if (mode == MeditationMode.REFORM && !com.example.yuanxian.cultivation.CultivationRecovery
                .canReform(player.registryAccess(), profile)) {
            player.displayClientMessage(Component.literal("需要达到元婴境且当前元婴尚未凝成。"), true);
            return status(player);
        }
        if (rejection != MeditationStopReason.NONE) {
            return reject(player, rejection);
        }
        var startReason = MeditationStopReason.START_ACCEPTED;
        if (mode == MeditationMode.NORMAL || mode == MeditationMode.SPIRIT) {
            var ready = AdvancementProfileTransition.automaticReplacement(player.registryAccess(), profile, resolved.stage());
            if (ready.isPresent()) {
                profile = ready.orElseThrow();
                startReason = commitOrdinaryStage(player, profile);
                if (startReason != MeditationStopReason.ADVANCEMENT_COMPLETED) return reject(player, startReason);
            }
        }

        MeditationSession session = new MeditationSession(
                mode == MeditationMode.SPIRIT && resolved.stage().cultivationCap().isEmpty() ? MeditationMode.NORMAL : mode,
                profile.realmId(),
                profile.stageId(),
                player.getX(),
                player.getY(),
                player.getZ(),
                player.level().dimension());
        return begin(player, session, startReason);
    }

    /**
     * Starts a study (研读) session reading the manual in inventory {@code slot}, which must teach
     * {@code techniqueId}. The item-side checks are {@code StudyStart}'s (in {@code ManualStudy.use}); this
     * applies the same running-session, eligibility and physical checks as meditation. Unlike meditation it
     * does not need a stage that still gains progress.
     */
    public static MeditationStatus requestStudy(
            ServerPlayer player, int slot, ResourceLocation techniqueId, StudyProgress initial) {
        Objects.requireNonNull(player, "player");
        MeditationSession.StudyTarget target = new MeditationSession.StudyTarget(slot, techniqueId);
        MeditationSession existing = SESSIONS.get(player.getUUID());
        if (existing != null) {
            return duplicateStatus(player, existing);
        }
        MeditationStopReason rejection = eligibilityFailure(player);
        if (rejection != MeditationStopReason.NONE) {
            return reject(player, rejection);
        }
        MeditationSession session = MeditationSession.study(
                target,
                initial,
                player.getX(),
                player.getY(),
                player.getZ(),
                player.level().dimension());
        return begin(player, session, MeditationStopReason.STUDY_ACCEPTED);
    }

    /** Focused mastery training shares all session ownership, interruption and lifespan checks. */
    public static MeditationStatus requestPractice(ServerPlayer player, ResourceLocation technique) {
        var existing = SESSIONS.get(player.getUUID());
        if (existing != null) return duplicateStatus(player, existing);
        var rejection = eligibilityFailure(player);
        if (rejection != MeditationStopReason.NONE) return reject(player, rejection);
        if (!com.example.yuanxian.cultivation.growth.TechniqueGrowthRuntime.eligible(player, technique)
                || player.containerMenu != player.inventoryMenu || CombatSessionManager.hudBusy(player))
            return reject(player, MeditationStopReason.PRACTICE_UNAVAILABLE);
        var plan = com.example.yuanxian.cultivation.growth.TechniqueGrowth.practice(
                com.example.yuanxian.cultivation.growth.TechniqueGrowthRules.bundled(), technique,
                CultivationService.getProfile(player), com.example.yuanxian.cultivation.growth.TechniqueGrowthRuntime.lookup(player));
        if (plan.isEmpty()) return reject(player, MeditationStopReason.PRACTICE_COMPLETE);
        if (!InventoryBatchRemoval.hasGrowthPrice(player, plan.get().stoneCost()))
            return reject(player, MeditationStopReason.PRACTICE_RESOURCES_EXHAUSTED);
        return begin(player, MeditationSession.practice(technique, player.getX(), player.getY(), player.getZ(), player.level().dimension()),
                MeditationStopReason.PRACTICE_ACCEPTED);
    }

    public static MeditationStatus requestRefinement(ServerPlayer player, ResourceLocation technique, long revision) {
        var existing = SESSIONS.get(player.getUUID());
        if (existing != null) return duplicateStatus(player, existing);
        var rejection = eligibilityFailure(player);
        if (rejection != MeditationStopReason.NONE) return reject(player, rejection);
        if (!TechniqueGrowthRuntime.eligible(player, technique) || player.containerMenu != player.inventoryMenu
                || CombatSessionManager.hudBusy(player)) return reject(player, MeditationStopReason.PRACTICE_UNAVAILABLE);
        var profile = CultivationService.getProfile(player);
        var offer = TechniqueRefinement.offer(player.registryAccess(), profile, technique, key -> AptitudeRuntime.score(player, key)).orElse(null);
        if (profile.learnedTechniques().get(technique).revision() != revision || offer == null || !offer.ready()) {
            TechniqueGrowthRuntime.message(player, offer != null && offer.shortage() != null
                    ? offer.shortage().message().getString() : "升炼条件不足，请检查当前境界及已学参证。");
            return reject(player, MeditationStopReason.PRACTICE_UNAVAILABLE);
        }
        if (!InventoryBatchRemoval.hasGrowthPrice(player, offer.price().stones()))
            return reject(player, MeditationStopReason.PRACTICE_RESOURCES_EXHAUSTED);
        var session = MeditationSession.practice(technique, player.getX(), player.getY(), player.getZ(), player.level().dimension());
        session.refinementRevision = revision;
        session.refinementDuration = offer.price().ticks();
        return begin(player, session, MeditationStopReason.PRACTICE_ACCEPTED);
    }

    /** True while the player has any session (preparing, meditating, studying or advancing). */
    public static boolean foundationAdvancing(ServerPlayer player) {
        MeditationSession session=SESSIONS.get(player.getUUID());
        return session!=null && session.foundationQuality>0 && session.state().advancing();
    }

    public static boolean active(ServerPlayer player) {
        if (NascentTrial.active(player) || SpiritTrial.active(player)) return true;
        Objects.requireNonNull(player, "player");
        return SESSIONS.containsKey(player.getUUID());
    }

    private static MeditationStatus begin(
            ServerPlayer player, MeditationSession session, MeditationStopReason acceptedReason) {
        CombatSessionManager.interrupt(player, CombatStopReason.CULTIVATION_STARTED, true);
        SESSIONS.put(player.getUUID(), session);
        MeditationStatus accepted = session.status(acceptedReason);
        notifyStatus(player, accepted);
        return accepted;
    }

    public static MeditationStopReason breakthroughEligibility(ServerPlayer player) {
        return eligibilityFailure(player);
    }

    public static MeditationStatus requestAdvancement(ServerPlayer player) {
        if (SpiritTrial.active(player)) return status(player);
        if (NascentTrial.active(player)) {
            NascentTrial.confirm(player);
            return status(player);
        }
        var profile = CultivationService.getProfile(player);
        if (com.example.yuanxian.cultivation.CultivationRecovery.canRestore(player.registryAccess(), profile)) {
            return requestRestoration(player, profile);
        }
        if (com.example.yuanxian.cultivation.tribulation.TribulationManager.source(CultivationService.getProfile(player))) {
            player.displayClientMessage(Component.literal("请按 H，在内视页选择金丹品质并引劫。"),false);
            return status(player);
        }
        return requestFoundationAdvancement(player,0);
    }

    private static MeditationStatus requestRestoration(ServerPlayer player, CultivationProfile profile) {
        if (active(player)) return status(player);
        var rejection = eligibilityFailure(player);
        if (rejection != MeditationStopReason.NONE) return reject(player, rejection);
        var current = resolveCurrentStage(player, profile).orElse(null);
        if (current == null || current.stage().advancement().isEmpty() || current.stage().cultivationCap().isEmpty())
            return reject(player, MeditationStopReason.ADVANCEMENT_UNAVAILABLE);
        var advance = current.stage().advancement().orElseThrow();
        var target = new com.example.yuanxian.cultivation.CultivationMemory.Stage(advance.targetRealm(), advance.targetStage());
        if (!com.example.yuanxian.cultivation.CultivationRecovery.covers(player.registryAccess(), profile, target))
            return reject(player, MeditationStopReason.ADVANCEMENT_TARGET_UNAVAILABLE);
        long cap = current.stage().cultivationCap().orElseThrow();
        if (profile.cultivationProgress() < cap)
            return reject(player, MeditationStopReason.ADVANCEMENT_PROGRESS_REQUIRED);
        var context = new AdvancementContext(profile.realmId(), profile.stageId(), cap, advance);
        var result = CultivationService.replaceProfile(player,
                AdvancementProfileTransition.restorationReplacement(profile, context));
        var restored = MeditationStatus.idle(result.success() ? MeditationStopReason.ADVANCEMENT_COMPLETED
                : MeditationStopReason.ADVANCEMENT_INVALIDATED);
        if (result.success()) player.sendSystemMessage(Component.literal("已恢复这个小境界，沿用原有突破品级。"));
        notifyStatus(player, restored);
        return restored;
    }

    public static MeditationStatus requestFoundationAdvancement(ServerPlayer player,int pillQuality) {
        Objects.requireNonNull(player, "player");
        if (SpiritTrial.source(CultivationService.getProfile(player))) {
            player.displayClientMessage(Component.literal("请在内视中选择化神渡劫路线。引劫前需要完整元婴。"), true);
            return status(player);
        }
        if (NascentTrial.source(CultivationService.getProfile(player))) {
            player.displayClientMessage(Component.literal("在内视中选择服丹、炼灵物或斩心魔结婴。"), true);
            return status(player);
        }
        if (com.example.yuanxian.cultivation.CultivationRecovery.canRestore(player.registryAccess(), CultivationService.getProfile(player))) {
            player.displayClientMessage(Component.translatable("message.yuanxian.alchemy.stage_pill_restore",
                    Component.keybind("key.yuanxian.start_advancement")), true);
            return status(player);
        }
        if (com.example.yuanxian.cultivation.tribulation.TribulationManager.source(CultivationService.getProfile(player))) {
            if (pillQuality == 0) player.displayClientMessage(Component.literal("请按 H，在内视页选择金丹品质并引劫。"),false);
            return status(player);
        }
        MeditationSession existing = SESSIONS.get(player.getUUID());
        if (existing != null) {
            return duplicateStatus(player, existing);
        }

        MeditationStopReason rejection = eligibilityFailure(player);
        CultivationProfile profile = CultivationService.getProfile(player);
        ResolvedStage resolved = null;
        AdvancementDefinition definition = null;
        long cap = 0;
        if (rejection == MeditationStopReason.NONE) {
            resolved = resolveCurrentStage(player, profile).orElse(null);
            if (resolved == null
                    || resolved.stage().cultivationCap().isEmpty()
                    || resolved.stage().advancement().isEmpty()) {
                rejection = MeditationStopReason.ADVANCEMENT_UNAVAILABLE;
            } else {
                cap = resolved.stage().cultivationCap().orElseThrow();
                definition = resolved.stage().advancement().orElseThrow();
            }
        }
        if (rejection == MeditationStopReason.NONE && definition.breakthroughPill().isPresent()) {
            showRequiredPill(player, definition);
            return status(player);
        }
        if (rejection == MeditationStopReason.NONE && !targetExists(player, definition)) {
            rejection = MeditationStopReason.ADVANCEMENT_TARGET_UNAVAILABLE;
        }
        if (rejection == MeditationStopReason.NONE && profile.cultivationProgress() < cap) {
            rejection = MeditationStopReason.ADVANCEMENT_PROGRESS_REQUIRED;
        }
        if (rejection == MeditationStopReason.NONE
                && profile.stability() < definition.requiredStability()) {
            rejection = MeditationStopReason.ADVANCEMENT_STABILITY_REQUIRED;
        }
        if (rejection != MeditationStopReason.NONE) {
            return reject(player, rejection);
        }

        boolean foundation=com.example.yuanxian.alchemy.FoundationRules.get().source(profile);
        if(foundation && (pillQuality<1 || pillQuality>3)) {
            return reject(player,MeditationStopReason.FOUNDATION_PILL_REQUIRED);
        }
        if(!foundation && pillQuality!=0)return reject(player,MeditationStopReason.ADVANCEMENT_UNAVAILABLE);
        AdvancementContext context = new AdvancementContext(
                profile.realmId(), profile.stageId(), cap, definition);
        if (definition.automaticFrom(profile.realmId(), profile.stageId())) {
            if (!AdvancementProfileTransition.full(profile, context, resolved.stage().stabilityCap().orElseThrow()))
                return reject(player, MeditationStopReason.ADVANCEMENT_STABILITY_REQUIRED);
            var replacement = AdvancementProfileTransition.successReplacement(profile, context);
            var status = MeditationStatus.idle(commitOrdinaryStage(player, replacement));
            notifyStatus(player, status);
            return status;
        }
        MeditationSession session = MeditationSession.advancement(
                context,
                player.getX(),
                player.getY(),
                player.getZ(),
                player.level().dimension());
        if(foundation){session.foundationQuality=pillQuality;session.foundationSuccess=com.example.yuanxian.alchemy.FoundationRules.get().succeeds(pillQuality,player.getRandom().nextInt(100));}
        return begin(player, session, MeditationStopReason.ADVANCEMENT_ACCEPTED);
    }

    /** Shared by the start and finish of the ordinary item-use cycle. Never starts a session. */
    static Optional<AdvancementContext> checkStagePill(ServerPlayer player, ItemStack stack) {
        if (active(player)) {
            player.displayClientMessage(Component.translatable("message.yuanxian.alchemy.stage_pill_busy"), true);
            return Optional.empty();
        }
        CultivationProfile profile = CultivationService.getProfile(player);
        if (CultivationRecovery.canRestore(player.registryAccess(), profile)) {
            player.displayClientMessage(Component.translatable("message.yuanxian.alchemy.stage_pill_restore",
                    Component.keybind("key.yuanxian.start_advancement")), true);
            return Optional.empty();
        }
        MeditationStopReason rejection = eligibilityFailure(player);
        if (rejection != MeditationStopReason.NONE) {
            reject(player, rejection);
            return Optional.empty();
        }

        var resolved = resolveCurrentStage(player, profile).orElse(null);
        if (resolved == null || resolved.stage().cultivationCap().isEmpty()
                || resolved.stage().advancement().isEmpty()) {
            reject(player, MeditationStopReason.ADVANCEMENT_UNAVAILABLE);
            return Optional.empty();
        }
        var definition = resolved.stage().advancement().orElseThrow();
        if (stack.isEmpty() || !(stack.getItem() instanceof StageBreakthroughPillItem)
                || !definition.acceptsBreakthroughPill(BuiltInRegistries.ITEM.getKey(stack.getItem()), PillQuality.get(stack))) {
            player.displayClientMessage(Component.translatable("message.yuanxian.alchemy.stage_pill_inapplicable"), true);
            return Optional.empty();
        }
        var context = new AdvancementContext(profile.realmId(), profile.stageId(),
                resolved.stage().cultivationCap().orElseThrow(), definition);
        rejection = finalAdvancementFailure(player, profile, context);
        if (rejection != MeditationStopReason.NONE) {
            reject(player, rejection);
            return Optional.empty();
        }
        return Optional.of(context);
    }

    static void finishStagePill(ServerPlayer player, ItemStack stack, AdvancementContext expected) {
        var checked = checkStagePill(player, stack);
        if (checked.isEmpty()) return;
        var context = checked.orElseThrow();
        if (!context.equals(expected)) {
            reject(player, MeditationStopReason.ADVANCEMENT_INVALIDATED);
            return;
        }
        var session = MeditationSession.advancement(context, player.getX(), player.getY(), player.getZ(),
                player.level().dimension());
        session.stageDose = new MeditationSession.StageDose(context.definition().breakthroughPill().orElseThrow(),
                PillQuality.get(stack));
        // Validation, debit and publication run together on the server thread.
        begin(player, session, MeditationStopReason.ADVANCEMENT_ACCEPTED);
        stack.shrink(1);
    }

    public static boolean stagePillAdvancing(ServerPlayer player) {
        var session = SESSIONS.get(player.getUUID());
        return session != null && session.stageDose != null && session.state().advancing();
    }

    public static boolean requestStop(ServerPlayer player, MeditationStopReason reason) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(reason, "reason");
        if (NascentTrial.interrupt(player, reason) || SpiritTrial.interrupt(player, reason)) return true;
        if (reason == MeditationStopReason.REQUESTED
                && com.example.yuanxian.cultivation.tribulation.TribulationManager.cancelPreparation(player)) return true;
        MeditationSession removed = SESSIONS.remove(player.getUUID());
        if (removed == null) {
            return false;
        }
        applyInterruptionPenalty(player, removed, reason);
        notifyStatus(player, MeditationStatus.idle(reason));
        return true;
    }

    public static void cancelAllAdministrative(
            MinecraftServer server, MeditationStopReason reason) {
        Objects.requireNonNull(server, "server");
        Objects.requireNonNull(reason, "reason");
        if (PENALIZED_INTERRUPTION_REASONS.contains(reason)) {
            throw new IllegalArgumentException(
                    "Administrative session teardown cannot use a penalized reason: " + reason);
        }
        for (UUID playerId : SESSIONS.keySet().toArray(UUID[]::new)) {
            ServerPlayer player = server.getPlayerList().getPlayer(playerId);
            if (player == null) {
                SESSIONS.remove(playerId);
            } else {
                requestStop(player, reason);
            }
        }
    }

    public static MeditationStatus status(ServerPlayer player) {
        return NascentTrial.sittingStatus(player).or(() -> SpiritTrial.sittingStatus(player))
                .orElseGet(() -> status(player.getUUID()));
    }

    public static boolean recoveryDue(ServerPlayer player, int delay, int interval) {
        var session = SESSIONS.get(player.getUUID());
        return session != null && session.recoveryDue(delay, interval) && status(player).state().meditating();
    }

    public static MeditationStatus status(UUID playerId) {
        MeditationSession session = SESSIONS.get(Objects.requireNonNull(playerId, "playerId"));
        return session == null
                ? MeditationStatus.idle(MeditationStopReason.NONE)
                : session.status(MeditationStopReason.NONE);
    }

    public static void tick(MinecraftServer server) {
        Objects.requireNonNull(server, "server");
        serverTick = CultivationTimeMath.saturatingAdd(serverTick, 1);
        for (UUID playerId : SESSIONS.keySet().toArray(UUID[]::new)) {
            ServerPlayer player = server.getPlayerList().getPlayer(playerId);
            if (player == null) {
                SESSIONS.remove(playerId);
                continue;
            }
            MeditationSession session = SESSIONS.get(playerId);
            MeditationStopReason interruption = continuingFailure(player, session);
            if (interruption != MeditationStopReason.NONE) {
                requestStop(player, interruption);
                continue;
            }
            if (player.swinging) {
                requestStop(player, MeditationStopReason.ATTACKED);
                continue;
            }
            if (session.state().preparing()) {
                if (session.advancePreparation()) {
                    notifyStatus(player, session.status(MeditationStopReason.PREPARATION_COMPLETE));
                }
            } else if (session.state().meditating()) {
                if (session.advanceMeditationTick()) {
                    if (session.studying()) {
                        settleStudy(player, session);
                    } else if (session.practiceTarget().isPresent()) {
                        settlePractice(player, session);
                    } else {
                        settleMeditation(player, session);
                    }
                }
            } else if (session.state().advancing()) {
                if (session.advanceAdvancementTick()) {
                    completeAdvancement(player, session);
                } else if (session.shouldReportAdvancementProgress()) {
                    notifyStatus(player, session.status(MeditationStopReason.NONE));
                }
            }
        }
        LAST_POSITIVE_DAMAGE_TICK.entrySet().removeIf(entry ->
                serverTick - entry.getValue() >= RECENT_DAMAGE_TICKS);
    }

    public static void recordPositiveDamage(ServerPlayer player) {
        Objects.requireNonNull(player, "player");
        LAST_POSITIVE_DAMAGE_TICK.put(player.getUUID(), serverTick);
        requestStop(player, MeditationStopReason.DAMAGED);
    }

    public static void onPlayerLoggedOut(ServerPlayer player) {
        requestStop(player, MeditationStopReason.LOGGED_OUT);
    }

    public static void onServerStarted() {
        SESSIONS.clear();
        LAST_POSITIVE_DAMAGE_TICK.clear();
        SETTLEMENTS_IN_PROGRESS.clear();
        serverTick = 0;
    }

    public static void onServerStopping(MinecraftServer server) {
        cancelAllAdministrative(server, MeditationStopReason.SERVER_STOPPING);
        SESSIONS.clear();
        LAST_POSITIVE_DAMAGE_TICK.clear();
        SETTLEMENTS_IN_PROGRESS.clear();
        serverTick = 0;
    }

    public static void installStatusListener(BiConsumer<ServerPlayer, MeditationStatus> listener) {
        statusListener = Objects.requireNonNull(listener, "listener");
    }

    public static void clearStatusListener() {
        statusListener = (player, status) -> {
        };
    }

    public static void notifyStatus(ServerPlayer player) {
        Objects.requireNonNull(player, "player");
        notifyStatus(player, status(player));
    }

    private static MeditationStatus duplicateStatus(
            ServerPlayer player, MeditationSession existing) {
        MeditationStatus duplicate = existing.status(MeditationStopReason.DUPLICATE_START);
        if (existing.allowDuplicateFeedback(serverTick)) {
            notifyStatus(player, duplicate);
        }
        return duplicate;
    }

    private static MeditationStatus reject(ServerPlayer player, MeditationStopReason reason) {
        MeditationStatus status = MeditationStatus.idle(reason);
        notifyStatus(player, status);
        return status;
    }

    private static void settleMeditation(ServerPlayer player, MeditationSession session) {
        UUID playerId = player.getUUID();
        if (!beginSettlement(playerId)) {
            LOGGER.error("Reentrant cultivation settlement rejected for {}",
                    player.getGameProfile().getName());
            return;
        }
        try {
            settleMeditationGuarded(player, session);
        } finally {
            endSettlement(playerId);
        }
    }

    static boolean beginSettlement(UUID playerId) {
        return SETTLEMENTS_IN_PROGRESS.add(Objects.requireNonNull(playerId, "playerId"));
    }

    static void endSettlement(UUID playerId) {
        SETTLEMENTS_IN_PROGRESS.remove(Objects.requireNonNull(playerId, "playerId"));
    }

    private static void settleMeditationGuarded(ServerPlayer player, MeditationSession session) {
        CultivationProfile current = CultivationService.getProfile(player);
        if (session.mode() == MeditationMode.REFORM) {
            settleReformation(player, current);
            return;
        }
        ResolvedStage resolved = resolveCurrentStage(player, current).orElse(null);
        if (resolved == null || resolved.stage().stabilityCap().isEmpty()) {
            requestStop(player, MeditationStopReason.STAGE_NOT_CULTIVATABLE);
            return;
        }

        BasicBreathingSettlement.Accrual accrual;
        long cap = resolved.stage().cultivationCap().orElse(0L);
        int spiritStoneCost = 0;
        boolean spiritStonesAvailable = false;
        if (session.mode() == MeditationMode.SPIRIT && current.cultivationProgress() < cap) {
            spiritStoneCost = resolved.stage().spiritStoneCost().orElse(0);
            if (spiritStoneCost <= 0) {
                requestStop(player, MeditationStopReason.SETTLEMENT_FAILED);
                return;
            }
            spiritStonesAvailable = InventoryBatchRemoval.has(
                    player, SpiritStoneTags.LOW_GRADE_SPIRIT_STONE, spiritStoneCost);
        }

        BasicBreathingSettlement.Plan basePlan;
        try {
            accrual = BasicBreathingSettlement.accrue(
                    session.settlementRemainders(),
                    BasicBreathingSettlement.SETTLEMENT_INTERVAL_TICKS,
                    CultivationServerConfig.scale().ticksPerYear());
            var heart = HeartTechniques.spirit(player.registryAccess(), current).orElse(null);
            int normal = heart == null ? 0 : heart.cultivation() + HeartTechniques.growth(current, Effect.FLAT_NORMAL);
            int stone = heart == null ? 0 : heart.cultivation() + heart.stoneExtra() + HeartTechniques.growth(current, Effect.FLAT_STONE);
            basePlan = cap == 0
                    ? BasicBreathingSettlement.consolidate(current, resolved.stage().stabilityCap().orElseThrow(), accrual, 1.0)
                    : BasicBreathingSettlement.plan(
                    current,
                    cap,
                    session.mode(),
                    accrual,
                    spiritStonesAvailable,
                    progressFactorBasisPoints(player, current),
                    1.0, normal, stone);
            basePlan = new BasicBreathingSettlement.Plan(com.example.yuanxian.cultivation.fate.SchoolInsightRuntime.boost(player,current,
                    com.example.yuanxian.cultivation.growth.TechniqueGrowth.meditationMastery(
                    com.example.yuanxian.cultivation.growth.TechniqueGrowthRules.bundled(), current, basePlan.replacement(),
                    accrual.masteryDue(), com.example.yuanxian.cultivation.growth.TechniqueGrowthRuntime.lookup(player))),
                    basePlan.consumeSpiritStones(), basePlan.downgradeToNormal(), basePlan.progressApplied(), basePlan.stabilityApplied());
        } catch (IllegalArgumentException | ArithmeticException exception) {
            LOGGER.warn("Cultivation settlement validation failed for {}",
                    player.getGameProfile().getName(), exception);
            requestStop(player, MeditationStopReason.SETTLEMENT_FAILED);
            return;
        }

        var gathering = com.example.yuanxian.gathering.GatheringRuntime.prepare(player, basePlan, cap);
        final BasicBreathingSettlement.Plan plan = gathering.plan();
        try {
            if (plan.consumeSpiritStones()) {
                int requiredSpiritStoneCost = spiritStoneCost;
                CultivationService.Result[] serviceResult = new CultivationService.Result[1];
                InventoryBatchRemoval.TransactionResult<InventoryBatchRemoval.Removal> transaction =
                        InventoryBatchRemoval.transact(
                                () -> InventoryBatchRemoval.remove(
                                        player,
                                        SpiritStoneTags.LOW_GRADE_SPIRIT_STONE,
                                        requiredSpiritStoneCost),
                                removed -> InventoryBatchRemoval.restore(player, removed),
                                () -> {
                                    serviceResult[0] = CultivationService.replaceProfile(
                                            player, plan.replacement());
                                    return serviceResult[0].success();
                                },
                                () -> CultivationService.getProfile(player).equals(plan.replacement()));
                if (!transaction.committed()) {
                    if (transaction.failure() != null) {
                        LOGGER.error(
                                transaction.state()
                                                == InventoryBatchRemoval.TransactionState.INSTALL_FAILED_AFTER_COMMIT
                                        ? "Cultivation settlement installed for {}, but later commit work threw"
                                        : "Cultivation settlement commit threw for {}",
                                player.getGameProfile().getName(),
                                transaction.failure());
                    } else if (serviceResult[0] != null) {
                        LOGGER.warn("Cultivation settlement commit failed for {}: {}",
                                player.getGameProfile().getName(), serviceResult[0].message());
                    }
                    requestStop(player, MeditationStopReason.SETTLEMENT_FAILED);
                    return;
                }
            } else if (plan.profileChangedFrom(current)) {
                CultivationService.Result result;
                try {
                    result = CultivationService.replaceProfile(player, plan.replacement());
                } catch (RuntimeException exception) {
                    LOGGER.error("Cultivation settlement commit threw for {}",
                            player.getGameProfile().getName(), exception);
                    requestStop(player, MeditationStopReason.SETTLEMENT_FAILED);
                    return;
                }
                if (!result.success()) {
                    LOGGER.warn("Cultivation settlement commit failed for {}: {}",
                            player.getGameProfile().getName(), result.message());
                    requestStop(player, MeditationStopReason.SETTLEMENT_FAILED);
                    return;
                }
            }

            session.settlementSucceeded(accrual.remainders());
            com.example.yuanxian.story.StoryRuntime.recordMeditationSettlement(player);
            com.example.yuanxian.story.capital.CapitalOpeningRuntime.recordMeditationSettlement(player);
            if (plan.downgradeToNormal()) {
                session.downgradeToNormal();
                notifyStatus(player, session.status(MeditationStopReason.SPIRIT_RESOURCES_EXHAUSTED));
            }
        } finally {
            // A notification failure after installation must not refund an earned array bonus.
            gathering.finish(CultivationService.getProfile(player).equals(plan.replacement()));
        }
        // 本批灵石、熟练度和聚灵阵余能都按原阶段结算，下一批再用新阶段。
        checkAdvancementAfterSettlement(player, session, current, resolved.stage());
    }

    private static void checkAdvancementAfterSettlement(ServerPlayer player, MeditationSession session,
            CultivationProfile before, RealmStageDefinition stage) {
        var profile = CultivationService.getProfile(player);
        if (SESSIONS.get(player.getUUID()) != session || !session.matchesSource(profile.realmId(), profile.stageId())) return;
        var next = AdvancementProfileTransition.automaticReplacement(player.registryAccess(), profile, stage);
        if (next.isPresent()) {
            var replacement = next.orElseThrow();
            var reason = commitOrdinaryStage(player, replacement);
            if (SESSIONS.get(player.getUUID()) != session) return;
            if (reason != MeditationStopReason.ADVANCEMENT_COMPLETED) {
                requestStop(player, reason);
                return;
            }
            session.continueAfterAdvancement(replacement);
            notifyStatus(player, session.status(reason));
            return;
        }

        if (!AdvancementProfileTransition.reachedManualGate(player.registryAccess(), before, profile, stage)) return;
        requestStop(player, MeditationStopReason.REQUESTED);
        var definition = stage.advancement().orElseThrow();
        boolean restoring = CultivationRecovery.canRestore(player.registryAccess(), profile);
        if (!restoring && definition.breakthroughPill().isPresent()) {
            showRequiredPill(player, definition);
        } else {
            player.displayClientMessage(Component.literal("按 ").append(Component.keybind("key.yuanxian.start_advancement"))
                    .append(restoring ? " 恢复原境界。" : " 选择突破方式。"), true);
        }
    }

    private static void showRequiredPill(ServerPlayer player, AdvancementDefinition definition) {
        var pill = BuiltInRegistries.ITEM.get(definition.breakthroughPill().orElseThrow());
        player.displayClientMessage(Component.translatable("message.yuanxian.alchemy.stage_pill_required",
                pill.getDescription()), true);
    }

    private static MeditationStopReason commitOrdinaryStage(ServerPlayer player, CultivationProfile replacement) {
        try {
            var result = CultivationService.replaceProfile(player, replacement);
            if (result.success()) return MeditationStopReason.ADVANCEMENT_COMPLETED;
            LOGGER.warn("Ordinary advancement commit failed for {}: {}", player.getGameProfile().getName(), result.message());
        } catch (RuntimeException exception) {
            LOGGER.error("Ordinary advancement commit threw for {}", player.getGameProfile().getName(), exception);
        }
        return MeditationStopReason.ADVANCEMENT_INVALIDATED;
    }

    private static void settleReformation(ServerPlayer player, CultivationProfile current) {
        if (!com.example.yuanxian.cultivation.CultivationRecovery.canReform(player.registryAccess(), current)) {
            requestStop(player, MeditationStopReason.PROFILE_INVALIDATED);
            return;
        }
        int target = com.example.yuanxian.cultivation.nascent.NascentRules.get().reformationTarget(current.memory());
        var heart = HeartTechniques.spirit(player.registryAccess(), current).orElse(null);
        long gain = Math.max(1, (long) current.spiritualAffinity() + (heart == null ? 0 : heart.cultivation()));
        long boosted = Math.round(gain * com.example.yuanxian.alchemy.MedicineRuntime.reformationMultiplier(player));
        int progress = (int) Math.min(target, current.memory().reformation() + boosted);
        var result = CultivationService.replaceProfile(player, current.withMemory(current.memory().reform(progress, target)));
        if (!result.success()) {
            requestStop(player, MeditationStopReason.SETTLEMENT_FAILED);
        } else if (result.profile().memory().intact()) {
            requestStop(player, MeditationStopReason.REQUESTED);
            player.sendSystemMessage(Component.literal("元婴已重新凝成，可以再护住一次境界和修为。"));
        } else if (current.memory().seedLost() && !result.profile().memory().seedLost()) {
            player.sendSystemMessage(Component.literal("新的婴种已成形，继续运功重凝元婴。"));
        }
    }

    private static void settleStudy(ServerPlayer player, MeditationSession session) {
        UUID playerId = player.getUUID();
        if (!beginSettlement(playerId)) {
            LOGGER.error("Reentrant study settlement rejected for {}",
                    player.getGameProfile().getName());
            return;
        }
        try {
            settleStudyGuarded(player, session);
        } finally {
            endSettlement(playerId);
        }
    }

    private static void settlePractice(ServerPlayer player, MeditationSession session) {
        var rules = TechniqueGrowthRules.bundled();
        if (!session.advancePracticeBatch(session.refining() ? session.refinementDuration : rules.practiceTicks())) {
            if (session.refining()) notifyStatus(player, session.status(MeditationStopReason.NONE));
            return;
        }
        UUID playerId = player.getUUID();
        if (!beginSettlement(playerId)) return;
        try {
            ResourceLocation id = session.practiceTarget().orElseThrow();
            if (!TechniqueGrowthRuntime.eligible(player, id)) {
                requestStop(player, MeditationStopReason.PRACTICE_UNAVAILABLE);
                return;
            }
            var before = CultivationService.getProfile(player);
            if (session.refining()) {
                var progress = before.learnedTechniques().get(id);
                var offer = TechniqueRefinement.offer(player.registryAccess(), before, id,
                        key -> AptitudeRuntime.score(player, key)).orElse(null);
                if (progress.revision() != session.refinementRevision || offer == null || !offer.ready()
                        || offer.price().ticks() != session.refinementDuration) {
                    requestStop(player, MeditationStopReason.PRACTICE_UNAVAILABLE);
                } else if (!InventoryBatchRemoval.payForProfile(player, offer.price().stones(),
                        before.withTechniqueProgress(id, progress.refine()))) {
                    requestStop(player, MeditationStopReason.PRACTICE_RESOURCES_EXHAUSTED);
                } else {
                    TechniqueGrowthRuntime.message(player, "功法升炼完成。");
                    requestStop(player, MeditationStopReason.PRACTICE_COMPLETE);
                }
                return;
            }
            var lookup = TechniqueGrowthRuntime.lookup(player);
            var plan = TechniqueGrowth.practice(rules, id, before, lookup,
                    SchoolInsightRuntime.bonus(player, lookup.apply(id), "school_mastery")).orElse(null);
            if (plan == null) { requestStop(player, MeditationStopReason.PRACTICE_COMPLETE); return; }
            if (!InventoryBatchRemoval.payForProfile(player, plan.stoneCost(), plan.replacement())) {
                requestStop(player, MeditationStopReason.PRACTICE_RESOURCES_EXHAUSTED);
                return;
            }
            LOGGER.info("TECHNIQUE_GROWTH player={} technique={} gained={} mastery={} stones={}", player.getGameProfile().getName(),
                    id, plan.gained(), plan.replacement().learnedTechniques().get(id).masteryPoints(), plan.stoneCost());
            if (TechniqueGrowth.mastered(TechniqueGrowth.definition(rules, id, lookup).orElseThrow(),
                    plan.replacement().learnedTechniques().get(id))) requestStop(player, MeditationStopReason.PRACTICE_COMPLETE);
        } finally { endSettlement(playerId); }
    }

    /** One study batch: the manual slot is re-read, profile changes go through CultivationService. */
    private static void settleStudyGuarded(ServerPlayer player, MeditationSession session) {
        var aptitudeDefinition = com.example.yuanxian.cultivation.data.ModCultivationRegistries.technique(player.registryAccess(), session.studyTarget().orElseThrow().techniqueId()).orElse(null);
        if (aptitudeDefinition != null && !com.example.yuanxian.aptitude.AptitudeLearning.accepts(player, aptitudeDefinition, false)) {
            requestStop(player, MeditationStopReason.STUDY_REQUIREMENTS); return;
        }

        MeditationSession.StudyTarget target = session.studyTarget().orElseThrow();
        Optional<Registry<TechniqueDefinition>> techniques =
                player.registryAccess().registry(ModCultivationRegistries.TECHNIQUES);
        if (techniques.isEmpty()) {
            requestStop(player, MeditationStopReason.SETTLEMENT_FAILED);
            return;
        }
        Function<ResourceLocation, TechniqueDefinition> lookup = techniques.get()::get;
        StudyStep.Result result;
        try {
            result = StudyStep.settle(
                    target.techniqueId(),
                    ManualStacks.slot(player.getInventory(), target.slot(), lookup),
                    CultivationService.getProfile(player),
                    lookup,
                    realmLookup(player),
                    elementLookup(player),
                    WorldSimRuntime.data().map(SimData::rules),
                    (int) Math.round(com.example.yuanxian.cultivation.fate.FateService.effect(player, "study") * 10000)
                            + com.example.yuanxian.cultivation.fate.SchoolInsightRuntime.bonus(player,aptitudeDefinition,"school_study"),
                    replacement -> CultivationService.replaceProfile(player, replacement).success());
        } catch (IllegalArgumentException | ArithmeticException exception) {
            LOGGER.warn("Study settlement validation failed for {}",
                    player.getGameProfile().getName(), exception);
            requestStop(player, MeditationStopReason.SETTLEMENT_FAILED);
            return;
        }
        TechniqueDefinition definition = lookup.apply(target.techniqueId());
        switch (result.outcome()) {
            case CONTINUE -> {
                session.updateStudyProgress(result.progress().orElseThrow());
                if (result.gatesPaid() > 0) {
                    StudyMessages.gatePassed(player, result.gatesPaid());
                }
                notifyStatus(player, session.status(MeditationStopReason.NONE));
            }
            case GATE_BLOCKED -> {
                session.updateStudyProgress(result.progress().orElseThrow());
                StudyMessages.gateBlocked(player, result.gateCost(), result.shortfall());
                requestStop(player, MeditationStopReason.STUDY_GATE);
            }
            case COMPLETE -> {
                if (definition != null) {
                    StudyMessages.completed(player, definition);
                }
                requestStop(player, MeditationStopReason.STUDY_COMPLETE);
            }
            case MANUAL_LOST -> requestStop(player, MeditationStopReason.MANUAL_LOST);
            case REQUIREMENTS -> requestStop(player, MeditationStopReason.STUDY_REQUIREMENTS);
            case COMMIT_FAILED -> {
                LOGGER.warn("Study settlement commit failed for {}", player.getGameProfile().getName());
                requestStop(player, MeditationStopReason.SETTLEMENT_FAILED);
            }
        }
    }

    /** The realm registry as a lookup; an absent registry resolves nothing. */
    public static Function<ResourceLocation, RealmDefinition> realmLookup(ServerPlayer player) {
        Optional<Registry<RealmDefinition>> realms =
                player.registryAccess().registry(ModCultivationRegistries.REALMS);
        return realms.<Function<ResourceLocation, RealmDefinition>>map(registry -> registry::get)
                .orElse(id -> null);
    }

    /** Whether a spiritual element is registered; an absent registry knows none. */
    public static Predicate<ResourceLocation> elementLookup(ServerPlayer player) {
        Optional<Registry<SpiritualElementDefinition>> elements =
                player.registryAccess().registry(ModCultivationRegistries.SPIRITUAL_ELEMENTS);
        return elements.<Predicate<ResourceLocation>>map(registry -> registry::containsKey)
                .orElse(id -> false);
    }

    private static void completeAdvancement(ServerPlayer player, MeditationSession session) {
        AdvancementContext context = session.advancementContext().orElseThrow();
        var profile = CultivationService.getProfile(player);
        if (SpiritTrial.source(profile)
                || com.example.yuanxian.cultivation.tribulation.TribulationManager.source(profile)) {
            requestStop(player, MeditationStopReason.ADVANCEMENT_INVALIDATED);
            return;
        }
        CultivationProfile current = CultivationService.getProfile(player);
        MeditationStopReason failure = finalAdvancementFailure(player, current, context);
        if (failure != MeditationStopReason.NONE) {
            requestStop(player, failure);
            return;
        }

        boolean failed=session.foundationQuality>0&&!session.foundationSuccess;
        CultivationProfile replacement = failed
                ? current.withStability(com.example.yuanxian.alchemy.FoundationRules.get().failedStability(current.stability()))
                : AdvancementProfileTransition.successReplacement(current, context);
        if(!failed && session.foundationQuality>0)replacement=replacement.withFoundationQuality(session.foundationQuality);
        SESSIONS.remove(player.getUUID());
        try {
            CultivationService.Result result = CultivationService.replaceProfile(player, replacement);
            if (!result.success()) {
                LOGGER.warn("Cultivation advancement commit failed for {}: {}",
                        player.getGameProfile().getName(), result.message());
                notifyStatus(player, MeditationStatus.idle(MeditationStopReason.ADVANCEMENT_INVALIDATED));
                return;
            }
        } catch (RuntimeException exception) {
            LOGGER.error("Cultivation advancement commit threw for {}",
                    player.getGameProfile().getName(), exception);
            notifyStatus(player, MeditationStatus.idle(MeditationStopReason.ADVANCEMENT_INVALIDATED));
            return;
        }
        if(failed)player.displayClientMessage(net.minecraft.network.chat.Component.literal("筑基失败：修为保留，稳定度减半。重新巩固后可再次服丹。"),false);
        notifyStatus(player, MeditationStatus.idle(failed?MeditationStopReason.FOUNDATION_FAILED:MeditationStopReason.ADVANCEMENT_COMPLETED));
    }

    private static MeditationStopReason finalAdvancementFailure(
            ServerPlayer player,
            CultivationProfile profile,
            AdvancementContext context) {
        if (!profile.realmId().equals(context.sourceRealm())
                || !profile.stageId().equals(context.sourceStage())) {
            return MeditationStopReason.ADVANCEMENT_INVALIDATED;
        }
        ResolvedStage resolved = resolveCurrentStage(player, profile).orElse(null);
        if (resolved == null
                || !resolved.stage().cultivationCap().equals(Optional.of(context.cultivationCap()))
                || !resolved.stage().advancement().equals(Optional.of(context.definition()))) {
            return MeditationStopReason.ADVANCEMENT_INVALIDATED;
        }
        if (!targetExists(player, context.definition())) {
            return MeditationStopReason.ADVANCEMENT_TARGET_UNAVAILABLE;
        }
        if (profile.cultivationProgress() < context.cultivationCap()) {
            return MeditationStopReason.ADVANCEMENT_PROGRESS_REQUIRED;
        }
        if (profile.stability() < context.definition().requiredStability()) {
            return MeditationStopReason.ADVANCEMENT_STABILITY_REQUIRED;
        }
        return MeditationStopReason.NONE;
    }

    private static void applyInterruptionPenalty(
            ServerPlayer player,
            MeditationSession session,
            MeditationStopReason reason) {
        AdvancementContext context = session.advancementContext().orElse(null);
        if (context == null
                || context.definition().kind() != AdvancementKind.BOTTLENECK
                || context.definition().interruptionStabilityLoss() == 0
                || !PENALIZED_INTERRUPTION_REASONS.contains(reason)) {
            return;
        }
        CultivationProfile current = CultivationService.getProfile(player);
        if (!current.realmId().equals(context.sourceRealm())
                || !current.stageId().equals(context.sourceStage())) {
            return;
        }
        CultivationProfile replacement = AdvancementProfileTransition
                .interruptionPenaltyReplacement(current, context);
        if (replacement.equals(current)) {
            return;
        }
        try {
            CultivationService.Result result = CultivationService.replaceProfile(
                    player, replacement);
            if (!result.success()) {
                LOGGER.warn("Cultivation advancement interruption penalty failed for {}: {}",
                        player.getGameProfile().getName(), result.message());
            }
        } catch (RuntimeException exception) {
            LOGGER.error("Cultivation advancement interruption penalty threw for {}",
                    player.getGameProfile().getName(), exception);
        }
    }

    private static Optional<ResolvedStage> resolveCurrentStage(
            ServerPlayer player, CultivationProfile profile) {
        Optional<Registry<RealmDefinition>> realms =
                player.registryAccess().registry(ModCultivationRegistries.REALMS);
        RealmDefinition realm = realms.map(registry -> registry.get(profile.realmId())).orElse(null);
        if (realm == null) {
            return Optional.empty();
        }
        return realm.stages().stream()
                .filter(stage -> stage.id().equals(profile.stageId()))
                .findFirst()
                .map(stage -> new ResolvedStage(realm, stage));
    }

    private static boolean targetExists(
            ServerPlayer player, AdvancementDefinition definition) {
        Optional<Registry<RealmDefinition>> realms =
                player.registryAccess().registry(ModCultivationRegistries.REALMS);
        RealmDefinition targetRealm = realms
                .map(registry -> registry.get(definition.targetRealm()))
                .orElse(null);
        return targetRealm != null && targetRealm.containsStage(definition.targetStage());
    }

    private static MeditationStopReason eligibilityFailure(ServerPlayer player) {
        if (NascentTrial.active(player)) return MeditationStopReason.ADVANCEMENT_UNAVAILABLE;
        if (com.example.yuanxian.cultivation.fate.PhoenixRuntime.active(player)) return MeditationStopReason.NOT_ALIVE;
        if (com.example.yuanxian.cultivation.tribulation.TribulationManager.isActive(player)
                || com.example.yuanxian.cultivation.tribulation.TribulationManager.recovering(player))
            return MeditationStopReason.ADVANCEMENT_UNAVAILABLE;
        if (!player.isAlive() || player.isRemoved()) {
            return MeditationStopReason.NOT_ALIVE;
        }
        if (!player.gameMode.isSurvival()) {
            return MeditationStopReason.INVALID_GAME_MODE;
        }
        CultivationProfile profile = CultivationService.getProfile(player);
        if (profile.spiritualRoot().isEmpty()) {
            return MeditationStopReason.NOT_AWAKENED;
        }
        if (!profile.learnedTechniques().containsKey(ModCultivationRegistries.BASIC_BREATHING_TECHNIQUE_ID)) {
            return MeditationStopReason.BASIC_BREATHING_REQUIRED;
        }
        if (!basicBreathingDefinitionEligible(player, profile)) {
            return MeditationStopReason.BASIC_BREATHING_UNAVAILABLE;
        }
        CultivationTimeStatus timeStatus = CultivationTimeRuntime.statusFor(player);
        if (!timeStatus.realmResolved()) {
            return MeditationStopReason.LIFESPAN_UNAVAILABLE;
        }
        if (timeStatus.exhausted()) {
            return MeditationStopReason.LIFESPAN_EXHAUSTED;
        }
        MeditationStopReason physicalFailure = physicalFailure(player);
        if (physicalFailure != MeditationStopReason.NONE) {
            return physicalFailure;
        }
        Long lastDamage = LAST_POSITIVE_DAMAGE_TICK.get(player.getUUID());
        if (lastDamage != null && serverTick - lastDamage < RECENT_DAMAGE_TICKS) {
            return MeditationStopReason.RECENT_DAMAGE;
        }
        return MeditationStopReason.NONE;
    }

    private static MeditationStopReason continuingFailure(
            ServerPlayer player, MeditationSession session) {
        if (!player.isAlive() || player.isRemoved()) {
            return MeditationStopReason.DIED;
        }
        if (!player.gameMode.isSurvival()) {
            return MeditationStopReason.GAME_MODE_CHANGED;
        }
        if (!session.dimension().equals(player.level().dimension())) {
            return MeditationStopReason.DIMENSION_CHANGED;
        }
        if (session.moved(player.getX(), player.getY(), player.getZ())) {
            return MeditationStopReason.MOVED;
        }
        CultivationProfile profile = CultivationService.getProfile(player);
        if (profile.spiritualRoot().isEmpty()) {
            return MeditationStopReason.NOT_AWAKENED;
        }
        if (!profile.learnedTechniques().containsKey(ModCultivationRegistries.BASIC_BREATHING_TECHNIQUE_ID)) {
            return MeditationStopReason.BASIC_BREATHING_REQUIRED;
        }
        if (!basicBreathingDefinitionEligible(player, profile)) {
            return MeditationStopReason.BASIC_BREATHING_UNAVAILABLE;
        }
        CultivationTimeStatus timeStatus = CultivationTimeRuntime.statusFor(player);
        if (!timeStatus.realmResolved()) {
            return MeditationStopReason.LIFESPAN_UNAVAILABLE;
        }
        if (timeStatus.exhausted()) {
            return MeditationStopReason.LIFESPAN_EXHAUSTED;
        }
        ResolvedStage resolved = resolveCurrentStage(player, profile).orElse(null);
        if (session.state().meditating()
                && !session.matchesSource(profile.realmId(), profile.stageId())) {
            return MeditationStopReason.PROFILE_INVALIDATED;
        }
        if (session.state().meditating()
                && !session.studying()
                && session.practiceTarget().isEmpty()
                && (resolved == null || resolved.stage().stabilityCap().isEmpty())) {
            return MeditationStopReason.STAGE_NOT_CULTIVATABLE;
        }
        if (session.practiceTarget().isPresent() && (!com.example.yuanxian.cultivation.growth.TechniqueGrowthRuntime.eligible(player,
                session.practiceTarget().get()) || player.containerMenu != player.inventoryMenu)) return MeditationStopReason.PRACTICE_UNAVAILABLE;
        if (session.state().advancing()) {
            AdvancementContext context = session.advancementContext().orElseThrow();
            if (!profile.realmId().equals(context.sourceRealm())
                    || !profile.stageId().equals(context.sourceStage())
                    || resolved == null
                    || !resolved.stage().cultivationCap().equals(Optional.of(context.cultivationCap()))
                    || !resolved.stage().advancement().equals(Optional.of(context.definition()))) {
                return MeditationStopReason.ADVANCEMENT_INVALIDATED;
            }
        }
        return physicalFailure(player);
    }

    /**
     * The progress factor of a settlement: the running core technique's factor times the master's
     * guidance ({@code WorldSimPlayers.masterGuidanceBasisPoints}, 10000 without a master), both in
     * basis points.
     */
    private static int progressFactorBasisPoints(ServerPlayer player, CultivationProfile profile) {
        boolean fixed = HeartTechniques.usesFixedSpirit(player.registryAccess(), profile);
        int core = fixed ? CoreTechniqueFactor.UNIT_BASIS_POINTS : coreTechniqueFactor(player, profile);
        int master = WorldSimPlayers.masterGuidanceBasisPoints(player);
        double fate = 1 + com.example.yuanxian.cultivation.fate.FateService.effect(player, "gain");
        double growth = fixed ? 1.0 : profile.activeCoreTechnique().map(id -> com.example.yuanxian.cultivation.growth.TechniqueGrowthRuntime.multiplier(
                player, id, com.example.yuanxian.cultivation.growth.TechniqueGrowthRules.Effect.CULTIVATION) / 10000.0).orElse(1.0);
        return (int) Math.min(Integer.MAX_VALUE,
                Math.round(core * (double) master / CoreTechniqueFactor.UNIT_BASIS_POINTS * fate * growth));
    }

    /** The running core technique's gain factor; rule numbers come only from the world-sim data. */
    private static int coreTechniqueFactor(ServerPlayer player, CultivationProfile profile) {
        Optional<Registry<TechniqueDefinition>> techniques =
                player.registryAccess().registry(ModCultivationRegistries.TECHNIQUES);
        if (techniques.isEmpty()) {
            return CoreTechniqueFactor.UNIT_BASIS_POINTS;
        }
        return CoreTechniqueFactor.progressBasisPoints(
                profile,
                techniques.get()::get,
                WorldSimRuntime.data().map(SimData::rules));
    }

    private static boolean basicBreathingDefinitionEligible(
            ServerPlayer player, CultivationProfile profile) {
        Optional<Registry<TechniqueDefinition>> techniques =
                player.registryAccess().registry(ModCultivationRegistries.TECHNIQUES);
        TechniqueDefinition definition = techniques
                .map(registry -> registry.get(ModCultivationRegistries.BASIC_BREATHING_TECHNIQUE_ID))
                .orElse(null);
        return definition != null
                && BasicBreathingEligibility.requirementsSatisfied(
                player.registryAccess(), profile, definition);
    }

    private static MeditationStopReason physicalFailure(ServerPlayer player) {
        if (!player.onGround()) {
            return MeditationStopReason.NOT_ON_GROUND;
        }
        if (player.isPassenger()) {
            return MeditationStopReason.MOUNTED;
        }
        if (player.isSwimming()) {
            return MeditationStopReason.SWIMMING;
        }
        if (player.isFallFlying() || player.getAbilities().flying) {
            return MeditationStopReason.FLYING;
        }
        if (player.isSleeping()) {
            return MeditationStopReason.SLEEPING;
        }
        if (player.isUsingItem()) {
            return MeditationStopReason.USING_ITEM;
        }
        return MeditationStopReason.NONE;
    }

    private static void notifyStatus(ServerPlayer player, MeditationStatus status) {
        try {
            statusListener.accept(player, status);
        } catch (RuntimeException exception) {
            LOGGER.error("Meditation status listener failed for {}",
                    player.getGameProfile().getName(), exception);
        }
    }

    private record ResolvedStage(RealmDefinition realm, RealmStageDefinition stage) {
    }

}
