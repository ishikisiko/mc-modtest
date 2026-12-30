package com.example.yuanxian.combat.runtime;

import com.example.yuanxian.cultivation.fate.JingangRuntime;
import com.example.yuanxian.combat.elemental.ElementalRules;
import com.example.yuanxian.combat.foundation.ShieldRuntime;
import com.example.yuanxian.combat.session.CombatSession;
import com.example.yuanxian.cultivation.fate.CompanionSwordRuntime;
import com.example.yuanxian.cultivation.tribulation.TribulationDamage;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;

/** 闪身、护身、削韧共用的直接攻击边界。归属者相同的持续伤害不算一次新攻击。 */
public final class CombatImpact {
    private CombatImpact() {}

    /** 没有投射物实体的飞剑、冲击波与落点爆炸沿用原怪物伤害类型，单独记录来向。 */
    public static final class RangedMob extends DamageSource {
        private final Vec3 origin;

        public RangedMob(LivingEntity caster, Vec3 origin) {
            super(caster.damageSources().mobAttack(caster).typeHolder(), caster);
            this.origin = origin;
        }

        public Vec3 origin() { return origin; }
    }

    /** 归属仍是主人，但格挡、招架和削韧都认这一剑的来向与施法记录。 */
    public static final class SpiritSword extends DamageSource {
        private final Vec3 origin;
        private final CombatSession.HeartContact spell;
        private boolean deflected;

        public SpiritSword(ServerPlayer owner, Vec3 origin, CombatSession.HeartContact spell) {
            super(owner.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                    .getHolderOrThrow(CompanionSwordRuntime.DAMAGE), owner);
            this.origin = origin;
            this.spell = spell;
        }

        @Override public Vec3 getSourcePosition() { return origin; }
        public boolean blade() { return spell == null; }
        public boolean deflected() { return deflected; }
        public void deflect() { if (blade()) deflected = true; }

        double poise(PoiseRules rules, LivingEntity target) {
            if (blade()) return rules.basic(rules.melee());
            double points = rules.techniques().getOrDefault(spell.technique().getPath(), rules.projectile());
            return spell.claimPoise(target.getId(), points, rules.castLimit(points));
        }
    }

    public static boolean bypasses(DamageSource source) {
        return ShieldRuntime.bypassesShields(source) || source.is(DamageTypes.FALL)
                || TribulationDamage.bypassesDodge(source);
    }

    public static boolean direct(LivingEntity target, DamageSource source) {
        if (bypasses(source) || CombatDamageService.isPeriodicElementalHit(target)
                || JingangRuntime.isPeriodic()
                || !(source.getEntity() instanceof LivingEntity attacker) || attacker == target
                || source.is(DamageTypes.THORNS) || source.is(DamageTypeTags.IS_FIRE)
                && !source.is(DamageTypeTags.IS_PROJECTILE) && ElementalRules.type(source).isEmpty()) return false;
        if (source instanceof SpiritSword || CombatDamageService.primary(target, source) != null) return true;
        if (CombatDamageService.isDerivedHit(target)) return false;
        return source.is(DamageTypes.PLAYER_ATTACK) || source.is(DamageTypes.MOB_ATTACK)
                || source.is(DamageTypes.MOB_ATTACK_NO_AGGRO) || source.is(DamageTypes.STING)
                || projectile(source) || ElementalRules.type(source).isPresent()
                || source.is(DamageTypes.INDIRECT_MAGIC) && source.getDirectEntity() != attacker;
    }

    public static boolean enemy(LivingEntity target, LivingEntity attacker) {
        if (attacker instanceof ServerPlayer player && target instanceof ServerPlayer other
                && (!player.getServer().isPvpAllowed() || !other.canHarmPlayer(player))) return false;
        return CombatActors.mayHarm(attacker, target);
    }

    public static boolean projectile(DamageSource source) {
        return source instanceof RangedMob || source.is(DamageTypeTags.IS_PROJECTILE)
                || source.getDirectEntity() instanceof Projectile;
    }

    public static boolean melee(LivingEntity target, DamageSource source) {
        if (source instanceof SpiritSword sword) return sword.blade();
        if (projectile(source) || ElementalRules.type(source).isPresent()) return false;
        var primary = CombatDamageService.primary(target, source);
        if (primary != null && primary.external()) return primary.closeCombat();
        return source.getEntity() == source.getDirectEntity()
                && (source.is(DamageTypes.PLAYER_ATTACK) || source.is(DamageTypes.MOB_ATTACK)
                || source.is(DamageTypes.MOB_ATTACK_NO_AGGRO) || source.is(DamageTypes.STING));
    }
}
