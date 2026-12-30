package com.example.yuanxian.combat.runtime;

import com.example.yuanxian.entity.tactics.MotionCue;
import net.minecraft.network.chat.Component;
import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.combat.network.PoiseState;
import com.example.yuanxian.combat.session.CombatSessionManager;
import com.example.yuanxian.entity.beast.BeastEntity;
import com.example.yuanxian.entity.npc.NpcEntity;
import com.example.yuanxian.equipment.immortal.ArmorSetEquipment;
import com.example.yuanxian.equipment.immortal.ArmorSetRules.Kind;
import com.example.yuanxian.stats.RealmKey;
import com.example.yuanxian.stats.runtime.StatsRuntime;
import com.example.yuanxian.tempering.BodyTempering;
import net.minecraft.world.entity.EntityType;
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
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/** 只有实际直击削韧。顿帧暂停动作，失衡才让动作终止；二者共用生命周期。 */
public final class CombatReactionService {
    public static final ResourceLocation STUN_MODIFIER_ID =
            ResourceLocation.fromNamespaceAndPath(YuanxianMod.MOD_ID, "combat_stun");
    private static final RealmKey MORTAL = new RealmKey("mortal", 0);
    static final double PLAYER_STUN_SLOW = -0.6;

    private static final Map<Integer, Reaction> REACTIONS = new HashMap<>();

    private CombatReactionService() {
    }

    private static Reaction reaction(LivingEntity target) {
        return REACTIONS.compute(target.getId(), (id, old) ->
                old != null && old.target == target ? old : new Reaction(target));
    }

    /** 在 Post 读取主击的确切伤害容器。护盾、格挡、身法抵尽伤害时不会消耗削韧额度。 */
    public static void damaged(LivingEntity target, DamageSource source, double guardScale) {
        if (target.level().isClientSide() || !target.isAlive() || !CombatImpact.direct(target, source)
                || !(source.getEntity() instanceof LivingEntity attacker)) return;
        var hit = CombatDamageService.primary(target, source);
        if (hit == null && !(source instanceof CombatImpact.SpiritSword)
                && !(target instanceof BeastEntity || target instanceof NpcEntity || target instanceof Player
                || attacker instanceof BeastEntity || attacker instanceof NpcEntity)) return;
        var rules = PoiseRules.get();
        double points = hit != null ? hit.poise(rules)
                : source instanceof CombatImpact.SpiritSword sword ? sword.poise(rules, target)
                : CombatImpact.projectile(source) ? rules.projectile()
                : attacker instanceof BeastEntity beast && heavy(beast, rules) ? rules.heavy()
                : attacker instanceof Player ? rules.basic(rules.melee()) : rules.melee();
        int freeze = hit != null && freezes(target.getClass(), hit.freeze()) ? hit.freeze() : 0;
        boolean broken = drain(target, attacker, points * guardScale, freeze, source);
        if (hit != null) hit.brokePoise = broken;
    }

    /** 精准格挡的反制不发起第二次伤害交易。 */
    public static void parry(LivingEntity attacker, LivingEntity defender, int points) {
        drain(attacker, defender, points, 0, null);
    }

    private static boolean drain(LivingEntity target, LivingEntity attacker, double points, int freeze, DamageSource source) {
        if (!target.isAlive() || excludedType(target.getClass())) return false;
        long now = target.level().getGameTime();
        Reaction r = reaction(target);
        r.lastContact = now;
        r.brokenBy = null;
        var rules = PoiseRules.get();
        var tier = target instanceof NpcEntity ? rules.tiers().get("cultivator") : rules.tier(EntityType.getKey(target.getType()));
        boolean boss = tier == rules.tiers().get("boss");
        RealmKey realm = realm(target);
        double base = target instanceof Player player
                ? rules.playerCapacity(realm, BodyTempering.of(player).poise(), ArmorSetEquipment.two(player, Kind.ZIXIAO)).total()
                : tier.capacity() * rules.growth(realm);
        boolean slowMove = heavy(target, rules);
        double capacity = slowMove ? base * rules.heavyFactor() : base;
        boolean resists = StaggerResistant.resists(target) || CombatSessionManager.braced(target)
                || CombatArtActions.traveling(target, DamageType.WATER)
                || com.example.yuanxian.cultivation.fate.FateDefenses.immune(target);
        if (resists) points = 0;
        else points *= rules.growth(realm(attacker));
        int stun = boss ? rules.bossStunTicks() : rules.stunTicks();
        long begin = Math.max(now + freeze, r.freezeUntil);
        int held = Math.toIntExact(begin - now) + stun;
        boolean guarded = r.poise.guarded(now);
        boolean spent = r.poise.hit(now, points, capacity, held, rules);
        boolean falls = spent && CombatSessionManager.breakAction(target, source);
        if (!guarded && !(target instanceof Player)) PacketDistributor.sendToPlayersTrackingEntity(target, new PoiseState(
                target.getId(), attacker.getId(), (float) (r.poise.lost() / base), falls ? held : 0,
                spent ? rules.graceTicks() + (falls ? 0 : held) : 0, slowMove));
        if (!falls) return false;
        AirMovement.knockDown(target);
        r.brokenBy = source;
        r.stunUntil = Math.max(r.stunUntil, begin + stun);
        if (stunSlows(target.getClass())) {
            setPlayerStun(target, true);
            CombatCaster.message(target, Component.literal("失衡"));
        }
        return true;
    }

    private static boolean heavy(LivingEntity actor, PoiseRules rules) {
        if (actor instanceof BeastEntity beast)
            return beast.shownMove().filter(move -> move.windupTicks() >= rules.heavyWindup()).isPresent();
        return CombatSessionManager.windup(actor) >= rules.heavyWindup();
    }

    /** 没有境界记录的生物按凡人计算。 */
    private static RealmKey realm(LivingEntity entity) {
        return StatsRuntime.assignedRealm(entity).orElse(MORTAL);
    }

    /** 原版受击冲量和妖兽自带的替代冲量均服从本次失衡结果。 */
    public static boolean steady(LivingEntity target, DamageSource source) {
        Reaction r = REACTIONS.get(target.getId());
        return r != null && r.target == target && r.lastContact == target.level().getGameTime()
                && (r.brokenBy == null || source != null && r.brokenBy != source);
    }

    /** 武器只在破势时施加击退。即使韧性还在，命中的顿帧也仍然有效。 */
    static void onHit(LivingEntity target, int freezeTicks, Vec3 impulse, DamageSource source, boolean broken) {
        if (target.level().isClientSide() || !target.isAlive() || CombatArtActions.traveling(target, DamageType.WATER)
                || com.example.yuanxian.cultivation.fate.FateDefenses.immune(target)) return;
        HitPlan plan = plan(target.getClass(), freezeTicks, broken ? 1 : 0, !broken, false);
        if (plan.freeze()) {
            Reaction r = reaction(target);
            r.freezeUntil = Math.max(r.freezeUntil, target.level().getGameTime() + freezeTicks);
            if (target instanceof MotionCue.Tracker tracker && tracker.motionCue() != 0) {
                tracker.setMotionCue(MotionCue.pause(tracker.motionCue(), target.level().getGameTime(), r.freezeUntil));
            }
            if (plan.impulse()) {
                r.pendingImpulse = impulse;
                r.pendingSource = source;
                target.setDeltaMovement(0, Math.min(0, target.getDeltaMovement().y), 0);
            }
        } else if (plan.impulse()) {
            applyControlAwareImpulse(target, impulse, source);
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
                    && reaction.poise.idle(now);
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
        if (!(direct instanceof Mob mob) || direct != source.getEntity() || CombatImpact.projectile(source)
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
        private final PoiseMeter poise = new PoiseMeter();
        private long lastContact = Long.MIN_VALUE;
        private DamageSource brokenBy;
        private Vec3 pendingImpulse;
        private net.minecraft.world.damagesource.DamageSource pendingSource;

        private Reaction(LivingEntity target) {
            this.target = target;
        }
    }
}
