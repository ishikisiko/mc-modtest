package com.example.yuanxian.qianji;

import com.example.yuanxian.manor.*;
import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.core.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.*;

public class QianjiComponentBlock extends Block implements ArchitecturalComponent {
    public static final DirectionProperty FACING=BlockStateProperties.HORIZONTAL_FACING;
    public static final IntegerProperty SHAPE=ManorComponentBlock.SHAPE;
    private final QianjiCatalog.Bank bank;
    private final MapCodec<QianjiComponentBlock> codec;
    public QianjiComponentBlock(QianjiCatalog.Bank bank, Properties properties) {
        super(properties);
        this.bank = bank;
        codec = simpleCodec(p -> new QianjiComponentBlock(bank, p));
        var north = stateDefinition.any().setValue(FACING, Direction.NORTH);
        var key = shapeProperty();
        registerDefaultState(key == null ? north : north.setValue(key, 0));
    }
    @Override protected MapCodec<? extends Block> codec(){return codec;}
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
        var key = shapeProperty();
        if (key != null) builder.add(key);
    }
    @Override public ManorCatalog.Profile profile(BlockState state) {
        return bank.profile(ArchitecturalComponent.shape(state));
    }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        int index = ArchitecturalComponent.shape(state);
        var books = bank.bookcases().get(index);
        return books == null ? bank.profile(index).shape(0, state.getValue(FACING)) : books.shape(state.getValue(FACING), pos);
    }
    @Override protected VoxelShape getCollisionShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext c){return profile(s).shape(1,s.getValue(FACING));}
    @Override protected VoxelShape getOcclusionShape(BlockState s,BlockGetter l,BlockPos p){return profile(s).shape(2,s.getValue(FACING));}
    @Override protected BlockState rotate(BlockState s,Rotation r){return s.setValue(FACING,r.rotate(s.getValue(FACING)));}
    @Override public BlockState getStateForPlacement(BlockPlaceContext c){return defaultBlockState().setValue(FACING,c.getHorizontalDirection().getOpposite());}
    @Override public ItemStack getCloneItemStack(BlockState state, HitResult hit, LevelReader level, BlockPos pos, Player player) {
        return ArchitecturalComponent.stack(state);
    }
    @Override protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        return super.getDrops(state, ArchitecturalComponent.drops(state, params));
    }
}
