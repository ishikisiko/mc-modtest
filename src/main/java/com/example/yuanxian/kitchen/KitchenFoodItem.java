package com.example.yuanxian.kitchen;

import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

public final class KitchenFoodItem extends Item {
    private final String mealId;

    public KitchenFoodItem(KitchenRules.Meal meal, Properties properties) {
        super(properties.stacksTo(16).food(new FoodProperties(meal.nutrition(), meal.saturation(), true,
                KitchenRules.bundled().useSeconds,
                meal.recipe().servedInBowl() ? Optional.of(new ItemStack(Items.BOWL)) : Optional.empty(), List.of())));
        this.mealId = meal.id();
    }

    @Override
    public Component getName(ItemStack stack) {
        return FoodTier.name(FoodTier.get(stack), super.getName(stack));
    }

    public static void serve(ServerPlayer player, KitchenRules.Meal meal, int tier) {
        player.addEffect(new MobEffectInstance(KitchenContent.effect(meal.id()),
                KitchenRules.get().heat(tier).duration(), tier - 1));
    }

    public static Component effectText(KitchenRules.Meal meal, int tier) {
        return Component.translatable("tooltip.yuanxian." + meal.id(), meal.percent(tier),
                KitchenRules.get().heat(tier).duration() / 1200).withStyle(ChatFormatting.DARK_GREEN);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        int tier = FoodTier.get(stack);
        ItemStack result = super.finishUsingItem(stack, level, entity);
        if (entity instanceof ServerPlayer player) {
            KitchenRuntime.rememberMeal(player);
            serve(player, KitchenRules.get().mealById.get(mealId), tier);
        }
        return result;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        var meal = KitchenRules.get().mealById.get(mealId);
        lines.add(Component.translatable("tooltip.yuanxian.kitchen.food", meal.nutrition(), meal.saturation()).withStyle(ChatFormatting.GRAY));
        lines.add(effectText(meal, FoodTier.get(stack)));
    }
}
