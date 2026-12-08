package com.example.yuanxian.citygate;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;

public final class WinchBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public static final IntegerProperty SPAN=IntegerProperty.create("span",7,11);
    private static final MapCodec<WinchBlock> CODEC=simpleCodec(WinchBlock::new);
    public WinchBlock(Properties p){super(p);registerDefaultState(stateDefinition.any().setValue(FACING,Direction.SOUTH).setValue(SPAN,9));}
    @Override protected MapCodec<? extends HorizontalDirectionalBlock> codec(){return CODEC;}
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(FACING,SPAN);}
    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state){return new WinchEntity(pos,state);}
    @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit){
        if(!player.isSpectator()&&level instanceof ServerLevel server&&server.getBlockEntity(pos) instanceof WinchEntity winch)winch.toggle(server);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
    @Override protected void tick(BlockState s,ServerLevel level,BlockPos pos,RandomSource random){
        if(level.getBlockEntity(pos) instanceof WinchEntity winch)winch.advance(level);
    }
    @Override protected void onRemove(BlockState old,Level level,BlockPos pos,BlockState next,boolean moving){
        if(!old.is(next.getBlock())&&level instanceof ServerLevel server&&level.getBlockEntity(pos) instanceof WinchEntity winch)winch.release(server);
        super.onRemove(old,level,pos,next,moving);
    }
}
