package com.example.yuanxian.mixin;

import com.example.yuanxian.compat.waystones.WaystoneFees;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "net.blay09.mods.waystones.InternalMethodsImpl", remap = false)
abstract class WaystoneFeesMixin {
    @ModifyExpressionValue(method = "resolveRequirements", at = @At(value = "FIELD",
            target = "Lnet/blay09/mods/waystones/config/WaystonesConfigData$Teleports;warpRequirements:Ljava/util/List;"))
    private List<String> yuanxian$stoneFees(List<String> requirements) {
        return WaystoneFees.effective(requirements);
    }
}
