package com.example.yuanxian.item;

import com.example.yuanxian.block.ModBlocks;
import com.example.yuanxian.ruins.*;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.*;
import net.minecraft.world.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import java.util.List;

/** A bounded server transaction: validate ground, create one saved trial, then consume one pearl. */
public final class DemonLurePearlItem extends Item {
    public DemonLurePearlItem(Properties p){super(p.stacksTo(DemonTrialRules.get().stackSize()));}
    private InteractionResult reject(ServerPlayer player,String key,Object... args){
        player.displayClientMessage(Component.translatable("message.yuanxian.demon_trial."+key,args),true);
        return InteractionResult.FAIL;
    }
    @Override public InteractionResult useOn(UseOnContext context){
        if(context.getLevel().isClientSide)return InteractionResult.SUCCESS;
        if(!(context.getPlayer() instanceof ServerPlayer player))return InteractionResult.FAIL;
        var level=player.serverLevel();var config=DemonTrialRules.get();var stack=context.getItemInHand();
        if(!player.isAlive() || player.isSpectator() || !player.mayBuild() || stack.isEmpty())return reject(player,"permission");
        if(player.getCooldowns().isOnCooldown(this))return InteractionResult.FAIL;
        if(level.getDifficulty()==Difficulty.PEACEFUL)return reject(player,"peaceful");
        if(context.getClickedFace()!=Direction.UP)return reject(player,"ground");
        BlockPos at = context.getClickedPos().above();
        int radius = config.radius();
        if (!level.mayInteract(player, at) || !player.mayUseItemAt(at, Direction.UP, stack)) return reject(player,"permission");
        int roadGap = (int) com.example.yuanxian.equipment.traits.InnateGearRules.special("demon_lure_pearl", 0).value();
        var layout = com.example.yuanxian.worldplan.runtime.WorldPlanRuntime.generator(level).flatMap(g -> g.roads().snapshot()).orElse(null);
        var loaded = new java.util.HashMap<Long, java.util.Set<Long>>();
        var sites = new java.util.ArrayList<BlockPos>();
        for (var candidate : BlockPos.betweenClosed(at.offset(-radius,0,-radius),at.offset(radius,0,radius))) {
            if (candidate.distSqr(at) <= radius*radius) sites.add(candidate.immutable());
        }
        sites.sort(java.util.Comparator.<BlockPos>comparingDouble(at::distSqr).thenComparingLong(BlockPos::asLong));
        BlockPos core = sites.stream().filter(candidate -> clearOfRoad(candidate, roadGap, layout, loaded)
                && validSite(player, candidate, config, stack)).findFirst().orElse(null);
        if (core == null) return reject(player,"space",radius*2+1,config.height());
        var state=ModBlocks.DEMON_TRIAL_CORE.get().defaultBlockState();
        if(!level.setBlock(core,state,Block.UPDATE_ALL))return reject(player,"ground");
        if(!(level.getBlockEntity(core) instanceof BattleCacheBlockEntity trial) || !trial.summonTrial()){
            level.removeBlock(core,false);return reject(player,"ground");
        }
        if(!player.getAbilities().instabuild)stack.shrink(1);
        player.getCooldowns().addCooldown(this,config.cooldownTicks());
        level.sendParticles(ParticleTypes.SOUL,core.getX()+.5,core.getY()+.8,core.getZ()+.5,24,.5,.5,.5,0);
        level.playSound(null,core,SoundEvents.RESPAWN_ANCHOR_CHARGE,SoundSource.BLOCKS,.7F,.7F);
        player.displayClientMessage(Component.translatable("message.yuanxian.demon_trial.start"),true);
        return InteractionResult.CONSUME;
    }
    private static boolean validSite(ServerPlayer player, BlockPos core, DemonTrialRules config, ItemStack pearl) {
        var level = player.serverLevel();
        int radius = config.radius();
        int gap = config.separation();
        if (!level.getWorldBorder().isWithinBounds(core.offset(-radius,0,-radius))
                || !level.getWorldBorder().isWithinBounds(core.offset(radius,0,radius))
                || level.isOutsideBuildHeight(core.below()) || level.isOutsideBuildHeight(core.above(config.height()-1))
                || !level.mayInteract(player,core) || !player.mayUseItemAt(core,Direction.UP,pearl)
                || !level.hasChunksAt(core.offset(-gap,0,-gap),core.offset(gap,0,gap))) return false;
        for (var floor : BlockPos.betweenClosed(core.offset(-radius,-1,-radius), core.offset(radius,-1,radius))) {
            if (!level.getBlockState(floor).isCollisionShapeFullBlock(level,floor) || !level.getFluidState(floor).isEmpty()) return false;
            for (int y=1; y<=config.height(); y++) {
                var cell = floor.above(y);
                if (!level.getBlockState(cell).isAir() || !level.getFluidState(cell).isEmpty()) return false;
            }
        }
        for (int x=(core.getX()-gap)>>4; x<=(core.getX()+gap)>>4; x++)
            for (int z=(core.getZ()-gap)>>4; z<=(core.getZ()+gap)>>4; z++)
                for (var entity : level.getChunk(x,z).getBlockEntities().values())
                    if (entity instanceof BattleCacheBlockEntity && entity.getBlockPos().distSqr(core)<gap*gap) return false;
        return level.noCollision(new AABB(core));
    }

    private static boolean clearOfRoad(BlockPos pos, int gap, com.example.yuanxian.worldplan.roads.RoadLayout layout,
                                       java.util.Map<Long, java.util.Set<Long>> cache) {
        if (layout == null) return true;
        for (var near : BlockPos.betweenClosed(pos.offset(-gap,0,-gap),pos.offset(gap,0,gap))) {
            if (near.distSqr(pos) >= gap*gap) continue;
            long chunk = net.minecraft.world.level.ChunkPos.asLong(near.getX()>>4,near.getZ()>>4);
            var road = cache.computeIfAbsent(chunk, key -> {
                var slice = layout.slice(key);
                if (slice == null) return java.util.Set.of();
                return slice.cells().stream().map(column -> BlockPos.asLong(column.x(),0,column.z()))
                        .collect(java.util.stream.Collectors.toUnmodifiableSet());
            });
            if (road.contains(BlockPos.asLong(near.getX(),0,near.getZ()))) return false;
        }
        return true;
    }

    @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag){
        var r=DemonTrialRules.get();
        lines.add(Component.translatable("tooltip.yuanxian.demon_lure_pearl",r.radius()*2+1,r.height()).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("tooltip.yuanxian.demon_lure_pearl.reward").withStyle(ChatFormatting.DARK_PURPLE));
    }
}
