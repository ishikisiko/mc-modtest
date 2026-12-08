package com.example.yuanxian.citygate;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.shapes.*;

/** 门洞的碰撞随区块保存。每一格只有方块状态，整座门只有一个绞盘实体。 */
public final class GatePassage extends HorizontalDirectionalBlock {
    static final IntegerProperty FILL=IntegerProperty.create("fill",0,8);
    private static final MapCodec<GatePassage> CODEC=simpleCodec(GatePassage::new);
    public GatePassage(Properties p){super(p);registerDefaultState(stateDefinition.any().setValue(FACING,Direction.EAST).setValue(FILL,0));}
    @Override protected MapCodec<? extends HorizontalDirectionalBlock> codec(){return CODEC;}
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(FACING,FILL);}
    @Override protected RenderShape getRenderShape(BlockState s){return RenderShape.INVISIBLE;}
    @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c){return Shapes.empty();}
    @Override protected VoxelShape getCollisionShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c){
        int fill=s.getValue(FILL);Direction dir=s.getValue(FACING);
        if(fill==0)return Shapes.empty();
        if(fill>4){
            double width=(fill-4)*2;
            return Shapes.or(strip(dir,0,width),strip(dir,16-width,16));
        }
        boolean high=dir==Direction.EAST||dir==Direction.SOUTH;
        return high?strip(dir,16-fill*4,16):strip(dir,0,fill*4);
    }
    private static VoxelShape strip(Direction d,double lo,double hi){
        return d.getAxis()==Direction.Axis.X?box(lo,0,4,hi,16,12):box(4,0,lo,12,16,hi);
    }
    @Override protected boolean isPathfindable(BlockState s,PathComputationType type){return s.getValue(FILL)==0;}
    @Override protected boolean propagatesSkylightDown(BlockState s,BlockGetter w,BlockPos p){return s.getValue(FILL)==0;}
}
