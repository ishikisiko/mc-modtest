package com.example.yuanxian.orchard;

import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.common.ItemAbility;
import net.neoforged.neoforge.common.ItemAbilities;

public final class NingyuanLogBlock extends RotatedPillarBlock {
    static final BooleanProperty GROWN = BooleanProperty.create("grown");
    private final Supplier<? extends RotatedPillarBlock> stripped;
    public NingyuanLogBlock(Properties properties,Supplier<? extends RotatedPillarBlock> stripped) {
        super(properties);
        this.stripped=stripped;
        registerDefaultState(defaultBlockState().setValue(GROWN, false));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(GROWN);
    }
    @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                                        Player player, InteractionHand hand, BlockHitResult hit) {
        return state.getValue(GROWN) ? NingyuanRootBlock.useTrunk(stack, level, pos, player, hand)
                : super.useItemOn(stack, state, level, pos, player, hand, hit);
    }
    @Override public BlockState getToolModifiedState(BlockState state,UseOnContext context,ItemAbility action,boolean simulate) {
        if(action==ItemAbilities.AXE_STRIP && context.getItemInHand().canPerformAction(action))
            return stripped.get().defaultBlockState().setValue(AXIS,state.getValue(AXIS));
        return super.getToolModifiedState(state,context,action,simulate);
    }
}
