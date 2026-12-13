package com.example.yuanxian.wilderness.dungeon;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/** The floor marker also serves as a permanent challenge point for later visitors. */
public final class DungeonSealBlock extends Block {
    private static final MapCodec<DungeonSealBlock> CODEC = simpleCodec(DungeonSealBlock::new);
    public static final IntegerProperty RUNE = IntegerProperty.create("rune",0,12);
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    private static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

    public DungeonSealBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(RUNE,0).setValue(LIT,true).setValue(FACING,Direction.NORTH));
    }
    @Override protected MapCodec<DungeonSealBlock> codec() { return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
        builder.add(RUNE,LIT,FACING);
    }
    @Override protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING,rotation.rotate(state.getValue(FACING)));
    }
}
