package com.example.yuanxian.enchanting;

import com.example.yuanxian.combat.runtime.CombatActors;
import com.example.yuanxian.combat.runtime.CombatDamageService;
import com.example.yuanxian.combat.runtime.CombatTargets;
import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.stats.StatsRules;
import com.example.yuanxian.stats.runtime.StatsRuntime;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.ItemStack;

public final class SealCombat {
    private static final String ROCKET_LEVEL = "yuanxian:seal_zhengfeng";

    private SealCombat() {}

    public static void rememberCrossbow(FireworkRocketEntity rocket, ItemStack weapon) {
        int level = SealRune.ZHENGFENG.level(weapon);
        if (level > 0) rocket.getPersistentData().putInt(ROCKET_LEVEL, level);
    }

    public static double weaponMultiplier(LivingEntity attacker, Entity target, ItemStack weapon) {
        return multiplier(attacker, CombatTargets.owner(target), SealRune.ZHENGFENG.level(weapon));
    }

    public static double attributedWeaponMultiplier(LivingEntity target, DamageSource source) {
        if (!(source.getEntity() instanceof LivingEntity attacker) || CombatDamageService.isDerivedHit(target)) return 1;
        if (source.is(DamageTypes.FIREWORKS) && source.getDirectEntity() instanceof FireworkRocketEntity rocket) {
            return multiplier(attacker, target, rocket.getPersistentData().getInt(ROCKET_LEVEL));
        }
        boolean weaponAttack = source.is(DamageTypeTags.IS_PROJECTILE) || source.is(DamageTypeTags.IS_PLAYER_ATTACK)
                || source.is(DamageTypes.PLAYER_ATTACK) || source.is(DamageTypes.MOB_ATTACK)
                || source.is(DamageTypes.MOB_ATTACK_NO_AGGRO);
        return weaponAttack ? multiplier(attacker, target, SealRune.ZHENGFENG.level(source.getWeaponItem())) : 1;
    }

    private static double multiplier(LivingEntity attacker, Entity target, int level) {
        if (level < 1 || !(target instanceof Mob mob) || !CombatActors.mayHarm(attacker, target)
                || !(mob instanceof Enemy || mob.getTarget() == attacker)) return 1;
        var defenderRealm = StatsRuntime.assignedRealm(mob);
        if (defenderRealm.isEmpty()) return 1;
        var rules = StatsRules.bundled();
        int attackerOrder = StatsRuntime.assignedRealm(attacker).map(key -> rules.definition(key).order()).orElse(-1);
        int defenderOrder = rules.definition(defenderRealm.get()).order();
        return defenderOrder > attackerOrder ? 1 + SealRune.ZHENGFENG.amount(level) / 100 : 1;
    }

    public static double bodyDefenseMultiplier(LivingEntity target) {
        if (!(target instanceof ServerPlayer player)) return 1;
        double bonus = SealRune.SHOUYUAN.worn(player, EquipmentSlot.CHEST);
        if (bonus == 0) return 1;
        long cap = CultivationService.spiritualPowerCap(player);
        long available = CultivationService.getProfile(player).currentSpiritualPower();
        return cap > 0 && available > cap * SealRune.guardMinQi() ? 1 + bonus : 1;
    }

    public static double physicalResistance(LivingEntity target) {
        return target.getHealth() < target.getMaxHealth() * SealRune.resolveMaxHealth()
                ? SealRune.ZHENXIN.worn(target, EquipmentSlot.CHEST) : 0;
    }
}
