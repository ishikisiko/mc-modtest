package com.example.yuanxian.manor;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import org.jetbrains.annotations.Nullable;

/** 同组方块只声明实际使用的造型。单款没有 shape，默认取第零款。 */
public interface ShapeGroup {
    IntegerProperty FULL_GROUP = IntegerProperty.create("shape", 0, 31);

    static @Nullable IntegerProperty property(int count) {
        if (count < 1 || count > 32) throw new IllegalArgumentException("建筑造型数越界：" + count);
        return switch (count) {
            case 1 -> null;
            case 32 -> FULL_GROUP;
            default -> IntegerProperty.create("shape", 0, count - 1);
        };
    }

    @Nullable IntegerProperty shapeProperty();

    static int shape(BlockState state) {
        var key = ((ShapeGroup) state.getBlock()).shapeProperty();
        return key == null ? 0 : state.getValue(key);
    }
}
