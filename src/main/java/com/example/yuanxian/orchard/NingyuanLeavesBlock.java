package com.example.yuanxian.orchard;

import static com.example.yuanxian.orchard.NingyuanRootBlock.TIER;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

public final class NingyuanLeavesBlock extends LeavesBlock {
    static final BooleanProperty BEARING = BooleanProperty.create("bearing");
    static final BooleanProperty GUARDED = BooleanProperty.create("guarded");
    public NingyuanLeavesBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(BEARING, true).setValue(TIER, 1).setValue(GUARDED, false));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(BEARING, TIER, GUARDED);
    }
    @Override public boolean isRandomlyTicking(BlockState state) { return !state.getValue(PERSISTENT); }
    @Override protected void randomTick(BlockState state,ServerLevel level,BlockPos pos,RandomSource random) {
        if(decaying(state)) { super.randomTick(state,level,pos,random); return; }
        if (!state.getValue(BEARING) || state.getValue(GUARDED)) return;
        var rules=OrchardRules.get(); BlockPos below=pos.below();
        if(level.isAreaLoaded(pos,1) && !state.getValue(WATERLOGGED) && level.isEmptyBlock(below)
                && level.getMaxLocalRawBrightness(below)>=rules.minimumLight()
                && random.nextInt(rules.newClusterChance())==0)
            level.setBlock(below, OrchardContent.FRUIT.get().defaultBlockState().setValue(TIER, state.getValue(TIER)), 3);
    }
}
