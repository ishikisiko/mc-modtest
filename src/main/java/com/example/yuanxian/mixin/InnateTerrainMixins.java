package com.example.yuanxian.mixin;

import com.example.yuanxian.forging.InnateTerrainWork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

public final class InnateTerrainMixins {
    private InnateTerrainMixins() { }

    @Mixin(FallingBlock.class)
    public static class Fall {
        @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
        private void yuanxian$innateSupport(BlockState state, ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo ci) {
            if (InnateTerrainWork.delayFall(level, pos, state)) ci.cancel();
        }
    }

    @Mixin(FlowingFluid.class)
    public static class Water {
        @Inject(method = "spreadTo", at = @At("HEAD"), cancellable = true)
        private void yuanxian$innateFlow(LevelAccessor level, BlockPos pos, BlockState state,
                                       Direction direction, FluidState fluid, CallbackInfo ci) {
            if (fluid.is(net.minecraft.tags.FluidTags.WATER) && InnateTerrainWork.delayFlow(level, pos, direction)) ci.cancel();
        }
    }

    @Mixin(FarmBlock.class)
    public static class Moisture {
        @Inject(method = "isNearWater", at = @At("RETURN"), cancellable = true)
        private static void yuanxian$innateWater(LevelReader level, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
            if (level instanceof ServerLevel server && InnateTerrainWork.retainMoisture(server, pos, cir.getReturnValue()))
                cir.setReturnValue(true);
        }
    }

    @Mixin(net.minecraft.world.level.block.LeavesBlock.class)
    public static class Leaves {
        @Inject(method = "randomTick", at = @At("HEAD"), cancellable = true)
        private void yuanxian$innateLeaf(BlockState state, ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo ci) {
            if (com.example.yuanxian.forging.WorkshopLeafDecay.holdLeaf(level, pos)) ci.cancel();
        }
    }
}
