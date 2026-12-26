package com.example.yuanxian.manor;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;

/** 各城保留的局部雕饰。玩家看见的名称和用料按同一造型索引查询。 */
public abstract class ManorComponentBlock extends RotatingComponentBlock {
    private final ManorCatalog.Bank bank;
    private final MapCodec<ManorComponentBlock> codec;

    private ManorComponentBlock(ManorCatalog.Bank bank, Properties properties) {
        super(properties);
        this.bank = bank;
        this.codec = simpleCodec(p -> create(bank, p));
    }

    public static ManorComponentBlock create(ManorCatalog.Bank bank, Properties properties) {
        var variant = ShapeGroup.property(bank.profiles().size());
        return new ManorComponentBlock(bank, properties) {
            @Override public IntegerProperty shapeProperty() { return variant; }
        };
    }

    @Override protected MapCodec<ManorComponentBlock> codec() { return codec; }

    @Override public ManorCatalog.Profile profile(BlockState state) {
        return bank.profile(ShapeGroup.shape(state));
    }

    public String bankId() { return bank.id(); }

    @Override protected boolean isPathfindable(BlockState state, PathComputationType type) { return false; }
}
