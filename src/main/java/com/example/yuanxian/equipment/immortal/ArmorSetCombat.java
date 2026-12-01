package com.example.yuanxian.equipment.immortal;

import com.example.yuanxian.combat.DodgeDirection;
import com.example.yuanxian.combat.elemental.ElementalEffects;
import com.example.yuanxian.combat.elemental.ElementalRules;
import com.example.yuanxian.combat.foundation.ShieldRuntime;
import com.example.yuanxian.combat.runtime.CombatActors;
import com.example.yuanxian.combat.runtime.CombatDamageService;
import com.example.yuanxian.combat.session.CombatSession;
import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.equipment.immortal.ArmorSetRules.Definition;
import com.example.yuanxian.equipment.immortal.ArmorSetRules.Kind;
import com.example.yuanxian.stats.DamageType;
import com.example.yuanxian.stats.runtime.StatsRuntime;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Set effects are independent of weapon, heart-technique and innate-fate receipts. */
public final class ArmorSetCombat {
    private record Contact(ResourceLocation technique, DamageType element, long at) { }
    private record Retaliation(UUID attacker, long until) { }
    private record Frost(Vec3 origin, long until) { }
    private record Flame(Vec3 origin, Vec3 forward) { }

    private static final class State {
        final Kind kind;
        Contact lastArt;
        long dodgeSpeedUntil;
        long landingUntil;
        long heatedUntil;
        long lastFire = -1;
        long chilledAttackUntil;
        Retaliation retaliation;
        Frost frost;
        Flame flame;

        State(Kind kind) { this.kind = kind; }
    }

    private static final Map<UUID, State> STATES = new HashMap<>();

    private ArmorSetCombat() { }

    private static State state(ServerPlayer player) {
        Kind kind = ((ImmortalArmorItem) player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).getItem()).set();
        var before = STATES.get(player.getUUID());
        if (before != null && before.kind == kind) return before;
        var created = new State(kind);
        STATES.put(player.getUUID(), created);
        return created;
    }

    private static Definition rule(Kind kind) { return ArmorSetRules.get(kind); }

    public static float finalDamage(LivingEntity target, DamageSource source, float damage) {
        if (!(damage > 0) || target.level().isClientSide() || ArmorSetAbilities.settlement(source)
                || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || source.is(DamageTypes.FELL_OUT_OF_WORLD)
                || source.is(DamageTypes.GENERIC_KILL)) return damage;
        double remaining = damage;
        if (source.is(DamageTypeTags.IS_EXPLOSION)) remaining *= 1 - ArmorSetEquipment.two(target, Kind.WUYAO);
        if (source.is(DamageTypes.ON_FIRE) || CombatDamageService.isPeriodicElementalHit(target)
                && ElementalRules.type(source).orElse(null) == DamageType.FIRE)
            remaining *= 1 - ArmorSetEquipment.two(target, Kind.DARI);

        LivingEntity attacker = enemy(target, source);
        if (attacker != null) {
            if (target instanceof ServerPlayer player) remaining = minorDefense(player, attacker, source, remaining);
            remaining = ArmorSetAbilities.guard(target, source, attacker, remaining);
            if (target instanceof ServerPlayer player) remaining = ArmorSetAbilities.defer(player, attacker, remaining);
        }
        return (float) (remaining * (1 - ArmorSetEquipment.two(target, Kind.XUANJI)));
    }

    private static double minorDefense(ServerPlayer player, LivingEntity attacker, DamageSource source, double damage) {
        if (player.isShiftKeyDown() && source.is(DamageTypeTags.IS_PROJECTILE)
                && ArmorSetAbilities.ready(player, Kind.TINGYU, 4)) {
            var rules = rule(Kind.TINGYU);
            var eyes = BlockPos.containing(player.getEyePosition());
            ArmorSetAbilities.cooldown(player, Kind.TINGYU,
                    rules.ticks(player.serverLevel().isRainingAt(eyes) ? "rain_cooldown" : "cooldown"));
            return damage - Math.min(damage * rules.number("reduction"), player.getMaxHealth() * rules.number("health_cap"));
        }
        var rules = rule(Kind.WUYAO);
        if (melee(attacker, source) && ArmorSetAbilities.ready(player, Kind.WUYAO, 4)
                && ArmorSetAbilities.inFront(player, attacker.position(), rules.number("facing_arc"))
                && wallBehind(player, rules.number("wall_range"))) {
            ArmorSetAbilities.cooldown(player, Kind.WUYAO, rules.ticks("cooldown"));
            return damage - Math.min(damage * rules.number("reduction"), player.getMaxHealth() * rules.number("health_cap"));
        }
        return damage;
    }

    private static boolean wallBehind(ServerPlayer player, double distance) {
        Vec3 start = player.getEyePosition();
        Vec3 end = start.subtract(ArmorSetAbilities.forward(player).scale(distance));
        BlockHitResult hit = player.serverLevel().clip(new ClipContext(start, end, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, player));
        return hit.getType() == HitResult.Type.BLOCK && player.serverLevel().getBlockState(hit.getBlockPos())
                .isFaceSturdy(player.serverLevel(), hit.getBlockPos(), hit.getDirection());
    }

    static LivingEntity enemy(LivingEntity target, DamageSource source) {
        return source.getEntity() instanceof LivingEntity attacker && CombatActors.mayHarm(attacker, target) ? attacker : null;
    }

    private static boolean melee(LivingEntity attacker, DamageSource source) {
        return source.getDirectEntity() == attacker && StatsRuntime.mappedType(source).orElse(null) == DamageType.PHYSICAL
                && !source.is(DamageTypeTags.IS_EXPLOSION);
    }

    /** Called after the one health update, before effects can heal or issue another hurt. */
    public static void received(LivingEntity target, DamageSource source, double loss) {
        if (loss <= 0 || ArmorSetAbilities.settlement(source)) return;
        if (!(source.getEntity() instanceof LivingEntity attacker) || attacker == target) return;
        boolean derived = CombatDamageService.isDerivedHit(target);
        if (target instanceof ServerPlayer player && player.isAlive() && enemy(player, source) != null) {
            ArmorSetAbilities.addHeat(player, loss);
            if (!derived && ArmorSetAbilities.ready(player, Kind.CHIXIA, 4)) grantChixia(player);
            var rule = rule(Kind.ZIXIAO);
            if (!derived && loss >= player.getMaxHealth() * rule.number("loss_threshold")
                    && ArmorSetAbilities.ready(player, Kind.ZIXIAO, 4))
                state(player).retaliation = new Retaliation(attacker.getUUID(), ArmorSetAbilities.now(player) + rule.ticks("duration"));
        }
        if (!derived && attacker instanceof ServerPlayer player && !CombatDamageService.isResolvingHit(target)
                && !CombatActors.allied(attacker, target) && melee(attacker, source)) meleeAccepted(player);
    }

    private static void grantChixia(ServerPlayer player) {
        var rule = rule(Kind.CHIXIA);
        float amount = (float) (player.getMaxHealth() * rule.number("shield"));
        int duration = rule.ticks("duration");
        boolean granted = ShieldRuntime.grant(player, Kind.CHIXIA.source(), amount, duration);
        var ally = ArmorSetAbilities.injuredAlly(player, player.position(), rule.number("range"), false);
        if (ally != null) granted |= ShieldRuntime.grant(ally, Kind.CHIXIA.source(), amount, duration);
        if (granted) ArmorSetAbilities.cooldown(player, Kind.CHIXIA, rule.ticks("cooldown"));
    }

    public static double retaliationMultiplier(LivingEntity attacker, Entity target, CombatSession.HeartContact contact) {
        if (!(attacker instanceof ServerPlayer player) || contact == null
                || contact.technique() == null || !ArmorSetAbilities.ready(player, Kind.ZIXIAO, 4)) return 1;
        var state = STATES.get(player.getUUID());
        if (state == null || state.retaliation == null || state.retaliation.until() <= ArmorSetAbilities.now(player)
                || !state.retaliation.attacker().equals(target.getUUID())) return 1;
        return 1 + rule(Kind.ZIXIAO).number("skill_bonus");
    }

    public static void accepted(LivingEntity attacker, Entity target, boolean melee, DamageType element,
                                CombatSession.HeartContact contact, boolean retaliated) {
        if (!(attacker instanceof ServerPlayer player)) return;
        double fireRange = rule(Kind.JINWU).number("range");
        if (melee && player.distanceToSqr(target) <= fireRange * fireRange) meleeAccepted(player);
        if (retaliated) {
            state(player).retaliation = null;
            ArmorSetAbilities.cooldown(player, Kind.ZIXIAO, rule(Kind.ZIXIAO).ticks("cooldown"));
        }
        if (contact == null || contact.technique() == null || !contact.markArmorSetAccepted()) return;
        long now = ArmorSetAbilities.now(player);
        if (contact.spiritSpent() > 0 && ArmorSetAbilities.ready(player, Kind.YUHENG, 4)) recordYuheng(player, contact, now);
        if (element == null || element == DamageType.PHYSICAL) return;
        if (ArmorSetAbilities.ready(player, Kind.JIUSE, 4)) recordJiuse(player, element, now);
        if (element == DamageType.FIRE && ArmorSetAbilities.ready(player, Kind.JINWU, 4)) {
            var state = state(player);
            var rule = rule(Kind.JINWU);
            if (state.heatedUntil <= now && state.lastFire >= 0 && now - state.lastFire < rule.ticks("record_window")) {
                state.heatedUntil = now + rule.ticks("duration");
                state.lastFire = -1;
            } else if (state.heatedUntil <= now) state.lastFire = now;
        }
        if (element == DamageType.WATER && ArmorSetAbilities.ready(player, Kind.TAIYIN, 4))
            state(player).chilledAttackUntil = now + rule(Kind.TAIYIN).ticks("record_window");
    }

    private static void recordYuheng(ServerPlayer player, CombatSession.HeartContact contact, long now) {
        var state = state(player);
        var previous = state.lastArt;
        var rule = rule(Kind.YUHENG);
        state.lastArt = new Contact(contact.technique(), null, now);
        if (previous != null && now - previous.at() < rule.ticks("duration") && !previous.technique().equals(contact.technique())) {
            long refund = ArmorSetRules.scaledSpirit(contact.spiritSpent(), rule.number("refund"), RoundingMode.FLOOR);
            long cap = ArmorSetRules.scaledSpirit(CultivationService.spiritualPowerCap(player), rule.number("qi_cap"), RoundingMode.FLOOR);
            if (Math.min(refund, cap) > 0) {
                CultivationService.recoverSpiritualPower(player, Math.min(refund, cap));
                state.lastArt = null;
                ArmorSetAbilities.cooldown(player, Kind.YUHENG, rule.ticks("cooldown"));
            }
        }
    }

    private static void recordJiuse(ServerPlayer player, DamageType element, long now) {
        var state = state(player);
        var previous = state.lastArt;
        var rule = rule(Kind.JIUSE);
        state.lastArt = new Contact(null, element, now);
        if (previous != null && previous.element() != element && now - previous.at() < rule.ticks("record_window")
                && ShieldRuntime.grant(player, Kind.JIUSE.source(),
                        (float) (player.getMaxHealth() * rule.number("shield")), rule.ticks("duration"))) {
            state.lastArt = null;
            ArmorSetAbilities.cooldown(player, Kind.JIUSE, rule.ticks("cooldown"));
        }
    }

    private static void meleeAccepted(ServerPlayer player) {
        var state = STATES.get(player.getUUID());
        if (state == null || state.heatedUntil <= ArmorSetAbilities.now(player)
                || !ArmorSetAbilities.ready(player, Kind.JINWU, 4)) return;
        state.heatedUntil = 0;
        state.flame = new Flame(player.position(), ArmorSetAbilities.forward(player));
        ArmorSetAbilities.cooldown(player, Kind.JINWU, rule(Kind.JINWU).ticks("cooldown"));
    }

    public static void landed(ServerPlayer player, float distance) {
        var rule = rule(Kind.BAIQING);
        if (distance >= rule.number("fall_distance") && ArmorSetAbilities.ready(player, Kind.BAIQING, 4))
            state(player).landingUntil = ArmorSetAbilities.now(player) + rule.ticks("duration");
    }

    public static double dodgeDistance(ServerPlayer player, double base) {
        var state = STATES.get(player.getUUID());
        if (state == null || state.landingUntil <= ArmorSetAbilities.now(player)
                || !ArmorSetAbilities.ready(player, Kind.BAIQING, 4)) return base;
        var rule = rule(Kind.BAIQING);
        return base + Math.min(base * rule.number("distance_bonus"), rule.number("extra_distance_cap"));
    }

    public static void groundDodge(ServerPlayer player, DodgeDirection direction, Vec3 start) {
        var state = STATES.get(player.getUUID());
        if (state == null) return;
        long now = ArmorSetAbilities.now(player);
        if (state.landingUntil > now && ArmorSetAbilities.ready(player, Kind.BAIQING, 4)) {
            state.landingUntil = 0;
            ArmorSetAbilities.cooldown(player, Kind.BAIQING, rule(Kind.BAIQING).ticks("cooldown"));
        }
        boolean backward = direction == DodgeDirection.BACK || direction == DodgeDirection.BACK_RIGHT
                || direction == DodgeDirection.BACK_LEFT;
        if (backward && state.chilledAttackUntil > now && ArmorSetAbilities.ready(player, Kind.TAIYIN, 4)) {
            var rule = rule(Kind.TAIYIN);
            state.chilledAttackUntil = 0;
            state.frost = new Frost(start, now + rule.ticks("duration"));
            ArmorSetAbilities.cooldown(player, Kind.TAIYIN, rule.ticks("cooldown"));
        }
    }

    public static void dodged(LivingEntity entity, DamageSource source) {
        if (!(entity instanceof ServerPlayer player) || enemy(player, source) == null) return;
        if (ArmorSetAbilities.ready(player, Kind.MOQING, 4)) {
            var rule = rule(Kind.MOQING);
            state(player).dodgeSpeedUntil = ArmorSetAbilities.now(player) + rule.ticks("duration");
            ArmorSetAbilities.cooldown(player, Kind.MOQING, rule.ticks("cooldown"));
        }
        ArmorSetAbilities.dodgedDebt(player);
    }

    static boolean tick(ServerPlayer player) {
        var state = STATES.get(player.getUUID());
        if (state == null) return false;
        if (!ArmorSetEquipment.active(player, state.kind, 4)) {
            clear(player);
            return false;
        }
        long now = ArmorSetAbilities.now(player);
        if (state.flame != null) {
            var flame = state.flame;
            state.flame = null;
            if (ArmorSetEquipment.active(player, Kind.JINWU, 4))
                ArmorSetAbilities.fireWave(player, flame.origin(), flame.forward(), rule(Kind.JINWU),
                        rule(Kind.JINWU).number("attack_fraction"));
        }
        if (state.frost != null) {
            if (state.frost.until() <= now || !ArmorSetEquipment.active(player, Kind.TAIYIN, 4)) state.frost = null;
            else tickFrost(player, state);
        }
        return state.dodgeSpeedUntil > now && ArmorSetEquipment.active(player, Kind.MOQING, 4);
    }

    private static void tickFrost(ServerPlayer player, State state) {
        var rule = rule(Kind.TAIYIN);
        Vec3 center = state.frost.origin();
        double radius = rule.number("range");
        if (ArmorSetAbilities.now(player) % 4 == 0)
            player.serverLevel().sendParticles(ParticleTypes.SNOWFLAKE, center.x, center.y + .1, center.z, 8, radius / 2, .04, radius / 2, 0);
        var nearby = player.serverLevel().getEntitiesOfClass(LivingEntity.class,
                ArmorSetAbilities.around(center, radius, .8), e -> CombatActors.mayHarm(player, e)
                        && e.position().distanceToSqr(center) <= radius * radius && ArmorSetAbilities.clearLine(player, center, e.getEyePosition()));
        nearby.sort(Comparator.comparingDouble(e -> e.position().distanceToSqr(center)));
        for (var target : nearby) {
            if (ElementalEffects.waterChill(player, target, rule.ticks("slow_duration"),
                    com.example.yuanxian.cultivation.data.TechniqueTraits.number("contact_chill_fraction"))) {
                state.frost = null;
                break;
            }
        }
    }

    static void equipmentChanged(ServerPlayer player) {
        var state = STATES.get(player.getUUID());
        if (state != null && !ArmorSetEquipment.active(player, state.kind, 4)) clear(player);
    }

    static void clear(ServerPlayer player) { STATES.remove(player.getUUID()); }
    static void clearAll() { STATES.clear(); }
}
