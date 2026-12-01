package com.example.yuanxian.mixin;

import com.example.yuanxian.stats.runtime.RealmArmorRuntime;
import com.example.yuanxian.equipment.immortal.ArmorSetRules;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Mixin(value = CombatRules.class, remap = false)
public abstract class CombatRulesMixin {
    @ModifyArgs(
            method = "getDamageAfterAbsorb(Lnet/minecraft/world/entity/LivingEntity;FLnet/minecraft/world/damagesource/DamageSource;FF)F",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;clamp(FFF)F", ordinal = 0, remap = false),
            require = 1, allow = 1, remap = false)
    private static void yuanxian$normalizeArmorPressure(
            Args arguments, LivingEntity defender, float damage, DamageSource source, float armor, float toughness) {
        float original = arguments.get(0);
        float lower = arguments.get(1);
        float upper = arguments.get(2);
        if (!defender.level().isClientSide() && armor > ArmorSetRules.Curve.VANILLA_ARMOR_LIMIT) {
            lower = ArmorSetRules.Curve.VANILLA_ARMOR_LIMIT * .2f;
            upper = ArmorSetRules.curve().effectiveLimit();
            arguments.set(1, lower);
            arguments.set(2, upper);
        }
        arguments.set(0, RealmArmorRuntime.normalizeUnclamped(
                defender, source, damage, armor, toughness, original, lower, upper));
    }
}
