package com.example.yuanxian.combat.runtime;

import com.example.yuanxian.combat.elemental.ElementalRules;
import com.example.yuanxian.cultivation.tribulation.TribulationDamage;
import com.example.yuanxian.equipment.immortal.ArmorSetAbilities;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;

/** 闪身、护身、削韧共用的直接攻击边界。归属者相同的持续伤害不算一次新攻击。 */
public final class CombatImpact {
    private CombatImpact() {}

    public static boolean bypasses(DamageSource source) {
        return source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || source.is(DamageTypes.FALL)
                || source.is(DamageTypes.FELL_OUT_OF_WORLD) || TribulationDamage.bypassesDodge(source)
                || ArmorSetAbilities.settlement(source);
    }

    public static boolean direct(LivingEntity target, DamageSource source) {
        if (bypasses(source) || CombatDamageService.isPeriodicElementalHit(target)
                || com.example.yuanxian.cultivation.fate.JingangRuntime.isPeriodic()
                || !(source.getEntity() instanceof LivingEntity attacker) || attacker == target
                || source.is(DamageTypes.THORNS) || source.is(DamageTypeTags.IS_FIRE)
                && !source.is(DamageTypeTags.IS_PROJECTILE) && ElementalRules.type(source).isEmpty()) return false;
        if (CombatDamageService.primary(target, source) != null) return true;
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
        return source.is(DamageTypeTags.IS_PROJECTILE) || source.getDirectEntity() instanceof Projectile;
    }

    public static boolean melee(LivingEntity target, DamageSource source) {
        if (projectile(source) || ElementalRules.type(source).isPresent()) return false;
        var primary = CombatDamageService.primary(target, source);
        if (primary != null && primary.external()) return primary.closeCombat();
        return source.getEntity() == source.getDirectEntity()
                && (source.is(DamageTypes.PLAYER_ATTACK) || source.is(DamageTypes.MOB_ATTACK)
                || source.is(DamageTypes.MOB_ATTACK_NO_AGGRO) || source.is(DamageTypes.STING));
    }
}
