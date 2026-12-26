package com.example.yuanxian.manor;

import java.util.Map;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import org.jetbrains.annotations.Nullable;

/** 细分建筑共用的碰撞与透明面轮廓，不依赖客户端。 */
public interface ArchitecturalComponent {
    ResourceLocation DROP = ResourceLocation.fromNamespaceAndPath("yuanxian", "architecture");

    ManorCatalog.Profile profile(BlockState state);

    /** 单款物件不需要造型属性。定向拼件和固定朝向的宗门雕件仍共用同一套取值规则。 */
    default @Nullable IntegerProperty shapeProperty() {
        return ManorComponentBlock.SHAPE;
    }

    static int shape(BlockState state) {
        var property = state.getBlock() instanceof ArchitecturalComponent part
                ? part.shapeProperty() : ManorComponentBlock.SHAPE;
        return property == null ? 0 : state.getValue(property);
    }

    /** 采集和创造模式选取使用同一件物品，重新放置只改变朝向。 */
    static ItemStack stack(BlockState state) {
        var stack = new ItemStack(state.getBlock());
        if (state.getBlock() instanceof ArchitecturalComponent part && part.shapeProperty() == null) return stack;
        int shape = shape(state);
        stack.set(DataComponents.BLOCK_STATE, new BlockItemStateProperties(Map.of("shape", Integer.toString(shape))));
        stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(shape + 1));
        return stack;
    }

    static LootParams.Builder drops(BlockState state, LootParams.Builder params) {
        return params.withDynamicDrop(DROP, output -> output.accept(stack(state)));
    }
}
