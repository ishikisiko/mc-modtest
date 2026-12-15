package com.example.yuanxian.mixin;

import com.example.yuanxian.worldplan.runtime.WorldPlanVegetationPlacement;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.AbstractHugeMushroomFeature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.HugeMushroomFeatureConfiguration;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(AbstractHugeMushroomFeature.class)
public abstract class WorldPlanMushroomMixin {
    @WrapMethod(method = "place(Lnet/minecraft/world/level/levelgen/feature/FeaturePlaceContext;)Z", require = 1)
    private boolean yuanxian$placeWholeMushroom(FeaturePlaceContext<HugeMushroomFeatureConfiguration> context,
            Operation<Boolean> original) {
        if (context.level() instanceof WorldGenRegion region) {
            return WorldPlanVegetationPlacement.grow(region, () -> original.call(context));
        }
        return original.call(context);
    }

    @WrapOperation(method = "placeTrunk", require = 1, allow = 1, at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/block/state/BlockState;isSolidRender(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Z"))
    private boolean yuanxian$guardStem(BlockState state, BlockGetter level, BlockPos pos, Operation<Boolean> original) {
        boolean solid = original.call(state, level, pos);
        if (solid && level instanceof WorldGenRegion region) WorldPlanVegetationPlacement.obstructed(region);
        return solid;
    }
}
