package com.example.yuanxian.worldplan.landmark;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 成形时使用雕面的精确碰撞，缺件时剩余构件恢复整格。 */
public class LandmarkSurfaceBlock extends Block {
    static final IntegerProperty PAGE = IntegerProperty.create("page", 0, LandmarkPattern.pages() - 1);
    private static final Map<Long, VoxelShape> SHAPES = new ConcurrentHashMap<>();

    LandmarkSurfaceBlock(Properties properties) {
        super(properties);
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(PAGE);
    }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        var cell = LandmarkPattern.cell(state, pos);
        if (cell == null || cell.mask() == -1L) return Shapes.block();
        if (world instanceof Level level) {
            var anchor = LandmarkAnchor.find(level, cell.anchor(pos), cell.kind());
            if (anchor == null || anchor.form() == LandmarkAnchor.Form.ROUGH) return Shapes.block();
        }
        return SHAPES.computeIfAbsent(cell.mask(), LandmarkSurfaceBlock::quarterShape);
    }

    @Override protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState previous, boolean moved) {
        super.onPlace(state,level,pos,previous,moved);
        if (previous != state) LandmarkAnchor.changed(level,pos,state);
    }

    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
        if (next != state) LandmarkAnchor.changed(level,pos,state);
        super.onRemove(state,level,pos,next,moved);
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                                          Player player, BlockHitResult hit) {
        var cell = LandmarkPattern.cell(state, pos);
        if (cell == null) return InteractionResult.PASS;
        if (player instanceof ServerPlayer server) LandmarkInteraction.use(server,pos,cell);
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    /** 地标与街坊共用 4×4×4 子格，位序为 x、y、z。 */
    public static VoxelShape quarterShape(long mask) {
        if (mask == -1L) return Shapes.block();
        if (mask == 0) throw new IllegalArgumentException("地标构件不可用空碰撞占一格");
        VoxelShape shape = Shapes.empty();
        for (int x = 0; x < 4; x++) {
            for (int y = 0; y < 4; y++) {
                int row = (int)(mask >>> (16 * x + 4 * y)) & 15;
                int z = 0;
                while (z < 4) {
                    if ((row & (1 << z)) == 0) {
                        z++;
                        continue;
                    }
                    int start = z++;
                    while (z < 4 && (row & (1 << z)) != 0) z++;
                    shape = Shapes.joinUnoptimized(shape, Block.box(x*4,y*4,start*4,x*4+4,y*4+4,z*4), BooleanOp.OR);
                }
            }
        }
        return shape.optimize();
    }
}
