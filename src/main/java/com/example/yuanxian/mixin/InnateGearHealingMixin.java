package com.example.yuanxian.mixin;

import com.example.yuanxian.equipment.traits.InnateGearCombat;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(LivingEntity.class)
public abstract class InnateGearHealingMixin {
    @WrapMethod(method = "heal")
    private void yuanxian$actualInnateHealing(float amount, Operation<Void> original) {
        var target = (LivingEntity) (Object) this;
        float before = target.getHealth();
        original.call(amount);
        InnateGearCombat.healed(target, Math.max(0, target.getHealth() - before));
    }

    @WrapMethod(method = "addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z")
    private boolean yuanxian$innateDebuff(net.minecraft.world.effect.MobEffectInstance effect,
                                        net.minecraft.world.entity.Entity source, Operation<Boolean> original) {
        return InnateGearCombat.applyStatus((LivingEntity) (Object) this, effect, source, original);
    }
}
