package com.example.yuanxian.combat.runtime;

import com.example.yuanxian.combat.CombatService;
import com.example.yuanxian.combat.DodgeDirection;
import com.example.yuanxian.combat.SkillBindings;
import com.example.yuanxian.combat.art.LockedSwordDefinition;
import com.example.yuanxian.combat.foundation.ControlService;
import com.example.yuanxian.combat.network.CombatDodgeStartPayload;
import com.example.yuanxian.combat.network.DefenseState;
import com.example.yuanxian.combat.session.AscendantFields;
import com.example.yuanxian.combat.session.CombatSessionManager.DodgeTiming;
import com.example.yuanxian.combat.session.CombatSessionManager;
import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.data.TechniqueCategory;
import com.example.yuanxian.cultivation.data.TechniqueDefinition;
import com.example.yuanxian.cultivation.data.TechniqueEffects;
import com.example.yuanxian.cultivation.fate.FateActors;
import com.example.yuanxian.cultivation.fate.FateService;
import com.example.yuanxian.cultivation.fate.PhoenixRuntime;
import com.example.yuanxian.cultivation.fate.SwordHeartRuntime;
import com.example.yuanxian.cultivation.fate.WindStepRuntime;
import com.example.yuanxian.cultivation.growth.TechniqueCombatGrowth;
import com.example.yuanxian.cultivation.meditation.MeditationManager;
import com.example.yuanxian.cultivation.technique.HeartTraitRuntime;
import com.example.yuanxian.entity.npc.NpcEntity;
import com.example.yuanxian.entity.undead.UndeadArrowEntity;
import com.example.yuanxian.equipment.immortal.ArmorSetCombat;
import com.example.yuanxian.quickuse.QuickUseRuntime;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ShulkerBullet;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** 服务器统一处理按键和修士意图、出招暂停、位移、空闪次数与完美闪避。 */
public final class CombatDodgeService {
    private static final Logger LOGGER = LoggerFactory.getLogger(CombatDodgeService.class);

    /** Ground needed within this depth below the destination, like an action step. */
    static final double SUPPORT_DEPTH = 1.0;
    /** The presentation lasts at least this long even with a short (or no) invulnerable window. */
    static final int MINIMUM_DURATION_TICKS = 6;

    private static final Map<UUID, DodgeState> STATES = new HashMap<>();

    private CombatDodgeService() {
    }

    /** Why a dodge intent was refused; the names are the {@code reason=} values of the log line. */
    public enum Rejection {
        STATE,
        MODE,
        AIRBORNE,
        NO_TECHNIQUE,
        COOLDOWN,
        TIMING,
        BLOCKED,
        NO_POWER
    }

    /** The movement technique a dodge uses. */
    public record Choice(ResourceLocation id, int grade, TechniqueEffects.Movement movement) {
        public Choice {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(movement, "movement");
        }
    }

    private static final Map<UUID, Pending> PENDING = new HashMap<>();
    private static final Map<UUID, Long> HURT_AT = new HashMap<>();
    private static final Map<UUID, Long> HELD_UNTIL = new HashMap<>();
    private record Pending(long revision, ResourceLocation technique, DodgeDirection direction) {}

    public static void cancelPending(UUID actor) {
        PENDING.remove(actor);
    }

    /** 本次闪身的判定影只参与相交测试，不生成可被锁定、挡箭或承伤的实体。 */
    static final class DodgeState {
        final long startTick;
        long invulnerableUntil;
        final long presentationEnd;
        long readyTick;
        final ResourceLocation techniqueId;
        AABB shadow;
        boolean airborne, continuing, perfect, phase;
        UUID echoSource;
        long echoUntil;
        int echoes;

        DodgeState(long start, long end, long presentationEnd, long ready, ResourceLocation id) {
            this.startTick = start;
            this.invulnerableUntil = end;
            this.presentationEnd = presentationEnd;
            this.readyTick = ready;
            this.techniqueId = id;
        }

        boolean expired(long now) {
            return now >= windowEnd(invulnerableUntil, LockedSwordDefinition.defence().tailTicks())
                    && now >= presentationEnd && now >= readyTick && now >= echoUntil;
        }

        boolean perfectWindow(long now) {
            return !perfect && !phase && now >= startTick && now < invulnerableUntil
                    && now - startTick < DefenseRules.get().perfectTicks();
        }
    }

    static final double GROUND_PRESS = -0.1;

    public static boolean handleIntent(ServerPlayer actor, DodgeDirection direction) {
        return handleIntent(actor, direction, null);
    }

    public static boolean handleIntent(LivingEntity actor, DodgeDirection direction, ResourceLocation requested) {
        long now = actor.level().getGameTime();
        if (!(actor instanceof ServerPlayer || actor instanceof NpcEntity && FateService.state(actor).confirmed())) return false;
        boolean sky = AirMovement.usesReserve(actor);
        if (AirMovement.busy(actor) || sky && !AirMovement.canDash(actor)) return reject(actor, now, Rejection.AIRBORNE);
        boolean grounded = !sky && WindStepRuntime.grounded(actor);
        var precondition = preconditionFailure(actor.isAlive() && !actor.isRemoved(),
                PhoenixRuntime.active(actor)
                        || actor.isSpectator() || actor.isSleeping() || actor.isUsingItem() || actor.isPassenger()
                        || actor instanceof ServerPlayer player && MeditationManager.status(player).state().active()
                        || ControlService.isRooted(actor) || isDodging(actor),
                CombatCaster.active(actor), grounded || sky || !FateService.state(actor).windStep().airSpent());
        if (precondition.isPresent()) return reject(actor, now, precondition.get());

        Choice choice = actor instanceof ServerPlayer player
                ? currentChoice(player).orElse(null) : currentChoice(actor, requested).orElse(null);
        if (choice == null || requested != null && !choice.id().equals(requested))
            return reject(actor, now, Rejection.NO_TECHNIQUE);
        var id = choice.id();
        var timing = CombatSessionManager.dodgeTiming(actor);
        boolean rescue = rescueReady(actor, id) && (!WindStepRuntime.cooldownReady(actor) || CombatReactionService.isStunned(actor));
        if (!rescue && CombatReactionService.isStaggered(actor)) return reject(actor, now, Rejection.STATE);
        if (!rescue && !WindStepRuntime.cooldownReady(actor) && (grounded || sky || !WindStepRuntime.airChargeAvailable(actor)))
            return reject(actor, now, Rejection.COOLDOWN);
        if (timing == DodgeTiming.WAIT_FOR_STRIKE) {
            PENDING.putIfAbsent(actor.getUUID(), new Pending(CombatSessionManager.currentRevision(actor.getUUID()), id, direction));
            return true;
        }

        var movement = TechniqueCombatGrowth.of(actor, id).dodge(choice.movement());
        var rules = DefenseRules.get();
        int rescueCost = rescue ? rules.specials().get(id.getPath()).cost() : 0;
        if (CombatCaster.power(actor) < rescueCost + (grounded ? 0 : movement.qiCost()))
            return reject(actor, now, Rejection.NO_POWER);
        float yaw = Mth.wrapDegrees(direction.worldYaw(actor.getYRot()));
        var step = sky ? AirMovement.plan((ServerPlayer) actor, direction) : null;
        Vec3 forward = sky ? step.direction() : forward(yaw);
        double requestedDistance = timing == DodgeTiming.PAUSE ? rules.combatDistance() : movement.dashDistance();
        if (grounded && timing != DodgeTiming.PAUSE && actor instanceof ServerPlayer player)
            requestedDistance = ArmorSetCombat.dodgeDistance(player, requestedDistance);
        // Only the server AI can request a stationary protection window. Player NONE stays a back step.
        boolean stationary = actor instanceof NpcEntity && grounded && direction == DodgeDirection.NONE;
        double distance = stationary ? 0 : sky ? step.distance()
                : grounded ? CombatStepService.supportedGroundDistance(actor, forward, requestedDistance, SUPPORT_DEPTH)
                : CombatStepService.safeAirDistance(actor, forward, requestedDistance);
        if (sky && distance <= 0) return reject(actor, now, Rejection.BLOCKED);
        if (actor instanceof NpcEntity npc && !npc.tactics().dodgeFits(forward, distance, grounded))
            return reject(actor, now, Rejection.BLOCKED);
        var origin = actor.position();
        var shadow = actor.getBoundingBox();
        if (!grounded) {
            var failure = commitAirDodge(
                    () -> movement.qiCost() == 0 || CombatCaster.spend(actor, movement.qiCost()),
                    () -> !rescue || DefenseRules.trigger(actor, id),
                    () -> CombatCaster.recover(actor, movement.qiCost()),
                    () -> {
                        CombatSessionManager.startDodge(actor, timing);
                        if (rescue) CombatReactionService.cleanse(actor);
                        if (sky) AirMovement.startDash((ServerPlayer) actor, step);
                        else teleportAirborne(actor, origin.add(forward.scale(distance)));
                    });
            if (failure.isPresent()) return reject(actor, now, failure.get());
        } else {
            if (rescue && !DefenseRules.trigger(actor, id)) return reject(actor, now, Rejection.NO_POWER);
            CombatSessionManager.startDodge(actor, timing);
            if (rescue) CombatReactionService.cleanse(actor);
            double speed = CombatStepService.impulseForDistance(distance);
            actor.setDeltaMovement(forward.x * speed, GROUND_PRESS, forward.z * speed);
            if (actor instanceof ServerPlayer player) ArmorSetCombat.groundDodge(player, direction, origin);
        }
        if (actor instanceof ServerPlayer player) QuickUseRuntime.interrupt(player);
        if (actor instanceof NpcEntity npc) {
            npc.getNavigation().stop();
            npc.tactics().dodged(direction);
        }
        actor.hurtMarked = true;
        actor.setSprinting(false);
        int protection = movement.invulnerableTicks();
        int duration = durationTicks(protection);
        int cooldown = rescue ? 0 : actor instanceof ServerPlayer player
                ? com.example.yuanxian.tempering.BodyTempering.of(player).dodgeCooldown(movement.cooldownTicks()) : movement.cooldownTicks();
        WindStepRuntime.onSuccessfulDodge(actor, !grounded, cooldown);
        if (rescue) {
            HURT_AT.remove(actor.getUUID());
            WindStepRuntime.shortenCooldown(actor, now);
        }
        var state = new DodgeState(now, windowEnd(now, protection), windowEnd(now, duration), windowEnd(now, cooldown), id);
        state.shadow = shadow;
        state.airborne = !grounded;
        state.continuing = timing == DodgeTiming.PAUSE;
        var previous = STATES.put(actor.getUUID(), state);
        // 踏风步能在照影的追击窗口内再闪；保留已经付费、尚未避完的次数。
        if (previous != null && previous.echoes > 0 && previous.echoUntil > now) {
            state.echoSource = previous.echoSource;
            state.echoUntil = previous.echoUntil;
            state.echoes = previous.echoes;
        }
        PENDING.remove(actor.getUUID());
        if (actor instanceof NpcEntity && id.getPath().equals("taixu_shen"))
            HELD_UNTIL.put(actor.getUUID(), state.invulnerableUntil + rules.phaseTicks());
        CombatGuardService.suspend(actor);
        DefenseRules.award(actor, id);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(actor, new CombatDodgeStartPayload(
                actor.getId(), Math.max(0, now), yaw, (float) distance, protection, duration, cooldown, id));
        CombatFeedbackService.dodge(actor, forward);
        com.example.yuanxian.cultivation.fate.SpearFates.dodge(actor, direction, origin, forward, distance, duration);
        if (actor instanceof ServerPlayer)
            LOGGER.info(startedLine(CombatCaster.name(actor), now, id, direction, yaw, distance, protection, cooldown));
        return true;
    }

    public static void hurt(LivingEntity actor) {
        if (CombatCaster.active(actor)) HURT_AT.put(actor.getUUID(), actor.level().getGameTime());
    }

    public static boolean rescueReady(LivingEntity actor, ResourceLocation id) {
        if (!id.getPath().equals("jinghong_bu")) return false;
        Long last = HURT_AT.get(actor.getUUID());
        return last != null && actor.level().getGameTime() - last < DefenseRules.get().rescueTicks()
                && DefenseRules.remaining(actor, id) == 0;
    }

    public static void hold(ServerPlayer actor, boolean held) {
        if (held && CombatCaster.active(actor))
            HELD_UNTIL.put(actor.getUUID(), actor.level().getGameTime() + CombatGuardService.INPUT_LEASE);
        else {
            HELD_UNTIL.remove(actor.getUUID());
            var state = STATES.get(actor.getUUID());
            if (state != null && state.phase) endPhase(actor, state);
        }
    }

    private static void endPhase(LivingEntity actor, DodgeState state) {
        state.phase = false;
        state.invulnerableUntil = actor.level().getGameTime();
        CombatFeedbackService.posture(actor, state.techniqueId, DefenseState.Pose.RETURN);
    }

    public static void tick(MinecraftServer server) {
        long now = server.overworld().getGameTime();
        // ServerTick.Pre 在世界时间推进前调用；下一刻的攻击应直接进入虚化或恢复护身。
        long entering = now + 1;
        DefenseRules.prune(now);
        HURT_AT.values().removeIf(t -> now - t >= DefenseRules.get().rescueTicks());
        HELD_UNTIL.values().removeIf(t -> t <= now);
        for (var request : List.copyOf(PENDING.entrySet())) {
            var id = request.getKey();
            var actor = FateActors.find(server, id);
            var queued = request.getValue();
            if (actor == null || !CombatCaster.active(actor) || CombatSessionManager.currentRevision(id) != queued.revision()) {
                PENDING.remove(id);
            } else if (CombatSessionManager.dodgeTiming(actor) != DodgeTiming.WAIT_FOR_STRIKE) {
                PENDING.remove(id);
                handleIntent(actor, queued.direction(), queued.technique());
            }
        }
        for (var entry : List.copyOf(STATES.entrySet())) {
            UUID id = entry.getKey();
            var state = entry.getValue();
            LivingEntity actor = FateActors.find(server, id);
            if (actor == null || !CombatCaster.active(actor) || state.expired(now)) {
                STATES.remove(id);
                continue;
            }
            if (!state.perfectWindow(now)) state.shadow = null;
            if (!state.techniqueId.getPath().equals("taixu_shen")) continue;
            boolean held = HELD_UNTIL.containsKey(id);
            if (state.phase) {
                if (!held || entering >= state.invulnerableUntil) endPhase(actor, state);
                if (now < state.invulnerableUntil) {
                    if (actor.isUsingItem()) actor.stopUsingItem();
                    CombatFeedbackService.phase(actor);
                }
            } else if (held && entering == state.invulnerableUntil && DefenseRules.trigger(actor, state.techniqueId)) {
                state.phase = true;
                state.invulnerableUntil = windowEnd(entering, DefenseRules.get().phaseTicks());
                CombatFeedbackService.posture(actor, state.techniqueId, DefenseState.Pose.PHASE);
                CombatSessionManager.cancelForDefense(actor);
                if (actor instanceof ServerPlayer player) QuickUseRuntime.interrupt(player);
                actor.stopUsingItem();
                CombatFeedbackService.phase(actor);
            }
        }
    }

    /** 只接收真实攻击的直接接触；先于护身和常规防御结算。 */
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        var actor = event.getEntity();
        if (actor.level().isClientSide() || !(event.getAmount() > 0)) return;
        var state = STATES.get(actor.getUUID());
        if (state == null) return;
        var source = event.getSource();
        if (!CombatImpact.direct(actor, source) || !(source.getEntity() instanceof LivingEntity attacker)
                || !CombatImpact.enemy(actor, attacker)) return;
        long now = actor.level().getGameTime();
        if (now < state.invulnerableUntil) {
            event.setCanceled(true);
            if (state.phase) return;
            if (state.airborne) avoidedInAir(actor);
            if (state.perfectWindow(now)) perfect(actor, attacker, state);
            AscendantFields.dodged(actor, source, event.getAmount());
            ArmorSetCombat.dodged(actor, source);
            HeartTraitRuntime.afterDodge(actor, source, event.getAmount());
            if (actor instanceof ServerPlayer)
                LOGGER.info(cancelledLine(CombatCaster.name(actor), now, event.getAmount(), source.typeHolder().getRegisteredName()));
        } else if (state.echoes > 0 && now < state.echoUntil && attacker.getUUID().equals(state.echoSource)) {
            state.echoes--;
            event.setCanceled(true);
            CombatFeedbackService.phase(actor);
        }
    }

    /** 判定影不制造 hurt 调用，不占用伤害、耐久或命中名额，也不拦截飞行物。 */
    public static void shadows(LivingEntity attacker, Vec3 origin, BiPredicate<LivingEntity, AABB> contact) {
        if (STATES.isEmpty() || attacker.level().isClientSide() || !attacker.isAlive()) return;
        var level = CombatCaster.level(attacker);
        long now = level.getGameTime();
        for (var entry : STATES.entrySet()) {
            var state = entry.getValue();
            if (state.shadow == null || !state.perfectWindow(now)
                    || !(level.getEntity(entry.getKey()) instanceof LivingEntity actor) || actor == attacker
                    || !contact.test(actor, state.shadow) || !CombatImpact.enemy(actor, attacker)
                    || !LockedSwordTargets.clear(attacker, origin, state.shadow.getCenter())) continue;
            if (state.airborne) avoidedInAir(actor);
            perfect(actor, attacker, state);
        }
    }

    private static void avoidedInAir(LivingEntity actor) {
        WindStepRuntime.avoidedInAir(actor);
        if (actor instanceof ServerPlayer player) AirMovement.contact(player);
    }

    public static void areaShadows(LivingEntity attacker, Vec3 center, double radius) {
        shadows(attacker, center.add(0, 1, 0), (actor, box) ->
                box.getCenter().distanceToSqr(center.add(0, box.getYsize() / 2, 0)) <= radius * radius
                        && LockedSwordTargets.clear(attacker, attacker.getEyePosition(), box.getCenter()));
    }

    private static void perfect(LivingEntity actor, LivingEntity attacker, DodgeState state) {
        state.perfect = true;
        var rules = DefenseRules.get();
        long now = actor.level().getGameTime();
        switch (state.techniqueId.getPath()) {
            case "liuyun_bu" -> {
                // 本刻后续重叠命中仍受保护，但立即放开出招。
                state.invulnerableUntil = now + 1;
                state.readyTick = Math.min(state.readyTick, state.startTick + rules.quickCooldown());
                WindStepRuntime.shortenCooldown(actor, state.readyTick);
            }
            case "youlong_shen" -> {
                if (state.continuing && DefenseRules.trigger(actor, state.techniqueId)) CombatSessionManager.brace(actor);
            }
            case "zhaoying_shen" -> {
                if (DefenseRules.trigger(actor, state.techniqueId)) {
                    state.echoSource = attacker.getUUID();
                    state.echoUntil = now + rules.echoTicks();
                    state.echoes = rules.echoHits();
                }
            }
        }
        SwordHeartRuntime.perfectDodge(actor, state.startTick);
        CombatFeedbackService.posture(actor, state.techniqueId, DefenseState.Pose.PERFECT);
        CombatFeedbackService.perfect(actor, state.shadow);
    }

    /** 只看实际飞过的区间。命中方块或实体而提前消失的箭由 impact 处理。 */
    public static void projectileMoved(EntityTickEvent.Post event) {
        if (!STATES.isEmpty() && event.getEntity() instanceof Projectile shot
                && !shot.level().isClientSide() && !shot.isRemoved()) {
            projectile(shot, new Vec3(shot.xo, shot.yo, shot.zo), shot.position());
        }
    }

    public static void projectileImpact(ProjectileImpactEvent event) {
        var shot = event.getProjectile();
        if (!STATES.isEmpty() && !shot.level().isClientSide())
            projectile(shot, shot.position(), event.getRayTraceResult().getLocation());
    }

    private static void projectile(Projectile shot, Vec3 from, Vec3 to) {
        if (!(shot.getOwner() instanceof LivingEntity attacker) || from.distanceToSqr(to) < 1e-8
                || shot instanceof UndeadArrowEntity undead && !undead.directShot()
                || !(shot instanceof AbstractArrow arrow && arrow.getBaseDamage() > 0
                || shot instanceof AbstractHurtingProjectile
                || shot instanceof ShulkerBullet)) return;
        shadows(attacker, from, (actor, box) -> {
            var hitbox = box.inflate(shot.getBbWidth() * .5);
            return hitbox.contains(from) || hitbox.clip(from, to).isPresent();
        });
    }

    public static boolean isDodging(LivingEntity actor) {
        return dodgingAt(actor, actor.level().getGameTime());
    }

    static boolean dodgingAt(LivingEntity actor, long tick) {
        DodgeState state = STATES.get(actor.getUUID());
        return state != null && !(state.perfect && state.techniqueId.getPath().equals("liuyun_bu"))
                && windowOpen(tick, state.invulnerableUntil);
    }

    public static boolean phased(LivingEntity actor) {
        var state = STATES.get(actor.getUUID());
        return state != null && state.phase && isDodging(actor);
    }

    public static double lockedArtDamageFraction(LivingEntity actor) {
        DodgeState state = STATES.get(actor.getUUID());
        return state == null ? 1 : LockedSwordDefinition.defence()
                .damageFraction(actor.level().getGameTime(), state.invulnerableUntil);
    }

    public static void clear(UUID playerId) {
        STATES.remove(playerId);
        HELD_UNTIL.remove(playerId);
        PENDING.remove(playerId);
        HURT_AT.remove(playerId);
        CombatGuardService.clear(playerId);
    }

    public static void clearAll() {
        STATES.clear();
        HELD_UNTIL.clear();
        PENDING.clear();
        HURT_AT.clear();
        DefenseRules.clear();
        CombatGuardService.clearAll();
    }

    public static Optional<Choice> currentChoice(ServerPlayer player) {
        var id = CombatService.getPreference(player).dodge();
        if (!id.equals(SkillBindings.AUTO)) return currentChoice(player, id);
        var profile = CultivationService.getProfile(player);
        return chooseTechnique(profile.learnedTechniques().keySet(),
                key -> ModCultivationRegistries.technique(player.registryAccess(), key)
                        .filter(t -> t.effects().flatMap(TechniqueEffects::movement).isPresent())
                        .filter(t -> CombatCaster.eligible(player, profile, t)));
    }

    public static Optional<Choice> currentChoice(LivingEntity actor, ResourceLocation id) {
        var profile = CombatCaster.profile(actor);
        if (id == null || !profile.learnedTechniques().containsKey(id)) return Optional.empty();
        return chooseTechnique(List.of(id), key ->
                ModCultivationRegistries.technique(actor.registryAccess(), key).filter(t -> CombatCaster.eligible(actor, profile, t)));
    }

    public static double plannedDistance(NpcEntity actor, Choice choice) {
        return CombatSessionManager.dodgeTiming(actor) == DodgeTiming.PAUSE
                ? DefenseRules.get().combatDistance()
                : TechniqueCombatGrowth.of(actor, choice.id()).dodge(choice.movement()).dashDistance();
    }

    public static long cooldownRemaining(ServerPlayer player) {
        return WindStepRuntime.cooldownRemaining(player);
    }

    /**
     * All geometry/timing checks precede this commit. Payment failure leaves an attack running;
     * an unexpected cancel refusal refunds payment and never submits a move or consumes a charge.
     */
    static Optional<Rejection> commitAirDodge(BooleanSupplier pay, BooleanSupplier cancel,
            Runnable refund, Runnable move) {
        if (!pay.getAsBoolean()) return Optional.of(Rejection.NO_POWER);
        if (!cancel.getAsBoolean()) {
            refund.run();
            return Optional.of(Rejection.TIMING);
        }
        move.run();
        return Optional.empty();
    }

    /** One already collision-checked air step; no lift or fall-distance reset. */
    private static void teleportAirborne(LivingEntity player, Vec3 destination) {
        Vec3 velocity = player.getDeltaMovement();
        float fallDistance = player.fallDistance;
        // Vanilla's teleport acknowledgement prevents the next queued old position packet undoing
        // the authoritative step. Unlike Entity.move, teleport/absMoveTo has no synchronous
        // entityInside callbacks: fire/portal contact cannot interleave with payment and window setup.
        if (player instanceof ServerPlayer user)
            user.connection.teleport(destination.x, destination.y, destination.z, player.getYRot(), player.getXRot());
        else player.teleportTo(destination.x, destination.y, destination.z);
        player.setDeltaMovement(0, velocity.y, 0);
        player.fallDistance = fallDistance;
    }

    /** For the status command: ticks of invulnerability left (0 = no window open). */
    public static long windowRemaining(ServerPlayer player) {
        DodgeState state = STATES.get(player.getUUID());
        return state == null ? 0L : remaining(player.serverLevel().getGameTime(), state.invulnerableUntil);
    }

    // ---- Pure rules (unit-tested without a Minecraft instance) ----

    /**
     * The first failed precondition, in log order: state (dead, spectating, sleeping, using an item,
     * riding, meditating), then combat mode, then footing.
     */
    static Optional<Rejection> preconditionFailure(
            boolean alive, boolean busy, boolean cultivationMode, boolean onGround) {
        if (!alive || busy) {
            return Optional.of(Rejection.STATE);
        }
        if (!cultivationMode) {
            return Optional.of(Rejection.MODE);
        }
        if (!onGround) {
            return Optional.of(Rejection.AIRBORNE);
        }
        return Optional.empty();
    }

    /**
     * The learned technique a dodge uses: among those that resolve to a {@code MOVEMENT} technique
     * with an {@code effects.movement} block, the highest grade; equal grades go to the smaller id
     * (string order). Learned ids that are unknown, of another category or without the block are
     * ignored.
     */
    static Optional<Choice> chooseTechnique(
            Collection<ResourceLocation> learned,
            Function<ResourceLocation, Optional<TechniqueDefinition>> lookup) {
        Choice best = null;
        for (ResourceLocation id : learned) {
            Optional<TechniqueDefinition> definition = lookup.apply(id);
            if (definition == null || definition.isEmpty()
                    || definition.get().category() != TechniqueCategory.MOVEMENT) {
                continue;
            }
            Optional<TechniqueEffects.Movement> movement =
                    definition.get().effects().flatMap(TechniqueEffects::movement);
            if (movement.isEmpty()) {
                continue;
            }
            Choice candidate = new Choice(id, definition.get().grade(), movement.get());
            if (best == null || better(candidate, best)) {
                best = candidate;
            }
        }
        return Optional.ofNullable(best);
    }

    private static boolean better(Choice candidate, Choice best) {
        if (candidate.grade() != best.grade()) {
            return candidate.grade() > best.grade();
        }
        return candidate.id().toString().compareTo(best.id().toString()) < 0;
    }

    /** Ticks the dodge presentation lasts: the invulnerable window, but at least six. */
    static int durationTicks(int invulnerableTicks) {
        return Math.max(invulnerableTicks, MINIMUM_DURATION_TICKS);
    }

    /** Exclusive end tick of a window of {@code ticks} starting at {@code start} (saturating). */
    static long windowEnd(long start, int ticks) {
        long length = Math.max(0, ticks);
        return start > Long.MAX_VALUE - length ? Long.MAX_VALUE : start + length;
    }

    /** Whether {@code now} lies in the window that ends (exclusively) at {@code end}. */
    static boolean windowOpen(long now, long end) {
        return now < end;
    }

    /** Whether a new dodge is accepted at {@code now}. */
    static boolean ready(long now, long readyTick) {
        return now >= readyTick;
    }

    /** Ticks from {@code now} until {@code end}, never negative. */
    static long remaining(long now, long end) {
        return Math.max(0L, end - now);
    }

    /** One more mastery point, saturating. */
    static long nextMastery(long points) {
        return points == Long.MAX_VALUE ? points : points + 1L;
    }

    /** Horizontal unit vector of a world yaw (Minecraft convention: 0 = +Z, 90 = -X). */
    static Vec3 forward(float yaw) {
        double radians = Math.toRadians(yaw);
        return new Vec3(-Math.sin(radians), 0.0, Math.cos(radians));
    }

    static String startedLine(
            String player,
            long tick,
            ResourceLocation technique,
            DodgeDirection direction,
            float yaw,
            double distance,
            int invulnerableTicks,
            int cooldownTicks) {
        return String.format(
                Locale.ROOT,
                "DODGE_DEBUG player=%s t=%d result=started technique=%s dir=%s yaw=%.2f distance=%.2f invuln=%d cooldown=%d",
                player, tick, technique, direction.name(), yaw, distance, invulnerableTicks, cooldownTicks);
    }

    static String rejectedLine(String player, long tick, Rejection reason) {
        return String.format(
                Locale.ROOT, "DODGE_DEBUG player=%s t=%d result=rejected reason=%s", player, tick, reason.name());
    }

    static String cancelledLine(String player, long tick, float amount, String damageType) {
        return String.format(
                Locale.ROOT,
                "DODGE_DEBUG player=%s t=%d cancelled_damage=%.2f source=%s",
                player, tick, amount, damageType);
    }

    private static boolean reject(LivingEntity player, long now, Rejection reason) {
        if (player instanceof ServerPlayer) LOGGER.info(rejectedLine(CombatCaster.name(player), now, reason));
        return false;
    }
}
