package com.example.yuanxian.market;

import com.example.yuanxian.block.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;

/** 区分能开货单的柜面与布景货架，供准星提示使用。 */
public final class MarketSigns {
    public record Sign(Component name, String action) {}

    private MarketSigns() {}

    /** region 为空表示不在州城内，origin 是州城原点。布景货架返回空。 */
    public static Sign at(BlockState state, BlockPos pos, String region, BlockPos origin) {
        var block = state.getBlock();
        if (block instanceof QuarterBlock quarter) {
            String shop = region.isEmpty() ? null : quarter.shopAt(state, region, pos.subtract(origin));
            return shop == null ? null : new Sign(Component.literal(shop), "右键看货");
        }
        if (block instanceof MarketBlock market) {
            return market.trades() ? new Sign(block.getName(), "右键看货") : null;
        }
        if (state.is(ModBlocks.LINLANG_COUNTER.get())) return new Sign(block.getName(), "右键看货");
        if (state.is(ModBlocks.JIANGHU_BOARD.get())) return new Sign(block.getName(), "右键看事务");
        return null;
    }
}
