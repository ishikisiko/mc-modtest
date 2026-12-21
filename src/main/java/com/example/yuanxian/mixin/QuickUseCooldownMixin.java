package com.example.yuanxian.mixin;

import com.example.yuanxian.client.combat.ClientQuickUse;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundCooldownPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class QuickUseCooldownMixin {
    // 重登、换维度时同步的是实际剩余时间，不能用配置的完整时长乘原版剩余比例。
    @Inject(method = "handleItemCooldown", at = @At("TAIL"))
    private void yuanxian$duration(ClientboundCooldownPacket packet, CallbackInfo ci) {
        ClientQuickUse.cooldown(packet.item(), packet.duration());
    }
}
