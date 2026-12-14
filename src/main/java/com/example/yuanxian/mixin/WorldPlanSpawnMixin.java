package com.example.yuanxian.mixin;

import com.example.yuanxian.worldplan.runtime.WorldPlanRuntime;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPlayer.class)
public abstract class WorldPlanSpawnMixin {
    @Inject(method = "adjustSpawnLocation", at = @At("HEAD"), cancellable = true)
    private void yuanxian$useAuthoredStreet(ServerLevel level, BlockPos requested, CallbackInfoReturnable<BlockPos> cir) {
        BlockPos at = WorldPlanRuntime.streetSpawn(level, (ServerPlayer)(Object)this, requested);
        if (at != null) cir.setReturnValue(at);
    }
}
