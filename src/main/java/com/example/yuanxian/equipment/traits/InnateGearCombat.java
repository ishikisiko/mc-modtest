package com.example.yuanxian.equipment.traits;

import com.example.yuanxian.combat.elemental.ElementalRules;
import com.example.yuanxian.combat.foundation.HealingRuntime;
import com.example.yuanxian.combat.foundation.ShieldLedger;
import com.example.yuanxian.combat.foundation.ShieldRuntime;
import com.example.yuanxian.combat.runtime.CombatActors;
import com.example.yuanxian.combat.runtime.CombatCaster;
import com.example.yuanxian.combat.runtime.CombatDamageService;
import com.example.yuanxian.equipment.immortal.ArmorSetAbilities;
import com.example.yuanxian.entity.npc.NpcEntity;
import com.example.yuanxian.stats.DamageType;
import com.example.yuanxian.stats.runtime.StatsRuntime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.Holder;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import static com.example.yuanxian.equipment.traits.InnateGearRules.*;

/** The server owns equipment state and consumes each actual receipt once. */
public final class InnateGearCombat {
    private static final int COMBAT_TICKS = 200, HOLD_SHIELD_TICKS = 80, MAX_COUNTERS = 128;
    private static final String PREFIX = "innate_gear/";
    private static final String DEFERRED_NBT = "yuanxian:innate_gear_deferred";
    private static final ResourceLocation MOVE = id("movement"), KNOCKBACK = id("knockback"), ATTACK = id("attack_speed");
    private static final ResourceKey<net.minecraft.world.damagesource.DamageType> SETTLEMENT = ResourceKey.create(
            Registries.DAMAGE_TYPE, ResourceLocation.parse("yuanxian:innate_gear_settlement"));
    private static final Map<LivingEntity, State> STATES = new IdentityHashMap<>();
    private static final Map<DamageContainer, Receipt> HITS = new IdentityHashMap<>();
    private static final List<Burst> BURSTS = new ArrayList<>();

    private record Key(ResourceLocation id, LivingEntity target) { }
    private record Timed(Effect effect, DamageType type, double value, long until, LivingEntity owner, boolean byHolder,
                         ResourceLocation key, double extra, double step, double range, double reward) { }
    private record Element(DamageType type, LivingEntity source, long until, double value) { }
    private record Rebate(ResourceLocation source, double amount, long at) { }
    private record Burst(LivingEntity owner, LivingEntity target, DamageType element, float damage) { }
    private record Repayment(LivingEntity actor, double amount, long tick, Account account) { }
    private static final class Account {
        final double original;
        final double refund;
        final long maxRefund;
        double paid;
        double offset;
        int outstanding;
        Account(double amount, double refund, long maxRefund, int outstanding) {
            original = amount; this.refund = refund; this.maxRefund = maxRefund; this.outstanding = outstanding;
        }
    }
    private static final class Counter {
        long until, lastAdd = Long.MIN_VALUE / 2;
        double remainder;
        int layers;
        final HashSet<LivingEntity> sources = new HashSet<>();
        void reset() { layers = 0; remainder = 0; sources.clear(); }
    }
    private static final class State {
        ItemStack held = ItemStack.EMPTY;
        long combatUntil, damagedAt, heldAt;
        double lastDealt;
        final Map<Key, Long> cooldowns = new HashMap<>();
        final Map<Key, Counter> counters = new HashMap<>();
        final Map<ResourceLocation, Rebate> rebates = new HashMap<>();
        final Map<ResourceLocation, Double> shieldCap = new HashMap<>();
        final Map<ResourceLocation, Timed> effects = new HashMap<>();
        final EnumMap<DamageType, Element> colors = new EnumMap<>(DamageType.class);
        final Map<Holder<MobEffect>, MobEffectInstance> trackedDebuffs = new HashMap<>();
        int wardProgress;
        long wardProgressUntil;
        boolean usedWard;
        final List<Repayment> debts = new ArrayList<>();
    }
    private static final class Receipt {
        final LivingEntity owner, target;
        final DamageSource source;
        final DamageType type;
        final boolean direct;
        final double conversion, resistanceSaved;
        final float health;
        double absorbed;
        boolean broken;
        Receipt(LivingEntity owner, LivingEntity target, DamageSource source, DamageType type, boolean direct,
                double conversion, float health, double resistanceSaved) {
            this.owner = owner; this.target = target; this.source = source; this.type = type;
            this.direct = direct; this.conversion = conversion; this.health = health; this.resistanceSaved = resistanceSaved;
        }
    }

    private InnateGearCombat() { }

    private static ResourceLocation id(String name) { return ResourceLocation.fromNamespaceAndPath("yuanxian", PREFIX + name); }
    private static long now(LivingEntity actor) { return actor.level().getGameTime(); }
    private static boolean server(LivingEntity actor) {
        return actor.level() instanceof ServerLevel level && level.getServer().isSameThread();
    }
    private static boolean readyActor(LivingEntity actor) {
        return actor != null && server(actor) && actor.isAlive() && !actor.isRemoved()
                && !(actor instanceof Player player && player.isSpectator());
    }
    private static boolean qiServer(LivingEntity actor) { return actor instanceof net.minecraft.server.level.ServerPlayer || actor instanceof NpcEntity; }
    private static boolean allied(LivingEntity a, LivingEntity b) {
        return a != b && a.level() == b.level() && CombatActors.allied(a, b);
    }
    private static boolean enemy(LivingEntity a, LivingEntity b) {
        return a != b && readyActor(a) && readyActor(b) && a.level() == b.level() && !allied(a, b)
                && CombatActors.mayHarm(a, b);
    }

    private static State state(LivingEntity actor) {
        var state = STATES.computeIfAbsent(actor, InnateGearCombat::readState);
        var held = actor.getMainHandItem();
        if (state.held != held) {
            state.held = held;
            state.heldAt = now(actor);
            state.counters.clear();
            state.colors.clear();
            state.trackedDebuffs.clear();
            state.wardProgress = 0;
            state.effects.values().removeIf(Timed::byHolder);
        }
        return state;
    }

    public static boolean settlement(DamageSource source) { return source.is(SETTLEMENT); }
    private static boolean melee(DamageSource source) {
        return source.getEntity() instanceof LivingEntity && source.getEntity() == source.getDirectEntity()
                && (source.is(DamageTypes.PLAYER_ATTACK) || source.is(DamageTypes.MOB_ATTACK)
                    || source.is(DamageTypes.MOB_ATTACK_NO_AGGRO));
    }
    private static boolean direct(LivingEntity target, DamageSource source) {
        return !settlement(source) && !ArmorSetAbilities.settlement(source)
                && !CombatDamageService.isDerivedHit(target) && !CombatDamageService.isPeriodicElementalHit(target)
                && (melee(source) || CombatDamageService.isResolvingSkillHit(target));
    }
    private static boolean wet(LivingEntity actor) {
        return actor.isInWater() || actor.level().isRainingAt(actor.blockPosition());
    }
    private static double healthFraction(LivingEntity actor) { return actor.getHealth() / Math.max(1, actor.getMaxHealth()); }

    private static boolean condition(Trait rule, LivingEntity actor, LivingEntity other, DamageSource source, DamageType damage) {
        return switch (rule.check()) {
            case ANY -> true;
            case WET -> wet(actor);
            case WATER -> actor.isInWater();
            case TARGET_WET -> other != null && wet(other);
            case BELOW -> healthFraction(actor) < rule.threshold();
            case TARGET_BELOW -> other != null && healthFraction(other) < rule.threshold();
            case TARGET_RESIST -> other != null && StatsRuntime.value(other, StatsRuntime.resistance(DamageType.PHYSICAL)) > rule.threshold();
            case PHYSICAL -> damage == DamageType.PHYSICAL;
            case FIRE -> damage == DamageType.FIRE;
            case ELEMENT -> damage != null && damage != DamageType.PHYSICAL
                    && (rule.element() == null || damage.id().equals(rule.element()));
            case MELEE -> source != null && melee(source);
            case PROJECTILE -> source != null && source.is(DamageTypeTags.IS_PROJECTILE);
            case SLOW -> actor.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) || negative(actor, Effect.MOVE, null) < 0;
            case NETHER -> actor.level().dimension() == net.minecraft.world.level.Level.NETHER;
            case HIGH_QI -> qiServer(actor) && CombatCaster.power(actor) > CombatCaster.capacity(actor) * rule.threshold();
            case COMBAT -> STATES.containsKey(actor) && STATES.get(actor).combatUntil > now(actor)
                    && (rule.threshold() <= 0 || rule.threshold() >= 1 || healthFraction(actor) < rule.threshold());
            case NEAR_TEAM -> !allies(actor, rule.range()).isEmpty();
            case TRAIL -> actor.level().getBlockState(actor.blockPosition().below()).is(net.minecraft.world.level.block.Blocks.DIRT_PATH);
            case SOIL -> actor.level().getBlockState(actor.blockPosition().below()).is(net.minecraft.tags.BlockTags.DIRT);
            case SNOW -> actor.level().getBlockState(actor.blockPosition()).is(net.minecraft.tags.BlockTags.SNOW)
                    || actor.level().getBlockState(actor.blockPosition().below()).is(net.minecraft.tags.BlockTags.SNOW);
            case SHIELD_BROKEN, GUARD, ROCK, ORE, WOOD, FIRE_EDGE -> false;
        };
    }

    private static double passive(LivingEntity actor, Effect effect, LivingEntity other, DamageSource source, DamageType type) {
        double value = 0;
        for (var rule : traits(CombatDamageService.weaponForHit(actor, source))) {
            if (rule.signal() != Signal.HOLD || rule.effect() != effect || rule.check() == Check.GUARD
                    || !condition(rule, actor, other, source, type)) continue;
            if (rule.element() != null && !rule.element().equals("all") && (type == null || !rule.element().equals(type.id()))) continue;
            if ("all".equals(rule.element()) && type == DamageType.PHYSICAL) continue;
            value += rule.value();
        }
        return value;
    }

    private static double negative(LivingEntity target, Effect effect, DamageType type) {
        State state = STATES.get(target);
        if (state == null) return 0;
        return state.effects.values().stream().filter(s -> s.effect == effect && s.value < 0 && active(target, s)
                        && (s.type == null || type == s.type))
                .mapToDouble(Timed::value).min().orElse(0);
    }

    private static boolean active(LivingEntity holder, Timed value) {
        var state = STATES.get(holder);
        return now(holder) < value.until && (!value.byHolder || state != null && state.held == holder.getMainHandItem());
    }

    private static double timedPositive(LivingEntity target, Effect effect, DamageType type) {
        State state = STATES.get(target);
        if (state == null) return 0;
        return state.effects.values().stream().filter(s -> s.effect == effect && s.value > 0 && active(target, s)
                    && (s.type == null || type == s.type))
                .mapToDouble(Timed::value).max().orElse(0);
    }

    public static double resistance(LivingEntity actor, DamageType type) {
        if (!server(actor)) return 0;
        return passive(actor, Effect.RESIST, null, null, type) + relicResistance(actor, type) + memoryResistance(actor, type)
                + negative(actor, Effect.RESIST, type) + timedPositive(actor, Effect.RESIST, type);
    }

    private static double relicResistance(LivingEntity actor, DamageType type) {
        if (type != DamageType.FIRE) return 0;
        var held = actor.getMainHandItem();
        return switch (InnateGearRules.id(held).getPath()) {
            case "chiyu_gourd" -> com.example.yuanxian.legacy.LegacyRuntime.charges(held, Integer.MAX_VALUE) > 0
                    ? special("chiyu_gourd", 0).value() : 0;
            case "fire_capture_bottle" -> actor instanceof Player p && p.getInventory().items.stream()
                    .anyMatch(s -> s.has(com.example.yuanxian.item.ModDataComponents.FIRE_SEED.get()))
                    ? special("fire_capture_bottle", 0).value() : 0;
            default -> 0;
        };
    }

    public static double memoryResistance(LivingEntity actor, DamageType type) {
        var state = STATES.get(actor);
        if (state != null && state.held == actor.getMainHandItem()) {
            var color = state.colors.get(type);
            if (color != null && color.until > now(actor)) return color.value;
        }
        return 0;
    }

    public static double incomingBoost(LivingEntity target, DamageSource source, DamageType type) {
        if (type != DamageType.PHYSICAL || !direct(target, source) || !(source.getEntity() instanceof LivingEntity owner)) return 1;
        return 1 + passive(owner, Effect.DAMAGE, target, source, type);
    }

    public static double conversion(LivingEntity target, DamageSource source, DamageType type, DamageType element) {
        if (type != DamageType.PHYSICAL || !direct(target, source) || !melee(source)
                || !(source.getEntity() instanceof LivingEntity owner)) return 0;
        return passive(owner, Effect.CONVERT, target, source, element);
    }

    public static double outputFactor(LivingEntity target, DamageSource source, DamageType type) {
        if (!(source.getEntity() instanceof LivingEntity owner)) return 1;
        var state = STATES.get(owner);
        if (state == null) return 1;
        double max = 0;
        for (var rule : state.effects.values()) {
            if (rule.effect != Effect.OUTGOING || !active(owner, rule) || rule.type != null && type != rule.type) continue;
            if (rule.extra == 1 && (!melee(source) || !(target instanceof Player) || target == rule.owner)) continue;
            if (rule.extra == -1 && type == DamageType.PHYSICAL) continue;
            if (rule.value > max) {
                max = rule.value;
            }
        }
        return 1 - max;
    }

    public static void entered(LivingDamageEvent.Pre event, DamageType type, double conversion, double saved) {
        var target = event.getEntity();
        var source = event.getSource();
        var owner = source.getEntity() instanceof LivingEntity living ? living : null;
        boolean tracked = STATES.containsKey(target) || !traits(target.getMainHandItem()).isEmpty()
                || owner != null && (STATES.containsKey(owner) || !traits(CombatDamageService.weaponForHit(owner, source)).isEmpty());
        if (!tracked || settlement(source) || ArmorSetAbilities.settlement(source)
                || CombatDamageService.isDerivedHit(target)) return;
        HITS.put(event.getContainer(), new Receipt(owner, target, source, type, direct(target, source), conversion, target.getHealth(), saved));
    }

    public static float finalDamage(LivingEntity target, DamageSource source, float damage) {
        if (damage <= 0 || !readyActor(target) || settlement(source) || ArmorSetAbilities.settlement(source)
                || ShieldRuntime.bypassesShields(source)) return damage;
        var type = StatsRuntime.mappedType(source).orElse(null);
        if (target.getVehicle() instanceof com.example.yuanxian.entity.RideableFlyingSwordEntity sword)
            damage = sword.protectRider(target, source, damage);
        double mitigation = passive(target, Effect.MITIGATION, null, source, type);
        if (melee(source)) mitigation += timedPositive(target, Effect.MITIGATION, DamageType.PHYSICAL);
        damage *= (float) (1 - Math.clamp(mitigation, 0, .9));
        if (damage <= 0 || traits(target.getMainHandItem()).isEmpty()) return damage;
        for (Trait item : traits(target.getMainHandItem())) {
            if (item.effect() != Effect.DELAY) continue;
            double delayed = Math.min(target.getMaxHealth() * item.secondary(),
                    (damage - target.getMaxHealth() * item.threshold()) * item.value());
            if (delayed <= 0) continue;
            var state = state(target);
            if (state.debts.size() >= 32) continue;
            var bonus = traits(target.getMainHandItem()).stream()
                    .filter(t -> t.effect() == Effect.QI && t.signal() == Signal.HURT && t.check() == Check.GUARD).findFirst();
            var account = new Account(delayed, bonus.map(Trait::value).orElse(0d),
                    bonus.map(t -> (long)t.threshold()).orElse(0L), item.layers());
            for (int i = 1; i <= item.layers(); i++)
                state.debts.add(new Repayment(target, delayed / item.layers(), now(target) + item.duration() * i / item.layers(), account));
            saveDebts(target, state);
            damage -= (float) delayed;
        }
        return Math.max(0, damage);
    }

    public static void accepted(DamageContainer container, LivingDamageEvent.Post event) {
        var hit = HITS.remove(container);
        if (hit == null) return;
        double loss = Math.min(event.getNewDamage(), Math.max(0, hit.health - hit.target.getHealth()));
        if (loss <= 0) return;
        finishWeakness(hit);
        var owner = hit.owner;
        var target = hit.target;
        if (owner != null && owner != target && (enemy(owner, target) || !target.isAlive())) {
            State actorState = state(owner);
            actorState.combatUntil = now(owner) + COMBAT_TICKS;
            actorState.lastDealt = loss;
            if (hit.direct) {
                if (hit.broken) dispatch(owner, target, Signal.SHIELD_HIT, hit.source, hit.type, hit.absorbed, true, 1);
                dispatch(owner, target, Signal.HIT, hit.source, hit.type, loss * (1 - hit.conversion), false, 0);
                if (hit.conversion > 0) {
                    DamageType converted = conversion(target, hit.source, DamageType.PHYSICAL, DamageType.FIRE) > 0 ? DamageType.FIRE : DamageType.METAL;
                    dispatch(owner, target, Signal.HIT, hit.source, converted, loss * hit.conversion, false, -1);
                }
                if (!target.isAlive()) dispatch(owner, target, Signal.KILL, hit.source, hit.type, loss, false, 0);
            }
        }
        if (!target.isAlive()) return;
        State targetState = state(target);
        if (owner != null && enemy(owner, target)) targetState.combatUntil = now(target) + COMBAT_TICKS;
        targetState.damagedAt = now(target);
        if (hit.resistanceSaved > 0 && held(target, "yuanying_jiuse_sword") && hit.type != null && owner != null) {
            var rule = special("yuanying_jiuse_sword", 0);
            var saved = counter(target, new Key(id("returned_" + hit.type.id()), owner), rule.duration());
            saved.until = now(target) + rule.duration();
            saved.remainder = Math.min(rule.layers()*rule.value(), saved.remainder + hit.resistanceSaved);
        }
        dispatch(target, owner, Signal.HURT, hit.source, hit.type, loss, false, hit.resistanceSaved);
        for (var ally : allies(target, 4)) {
            if (!held(ally, "huashen_xuanji_spear") || !allies(ally, 4).stream().limit(2).toList().contains(target)) continue;
            dispatch(ally, target, Signal.TEAM_HURT, hit.source, hit.type, loss, false, 0);
        }
    }

    private static void finishWeakness(Receipt hit) {
        if (!melee(hit.source) || !(hit.target instanceof Player) || hit.owner == null) return;
        var state = STATES.get(hit.owner);
        if (state == null) return;
        var pick = state.effects.values().stream().filter(t -> t.effect == Effect.OUTGOING
                        && t.extra == 1 && t.owner != hit.target && active(hit.owner, t))
                .max(Comparator.comparingDouble(Timed::value)).orElse(null);
        if (pick == null) return;
        state.effects.remove(pick.key);
        if (!readyActor(pick.owner) || !hit.target.isAlive()) return;
        var rule = special("qi_chixia_spear", 0);
        var guard = state(pick.owner);
        var key = new Key(id("spear_ally_heal"), null);
        if (guard.cooldowns.getOrDefault(key, 0L) > now(pick.owner)) return;
        heal(hit.target, rule.value(), key.id);
        guard.cooldowns.put(key, now(pick.owner) + rule.cooldown());
    }

    public static boolean held(LivingEntity actor, String path) {
        return InnateGearRules.id(actor.getMainHandItem()).equals(ResourceLocation.fromNamespaceAndPath("yuanxian", path));
    }

    public static double shieldDamageFactor(DamageSource source) {
        return melee(source) && source.getEntity() instanceof LivingEntity actor && held(actor, "zhuji_yuheng_yizhuang_spear")
                ? 1 + special("zhuji_yuheng_yizhuang_spear", 0).value() : 1;
    }

    private static long reducedDrain(LivingEntity target, long amount) {
        if (!held(target, "zhuji_yuheng_yizhuang_sword") || target.getActiveEffects().stream()
                .noneMatch(x -> x.getEffect().value().getCategory() == MobEffectCategory.HARMFUL)) return amount;
        return Math.max(0, (long) Math.floor(amount * (1 - special("zhuji_yuheng_yizhuang_sword", 0).value())));
    }

    public static boolean applyStatus(LivingEntity actor, MobEffectInstance effect, Entity source,
                                      com.llamalad7.mixinextras.injector.wrapoperation.Operation<Boolean> original) {
        if (!readyActor(actor) || effect.getDuration() <= 0 || effect.getEffect().value().getCategory() != MobEffectCategory.HARMFUL
                || source == actor || source instanceof LivingEntity owner && !enemy(owner, actor)) return original.call(effect, source);
        boolean xuanji = held(actor, "huashen_xuanji_sword");
        boolean wuye = held(actor, "zhuji_wuyao_yeque_spear") && effect.getEffect().equals(MobEffects.MOVEMENT_SLOWDOWN);
        if (!xuanji && !wuye) return original.call(effect, source);
        var state = state(actor);
        int duration = effect.getDuration();
        boolean softened = false;
        if (xuanji) {
            duration = Math.max(1, (int) Math.floor(duration * (1 - special(actor.getMainHandItem(), 0).value())));
            var shield = id("huashen_xuanji_sword/2");
            softened = !state.usedWard && effect.getEffect().equals(MobEffects.MOVEMENT_SLOWDOWN) && sourceShield(actor, shield) > 0;
            if (softened) duration = Math.max(0, duration - (int) special("huashen_xuanji_sword", 3).value());
            if (duration == 0) {
                state.usedWard = true;
                return false;
            }
        }
        var applied = new MobEffectInstance(effect.getEffect(), duration, effect.getAmplifier(), effect.isAmbient(),
                effect.isVisible(), effect.showIcon());
        boolean success = original.call(applied, source);
        if (!success) return false;
        if (xuanji) {
            state.trackedDebuffs.put(effect.getEffect(), applied);
            if (softened) state.usedWard = true;
        }
        if (wuye) {
            var key = new Key(id("night_spear_slow"), null);
            if (state.cooldowns.getOrDefault(key, 0L) <= now(actor)) {
                var rule = special(actor.getMainHandItem(), 0);
                double reduction = Math.min(.9, .15 * (effect.getAmplifier() + 1));
                double compensation = reduction * rule.value() / (1 - reduction);
                apply(actor, new Timed(Effect.MOVE, null, compensation, now(actor) + duration, actor, true,
                        key.id, 0, 0, 0, 0));
                state.cooldowns.put(key, now(actor) + rule.cooldown());
                if (source instanceof LivingEntity other)
                    relicModifier(actor, other, "zhuji_wuyao_yeque_spear", 1, Effect.MOVE, null, false, 40);
            }
        }
        return true;
    }

    public static void shieldConsumed(DamageContainer container, List<ShieldLedger.Consumption> sources) {
        var hit = HITS.get(container);
        if (hit == null || sources.isEmpty()) return;
        double absorbed = sources.stream().mapToDouble(ShieldLedger.Consumption::blocked).sum();
        boolean broken = sources.stream().anyMatch(ShieldLedger.Consumption::broken);
        hit.absorbed += absorbed;
        hit.broken |= broken;
        if (hit.owner != null && hit.direct) {
            dispatch(hit.owner, hit.target, Signal.SHIELD_HIT, hit.source, hit.type, absorbed, broken, 0);
        }
        boolean innateBroken = sources.stream().anyMatch(s -> s.broken() && s.source().getPath().startsWith(PREFIX));
        dispatch(hit.target, hit.owner, Signal.SHIELD_TAKE, hit.source, hit.type, absorbed, broken, innateBroken ? 1 : 0);
    }

    public static double shieldGrantFactor(LivingEntity target) {
        var state = STATES.get(target);
        if (state == null) return 1;
        return 1 - state.effects.values().stream()
                .filter(s -> s.effect == Effect.SHIELD_BLOCK && s.extra != 1 && active(target, s))
                .mapToDouble(Timed::value).max().orElse(0);
    }

    public static double shieldAbsorptionFactor(LivingEntity target) {
        var state = STATES.get(target);
        if (state == null) return 1;
        return 1 - state.effects.values().stream()
                .filter(s -> s.effect == Effect.SHIELD_BLOCK && s.extra == 1 && active(target, s))
                .mapToDouble(Timed::value).max().orElse(0);
    }

    public static void paid(LivingEntity actor, long amount) {
        if (amount > 0 && readyActor(actor)) dispatch(actor, null, Signal.PAID, null, null, amount, false, 0);
    }

    public static void relicModifier(LivingEntity actor, LivingEntity target, String item, int index, Effect effect,
                                     DamageType type, boolean held, int ticks) {
        if (!readyActor(target)) return;
        var rule = special(item, index);
        var key = rule.source(ResourceLocation.fromNamespaceAndPath("yuanxian", item), index);
        apply(target, new Timed(effect, type, rule.value(), now(target) + rule.ticks(ticks), actor, held, key, 0, 0, 0, 0));
    }

    public static boolean relicShield(LivingEntity actor, String item, int index) {
        var rule = special(item, index);
        return ShieldRuntime.grant(actor, rule.source(ResourceLocation.fromNamespaceAndPath("yuanxian", item), index),
                (float) rule.value(), rule.ticks(HOLD_SHIELD_TICKS));
    }

    public static boolean shieldMatches(ResourceLocation key, DamageSource source) {
        return !key.toString().equals("yuanxian:innate_gear/chiyu_gourd/1")
                || StatsRuntime.mappedType(source).orElse(null) == DamageType.FIRE;
    }

    public static long artCost(LivingEntity actor, long amount) {
        long forged = com.example.yuanxian.forging.ForgedEquipment.qiCost(actor.getMainHandItem(), amount);
        double discount = 0;
        for (var rule : traits(actor.getMainHandItem())) {
            if (rule.signal() == Signal.COST && condition(rule, actor, null, null, null)) discount += rule.value();
        }
        return amount == 0 ? 0 : Math.max(1, (long) Math.floor(forged * (1 - discount)));
    }

    public static double capacityBonus(LivingEntity actor) { return passive(actor, Effect.QI_CAP, null, null, null); }
    public static double recoveryBonus(LivingEntity actor) { return passive(actor, Effect.QI_RATE, null, null, null); }

    public static double healFactor(LivingEntity target, double otherwise, double limit) {
        double increased = 1 + passive(target, Effect.HEALING, null, null, null);
        double base = otherwise * increased;
        var state = STATES.get(target);
        if (state == null) return base;
        var picked = state.effects.values().stream().filter(s -> s.effect == Effect.HEAL_BLOCK && active(target, s))
                .max(Comparator.comparingDouble(Timed::value).thenComparing(s -> s.key.toString())).orElse(null);
        if (picked == null) return base;
        double result = base * (1 - picked.value);
        double room = Math.min(limit, target.getMaxHealth() - target.getHealth());
        double saved = Math.max(0, Math.min(base, room) - Math.min(result, room));
        if (saved > 0 && picked.extra > 0 && readyActor(picked.owner)) {
            var meter = counter(picked.owner, new Key(picked.key, null), picked.step > 0 ? 160 : 40);
            meter.remainder += saved;
            if (picked.step > 0 && meter.remainder >= picked.step) {
                meter.reset();
                restore(picked.owner, 5);
                allies(picked.owner, picked.range).stream().filter(a -> healthFraction(a) < 1)
                        .min(Comparator.comparingDouble(a -> a.distanceToSqr(target)))
                        .ifPresent(a -> heal(a, picked.reward, picked.key));
            } else if (picked.step == 0) {
                var rule = special("zhuji_wuyao_yeque_sword", 0);
                var updates = state(picked.owner).rebates;
                var prior = updates.get(picked.key);
                long deadline = prior == null ? now(picked.owner) + rule.duration() : prior.at;
                double total = (prior == null ? 0 : prior.amount) + saved * rule.value();
                updates.put(picked.key, new Rebate(picked.key, Math.min(rule.threshold(), total), deadline));
                meter.reset();
            }
        }
        return result;
    }

    public static void healed(LivingEntity target, double actual) {
        if (actual > 0 && readyActor(target) && !HealingRuntime.currentSource(target).getPath().startsWith(PREFIX))
            dispatch(target, null, Signal.HEAL, null, null, actual, false, 0);
    }

    private static Counter counter(LivingEntity actor, Key key, int duration) {
        var counters = state(actor).counters;
        if (counters.size() >= MAX_COUNTERS && !counters.containsKey(key)) {
            var earliest = counters.entrySet().stream().min(Comparator.comparingLong(e -> e.getValue().until)).orElseThrow();
            counters.remove(earliest.getKey());
        }
        var counter = counters.computeIfAbsent(key, unused -> new Counter());
        if (counter.until <= now(actor)) {
            counter.reset();
            counter.until = now(actor) + duration;
        }
        return counter;
    }

    private static void dispatch(LivingEntity actor, LivingEntity other, Signal signal, DamageSource source,
                                 DamageType type, double amount, boolean broke, double extra) {
        if (!readyActor(actor)) return;
        var weapon = CombatDamageService.weaponForHit(actor, source);
        var traits = traits(weapon);
        if (traits.isEmpty()) return;
        State state = state(actor);
        Counter meter = null;
        int index = 0;
        for (var rule : traits) {
            ResourceLocation key = rule.source(InnateGearRules.id(weapon), index++);
            if (rule.signal() != signal || !eligible(rule, actor, other, signal, source, type, broke, extra)) continue;
            if (signal == Signal.HIT && extra == -1 && rule.check() != Check.FIRE && rule.check() != Check.ELEMENT) continue;
            if (signal == Signal.SHIELD_HIT && extra > 0 && rule.check() != Check.SHIELD_BROKEN) continue;
            long time = now(actor);
            boolean isTarget = signal == Signal.HIT || signal == Signal.SHIELD_HIT;
            boolean targeted = isTarget && other != null;
            Key cooldown = new Key(key, targeted && rule.effect() == Effect.MOVE ? other : null);
            if (state.cooldowns.getOrDefault(cooldown, 0L) > time) continue;
            double tally = rule.secondary() == -1 && rule.effect() == Effect.WARD ? actor.getMaxHealth() * rule.step() : rule.step();
            if (rule.effect() == Effect.EXPOSURE) {
                if (rule.signal() == Signal.HARVEST) continue;
                meter = counter(actor, new Key(key, targeted ? other : null), rule.ticks(COMBAT_TICKS));
                if (signal == Signal.HIT && time - meter.lastAdd < 8) continue;
                double add = rule.check() == Check.GUARD && signal == Signal.HURT && rule.step() == 9 ? extra : amount;
                if (rule.check() == Check.GUARD && signal == Signal.HURT && rule.step() == 0 && (other == null || !meter.sources.add(other))) continue;
                meter.remainder += rule.step() > 0 ? add : 1;
                double step = rule.step() > 0 ? rule.step() : 1;
                if (meter.remainder >= step && meter.layers < rule.layers()) {
                    int increase = Math.min((int) (meter.remainder / step), rule.layers() - meter.layers);
                    meter.layers += increase;
                    meter.remainder -= increase * step;
                    meter.lastAdd = time;
                    if (rule.check() != Check.GUARD || signal != Signal.HURT || rule.step() > 0) meter.until = time + rule.ticks(COMBAT_TICKS);
                }
                if (rule.value() < 0 && targeted && meter.layers > 0)
                    apply(other, new Timed(Effect.RESIST, DamageType.fromId(rule.element()), rule.value() * meter.layers,
                            meter.until, actor, false, key, 0, 0, 0, 0));
                continue;
            }
            if (rule.layers() > 0 && rule.effect() != Effect.RECOLLECT && rule.effect() != Effect.DELAY
                    && !(rule.effect() == Effect.BURST && rule.check() == Check.GUARD)
                    && rule.effect() != Effect.HEAL_BLOCK && !(rule.effect() == Effect.WARD && rule.secondary() == 1)) {
                if (meter == null) meter = relatedMeter(actor, targeted ? other : null, traits);
                if (meter == null || meter.layers < rule.layers()) continue;
            }
            if (tally > 0 && (rule.effect() == Effect.WARD || rule.effect() == Effect.QI || rule.effect() == Effect.HEAL_TEAM
                    || rule.effect() == Effect.SHIELD_TEAM || rule.effect() == Effect.BURST && meter == null)) {
                var accumulated = counter(actor, new Key(key, targeted ? other : null), rule.ticks(COMBAT_TICKS));
                accumulated.remainder += amount;
                if (amount > 0) accumulated.until = time + rule.ticks(COMBAT_TICKS);
                if (accumulated.remainder < tally) continue;
                if (rule.effect() != Effect.HEAL_TEAM && rule.effect() != Effect.SHIELD_TEAM) accumulated.remainder -= tally;
            }
            boolean activated = effect(actor, other, signal, rule, key, type, meter);
            if (activated && rule.cooldown() > 0) state.cooldowns.put(cooldown, time + rule.cooldown());
            if (activated && meter != null && rule.layers() > 0 && (rule.effect() == Effect.BURST || rule.effect() == Effect.WARD
                    || rule.effect() == Effect.SETTLE || rule.effect() == Effect.QI_DRAIN)) {
                if (other != null) {
                    var targetState = STATES.get(other);
                    if (targetState != null) targetState.effects.values().removeIf(effect -> effect.effect == Effect.RESIST
                            && effect.owner == actor && effect.key.getPath().startsWith(PREFIX));
                }
                meter.reset();
            }
        }
    }

    private static boolean eligible(Trait rule, LivingEntity actor, LivingEntity other, Signal signal, DamageSource source,
                                    DamageType type, boolean broke, double extra) {
        return switch (rule.check()) {
            case SHIELD_BROKEN -> broke && (signal != Signal.SHIELD_TAKE || rule.range() == 0 || extra > 0)
                    && (signal != Signal.SHIELD_HIT || (rule.secondary() == 1) == (extra > 0));
            case GUARD -> switch (signal) {
                case HIT -> !state(actor).colors.isEmpty();
                case HURT -> switch (rule.effect()) {
                    case WARD -> rule.step() == 6 ? other != null && negative(other, Effect.ATTACK_RATE, null) < 0 : extra > 0;
                    case EXPOSURE -> rule.step() == 9 ? extra > 0 : rule.step() == 6 ? source != null && source.getEntity() == null : other != null && enemy(other, actor);
                    default -> false;
                };
                default -> false;
            };
            default -> condition(rule, actor, other, source, type);
        };
    }

    private static Counter relatedMeter(LivingEntity actor, LivingEntity target, List<Trait> traits) {
        State state = state(actor);
        for (int i = 0; i < traits.size(); i++) {
            if (traits.get(i).effect() != Effect.EXPOSURE) continue;
            var key = traits.get(i).source(InnateGearRules.id(actor.getMainHandItem()), i);
            var meter = state.counters.get(new Key(key, target));
            if (meter == null) meter = state.counters.get(new Key(key, null));
            if (meter != null && meter.until > now(actor)) return meter;
        }
        return null;
    }

    private static boolean effect(LivingEntity actor, LivingEntity other, Signal signal, Trait rule, ResourceLocation key, DamageType type, Counter meter) {
        boolean attacking = signal == Signal.HIT || signal == Signal.SHIELD_HIT;
        LivingEntity recipient = attacking ? other : actor;
        double value = rule.value();
        long end = now(actor) + rule.ticks(HOLD_SHIELD_TICKS);
        var state = state(actor);
        switch (rule.effect()) {
            case RESIST, MOVE, ATTACK_RATE, MITIGATION, IMPULSE, OUTGOING, SHIELD_BLOCK, HEAL_BLOCK -> {
                if (recipient == null || !readyActor(recipient)) return false;
                DamageType relevant = rule.element() != null && !rule.element().equals("all") ? DamageType.fromId(rule.element())
                        : rule.check() == Check.PHYSICAL || rule.effect() == Effect.MITIGATION ? DamageType.PHYSICAL : null;
                if (rule.effect() == Effect.RESIST && "all".equals(rule.element())) {
                    var recent = state.colors.values().stream().max(Comparator.comparingLong(Element::until)).orElse(null);
                    if (recent == null) return false;
                    relevant = recent.type;
                    if (StatsRuntime.value(recipient, StatsRuntime.resistance(relevant)) > rule.threshold()) value -= rule.secondary();
                }
                if (rule.effect() == Effect.HEAL_BLOCK && rule.layers() > 0) {
                    if (meter == null || meter.layers < rule.layers()) return false;
                    if (rule.secondary() == -2) {
                        var nearby = enemies(actor, recipient, rule.range()).stream()
                                .filter(a -> relatedMeter(actor, a, traits(actor.getMainHandItem())) != null).findFirst().orElse(null);
                        if (nearby == null) return false;
                        apply(nearby, new Timed(rule.effect(), null, value, end, actor, false, key, 0, 0, 0, 0));
                        var otherMeter = relatedMeter(actor, nearby, traits(actor.getMainHandItem()));
                        otherMeter.layers = Math.max(0, otherMeter.layers - 1);
                        meter.layers = Math.max(0, meter.layers - 1);
                    }
                }
                var modifier = new Timed(rule.effect(), relevant, value, end, actor, !attacking,
                        key, rule.secondary(), rule.step(), rule.range(), rule.threshold());
                apply(recipient, modifier);
                if (rule.effect() == Effect.MOVE && attacking && rule.layers() > 0 && meter != null) {
                    enemies(actor, recipient, rule.range()).stream().findFirst().ifPresent(enemy -> apply(enemy, modifier));
                    meter.reset();
                }
            }
            case IGNITE -> {
                if (recipient == null || !readyActor(recipient) || recipient.fireImmune() || wet(recipient)) return false;
                recipient.setRemainingFireTicks(Math.max(recipient.getRemainingFireTicks(), rule.duration()));
            }
            case QI -> restore(actor, (long) value);
            case QI_DRAIN -> {
                if (other == null) return false;
                if (qiServer(other)) {
                    long debit = Math.min(reducedDrain(other, (long) value), CombatCaster.power(other));
                    if (debit > 0 && CombatCaster.spend(other, debit)) restore(actor, Math.min((long) rule.threshold(), debit));
                } else burst(actor, other, DamageType.METAL, rule.secondary());
            }
            case WARD -> {
                double amount = rule.threshold() > 1 ? Math.min(rule.threshold(), actor.getMaxHealth() * value) : value;
                if (rule.secondary() == 1 && rule.step() > 0) amount = Math.min(rule.layers(), sourceShield(actor, key) + value);
                grant(actor, key, amount, rule.ticks(HOLD_SHIELD_TICKS));
                if (rule.range() > 0 && rule.secondary() > 0 && signal == Signal.HURT) {
                    if (rule.threshold() > 1 && healthFraction(actor) < .4)
                        lowest(actor, rule.range(), 1).ifPresent(friend -> grant(friend, key, rule.secondary(), rule.duration()));
                    if (rule.threshold() <= 1)
                        enemies(actor, actor, rule.range()).stream().findFirst().ifPresent(foe ->
                                apply(foe, new Timed(Effect.OUTGOING, null, rule.secondary(), now(actor) + 60,
                                        actor, false, key, -1, 0, 0, 0)));
                }
            }
            case HEAL_TEAM, SHIELD_TEAM -> {
                var ally = lowest(actor, rule.range(), rule.threshold() > 0 ? rule.threshold() : 1);
                if (rule.effect() == Effect.SHIELD_TEAM && rule.secondary() == 1) grant(actor, key, value, rule.ticks(HOLD_SHIELD_TICKS));
                if (ally.isEmpty()) return false;
                if (rule.effect() == Effect.HEAL_TEAM) {
                    double room = ally.get().getMaxHealth() - ally.get().getHealth();
                    heal(ally.get(), value, key);
                    if (rule.secondary() > 0) grant(ally.get(), key, Math.min(rule.secondary(), Math.max(0, value - room)), HOLD_SHIELD_TICKS);
                } else grant(ally.get(), key, value, rule.ticks(HOLD_SHIELD_TICKS));
                state.counters.remove(new Key(key, null));
                if (meter != null) meter.reset();
            }
            case BURST -> {
                var element = rule.element() == null ? type : DamageType.fromId(rule.element());
                if (other == null || !enemy(actor, other)) {
                    if (rule.secondary() < 0) restore(actor, (long) -rule.secondary());
                } else {
                    if (rule.threshold() > 0) value = Math.clamp(other.getMaxHealth() * value, rule.secondary(), rule.threshold());
                    if (rule.check() == Check.GUARD) {
                        var color = state.colors.values().stream().filter(e -> e.source == other && e.until > now(actor))
                                .max(Comparator.comparingLong(Element::until)).orElse(null);
                        if (color == null) return false;
                        var ruleBook = special("yuanying_jiuse_sword", 0);
                        var saved = state.counters.get(new Key(id("returned_" + color.type.id()), other));
                        if (saved == null || saved.until <= now(actor)) return false;
                        int charges = Math.min(ruleBook.layers(), (int) (saved.remainder / ruleBook.value()));
                        if (charges == 0) return false;
                        element = color.type;
                        value *= charges;
                        saved.remainder -= charges * ruleBook.value();
                    }
                    if (rule.secondary() == .5 && rule.step() > 0) {
                        var recipientOfCharge = enemies(actor, other, rule.range()).stream().findFirst().orElse(other);
                        burst(actor, recipientOfCharge, element, value);
                        return true;
                    }
                    burst(actor, other, element, value);
                    if (rule.range() > 0) {
                        var extraTarget = enemies(actor, other, rule.range()).stream().findFirst().orElse(null);
                        if (extraTarget != null) {
                            double additional = rule.threshold() > 0 ? Math.clamp(extraTarget.getMaxHealth() * rule.value(), rule.secondary(), rule.threshold())
                                    : rule.secondary() >= 1 ? rule.secondary() : value;
                            burst(actor, extraTarget, element, additional);
                        }
                        if (rule.secondary() > 0 && rule.secondary() < 1 && rule.step() == 4) {
                            var debuff = new Timed(Effect.HEAL_BLOCK, null, rule.secondary(), now(actor) + 80,
                                    actor, false, key, 0, 0, 0, 0);
                            apply(other, debuff);
                            if (extraTarget != null) apply(extraTarget, debuff);
                        }
                    }
                }
            }
            case RECOLLECT -> {
                if (type == null || type == DamageType.PHYSICAL) return false;
                state.colors.entrySet().removeIf(e -> e.getValue().until <= now(actor));
                if (!state.colors.containsKey(type) && state.colors.size() >= rule.layers()) {
                    var oldest = state.colors.values().stream().min(Comparator.comparingLong(Element::until)).orElseThrow();
                    state.colors.remove(oldest.type);
                }
                state.colors.put(type, new Element(type, other, end, value));
            }
            case SETTLE -> {
                if (state.debts.isEmpty()) return false;
                boolean settled = settle(state, rule, state.lastDealt);
                if (settled) saveDebts(actor, state);
                return settled;
            }
            default -> { return false; }
        }
        return true;
    }

    public static void resumed(LivingEntity actor) {
        if (readyActor(actor) && actor.getPersistentData().contains(DEFERRED_NBT)) state(actor);
    }

    private static State readState(LivingEntity actor) {
        var state = new State();
        var data = actor.getPersistentData().getList(DEFERRED_NBT, net.minecraft.nbt.Tag.TAG_COMPOUND);
        for (int i = 0; i < Math.min(32, data.size()); i++) {
            var saved = data.getCompound(i);
            var entries = saved.getList("payments", net.minecraft.nbt.Tag.TAG_COMPOUND);
            double amount = saved.getDouble("original");
            if (!(amount > 0) || !Double.isFinite(amount) || entries.isEmpty() || entries.size() > 3
                    || state.debts.size() + entries.size() > 32) continue;
            var account = new Account(amount, Math.clamp(saved.getDouble("refund"), 0, 1),
                    Math.clamp(saved.getLong("refund_cap"), 0, 100_000), entries.size());
            account.paid = Math.clamp(saved.getDouble("paid"), 0, amount);
            account.offset = Math.clamp(saved.getDouble("offset"), 0, amount);
            for (int j = 0; j < entries.size(); j++) {
                var entry = entries.getCompound(j);
                state.debts.add(new Repayment(actor, Math.clamp(entry.getDouble("amount"), 0, amount),
                        Math.max(0, entry.getLong("tick")), account));
            }
        }
        return state;
    }

    private static void saveDebts(LivingEntity actor, State state) {
        var data = actor.getPersistentData();
        if (!actor.isAlive() || state.debts.isEmpty()) { data.remove(DEFERRED_NBT); return; }
        var receipts = new java.util.LinkedHashMap<Account, net.minecraft.nbt.ListTag>();
        for (var payment : state.debts) {
            var entry = new net.minecraft.nbt.CompoundTag();
            entry.putDouble("amount", payment.amount);
            entry.putLong("tick", payment.tick);
            receipts.computeIfAbsent(payment.account, unused -> new net.minecraft.nbt.ListTag()).add(entry);
        }
        var saved = new net.minecraft.nbt.ListTag();
        receipts.forEach((account, payments) -> {
            var receipt = new net.minecraft.nbt.CompoundTag();
            receipt.putDouble("original", account.original);
            receipt.putDouble("refund", account.refund);
            receipt.putLong("refund_cap", account.maxRefund);
            receipt.putDouble("paid", account.paid);
            receipt.putDouble("offset", account.offset);
            receipt.put("payments", payments);
            saved.add(receipt);
        });
        data.put(DEFERRED_NBT, saved);
    }

    private static boolean settle(State state, Trait rule, double dealt) {
        var account = state.debts.getFirst().account;
        double budget = rule.layers() > 0 ? rule.value() : dealt * rule.value();
        budget = Math.min(budget, account.original * rule.threshold() - account.offset);
        for (int index = state.debts.size() - 1; index >= 0 && budget > 0; index--) {
            var debt = state.debts.get(index);
            if (debt.account != account) continue;
            double amount = Math.min(budget, debt.amount);
            budget -= amount;
            account.offset += amount;
            state.debts.set(index, new Repayment(debt.actor, debt.amount - amount, debt.tick, account));
        }
        return true;
    }

    private static void apply(LivingEntity target, Timed effect) { state(target).effects.put(effect.key, effect); }

    private static double sourceShield(LivingEntity actor, ResourceLocation key) {
        return ShieldRuntime.sources(actor).stream().filter(s -> s.source().equals(key)).mapToDouble(ShieldLedger.Entry::amount).sum();
    }

    private static void grant(LivingEntity actor, ResourceLocation key, double amount, int duration) {
        double remaining = sourceShield(actor, key);
        var owner = state(actor);
        double old = remaining > 0 ? owner.shieldCap.getOrDefault(key, remaining) : 0;
        if (amount > old && ShieldRuntime.grant(actor, key, (float) (remaining + amount - old), duration))
            owner.shieldCap.put(key, amount);
    }

    private static void restore(LivingEntity actor, long qi) {
        if (qi > 0 && qiServer(actor)) CombatCaster.recover(actor, qi);
    }

    private static void heal(LivingEntity actor, double amount, ResourceLocation key) {
        HealingRuntime.healCapped(actor, (float) amount, key);
    }

    private static void burst(LivingEntity actor, LivingEntity target, DamageType type, double damage) {
        if (damage > 0 && type != null && BURSTS.size() < 2048 && enemy(actor, target))
            BURSTS.add(new Burst(actor, target, type, (float) damage));
    }

    private static List<LivingEntity> allies(LivingEntity actor, double range) {
        if (range <= 0) return List.of();
        return actor.level().getEntitiesOfClass(LivingEntity.class, actor.getBoundingBox().inflate(range),
                a -> allied(actor, a) && readyActor(a) && actor.distanceToSqr(a) <= range * range).stream()
                .sorted(Comparator.<LivingEntity>comparingDouble(actor::distanceToSqr).thenComparingInt(Entity::getId)).toList();
    }

    private static List<LivingEntity> enemies(LivingEntity actor, LivingEntity origin, double range) {
        var result = origin.level().getEntitiesOfClass(LivingEntity.class, origin.getBoundingBox().inflate(range),
                a -> a != origin && enemy(actor, a) && origin.distanceToSqr(a) <= range * range);
        return result.stream().sorted(Comparator.<LivingEntity>comparingDouble(origin::distanceToSqr).thenComparingInt(Entity::getId)).toList();
    }

    private static java.util.Optional<LivingEntity> lowest(LivingEntity source, double range, double fraction) {
        return allies(source, range).stream().filter(a -> healthFraction(a) < fraction)
                .min(Comparator.comparingDouble(InnateGearCombat::healthFraction)
                        .thenComparingDouble(source::distanceToSqr).thenComparingInt(Entity::getId));
    }

    public static double incomingKnockback(LivingEntity actor, DamageSource source, float healthDamage) {
        double factor = passive(actor, Effect.IMPULSE, null, source, null);
        if (source != null && source.getEntity() instanceof LivingEntity other)
            factor -= negative(other, Effect.IMPULSE, null);
        for (int index = 0; index < traits(actor.getMainHandItem()).size(); index++) {
            var rule = traits(actor.getMainHandItem()).get(index);
            if (rule.effect() != Effect.IMPULSE || rule.signal() != Signal.HOLD) continue;
            if (rule.check() == Check.GUARD && rule.threshold() > 0 && healthDamage > 0
                    && healthDamage < actor.getMaxHealth() * rule.threshold()) factor += rule.value();
            if (rule.check() == Check.HIGH_QI && rule.step() > 0 && condition(rule, actor, null, source, null)) {
                var state = state(actor);
                var key = new Key(rule.source(InnateGearRules.id(actor.getMainHandItem()), index), null);
                if (state.cooldowns.getOrDefault(key, 0L) <= now(actor) && CombatCaster.spend(actor, (long) rule.step()))
                    state.cooldowns.put(key, now(actor) + rule.cooldown());
                else factor -= rule.value();
            }
        }
        return 1 - Math.clamp(factor, 0, .9);
    }

    private static void statusEnds(LivingEntity actor, State state) {
        if (state.trackedDebuffs.isEmpty()) return;
        int before = state.trackedDebuffs.size();
        state.trackedDebuffs.keySet().removeIf(key -> actor.getEffect(key) == null);
        int cleared = before - state.trackedDebuffs.size();
        if (cleared == 0) return;
        var collect = special("huashen_xuanji_sword", 1);
        if (now(actor) >= state.wardProgressUntil) state.wardProgress = 0;
        state.wardProgress += cleared;
        state.wardProgressUntil = now(actor) + collect.duration();
        if (state.wardProgress >= collect.value() && relicShield(actor, "huashen_xuanji_sword", 2)) {
            state.usedWard = false;
            state.wardProgress = 0;
        }
    }

    public static void tick(net.minecraft.server.MinecraftServer server) {
        for (var player : server.getPlayerList().getPlayers())
            if (readyActor(player) && (!traits(player.getMainHandItem()).isEmpty() || player.getPersistentData().contains(DEFERRED_NBT))) state(player);
        for (var actor : List.copyOf(STATES.keySet())) {
            if (!readyActor(actor)) { forget(actor); continue; }
            var state = state(actor);
            long now = now(actor);
            state.effects.values().removeIf(e -> e.until <= now);
            state.counters.entrySet().removeIf(e -> {
                var key = e.getKey();
                var meter = e.getValue();
                if (meter.until <= now && key.target != null && key.id.getPath().equals(PREFIX + "jindan_zixiao_sword/1")
                        && meter.remainder > 0 && enemy(actor, key.target)) {
                    var rule = traits(actor.getMainHandItem()).stream().filter(t -> t.effect() == Effect.BURST).findFirst().orElse(null);
                    if (rule != null) {
                        var picked = enemies(actor,key.target,rule.range()).stream().findFirst().orElse(key.target);
                        burst(actor,picked,DamageType.METAL,Math.min(rule.value(),meter.remainder*rule.secondary()));
                    }
                }
                return meter.until <= now || key.target != null && key.target.isRemoved();
            });
            for (var rebate : List.copyOf(state.rebates.values())) {
                if (rebate.at > now) continue;
                grant(actor,rebate.source,rebate.amount,HOLD_SHIELD_TICKS);
                state.rebates.remove(rebate.source);
            }
            state.cooldowns.entrySet().removeIf(e -> e.getValue() <= now);
            state.colors.values().removeIf(e -> e.until <= now);
            boolean repaid = false;
            for (var debt : List.copyOf(state.debts)) {
                if (debt.tick > now) continue;
                state.debts.remove(debt);
                repaid = true;
                Account account = debt.account;
                if (debt.amount > 0) {
                    var holder = actor.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(SETTLEMENT);
                    float before = actor.getHealth();
                    int immunity = actor.invulnerableTime;
                    actor.invulnerableTime = 0;
                    actor.hurt(new DamageSource(holder), (float) debt.amount);
                    actor.invulnerableTime = Math.max(immunity, actor.invulnerableTime);
                    account.paid += Math.max(0, before - actor.getHealth());
                }
                if (--account.outstanding == 0 && account.paid + 1e-5 >= account.original / 2 && qiServer(actor))
                    restore(actor, Math.min(account.maxRefund, (long) (CombatCaster.capacity(actor) * account.refund)));
            }
            if (repaid) saveDebts(actor, state);
            statusEnds(actor, state);
            var rules = traits(actor.getMainHandItem());
            int index = 0;
            for (var rule : rules) {
                var key = new Key(rule.source(InnateGearRules.id(actor.getMainHandItem()), index++), null);
                if (rule.signal() != Signal.TICK || rule.effect() != Effect.WARD
                        || state.cooldowns.getOrDefault(key, 0L) > now || !condition(rule, actor, null, null, null)
                        || rule.threshold() >= 1 && now - Math.max(state.damagedAt, state.heldAt) < rule.threshold()) continue;
                grant(actor, key.id, rule.value(), rule.ticks(HOLD_SHIELD_TICKS));
                state.cooldowns.put(key, now + rule.cooldown());
            }
            attribute(actor, Attributes.MOVEMENT_SPEED, MOVE, passive(actor, Effect.MOVE, null, null, null)
                    + negative(actor, Effect.MOVE, null) + timedPositive(actor, Effect.MOVE, null)
                    + com.example.yuanxian.forging.InnateGroundWork.routeSpeed(actor), AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
            attribute(actor, Attributes.ATTACK_SPEED, ATTACK, negative(actor, Effect.ATTACK_RATE, null), AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
            attribute(actor, Attributes.KNOCKBACK_RESISTANCE, KNOCKBACK, passive(actor, Effect.KNOCKBACK, null, null, null)
                            + timedPositive(actor, Effect.KNOCKBACK, null),
                    AttributeModifier.Operation.ADD_VALUE);
            if (rules.isEmpty() && state.effects.isEmpty() && state.debts.isEmpty() && state.cooldowns.isEmpty()) forget(actor);
        }
        HITS.clear();
        var pending = List.copyOf(BURSTS);
        BURSTS.clear();
        for (var hit : pending) {
            if (!enemy(hit.owner, hit.target)) continue;
            var source = hit.element == DamageType.PHYSICAL ? CombatActors.source(hit.owner) : ElementalRules.source(hit.owner, hit.element);
            CombatDamageService.hurtDerived(hit.owner, hit.target, source, hit.damage);
        }
    }

    private static void attribute(LivingEntity actor, Holder<Attribute> type, ResourceLocation id, double value,
                                  AttributeModifier.Operation operation) {
        var attr = actor.getAttribute(type);
        if (attr == null) return;
        var old = attr.getModifier(id);
        if (old != null && old.amount() == value) return;
        if (old != null) attr.removeModifier(id);
        if (value != 0) attr.addTransientModifier(new AttributeModifier(id, value, operation));
    }

    public static void forget(Entity entity) {
        if (!(entity instanceof LivingEntity actor)) return;
        if (STATES.remove(actor) != null) {
            attribute(actor, Attributes.MOVEMENT_SPEED, MOVE, 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
            attribute(actor, Attributes.ATTACK_SPEED, ATTACK, 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
            attribute(actor, Attributes.KNOCKBACK_RESISTANCE, KNOCKBACK, 0, AttributeModifier.Operation.ADD_VALUE);
        }
    }

    public static void clear() {
        for (var actor : List.copyOf(STATES.keySet())) forget(actor);
        HITS.clear();
        BURSTS.clear();
    }
}
