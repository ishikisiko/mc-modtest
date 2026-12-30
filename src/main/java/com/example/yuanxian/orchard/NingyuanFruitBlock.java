package com.example.yuanxian.orchard;

import static com.example.yuanxian.orchard.NingyuanLeavesBlock.GUARDED;
import static com.example.yuanxian.orchard.NingyuanRootBlock.TIER;

import com.example.yuanxian.aptitude.AptitudeFruitDrops;
import com.example.yuanxian.forging.SealToolDrops;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class NingyuanFruitBlock extends Block implements BonemealableBlock {
    public static final IntegerProperty AGE=IntegerProperty.create("age",0,2);
    public static final BooleanProperty ENRICHED=BooleanProperty.create("enriched");
    public static final MapCodec<NingyuanFruitBlock> CODEC=simpleCodec(NingyuanFruitBlock::new);
    public NingyuanFruitBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(TIER, 1).setValue(AGE, 0)
                .setValue(ENRICHED, false).setValue(GUARDED, false));
    }
    @Override public MapCodec<? extends Block> codec() { return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) { builder.add(TIER,AGE,ENRICHED,GUARDED); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState support = context.getLevel().getBlockState(context.getClickedPos().above());
        if (!support.is(OrchardContent.LEAVES.get()) || support.getValue(GUARDED)) return null;
        return defaultBlockState().setValue(TIER, support.getValue(TIER));
    }
    public static Item fruitItem(BlockState state) {
        var tier = OrchardRules.get().tier(state.getValue(TIER));
        return BuiltInRegistries.ITEM.get(ResourceLocation.parse(tier.fruit(state.getValue(ENRICHED))));
    }
    private static FruitCycle cycle(BlockState state) { return new FruitCycle(state.getValue(AGE),state.getValue(ENRICHED)); }
    private static BlockState withCycle(BlockState state,FruitCycle c) { return state.setValue(AGE,c.age()).setValue(ENRICHED,c.enriched()); }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return OrchardGeometry.fruit(state.getValue(TIER), state.getValue(ENRICHED), state.getValue(AGE));
    }
    @Override protected boolean canSurvive(BlockState state,LevelReader level,BlockPos pos) {
        BlockState support=level.getBlockState(pos.above());
        return support.is(OrchardContent.LEAVES.get()) && support.getValue(TIER).equals(state.getValue(TIER))
                && support.getValue(LeavesBlock.DISTANCE)<7 && !support.getValue(LeavesBlock.WATERLOGGED);
    }
    @Override protected BlockState updateShape(BlockState state,Direction direction,BlockState other,LevelAccessor level,BlockPos pos,BlockPos otherPos) {
        return direction==Direction.UP && !canSurvive(state,level,pos)?Blocks.AIR.defaultBlockState():super.updateShape(state,direction,other,level,pos,otherPos);
    }
    @Override public boolean isRandomlyTicking(BlockState state) {
        return !state.getValue(GUARDED) && state.getValue(AGE) < 2;
    }
    @Override protected void randomTick(BlockState state,ServerLevel level,BlockPos pos,RandomSource random) {
        if (!isRandomlyTicking(state)) return;
        var rules=OrchardRules.get();
        // Check skylight without night dimming so an outdoor branch gets a full day's random ticks.
        if(level.isAreaLoaded(pos,1) && canSurvive(state,level,pos) && level.getRawBrightness(pos,0)>=rules.minimumLight()
                && net.neoforged.neoforge.common.CommonHooks.canCropGrow(level,pos,state,random.nextInt(rules.fruitChanceTicks())==0)) {
            level.setBlock(pos,withCycle(state,cycle(state).grow()),2);
            net.neoforged.neoforge.common.CommonHooks.fireCropGrowPost(level,pos,state);
        }
    }
    private static void showGuardHint(Level level, Player player) {
        if (!level.isClientSide) player.displayClientMessage(Component.literal(
                level.getDifficulty() == Difficulty.PEACEFUL ? "请先用剪刀从树干下部取下胚芽。" : "请先击败这棵树的守兽。"), true);
    }
    @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState state,Level level,BlockPos pos,Player player,InteractionHand hand,BlockHitResult hit) {
        if(stack.is(OrchardContent.FERTILIZER.get())) {
            if (state.getValue(GUARDED)) {
                showGuardHint(level, player);
                return ItemInteractionResult.FAIL;
            }
            if(!cycle(state).canEnrich()) {
                if(!level.isClientSide) player.displayClientMessage(Component.literal("培元肥仅用于未施肥的花芽，一份供这一轮结出上品果。"),true);
                return ItemInteractionResult.FAIL;
            }
            if(!level.isClientSide) {
                level.setBlock(pos,withCycle(state,cycle(state).enrich()),3);stack.consume(1,player);
                level.playSound(null,pos,SoundEvents.BONE_MEAL_USE,SoundSource.BLOCKS,1,1);
                level.gameEvent(GameEvent.BLOCK_CHANGE,pos,GameEvent.Context.of(player,state));
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        return stack.is(Items.BONE_MEAL) && !cycle(state).ripe()?ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION
                :super.useItemOn(stack,state,level,pos,player,hand,hit);
    }
    @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit) {
        var c=cycle(state);
        if (!c.ripe()) return InteractionResult.PASS;
        if (state.getValue(GUARDED)) {
            showGuardHint(level, player);
            return InteractionResult.FAIL;
        }
        if(player instanceof ServerPlayer server) {
            var rules=OrchardRules.get();
            var item = fruitItem(state);
            if (!level.mayInteract(server, pos) || !level.setBlock(pos,withCycle(state,c.afterHarvest()),3)) return InteractionResult.FAIL;
            SealToolDrops.harvestFruit(server,pos,new ItemStack(item,rules.harvestCount()));
            if (!server.isCreative() && !server.isSpectator()) {
                var companion = AptitudeFruitDrops.harvest(server.serverLevel(), pos);
                if (!companion.isEmpty()) SealToolDrops.popHarvest(server, server.getMainHandItem(), pos, companion);
            }
            level.playSound(null,pos,SoundEvents.SWEET_BERRY_BUSH_PICK_BERRIES,SoundSource.BLOCKS,1,1);
            level.gameEvent(GameEvent.BLOCK_CHANGE,pos,GameEvent.Context.of(player,state));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
    @Override public boolean isValidBonemealTarget(LevelReader level,BlockPos pos,BlockState state) { return false; }
    @Override public boolean isBonemealSuccess(Level level,RandomSource random,BlockPos pos,BlockState state) { return false; }
    @Override public void performBonemeal(ServerLevel level,RandomSource random,BlockPos pos,BlockState state) {}
}
