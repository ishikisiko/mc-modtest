package com.example.yuanxian.citygate;

import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** 服务端逐步推进门扇，仅在碰撞形状变化时更新所属格。 */
public final class WinchEntity extends BlockEntity {
    public static final int TRAVEL_TICKS=42;
    public static final int HEIGHT=9;
    private int progress;
    private boolean closing;
    private long lastSync;
    public WinchEntity(BlockPos pos,BlockState state){super(CityGateContent.ENTITY.get(),pos,state);}
    public int span(){return getBlockState().getValue(WinchBlock.SPAN);}
    public Direction front(){return getBlockState().getValue(WinchBlock.FACING);}
    public int offset(){return (int)Math.round(span()*.75+1.34);}
    public BlockPos door(){return worldPosition.relative(front().getCounterClockWise(),offset()).relative(front(),2).below(2);}
    public float fraction(float partial){
        if(level==null)return progress/(float)TRAVEL_TICKS;
        float dt=Mth.clamp(level.getGameTime()-lastSync+partial,0,3);
        return Mth.clamp((progress+(closing?dt:-dt))/TRAVEL_TICKS,0,1);
    }
    @Override public void onLoad(){
        super.onLoad();
        if(level instanceof ServerLevel server && progress!=(closing?TRAVEL_TICKS:0))
            server.scheduleTick(worldPosition,getBlockState().getBlock(),1);
    }
    public void toggle(ServerLevel level){
        closing=!closing;sync(level);
        level.playSound(null,worldPosition,SoundEvents.CHAIN_PLACE,SoundSource.BLOCKS,.9f,.8f);
        level.scheduleTick(worldPosition,getBlockState().getBlock(),1);
    }
    public void openFromBreach(ServerLevel level) {
        if (closing) toggle(level);
    }
    private void sync(ServerLevel level){
        lastSync=level.getGameTime();setChanged();level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),2);
    }
    static int fill(int span,int column,int step){
        double gap=Math.max(0,(span*.5+.3)*(1-step/(double)TRAVEL_TICKS)-.09);
        double coverage=column==0?1-2*gap:Math.abs(column)+.5-gap;
        int q=Mth.clamp((int)Math.round(4*coverage),0,4);
        return column==0&&q>0&&q<4?4+q:q;
    }
    private boolean occupied(ServerLevel level,BlockPos at,BlockState candidate){
        var shape=candidate.getCollisionShape(level,at);
        for(AABB part:shape.toAabbs()){
            if(!level.getEntitiesOfClass(LivingEntity.class,part.move(at),entity->entity.isAlive()&&!entity.isSpectator()).isEmpty())return true;
        }
        return false;
    }
    public void advance(ServerLevel level){
        int next=Mth.clamp(progress+(closing?1:-1),0,TRAVEL_TICKS);
        if(next==progress)return;
        int half=span()/2;Direction axis=front().getCounterClockWise();BlockPos center=door();
        if(!level.hasChunkAt(center.relative(axis,-half))||!level.hasChunkAt(center.relative(axis,half))){
            level.scheduleTick(worldPosition,getBlockState().getBlock(),5);return;
        }
        // 先检查整列再写，防止同一帧一边已夹住坐骑、另一边仍在闭合。
        for(int x=-half;x<=half;x++){
            int value=fill(span(),x,next);
            if(!closing||value==fill(span(),x,progress))continue;
            for(int y=0;y<HEIGHT;y++){
                BlockPos pos=center.relative(axis,x).above(y);BlockState old=level.getBlockState(pos);
                if(old.is(CityGateContent.PASSAGE.get())&&occupied(level,pos,old.setValue(GatePassage.FILL,value))){
                    closing=false;sync(level);level.scheduleTick(worldPosition,getBlockState().getBlock(),1);return;
                }
            }
        }
        for(int x=-half;x<=half;x++){
            int value=fill(span(),x,next);
            if(value==fill(span(),x,progress))continue;
            for(int y=0;y<HEIGHT;y++){
                BlockPos pos=center.relative(axis,x).above(y);BlockState old=level.getBlockState(pos);
                if(old.is(CityGateContent.PASSAGE.get()))level.setBlock(pos,old.setValue(GatePassage.FILL,value),3);
            }
        }
        progress=next;setChanged();
        if(progress%3==0||progress==TRAVEL_TICKS)sync(level);
        if(progress!=(closing?TRAVEL_TICKS:0))level.scheduleTick(worldPosition,getBlockState().getBlock(),1);
        else level.playSound(null,worldPosition,SoundEvents.IRON_DOOR_CLOSE,SoundSource.BLOCKS,.75f,closing?.7f:1.1f);
    }
    void release(ServerLevel level){
        BlockPos start=door();Direction axis=front().getCounterClockWise();
        for(int x=-span()/2;x<=span()/2;x++)for(int y=0;y<HEIGHT;y++){
            BlockPos pos=start.relative(axis,x).above(y);
            if(level.getBlockState(pos).is(CityGateContent.PASSAGE.get()))level.setBlock(pos,Blocks.AIR.defaultBlockState(),3);
        }
    }
    @Override protected void saveAdditional(CompoundTag n,HolderLookup.Provider p){
        super.saveAdditional(n,p);n.putInt("Travel",progress);n.putBoolean("Closing",closing);n.putLong("SyncTime",lastSync);
    }
    @Override protected void loadAdditional(CompoundTag n,HolderLookup.Provider p){
        super.loadAdditional(n,p);progress=Mth.clamp(n.getInt("Travel"),0,TRAVEL_TICKS);closing=n.getBoolean("Closing");lastSync=n.getLong("SyncTime");
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider p){return saveWithoutMetadata(p);}
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this);}
}
