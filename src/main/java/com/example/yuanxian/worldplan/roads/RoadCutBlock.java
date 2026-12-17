package com.example.yuanxian.worldplan.roads;

import com.mojang.serialization.MapCodec;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 不使用方块实体；区块状态直接指向这一层的四块三角形。 */
public final class RoadCutBlock extends Block {
    private static final MapCodec<RoadCutBlock> CODEC = simpleCodec(RoadCutBlock::new);
    private static final IntegerProperty TILE = IntegerProperty.create("tile", 0, RoadTile.TILES.size() - 1);
    private static final List<VoxelShape> COLLISIONS = collisions();

    public RoadCutBlock(Properties properties) {
        super(properties);
        registerDefaultState(state(inventoryTile()));
    }

    @Override protected MapCodec<? extends Block> codec() { return CODEC; }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(TILE);
    }

    public static RoadTile inventoryTile() {
        var cell = new RoadPlan.Cell(0, 0, 2, false, 0, -1, null, RoadCut.EDGE_NE);
        return RoadTile.layer(cell, 0, RoadTile.GRASS);
    }

    public static RoadTile tile(BlockState state) { return RoadTile.TILES.get(state.getValue(TILE)); }

    BlockState state(RoadTile tile) { return defaultBlockState().setValue(TILE, tile.id()); }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var facing = context.getHorizontalDirection();
        return state(inventoryTile().transform(side -> Direction.from2DDataValue(
                side.get2DDataValue() + facing.get2DDataValue() - Direction.NORTH.get2DDataValue() + 4)));
    }

    @Override protected BlockState rotate(BlockState state, Rotation rotation) {
        return state(tile(state).transform(rotation::rotate));
    }

    @Override protected BlockState mirror(BlockState state, Mirror mirror) {
        return state(tile(state).transform(mirror::mirror));
    }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return COLLISIONS.get(state.getValue(TILE));
    }

    private static List<VoxelShape> collisions() {
        Map<Integer, VoxelShape> shapes = new HashMap<>();
        return RoadTile.TILES.stream().map(tile -> {
            int key = 0;
            for (int i = 0; i < 4; i++) key |= tile.height(i) << (2 * i);
            return shapes.computeIfAbsent(key, ignored -> collision(tile));
        }).toList();
    }

    /** 同高的物理格合并成长条。渲染器不读取这些轴对齐包围盒。 */
    private static VoxelShape collision(RoadTile tile) {
        VoxelShape shape = Shapes.empty();
        for (int z = 0; z < 16; z++) {
            int x = 0;
            while (x < 16) {
                int first = x;
                int height = tile.collisionHeight(x++, z);
                while (x < 16 && tile.collisionHeight(x, z) == height) x++;
                if (height != 0) shape = Shapes.joinUnoptimized(shape,
                        Block.box(first, 0, z, x, height * 8, z + 1), BooleanOp.OR);
            }
        }
        return shape.optimize();
    }
}
