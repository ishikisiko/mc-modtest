package com.example.yuanxian.manor;

import java.util.Map;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;

/** 细分建筑共用的碰撞与透明面轮廓，不依赖客户端。 */
public interface ArchitecturalComponent extends ShapeGroup {
    ResourceLocation DROP = ResourceLocation.fromNamespaceAndPath("yuanxian", "architecture");

    ManorCatalog.Profile profile(BlockState state);

    default Item.Properties itemProperties(Item.Properties properties) {
        if (shapeProperty() == null) return properties;
        return properties.component(DataComponents.BLOCK_STATE, new BlockItemStateProperties(Map.of("shape", "0")))
                .component(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(1));
    }

    /** 采集和创造模式选取使用同一件物品，重新放置只改变朝向。 */
    static ItemStack stack(BlockState state) {
        var stack = new ItemStack(state.getBlock());
        if (state.getBlock() instanceof ArchitecturalComponent part && part.shapeProperty() == null) return stack;
        int shape = ShapeGroup.shape(state);
        stack.set(DataComponents.BLOCK_STATE, new BlockItemStateProperties(Map.of("shape", Integer.toString(shape))));
        stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(shape + 1));
        return stack;
    }

    static LootParams.Builder drops(BlockState state, LootParams.Builder params) {
        return params.withDynamicDrop(DROP, output -> output.accept(stack(state)));
    }
}
