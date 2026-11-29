package com.example.myvillage.block;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 可定向摆放的宝箱外观方块。 */
public final class TreasureChestBlock extends HorizontalDirectionalBlock {
    public enum Tier implements StringRepresentable {
        COMMON("common"),
        RARE("rare"),
        LEGENDARY("legendary");

        private static final Codec<Tier> CODEC = StringRepresentable.fromEnum(Tier::values);
        private final String id;

        Tier(String id) {
            this.id = id;
        }

        @Override
        public String getSerializedName() {
            return id;
        }
    }

    public static final MapCodec<TreasureChestBlock> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            propertiesCodec(),
            Tier.CODEC.fieldOf("tier").forGetter(block -> block.tier)
    ).apply(instance, TreasureChestBlock::new));

    private final Tier tier;
    private final VoxelShape northSouthShape;
    private final VoxelShape eastWestShape;

    public TreasureChestBlock(Properties properties, Tier tier) {
        super(properties);
        this.tier = tier;
        northSouthShape = shape(tier, false);
        eastWestShape = shape(tier, true);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<TreasureChestBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(FACING).getAxis() == Direction.Axis.X ? eastWestShape : northSouthShape;
    }

    private static VoxelShape shape(Tier tier, boolean turned) {
        VoxelShape shape = Shapes.empty();
        for (var band : TreasureChestGeometry.bands(tier)) {
            double x = turned ? band.halfDepth() : band.halfWidth();
            double z = turned ? band.halfWidth() : band.halfDepth();
            shape = Shapes.or(shape, box(8 - x, band.bottom(), 8 - z, 8 + x, band.top(), 8 + z));
        }
        return shape.optimize();
    }
}
