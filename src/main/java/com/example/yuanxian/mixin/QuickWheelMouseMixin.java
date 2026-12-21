package com.example.yuanxian.mixin;

import com.example.yuanxian.client.combat.ClientQuickUse;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public abstract class QuickWheelMouseMixin {
    @Shadow private double accumulatedDX;
    @Shadow private double accumulatedDY;

    // 在鼠标回调内完成选向，确保同帧随后松键能读到最后一段移动。
    @Inject(method = "onMove", at = @At("TAIL"))
    private void yuanxian$wheelMotion(long window, double x, double y, CallbackInfo ci) {
        if (ClientQuickUse.move(accumulatedDX, accumulatedDY)) {
            accumulatedDX = 0;
            accumulatedDY = 0;
        }
    }
}
