package com.example.yuanxian.orchard;

import com.example.yuanxian.forging.SealToolDrops;
import com.mojang.serialization.MapCodec;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.grower.TreeGrower;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.ItemAbility;

final class WangquanBlocks {
    private WangquanBlocks() {}

    static final class Sapling extends SaplingBlock {
        private static final ResourceLocation TREE = ResourceLocation.fromNamespaceAndPath("yuanxian", "wangquan_tree");
        Sapling(Properties properties) {
            super(new TreeGrower(TREE.toString(), Optional.empty(),
                    Optional.of(ResourceKey.create(Registries.CONFIGURED_FEATURE, TREE)), Optional.empty()), properties);
        }
        @Override protected boolean mayPlaceOn(BlockState state, BlockGetter level, BlockPos pos) {
            return WangquanTree.sand(state);
        }
        @Override protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
            return WangquanTree.sand(level.getBlockState(pos.below()));
        }
    }

    static final class Log extends RotatedPillarBlock {
        // 只有自然长成的根格记录枝向。背包里的木料及玩家放置的方块没有结果能力。
        private static final IntegerProperty FORM = IntegerProperty.create("form", 0, 4);
        Log(Properties properties) {
            super(properties);
            registerDefaultState(defaultBlockState().setValue(FORM, 0));
        }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(FORM);
        }
        @Override public boolean isRandomlyTicking(BlockState state) { return state.getValue(FORM) > 0; }
        @Override protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            WangquanTree.bear(level, pos, state.getValue(FORM), random);
        }
        @Override public BlockState getToolModifiedState(BlockState state, UseOnContext context, ItemAbility action, boolean simulate) {
            if (action == ItemAbilities.AXE_STRIP && context.getItemInHand().canPerformAction(action))
                return OrchardContent.DATE_STRIPPED.get().defaultBlockState().setValue(AXIS, state.getValue(AXIS));
            return super.getToolModifiedState(state, context, action, simulate);
        }
    }

    static final class Leaves extends LeavesBlock {
        private static final IntegerProperty TIP = IntegerProperty.create("tip", 0, 2);
        Leaves(Properties properties) {
            super(properties);
            registerDefaultState(defaultBlockState().setValue(TIP, 0));
        }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(TIP);
        }
    }

    static final class Cluster extends Block {
        private static final MapCodec<Cluster> CODEC = simpleCodec(Cluster::new);
        private static final IntegerProperty AGE = IntegerProperty.create("age", 0, 2);
        private static final VoxelShape SHAPE = Block.box(1, 1, 1, 15, 16, 15);
        Cluster(Properties properties) {
            super(properties);
            registerDefaultState(defaultBlockState().setValue(AGE, 0));
        }
        @Override protected MapCodec<Cluster> codec() { return CODEC; }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(AGE);
        }
        @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPE;
        }
        static boolean supports(BlockState state) {
            return state.is(OrchardContent.DATE_LEAVES.get()) && !state.getValue(LeavesBlock.PERSISTENT)
                    && state.getValue(LeavesBlock.DISTANCE) < 7 && !state.getValue(LeavesBlock.WATERLOGGED);
        }
        @Override protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
            return supports(level.getBlockState(pos.above()));
        }
        @Override protected BlockState updateShape(BlockState state, Direction side, BlockState next, LevelAccessor level, BlockPos pos, BlockPos adjacent) {
            if (side == Direction.UP && !supports(next)) return Blocks.AIR.defaultBlockState();
            return super.updateShape(state, side, next, level, pos, adjacent);
        }
        @Override public boolean isRandomlyTicking(BlockState state) { return state.getValue(AGE) < 2; }
        @Override protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            if (random.nextInt(WangquanTree.RIPEN) == 0 && canSurvive(state, level, pos))
                level.setBlock(pos, state.cycle(AGE), Block.UPDATE_CLIENTS);
        }
        @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (state.getValue(AGE) < 2) return InteractionResult.PASS;
            if (player instanceof ServerPlayer server) {
                if (!level.mayInteract(server, pos) || !level.removeBlock(pos, false)) return InteractionResult.FAIL;
                SealToolDrops.harvestFruit(server, pos, new ItemStack(OrchardContent.DATE.get(), WangquanTree.HARVEST));
                level.playSound(null, pos, SoundEvents.SWEET_BERRY_BUSH_PICK_BERRIES, SoundSource.BLOCKS, 1, 1);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
    }
}
