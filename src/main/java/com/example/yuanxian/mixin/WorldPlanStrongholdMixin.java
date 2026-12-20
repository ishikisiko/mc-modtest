package com.example.yuanxian.mixin;

import com.example.yuanxian.worldplan.runtime.PlannedBiomeSource;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.Holder;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.BuiltinStructureSets;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

@Mixin(ChunkGeneratorStructureState.class)
public abstract class WorldPlanStrongholdMixin {
    @Shadow @Final private BiomeSource biomeSource;
    @Shadow @Final private long concentricRingsSeed;

    @WrapMethod(method = "generateRingPositions")
    private CompletableFuture<List<ChunkPos>> yuanxian$strongholds(Holder<StructureSet> set,
            ConcentricRingsStructurePlacement placement, Operation<CompletableFuture<List<ChunkPos>>> original) {
        if (biomeSource instanceof PlannedBiomeSource source && set.is(BuiltinStructureSets.STRONGHOLDS)) {
            return source.strongholds().positions(concentricRingsSeed, placement, () -> original.call(set, placement));
        }
        return original.call(set, placement);
    }

    @ModifyArg(method = "generateRingPositions", index = 1, at = @At(value = "INVOKE",
            target = "Ljava/util/concurrent/CompletableFuture;supplyAsync(Ljava/util/function/Supplier;Ljava/util/concurrent/Executor;)Ljava/util/concurrent/CompletableFuture;"))
    private Executor yuanxian$strongholdExecutor(Executor executor) {
        return biomeSource instanceof PlannedBiomeSource source ? source.strongholds().executor(executor) : executor;
    }
}
