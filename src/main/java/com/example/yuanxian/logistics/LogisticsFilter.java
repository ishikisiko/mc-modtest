package com.example.yuanxian.logistics;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;

public final class LogisticsFilter {
    private static final String KEY = "YuanxianLogisticsTag";

    private LogisticsFilter() {}

    static ItemStack tagStack(ResourceLocation id) {
        var stack = new ItemStack(Items.PAPER);
        var data = new CompoundTag();
        data.putString(KEY, id.toString());
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("#" + id));
        return stack;
    }

    public static boolean matches(ItemStack rule, ItemStack candidate) {
        if (rule.isEmpty()) return false;
        if (rule.is(Items.PAPER)) {
            var data = rule.get(DataComponents.CUSTOM_DATA);
            if (data != null && data.contains(KEY)) {
                var id = ResourceLocation.tryParse(data.copyTag().getString(KEY));
                return id != null && candidate.is(TagKey.create(Registries.ITEM, id));
            }
        }
        return candidate.is(rule.getItem());
    }
}
