package com.example.yuanxian.mixin;

import com.example.yuanxian.worldplan.runtime.WorldPlanGuard;
import com.example.yuanxian.worldplan.runtime.WorldPlanTreePlacement;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Prevent neighbouring decoration from overwriting city cells in either visit order. */
@Mixin(WorldGenRegion.class)
public abstract class WorldPlanReservationMixin {
    // ConfiguredFeature checks this at its origin before placing any tree/plant.
    // Reject the complete feature, so filtering its lower writes cannot leave a floating crown.
    @Inject(method="ensureCanWrite(Lnet/minecraft/core/BlockPos;)Z",at=@At("HEAD"),cancellable=true)
    private void worldplan$reserveOrigin(BlockPos pos,CallbackInfoReturnable<Boolean> callback){
        WorldGenRegion world=(WorldGenRegion)(Object)this;
        if(!WorldPlanGuard.allows(world,pos)||!com.example.yuanxian.regiongen.BayTerracesGuard.allows(world,pos))callback.setReturnValue(false);
    }
    @Inject(method="setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z",at=@At("HEAD"),cancellable=true)
    private void worldplan$protect(BlockPos pos,BlockState state,int flags,int recursion,CallbackInfoReturnable<Boolean> callback){
        WorldGenRegion world=(WorldGenRegion)(Object)this;
        if(WorldPlanTreePlacement.stage(world,pos,state,flags,recursion))callback.setReturnValue(true);
        // When no tree is staged, WorldGenRegion.setBlock calls the guarded ensureCanWrite itself.
    }

    // The vanilla foliage and root placers can read blocks already placed by the same tree.
    @Inject(method="getBlockState",at=@At("HEAD"),cancellable=true)
    private void worldplan$treeState(BlockPos pos,CallbackInfoReturnable<BlockState> callback){
        var state=WorldPlanTreePlacement.stagedState((WorldGenRegion)(Object)this,pos);
        if(state!=null)callback.setReturnValue(state);
    }

    @Inject(method="getFluidState",at=@At("HEAD"),cancellable=true)
    private void worldplan$treeFluid(BlockPos pos,CallbackInfoReturnable<FluidState> callback){
        var state=WorldPlanTreePlacement.stagedState((WorldGenRegion)(Object)this,pos);
        if(state!=null)callback.setReturnValue(state.getFluidState());
    }
}
