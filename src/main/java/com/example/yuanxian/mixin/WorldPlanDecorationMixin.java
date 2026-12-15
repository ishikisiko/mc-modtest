package com.example.yuanxian.mixin;

import com.example.yuanxian.regiongen.BayTerracesGuard;
import com.example.yuanxian.worldplan.runtime.WorldPlanVegetationPlacement;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ChunkGenerator.class)
public abstract class WorldPlanDecorationMixin {
    @WrapMethod(method="applyBiomeDecoration")
    private void yuanxian$decorate(WorldGenLevel world, ChunkAccess chunk, StructureManager structures, Operation<Void> original) {
        try (var bay = BayTerracesGuard.decorating(world, chunk);
             var vegetation = WorldPlanVegetationPlacement.decorating(world, chunk, structures)) {
            original.call(world, chunk, structures);
        }
    }
}
