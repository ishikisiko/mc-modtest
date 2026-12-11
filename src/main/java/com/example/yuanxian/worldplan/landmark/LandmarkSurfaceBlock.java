package com.example.yuanxian.worldplan.landmark;

import com.example.yuanxian.resources.BuiltinResources;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 结构切片中的每一格均拥有雕面对应的实体碰撞。 */
public final class LandmarkSurfaceBlock extends Block {
    private static final VoxelShape[] SHAPES = readShapes();
    public static final IntegerProperty PART = IntegerProperty.create("part", 0, SHAPES.length - 1);

    LandmarkSurfaceBlock(Properties properties) {
        super(properties);
    }

    public static int partCount() {
        return SHAPES.length;
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(PART);
    }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        return SHAPES[state.getValue(PART)];
    }

    private static VoxelShape[] readShapes() {
        String path = "data/yuanxian/capital_landmark/shapes.bin";
        try (var input = Objects.requireNonNull(BuiltinResources.open(path), path)) {
            byte[] data = input.readNBytes(80_001);
            if (data.length < 16 || data.length > 80_000 || data.length % Long.BYTES != 0) {
                throw new IOException("省城地标碰撞数据长度无效");
            }
            VoxelShape[] shapes = new VoxelShape[data.length / Long.BYTES];
            Map<Long, VoxelShape> shared = new HashMap<>();
            try (var reader = new DataInputStream(new ByteArrayInputStream(data))) {
                for (int i = 0; i < shapes.length; i++) {
                    shapes[i] = shared.computeIfAbsent(reader.readLong(), LandmarkSurfaceBlock::quarterShape);
                }
            }
            return shapes;
        } catch (IOException error) {
            throw new UncheckedIOException("无法读取省城地标碰撞", error);
        }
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
