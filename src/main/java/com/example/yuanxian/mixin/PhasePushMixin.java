package com.example.yuanxian.mixin;

import com.example.yuanxian.combat.network.DefenseState;
import com.example.yuanxian.combat.runtime.CombatDodgeService;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 太虚身只略过生物之间的推挤，仍由原版处理地形、载具和方块碰撞。 */
@Mixin(Entity.class)
abstract class PhasePushMixin {
    @Inject(method = "push(Lnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"), cancellable = true)
    private void yuanxian$phasePastBody(Entity other, CallbackInfo ci) {
        if ((Object) this instanceof LivingEntity self && other instanceof LivingEntity body
                && (phased(self) || phased(body))) ci.cancel();
    }

    private static boolean phased(LivingEntity actor) {
        return actor.level().isClientSide() ? DefenseState.phased(actor) : CombatDodgeService.phased(actor);
    }
}
