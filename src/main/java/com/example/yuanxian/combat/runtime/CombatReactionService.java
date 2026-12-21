package com.example.yuanxian.combat.runtime;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.combat.definition.AttackMoveDefinition;
import com.example.yuanxian.combat.session.CombatArtActions;
import com.example.yuanxian.stats.DamageType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Server-authoritative target reaction to a successful combat-weapon hit.
 *
 * <ol>
 *     <li>Freeze: a struck non-player {@link Mob} skips its whole entity tick for
 *     {@code round(hitStopTicks)} ticks (EntityTickEvent.Pre is cancelled after
 *     {@code setOldPosAndRot}, so it holds still cleanly). Its horizontal motion is zeroed on the
 *     hit tick and the knockback impulse is held until the freeze ends: impact, then launch.</li>
 *     <li>Hitstun: for {@code reaction.hitstunTicks} after the freeze the mob's navigation is
 *     stopped, its MOVE/LOOK/JUMP goal flags are disabled and its input is zeroed every tick, and
 *     its melee damage is cancelled.</li>
 *     <li>Anti-lock: each further stun within 40 ticks of the previous one is scaled by 0.7,
 *     targets with at least 100 max health take 30%, and the Ender Dragon, Wither and Warden are
 *     never frozen or stunned (they still receive knockback, scaled by their resistance).</li>
 *     <li>Players are never frozen and keep full control; they get the knockback at once and a
 *     transient 60% MOVEMENT_SPEED slow for the stun.</li>
 *     <li>Poise: a target that is a {@link StaggerResistant} and resists at the moment of the hit
 *     still takes the damage and the hit-stop freeze, but gets no stun and no knockback impulse,
 *     and its own motion is kept through the freeze.</li>
 * </ol>
 * State is cleared on death, unload, dimension change and server stop.
 */
public final class CombatReactionService {
    public static final ResourceLocation STUN_MODIFIER_ID =
            ResourceLocation.fromNamespaceAndPath(YuanxianMod.MOD_ID, "combat_stun");
    static final double PLAYER_STUN_SLOW = -0.6;

    private static final Map<Integer, Reaction> REACTIONS = new HashMap<>();

    private CombatReactionService() {
    }

    /** Registers a hit's reaction. Called by CombatDamageService after a successful hurt. */
    static void onHit(LivingEntity target, AttackMoveDefinition move, int freezeTicks, Vec3 impulse, net.minecraft.world.damagesource.DamageSource source, boolean art) {
        if (target.level().isClientSide()) {
            return;
        }
        if (CombatArtActions.traveling(target,DamageType.WATER)) return;
        if (com.example.yuanxian.cultivation.fate.FateDefenses.immune(target)) {
            if (!art && !StaggerResistant.resists(target)) applyControlAwareImpulse(target, impulse.multiply(1, 0, 1), source);
            return;
        }
        long now = target.level().getGameTime();
        Reaction reaction = REACTIONS.get(target.getId());
        if (reaction == null || reaction.target != target) {
            reaction = new Reaction(target);
            REACTIONS.put(target.getId(), reaction);
        }

        HitPlan plan = plan(
                target.getClass(),
                freezeTicks,
                move.reaction().hitstunTicks(),
                StaggerResistant.resists(target),
                target.isDeadOrDying());
        if (plan.freeze()) {
            reaction.freezeUntil = Math.max(reaction.freezeUntil, now + freezeTicks);
            if (plan.impulse()) {
                reaction.pendingImpulse = impulse;
                reaction.pendingSource = source;
                Vec3 motion = target.getDeltaMovement();
                target.setDeltaMovement(0.0, Math.min(0.0, motion.y), 0.0);
            }
        } else if (plan.impulse()) {
            applyControlAwareImpulse(target, impulse, source);
        }

        int baseStun = move.reaction().hitstunTicks();
        if (plan.stun()) {
            boolean stacked = reaction.lastStunTick != Long.MIN_VALUE
                    && now - reaction.lastStunTick <= CombatReactionMath.STUN_STACK_WINDOW_TICKS;
            reaction.stunStacks = stacked ? reaction.stunStacks + 1 : 0;
            reaction.lastStunTick = now;
            int stun = CombatReactionMath.stunTicks(baseStun, reaction.stunStacks, target.getMaxHealth());
            if (stun > 0) {
                long begin = Math.max(now, reaction.freezeUntil);
                reaction.stunUntil = Math.max(reaction.stunUntil, begin + stun);
                if (stunSlows(target.getClass())) {
                    setPlayerStun(target, true);
                }
            }
        }
    }

    /**
     * What one hit does to a target of {@code type}: freeze it for the hit-stop, apply (or hold
     * until the freeze ends) the knockback impulse, and stun it. A resisting
     * {@link StaggerResistant} keeps only the freeze.
     */
    static HitPlan plan(Class<? extends Entity> type, int freezeTicks, int baseStunTicks, boolean resisting, boolean dying) {
        boolean freeze = freezes(type, freezeTicks) && !dying;
        boolean stun = !excludedType(type) && baseStunTicks > 0 && !dying && !resisting;
        return new HitPlan(freeze, !resisting, stun);
    }

    record HitPlan(boolean freeze, boolean impulse, boolean stun) {
    }

    /** Server tick: releases held impulses when a freeze ends and ends expired stuns. */
    public static void tick() {
        if (REACTIONS.isEmpty()) {
            return;
        }
        Iterator<Reaction> iterator = REACTIONS.values().iterator();
        while (iterator.hasNext()) {
            Reaction reaction = iterator.next();
            LivingEntity target = reaction.target;
            if (target.isRemoved() || !target.isAlive()) {
                endStun(reaction);
                iterator.remove();
                continue;
            }
            long now = target.level().getGameTime();
            if (reaction.pendingImpulse != null && now >= reaction.freezeUntil) {
                applyControlAwareImpulse(target, reaction.pendingImpulse, reaction.pendingSource);
                reaction.pendingSource = null;
                reaction.pendingImpulse = null;
            }
            if (reaction.stunUntil != Long.MIN_VALUE && now >= reaction.stunUntil) {
                endStun(reaction);
                reaction.stunUntil = Long.MIN_VALUE;
            }
            boolean idle = reaction.pendingImpulse == null
                    && reaction.stunUntil == Long.MIN_VALUE
                    && now >= reaction.freezeUntil
                    && (reaction.lastStunTick == Long.MIN_VALUE
                    || now - reaction.lastStunTick > CombatReactionMath.STUN_STACK_WINDOW_TICKS);
            if (idle) {
                iterator.remove();
            }
        }
    }

    /** Add a separate authoritative pulse without letting a frozen hit's later launch erase it. */
    public static boolean holdAdditionalImpulse(LivingEntity target, Vec3 additional) {
        Reaction reaction = REACTIONS.get(target.getId());
        if (reaction == null || reaction.target != target || target.level().getGameTime() >= reaction.freezeUntil)
            return false;
        Vec3 pending = reaction.pendingImpulse;
        reaction.pendingImpulse = pending == null ? additional
                : new Vec3(pending.x + additional.x, Math.max(pending.y, additional.y), pending.z + additional.z);
        return true;
    }

    /** Cancels a frozen mob's tick and holds a stunned mob's AI still. */
    public static void onEntityTickPre(EntityTickEvent.Pre event) {
        Entity entity = event.getEntity();
        if (entity.level().isClientSide() || REACTIONS.isEmpty()
                || !(entity instanceof Mob mob) || mob.isDeadOrDying()) {
            return;
        }
        Reaction reaction = REACTIONS.get(entity.getId());
        if (reaction == null || reaction.target != entity) {
            return;
        }
        long now = entity.level().getGameTime();
        if (now <= reaction.freezeUntil) {
            event.setCanceled(true);
            return;
        }
        if (now <= reaction.stunUntil) {
            // Mob.tick re-enables control flags every 5 ticks after aiStep, so this runs each tick.
            mob.getNavigation().stop();
            mob.goalSelector.disableControlFlag(Goal.Flag.MOVE);
            mob.goalSelector.disableControlFlag(Goal.Flag.LOOK);
            mob.goalSelector.disableControlFlag(Goal.Flag.JUMP);
            mob.setZza(0.0F);
            mob.setXxa(0.0F);
            mob.setJumping(false);
        }
    }

    /** A frozen or staggered mob's melee swing does no damage. */
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity().level().isClientSide() || REACTIONS.isEmpty()) {
            return;
        }
        DamageSource source = event.getSource();
        Entity direct = source.getDirectEntity();
        if (!(direct instanceof Mob mob) || direct != source.getEntity()
                || !(source.is(DamageTypes.MOB_ATTACK) || source.is(DamageTypes.MOB_ATTACK_NO_AGGRO))) {
            return;
        }
        if (isStaggered(mob)) {
            event.setCanceled(true);
        }
    }

    public static boolean isFrozen(LivingEntity entity) {
        Reaction r = REACTIONS.get(entity.getId());
        return r != null && r.target == entity && entity.level().getGameTime() <= r.freezeUntil;
    }

    public static boolean isStunned(LivingEntity entity) {
        Reaction r = REACTIONS.get(entity.getId());
        return r != null && r.target == entity && entity.level().getGameTime() <= r.stunUntil;
    }

    public static boolean isStaggered(LivingEntity entity) {
        if (entity.level().isClientSide()) {
            return false;
        }
        Reaction reaction = REACTIONS.get(entity.getId());
        if (reaction == null || reaction.target != entity) {
            return false;
        }
        long now = entity.level().getGameTime();
        return now <= reaction.freezeUntil || now <= reaction.stunUntil;
    }

    /** Drops all reaction state for an entity that died, unloaded or changed dimension. */
    public static void clear(Entity entity) {
        if (entity.level().isClientSide()) {
            return;
        }
        Reaction reaction = REACTIONS.get(entity.getId());
        if (reaction != null && reaction.target == entity) {
            endStun(reaction);
            REACTIONS.remove(entity.getId());
        }
    }

    public static void clearAll() {
        for (Reaction reaction : REACTIONS.values()) {
            endStun(reaction);
        }
        REACTIONS.clear();
    }

    private static void endStun(Reaction reaction) {
        LivingEntity target = reaction.target;
        if (target instanceof Player) {
            setPlayerStun(target, false);
        } else if (target instanceof Mob mob && reaction.stunUntil != Long.MIN_VALUE) {
            // Same rule as Mob.updateControlFlags, so control returns on time rather than at the
            // next five-tick refresh.
            boolean notControlledByMob = !(mob.getControllingPassenger() instanceof Mob);
            boolean notInBoat = !(mob.getVehicle() instanceof Boat);
            mob.goalSelector.setControlFlag(Goal.Flag.MOVE, notControlledByMob);
            mob.goalSelector.setControlFlag(Goal.Flag.JUMP, notControlledByMob && notInBoat);
            mob.goalSelector.setControlFlag(Goal.Flag.LOOK, notControlledByMob);
        }
    }

    private static void setPlayerStun(LivingEntity player, boolean stunned) {
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) {
            return;
        }
        if (stunned) {
            speed.addOrUpdateTransientModifier(new AttributeModifier(
                    STUN_MODIFIER_ID, PLAYER_STUN_SLOW, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        } else {
            speed.removeModifier(STUN_MODIFIER_ID);
        }
    }

    /** 控制模块复用旧硬直的首领分类，不按新增阈值改变旧武器反应。 */
    public static boolean isControlImmune(LivingEntity target) {
        return excludedType(target.getClass()) || target.isMultipartEntity() || CombatArtActions.traveling(target,DamageType.WATER)
                || com.example.yuanxian.cultivation.fate.FateDefenses.immune(target);
    }

    /** 仅清除此服务拥有的硬直、击停和待发冲量，不碰其他属性或药水。 */
    public static boolean cleanse(LivingEntity target) {
        if (target.level().isClientSide() || target.getServer() == null || !target.getServer().isSameThread()) return false;
        Reaction reaction = REACTIONS.get(target.getId());
        if (reaction == null || reaction.target != target) return false;
        boolean active = isStaggered(target) || reaction.pendingImpulse != null;
        endStun(reaction);
        reaction.freezeUntil = Long.MIN_VALUE;
        reaction.stunUntil = Long.MIN_VALUE;
        reaction.pendingImpulse = null;
        // 净化不重置原有抗连控历史，避免下一个硬直恢复完整时长。
        return active;
    }

    public static void wallStun(LivingEntity target, int ticks) {
        if (ticks <= 0 || !target.isAlive() || isControlImmune(target) || StaggerResistant.resists(target)
                || com.example.yuanxian.combat.foundation.ControlService.isPoised(target)) return;
        int stun = CombatReactionMath.stunTicks(ticks, 0, target.getMaxHealth());
        if (stun <= 0) return;
        Reaction reaction = REACTIONS.compute(target.getId(), (id, old) -> old != null && old.target == target ? old : new Reaction(target));
        reaction.stunUntil = Math.max(reaction.stunUntil, target.level().getGameTime() + stun);
        if (stunSlows(target.getClass())) setPlayerStun(target, true);
    }

    private static void applyControlAwareImpulse(LivingEntity target, Vec3 impulse, net.minecraft.world.damagesource.DamageSource source) {
        impulse = impulse.scale(com.example.yuanxian.cultivation.fate.FateRuntime.groundKnockbackFactor(target));
        double factor = com.example.yuanxian.combat.session.AscendantWards.knockbackFactor(target);
        if (factor < 1) impulse = impulse.multiply(factor, 1, factor);
        if (impulse.horizontalDistanceSqr() > 0 && (source == null
                || !com.example.yuanxian.combat.foundation.ShieldRuntime.bypassesShields(source))
                && com.example.yuanxian.cultivation.technique.HeartTechniques.shieldAgainstKnockback(target)) return;
        com.example.yuanxian.combat.foundation.ControlService.allowImpulse(target, impulse);
        CombatDamageService.applyImpulse(target, impulse);
        com.example.yuanxian.cultivation.fate.HeavyHandRuntime.launched(target, impulse, source);
    }

    /** The Ender Dragon, Wither and Warden are never frozen or stunned. */
    static boolean excludedType(Class<? extends Entity> type) {
        return EnderDragon.class.isAssignableFrom(type)
                || WitherBoss.class.isAssignableFrom(type)
                || Warden.class.isAssignableFrom(type);
    }

    /** Only non-boss {@link Mob}s freeze for the hit-stop; players and other entities never do. */
    static boolean freezes(Class<? extends Entity> type, int freezeTicks) {
        return Mob.class.isAssignableFrom(type) && !excludedType(type) && freezeTicks > 0;
    }

    /** Players are not frozen; a stun gives them the transient movement slow instead. */
    static boolean stunSlows(Class<? extends Entity> type) {
        return Player.class.isAssignableFrom(type);
    }

    private static final class Reaction {
        private final LivingEntity target;
        private long freezeUntil = Long.MIN_VALUE;
        private long stunUntil = Long.MIN_VALUE;
        private long lastStunTick = Long.MIN_VALUE;
        private int stunStacks;
        private Vec3 pendingImpulse;
        private net.minecraft.world.damagesource.DamageSource pendingSource;

        private Reaction(LivingEntity target) {
            this.target = target;
        }
    }
}
