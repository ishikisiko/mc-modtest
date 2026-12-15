package com.example.yuanxian.mixin;

import com.example.yuanxian.regiongen.BayTerracesPiece;
import com.example.yuanxian.regiongen.BayTerracesStructure;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.RandomState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "net.minecraft.world.level.chunk.status.ChunkStatusTasks")
public abstract class BayTerracesTerrainMixin {
    @WrapOperation(method = "generateCarvers", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/chunk/ChunkGenerator;applyCarvers(Lnet/minecraft/server/level/WorldGenRegion;J"
            + "Lnet/minecraft/world/level/levelgen/RandomState;Lnet/minecraft/world/level/biome/BiomeManager;"
            + "Lnet/minecraft/world/level/StructureManager;Lnet/minecraft/world/level/chunk/ChunkAccess;"
            + "Lnet/minecraft/world/level/levelgen/GenerationStep$Carving;)V"))
    private static void yuanxian$prepareNativeBay(ChunkGenerator generator, WorldGenRegion region, long seed,
            RandomState random, BiomeManager biomes, StructureManager structures, ChunkAccess chunk,
            GenerationStep.Carving step, Operation<Void> original) {
        original.call(generator, region, seed, random, biomes, structures, chunk, step);
        if (!structures.shouldGenerateStructures()
                || chunk.getAllReferences().keySet().stream().noneMatch(BayTerracesStructure.class::isInstance)) return;
        for (var start : structures.startsForStructure(chunk.getPos(), BayTerracesStructure.class::isInstance)) {
            for (var piece : start.getPieces()) if (piece instanceof BayTerracesPiece bay) {
                bay.prepareTerrain(region, generator, chunk);
            }
        }
    }
}
