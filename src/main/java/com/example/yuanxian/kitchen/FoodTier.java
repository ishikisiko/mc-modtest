package com.example.yuanxian.kitchen;

import com.example.yuanxian.item.ModDataComponents;
import com.example.yuanxian.item.QualityDisplay;
import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

/** 街铺食饮、砖灶成菜和暖膳的原菜共用同一套阶位。 */
public final class FoodTier {
    public static final int MAX = 5;
    public static final Codec<Integer> CODEC = Codec.intRange(1, MAX);
    public static final StreamCodec<ByteBuf, Integer> STREAM_CODEC =
            ByteBufCodecs.VAR_INT.map(FoodTier::require, FoodTier::require);

    private FoodTier() {}

    public static int require(int tier) {
        if (tier < 1 || tier > MAX) throw new IllegalArgumentException("食饮品阶无效：" + tier);
        return tier;
    }

    public static int get(ItemStack stack) {
        return require(stack.getOrDefault(ModDataComponents.FOOD_TIER.get(), 1));
    }

    public static void apply(ItemStack stack, int tier) {
        // 一阶保留默认堆叠，与物品栏和普通配方直接给出的成品一致。
        if (require(tier) == 1) stack.remove(ModDataComponents.FOOD_TIER.get());
        else stack.set(ModDataComponents.FOOD_TIER.get(), tier);
    }

    public static int fromAmplifier(int amplifier) {
        return Math.clamp(amplifier, 0, MAX - 1) + 1;
    }

    public static Component label(int tier) {
        return Component.translatable("gui.yuanxian.kitchen.tier." + require(tier));
    }

    public static Component name(int tier, Component dish) {
        return label(tier).copy().append("·").append(dish).withColor(QualityDisplay.color(tier - 1));
    }
}
