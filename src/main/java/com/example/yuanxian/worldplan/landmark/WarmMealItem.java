package com.example.yuanxian.worldplan.landmark;

import com.example.yuanxian.kitchen.KitchenContent;
import com.example.yuanxian.kitchen.KitchenRules;
import com.example.yuanxian.kitchen.KitchenRules.Meal;
import com.example.yuanxian.kitchen.KitchenRuntime;
import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/** 成品只记原菜谱标识。时长和效果仍从厨房读取，不接受任意药水效果列表。 */
final class WarmMealItem extends Item {
    WarmMealItem(Properties properties) {
        super(defaultDish(properties));
    }

    private static Properties defaultDish(Properties properties) {
        var meals = KitchenRules.get().meals;
        return properties.stacksTo(16).food(food(meals.get(0),meals.get(1)))
                .component(DataComponents.CUSTOM_DATA, ingredients(meals.get(0),meals.get(1)));
    }

    static @Nullable Meal meal(ItemStack stack) {
        for (Meal meal : KitchenRules.get().meals) {
            if (stack.is(KitchenContent.item(meal.id()))) return meal;
        }
        return null;
    }

    private static FoodProperties food(Meal a, Meal b) {
        return new FoodProperties(Math.min(20,a.nutrition()+b.nutrition()), Math.min(20,a.saturation()+b.saturation()),
                true, KitchenRules.get().useSeconds, Optional.of(new ItemStack(Items.BOWL)), List.of());
    }

    private static CustomData ingredients(Meal a, Meal b) {
        CompoundTag tag = new CompoundTag();
        tag.putString("first_meal",a.id());
        tag.putString("second_meal",b.id());
        return CustomData.of(tag);
    }

    static ItemStack cook(Meal a, Meal b) {
        if (a.id().equals(b.id())) throw new IllegalArgumentException("需要两道不同的灵膳");
        var result = new ItemStack(LandmarkItems.STEW.get());
        result.set(DataComponents.FOOD,food(a,b));
        result.set(DataComponents.CUSTOM_DATA,a.id().compareTo(b.id()) < 0 ? ingredients(a,b) : ingredients(b,a));
        return result;
    }

    static List<Meal> meals(ItemStack stack) {
        var tag = stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
        String first = tag.getString("first_meal"), second = tag.getString("second_meal");
        if (first.equals(second)) return List.of();
        var meals = KitchenRules.get().meals.stream()
                .filter(meal -> meal.id().equals(first) || meal.id().equals(second)).toList();
        return meals.size() == 2 ? meals : List.of();
    }

    @Override public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        var pair = meals(stack);
        if (pair.isEmpty()) return stack;
        var result = super.finishUsingItem(stack,level,entity);
        if (entity instanceof ServerPlayer player) {
            KitchenRuntime.rememberMeal(player);
            for (Meal meal : pair)
                player.addEffect(new MobEffectInstance(KitchenContent.effect(meal.id()), KitchenRules.get().duration));
        }
        return result;
    }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        for (Meal meal : meals(stack)) {
            lines.add(KitchenContent.item(meal.id()).getDescription().copy().withStyle(ChatFormatting.GOLD));
            lines.add(Component.translatable("tooltip.yuanxian."+meal.id(),meal.percent(),KitchenRules.get().duration/1200)
                    .withStyle(ChatFormatting.DARK_GREEN));
        }
    }
}
