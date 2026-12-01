package com.example.yuanxian.combat.runtime;

import com.example.yuanxian.combat.CombatMode;
import com.example.yuanxian.combat.CombatService;
import com.example.yuanxian.combat.DodgeDirection;
import com.example.yuanxian.combat.network.CombatDodgeStartPayload;
import com.example.yuanxian.combat.session.CombatSessionManager;
import com.example.yuanxian.cultivation.CultivationProfile;
import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.cultivation.TechniqueProgress;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.data.TechniqueCategory;
import com.example.yuanxian.cultivation.data.TechniqueDefinition;
import com.example.yuanxian.cultivation.data.TechniqueEffects;
import com.example.yuanxian.cultivation.meditation.MeditationManager;
import com.example.yuanxian.cultivation.fate.SwordHeartRuntime;
import com.example.yuanxian.cultivation.fate.WindStepRuntime;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Collection;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.BooleanSupplier;

/**
 * Server-authoritative 身法 dodge. The client sends only the key press and its eight-way movement
 * input; the server decides everything else:
 *
 * <ol>
 *   <li>preconditions: cultivation combat mode, alive, not spectating, sleeping, using an item,
 *       riding or meditating, and on the ground (as an action step);</li>
 *   <li>the technique: the highest-grade learned movement technique with a movement effect (ties go
 *       to the smaller id), whose data gives distance, invulnerable ticks and cooldown;</li>
 *   <li>the per-player cooldown;</li>
 *   <li>a running attack may be cancelled only in its recovery ({@code CombatStopReason.DODGED});</li>
 *   <li>a collision- and support-safe impulse exactly like {@link CombatStepService};</li>
 *   <li>the invulnerable window, during which {@link #onIncomingDamage} cancels damage (except
 *       sources tagged {@code bypasses_invulnerability}) and attack intents are refused;</li>
 *   <li>one mastery point on the technique, the presentation broadcast, sound and particles, and a
 *       {@code DODGE_DEBUG} log line the capture tooling parses.</li>
 * </ol>
 *
 * <p>Legacy ground dodges remain free. Wind-step air dodges pay the selected movement's
 * {@code qi_cost}, and share both their in-memory and saved cooldown with ground dodges.
 */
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

    /**
     * One player's dodge state, all in server game ticks.
     *
     * @param startTick         the tick the dodge started
     * @param invulnerableUntil first tick no longer protected (exclusive end of the window)
     * @param presentationEnd   first tick after the presentation
     * @param readyTick         first tick a new dodge is accepted
     * @param techniqueId       the technique used
     */
    record DodgeState(
            long startTick,
            long invulnerableUntil,
            long presentationEnd,
            long readyTick,
            ResourceLocation techniqueId) {
        boolean expired(long now) {
            return now >= windowEnd(invulnerableUntil, com.example.yuanxian.combat.art.LockedSwordDefinition.defence().tailTicks())
                    && now >= presentationEnd && now >= readyTick;
        }
    }

    /**
     * Vertical motion of the dash impulse. A flat impulse (y = 0) leaves the client's next
     * {@code move} without a vertical collision, so for one tick it reports {@code onGround=false}
     * and uses air friction (0.91 instead of block friction x 0.91); the capture measured a 4.5-block
     * dash travelling 5.39 blocks and a dodge asked one tick after an attack step rejected as
     * airborne. A slight downward press keeps the body grounded, so the drag compensation of
     * {@link CombatStepService#impulseForDistance} holds every tick.
     */
    static final double GROUND_PRESS = -0.1;
    /** How far below the feet {@link #supported} looks for a block (covers the one-tick flag glitch). */
    static final double SUPPORT_PROBE = 0.25;

    /**
     * Grounded by the client's flag, or by geometry: a block within {@link #SUPPORT_PROBE} below the
     * feet. The geometry covers the tick after a flat step impulse, when the flag is false although
     * the body never left the floor; a jumping or falling body has nothing that close below it.
     */
    static boolean supported(ServerPlayer player) {
        if (player.onGround()) {
            return true;
        }
        return !player.level().noCollision(player, player.getBoundingBox().move(0.0, -SUPPORT_PROBE, 0.0));
    }

    /** A dodge key press with the movement input it was pressed with. Returns whether it started. */
    public static boolean handleIntent(ServerPlayer player, DodgeDirection direction) {return handleIntent(player,direction,null);}
    public static boolean handleIntent(ServerPlayer player,DodgeDirection direction,ResourceLocation requested) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(direction, "direction");
        long now = player.serverLevel().getGameTime();
        boolean windStep = WindStepRuntime.enabled(player);
        // The wind-step charge must not be bypassed by a forged onGround packet.
        boolean grounded = windStep ? WindStepRuntime.grounded(player) : supported(player);
        boolean airDodge = !grounded && windStep;

        // 1. Preconditions.
        Optional<Rejection> precondition = preconditionFailure(
                player.isAlive() && !player.isRemoved(),
                com.example.yuanxian.cultivation.fate.PhoenixRuntime.active(player) || player.isSpectator() || player.isSleeping() || player.isUsingItem() || player.isPassenger()
                        || MeditationManager.status(player).state().active()
                        || com.example.yuanxian.combat.foundation.ControlService.isRooted(player),
                CombatService.getMode(player) == CombatMode.CULTIVATION,
                grounded || (airDodge && WindStepRuntime.airChargeAvailable(player)));
        if (precondition.isPresent()) {
            return reject(player, now, precondition.get());
        }

        // 2. The technique.
        CultivationProfile profile = CultivationService.getProfile(player);
        Optional<Choice> choice = requested==null?currentChoice(player):currentChoice(player,requested);
        if (choice.isEmpty()) {
            return reject(player, now, Rejection.NO_TECHNIQUE);
        }
        TechniqueEffects.Movement movement = choice.get().movement();

        // 3. Cooldown.
        DodgeState previous = STATES.get(player.getUUID());
        if ((previous != null && !ready(now, previous.readyTick())) || !WindStepRuntime.cooldownReady(player)) {
            return reject(player, now, Rejection.COOLDOWN);
        }

        // 4. The attack session: only an action's recovery can be cancelled. Checked before the
        // impulse so that a blocked dodge never costs the player a running attack.
        if (!CombatSessionManager.canDodgeCancel(player)) {
            return reject(player, now, Rejection.TIMING);
        }

        // 5. The impulse.
        float yaw = Mth.wrapDegrees(direction.worldYaw(player.getYRot()));
        Vec3 forward = forward(yaw);
        double distance = airDodge
                ? CombatStepService.safeAirDistance(player, forward, movement.dashDistance())
                : CombatStepService.safeDistance(player, forward,
                        com.example.yuanxian.equipment.immortal.ArmorSetCombat.dodgeDistance(player, movement.dashDistance()), SUPPORT_DEPTH);
        if (!(distance > 0.0)) {
            return reject(player, now, Rejection.BLOCKED);
        }
        if (airDodge && !hasAirDodgePower(player, movement.qiCost()))
            return reject(player, now, Rejection.NO_POWER);
        if (airDodge) {
            Vec3 destination = player.position().add(forward.scale(distance));
            Optional<Rejection> failure = commitAirDodge(
                    () -> CultivationService.spendSpiritualPower(player, movement.qiCost()),
                    () -> CombatSessionManager.tryDodgeCancel(player),
                    () -> CultivationService.recoverSpiritualPower(player, movement.qiCost()),
                    () -> teleportAirborne(player, destination));
            if (failure.isPresent()) return reject(player, now, failure.get());
        } else {
            if (!CombatSessionManager.tryDodgeCancel(player)) return reject(player, now, Rejection.TIMING);
            double speed = CombatStepService.impulseForDistance(distance);
            player.setDeltaMovement(forward.x * speed, GROUND_PRESS, forward.z * speed);
            com.example.yuanxian.equipment.immortal.ArmorSetCombat.groundDodge(player, direction, player.position());
        }
        player.hurtMarked = true;
        player.setSprinting(false);

        // 6. The window.
        int invulnerableTicks = movement.invulnerableTicks();
        int durationTicks = durationTicks(invulnerableTicks);
        int cooldownTicks = movement.cooldownTicks();
        WindStepRuntime.onSuccessfulDodge(player, airDodge, cooldownTicks);
        ResourceLocation techniqueId = choice.get().id();
        STATES.put(player.getUUID(), new DodgeState(
                now,
                windowEnd(now, invulnerableTicks),
                windowEnd(now, durationTicks),
                windowEnd(now, cooldownTicks),
                techniqueId));

        // 7. Mastery.
        CultivationService.Result mastery = CultivationService.updateProfile(player, current -> {
            TechniqueProgress progress = current.learnedTechniques().get(techniqueId);
            long points = progress == null ? 0L : progress.masteryPoints();
            return com.example.yuanxian.cultivation.fate.SchoolInsightRuntime.boost(player,current,
                    current.withTechniqueMastery(techniqueId, nextMastery(points)));
        });
        if (!mastery.success()) {
            LOGGER.warn("Dodge mastery for {} on {} not raised: {}",
                    player.getGameProfile().getName(), techniqueId, mastery.message());
        }

        // 8. Presentation.
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(
                player,
                new CombatDodgeStartPayload(
                        player.getId(),
                        Math.max(0L, now),
                        yaw,
                        (float) distance,
                        invulnerableTicks,
                        durationTicks,
                        cooldownTicks,
                        techniqueId));
        CombatFeedbackService.dodge(player, forward);

        // 9. Log.
        LOGGER.info(startedLine(
                player.getGameProfile().getName(), now, techniqueId, direction, yaw, distance,
                invulnerableTicks, cooldownTicks));
        return true;
    }

    /** AI 提交方向与已学身法，沿用原位移几何、无敌窗口、冷却和表现消息。 */
    public static boolean handleIntent(com.example.yuanxian.entity.npc.NpcEntity npc, DodgeDirection direction, ResourceLocation id) {
        var def=ModCultivationRegistries.technique(npc.registryAccess(),id).orElse(null);
        if(!com.example.yuanxian.entity.npc.NpcCombatRuntime.canAct(npc)||!npc.onGround()
                ||npc.isPassenger()||isDodging(npc)||CombatReactionService.isStaggered(npc)
                ||com.example.yuanxian.combat.foundation.ControlService.isRooted(npc)
                ||def==null||def.category()!=TechniqueCategory.MOVEMENT
                ||!com.example.yuanxian.combat.runtime.CombatCaster.profile(npc).learnedTechniques().containsKey(id)
                ||!com.example.yuanxian.combat.runtime.CombatCaster.eligible(npc,def)
                ||def.effects().flatMap(TechniqueEffects::movement).isEmpty()
                ||!CombatSessionManager.canDodgeCancel(npc)
                ||com.example.yuanxian.entity.npc.NpcSkillRuntime.cooldown(npc,id)>0||!WindStepRuntime.cooldownReady(npc))return false;
        var movement=def.effects().flatMap(TechniqueEffects::movement).orElseThrow();
        float yaw=Mth.wrapDegrees(direction.worldYaw(npc.getYRot()));var forward=forward(yaw);
        double distance=CombatStepService.safeDistance(npc,forward,movement.dashDistance(),SUPPORT_DEPTH);
        if(!(distance>0)||!CombatSessionManager.tryDodgeCancel(npc))return false;
        double speed=CombatStepService.impulseForDistance(distance);
        npc.getNavigation().stop();npc.setDeltaMovement(forward.x*speed,GROUND_PRESS,forward.z*speed);npc.hurtMarked=true;
        long now=npc.level().getGameTime();int duration=durationTicks(movement.invulnerableTicks());
        STATES.put(npc.getUUID(),new DodgeState(now,windowEnd(now,movement.invulnerableTicks()),windowEnd(now,duration),windowEnd(now,movement.cooldownTicks()),id));
        com.example.yuanxian.entity.npc.NpcSkillRuntime.cooldown(npc,id,now+movement.cooldownTicks());
        WindStepRuntime.onSuccessfulDodge(npc,false,movement.cooldownTicks());
        com.example.yuanxian.entity.npc.NpcSkillRuntime.award(npc,id,1);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(npc,new CombatDodgeStartPayload(npc.getId(),Math.max(0,now),yaw,
                (float)distance,movement.invulnerableTicks(),duration,movement.cooldownTicks(),id));
        CombatFeedbackService.dodge(npc,forward);return true;
    }

    /** Server tick: ends windows, expires cooldowns, drops offline players. */
    public static void tick(MinecraftServer server) {
        if (STATES.isEmpty()) {
            return;
        }
        STATES.entrySet().removeIf(entry -> {
            var player=com.example.yuanxian.cultivation.fate.FateActors.find(server,entry.getKey());
            return player == null || !CombatCaster.active(player) || entry.getValue().expired(player.level().getGameTime());
        });
    }

    /** Cancels damage to a player inside its invulnerable window. */
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (STATES.isEmpty()) {
            return;
        }
        var player=event.getEntity();
        DamageSource source = event.getSource();
        if (!isDodging(player) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                || com.example.yuanxian.equipment.immortal.ArmorSetAbilities.settlement(source)
                || com.example.yuanxian.cultivation.tribulation.TribulationDamage.bypassesDodge(source)) {
            return;
        }
        event.setCanceled(true);
        com.example.yuanxian.combat.session.AscendantFields.dodged(player, source, event.getAmount());
        DodgeState state = STATES.get(player.getUUID());
        SwordHeartRuntime.onDodgedAttack(player, source, event.getAmount(), state.startTick());
        if (event.getAmount() > 0) com.example.yuanxian.equipment.immortal.ArmorSetCombat.dodged(player, source);
        com.example.yuanxian.cultivation.technique.HeartTraitRuntime.afterDodge(player, source, event.getAmount());
        LOGGER.info(cancelledLine(
                CombatCaster.name(player),
                player.level().getGameTime(),
                event.getAmount(),
                source.typeHolder().getRegisteredName()));
    }

    /** True while the player's dodge window (invulnerable ticks) is open. */
    public static boolean isDodging(net.minecraft.world.entity.LivingEntity player) {
        DodgeState state = STATES.get(player.getUUID());
        return state != null && windowOpen(player.level().getGameTime(), state.invulnerableUntil());
    }

    /** Only locked sword arts read this tail; existing melee/waves keep their original rules. */
    public static double lockedArtDamageFraction(net.minecraft.world.entity.LivingEntity player) {
        DodgeState state=STATES.get(player.getUUID());
        return state==null?1:com.example.yuanxian.combat.art.LockedSwordDefinition.defence()
                .damageFraction(player.level().getGameTime(),state.invulnerableUntil());
    }

    /** Drops all dodge state of a player (logout, death, dimension change). */
    public static void clear(UUID playerId) {
        STATES.remove(playerId);
    }

    public static void clearAll() {
        STATES.clear();
    }

    /** For {@code /yuanxian combat dodge status}: the technique a dodge would use now, if any. */
    public static Optional<Choice> currentChoice(ServerPlayer player) {
        return chooseTechnique(
                CultivationService.getProfile(player).learnedTechniques().keySet(),
                id -> ModCultivationRegistries.technique(player.registryAccess(), id));
    }

    public static Optional<Choice> currentChoice(ServerPlayer player,ResourceLocation id) {
        if(!CultivationService.getProfile(player).learnedTechniques().containsKey(id))return Optional.empty();
        return chooseTechnique(java.util.List.of(id),key->ModCultivationRegistries.technique(player.registryAccess(),key));
    }

    /** For the status command: ticks until the next dodge is accepted (0 = ready). */
    public static long cooldownRemaining(ServerPlayer player) {
        DodgeState state = STATES.get(player.getUUID());
        long ordinary = state == null ? 0L : remaining(player.serverLevel().getGameTime(), state.readyTick());
        return Math.max(ordinary, WindStepRuntime.cooldownRemaining(player));
    }

    private static boolean hasAirDodgePower(ServerPlayer player, int qiCost) {
        return com.example.yuanxian.cultivation.qi.SpiritualPower.spend(
                CultivationService.getProfile(player).currentSpiritualPower(),
                CultivationService.spiritualPowerCap(player), qiCost).isPresent();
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
    private static void teleportAirborne(ServerPlayer player, Vec3 destination) {
        Vec3 velocity = player.getDeltaMovement();
        float fallDistance = player.fallDistance;
        // Vanilla's teleport acknowledgement prevents the next queued old position packet undoing
        // the authoritative step. Unlike Entity.move, teleport/absMoveTo has no synchronous
        // entityInside callbacks: fire/portal contact cannot interleave with payment and window setup.
        player.connection.teleport(destination.x, destination.y, destination.z, player.getYRot(), player.getXRot());
        player.setDeltaMovement(0, velocity.y, 0);
        player.fallDistance = fallDistance;
    }

    /** For the status command: ticks of invulnerability left (0 = no window open). */
    public static long windowRemaining(ServerPlayer player) {
        DodgeState state = STATES.get(player.getUUID());
        return state == null ? 0L : remaining(player.serverLevel().getGameTime(), state.invulnerableUntil());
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

    private static boolean reject(ServerPlayer player, long now, Rejection reason) {
        LOGGER.info(rejectedLine(player.getGameProfile().getName(), now, reason));
        return false;
    }
}
