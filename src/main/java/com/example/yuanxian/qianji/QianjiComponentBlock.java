package com.example.yuanxian.qianji;

import com.example.yuanxian.manor.ManorCatalog;
import com.example.yuanxian.manor.RotatingComponentBlock;
import com.example.yuanxian.manor.ShapeGroup;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public abstract class QianjiComponentBlock extends RotatingComponentBlock {
    private final QianjiCatalog.Bank bank;

    protected QianjiComponentBlock(QianjiCatalog.Bank bank, Properties properties) {
        super(properties);
        this.bank = bank;
    }

    public static QianjiComponentBlock create(QianjiCatalog.Bank bank, Properties properties) {
        var variant = ShapeGroup.property(bank.profiles().size());
        return new QianjiComponentBlock(bank, properties) {
            private final MapCodec<QianjiComponentBlock> codec = simpleCodec(p -> create(bank, p));
            @Override protected MapCodec<QianjiComponentBlock> codec() { return codec; }
            @Override public IntegerProperty shapeProperty() { return variant; }
        };
    }

    @Override public ManorCatalog.Profile profile(BlockState state) {
        return bank.profile(ShapeGroup.shape(state));
    }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        int index = ShapeGroup.shape(state);
        var books = bank.bookcases().get(index);
        var facing = state.getValue(FACING);
        return books == null ? bank.profile(index).outline().shape(facing) : books.shape(facing, pos);
    }
}
