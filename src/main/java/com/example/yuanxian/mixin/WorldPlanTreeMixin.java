package com.example.yuanxian.mixin;

import com.example.yuanxian.worldplan.runtime.WorldPlanVegetationPlacement;
import com.example.yuanxian.worldplan.runtime.LandscapeTrees;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.TreeFeature;
import net.minecraft.world.level.levelgen.feature.configurations.TreeConfiguration;
import net.minecraft.world.level.levelgen.feature.foliageplacers.FoliagePlacer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(TreeFeature.class)
public abstract class WorldPlanTreeMixin {
    @WrapOperation(method = "place", require = 1, allow = 1, at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/levelgen/feature/TreeFeature;doPlace("
            + "Lnet/minecraft/world/level/WorldGenLevel;Lnet/minecraft/util/RandomSource;Lnet/minecraft/core/BlockPos;"
            + "Ljava/util/function/BiConsumer;Ljava/util/function/BiConsumer;"
            + "Lnet/minecraft/world/level/levelgen/feature/foliageplacers/FoliagePlacer$FoliageSetter;"
            + "Lnet/minecraft/world/level/levelgen/feature/configurations/TreeConfiguration;)Z"))
    private boolean yuanxian$placeWholeTree(TreeFeature tree, WorldGenLevel level, RandomSource random, BlockPos origin,
            BiConsumer<BlockPos, BlockState> roots, BiConsumer<BlockPos, BlockState> trunk,
            FoliagePlacer.FoliageSetter foliage, TreeConfiguration config, Operation<Boolean> original) {
        BooleanSupplier grow = () -> LandscapeTrees.place(level, random, origin, trunk, foliage, config)
                || original.call(tree, level, random, origin, roots, trunk, foliage, config);
        return level instanceof WorldGenRegion region ? WorldPlanVegetationPlacement.grow(region, grow) : grow.getAsBoolean();
    }
}
