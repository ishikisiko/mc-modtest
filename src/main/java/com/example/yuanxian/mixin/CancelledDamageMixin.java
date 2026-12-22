package com.example.yuanxian.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** NeoForge 21.1.233 取消来伤时会直接返回，跳过 hurt 末尾的出栈。 */
@Mixin(LivingEntity.class)
abstract class CancelledDamageMixin {
    @WrapOperation(method = "hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z",
            at = @At(value = "INVOKE", remap = false, target =
                    "Lnet/neoforged/neoforge/common/CommonHooks;onEntityIncomingDamage("
                    + "Lnet/minecraft/world/entity/LivingEntity;Lnet/neoforged/neoforge/common/damagesource/DamageContainer;)Z"),
            require = 1, allow = 1)
    private boolean yuanxian$finishCancelledHit(LivingEntity target, DamageContainer frame, Operation<Boolean> original) {
        boolean cancelled = original.call(target, frame);
        if (cancelled && target instanceof LivingDamageContainerAccess access) {
            // 等所有监听器返回后只移除本次交易，保留外层反击、护甲和伤害归属。
            var stack = access.yuanxian$damageContainers();
            if (!stack.isEmpty() && stack.peek() == frame) stack.pop();
        }
        return cancelled;
    }
}
