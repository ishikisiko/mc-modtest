package com.example.yuanxian.mixin;

import com.example.yuanxian.worldplan.runtime.LandscapeTrees;
import com.example.yuanxian.worldplan.runtime.PlannedChunkGenerator;
import com.example.yuanxian.worldplan.runtime.WorldPlanVegetationPlacement;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.levelgen.feature.BambooFeature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.ProbabilityFeatureConfiguration;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(BambooFeature.class)
public abstract class WorldPlanBambooMixin {
    @WrapMethod(method = "place", require = 1)
    private boolean yuanxian$plantBamboo(FeaturePlaceContext<ProbabilityFeatureConfiguration> context,
                                         Operation<Boolean> original) {
        if (!(context.level() instanceof WorldGenRegion region)
                || !(context.chunkGenerator() instanceof PlannedChunkGenerator)) return original.call(context);
        return WorldPlanVegetationPlacement.grow(region, () -> {
            if (!original.call(context)) return false;
            LandscapeTrees.bambooLeaves(region, context.origin(), context.random());
            return true;
        });
    }
}
