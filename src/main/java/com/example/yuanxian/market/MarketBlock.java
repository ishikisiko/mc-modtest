package com.example.yuanxian.market;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

final class MarketBlock extends Block {
    private final VoxelShape shape;
    private final MarketCatalog.Shop shop;

    MarketBlock(Properties properties, List<int[]> boxes, MarketCatalog.Shop shop) {
        super(properties.dynamicShape());
        var combined = Shapes.empty();
        for (int[] b : boxes) combined = Shapes.or(combined, box(b[0], b[1], b[2], b[3], b[4], b[5]));
        this.shape = combined.optimize();
        this.shop = shop;
    }

    boolean trades() { return shop != null; }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        // The block state cache can query shape during superclass construction.
        return shape == null ? Shapes.block() : shape;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (shop == null) return InteractionResult.PASS;
        if (player instanceof ServerPlayer serverPlayer) MarketMenu.open(serverPlayer, pos, this, shop);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
