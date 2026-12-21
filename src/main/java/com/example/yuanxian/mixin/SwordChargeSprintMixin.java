package com.example.yuanxian.mixin;

import com.example.yuanxian.client.combat.ClientSwordQi;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 蓄力期间拦住本地双击前进和长按疾跑的重启，不改按键状态。 */
@Mixin(LocalPlayer.class)
public abstract class SwordChargeSprintMixin {
    @Inject(method = "canStartSprinting", at = @At("HEAD"), cancellable = true)
    private void yuanxian$charging(CallbackInfoReturnable<Boolean> result) {
        if (ClientSwordQi.chargingLocal()) result.setReturnValue(false);
    }
}
