package com.example.yuanxian.mixin;

import com.example.yuanxian.enchanting.SealCombat;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(CrossbowItem.class)
abstract class CrossbowSealRuneMixin {
    @Inject(method = "createProjectile", at = @At("RETURN"))
    private void yuanxian$rememberSealRune(Level level, LivingEntity shooter, ItemStack weapon, ItemStack ammo,
                                           boolean critical, CallbackInfoReturnable<Projectile> callback) {
        if (!level.isClientSide() && callback.getReturnValue() instanceof FireworkRocketEntity rocket)
            SealCombat.rememberCrossbow(rocket, weapon);
    }
}
