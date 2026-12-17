package com.example.yuanxian.worldplan.landmark;

import com.example.yuanxian.kitchen.FoodTier;
import com.example.yuanxian.kitchen.KitchenContent;
import com.example.yuanxian.kitchen.KitchenFoodItem;
import com.example.yuanxian.kitchen.KitchenRules;
import com.example.yuanxian.kitchen.KitchenRules.Meal;
import com.example.yuanxian.kitchen.KitchenRuntime;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/** 合煨时按菜名排好两份原菜，品阶随各自的菜谱一起保存。 */
final class WarmMealItem extends Item {
    record Portion(Meal meal, int tier) {
        String id() { return meal.id(); }
    }

    WarmMealItem(Properties properties) {
        super(defaultDish(properties));
    }

    private static Properties defaultDish(Properties properties) {
        var meals = KitchenRules.get().meals;
        return properties.stacksTo(16).food(food(meals.get(0),meals.get(1)))
                .component(DataComponents.CUSTOM_DATA, ingredients(new Portion(meals.get(0), 1), new Portion(meals.get(1), 1)));
    }

    static @Nullable Portion meal(ItemStack stack) {
        for (Meal meal : KitchenRules.get().meals) {
            if (stack.is(KitchenContent.item(meal.id()))) return new Portion(meal, FoodTier.get(stack));
        }
        return null;
    }

    private static FoodProperties food(Meal a, Meal b) {
        return new FoodProperties(Math.min(20,a.nutrition()+b.nutrition()), Math.min(20,a.saturation()+b.saturation()),
                true, KitchenRules.get().useSeconds, Optional.of(new ItemStack(Items.BOWL)), List.of());
    }

    private static CustomData ingredients(Portion a, Portion b) {
        if (a.id().compareTo(b.id()) > 0) return ingredients(b, a);
        CompoundTag tag = new CompoundTag();
        tag.putString("first_meal", a.id());
        tag.putInt("first_tier", a.tier());
        tag.putString("second_meal", b.id());
        tag.putInt("second_tier", b.tier());
        return CustomData.of(tag);
    }

    static ItemStack cook(Portion a, Portion b) {
        if (a.id().equals(b.id())) throw new IllegalArgumentException("需要两道不同的灵膳");
        var result = new ItemStack(LandmarkItems.STEW.get());
        result.set(DataComponents.FOOD, food(a.meal(), b.meal()));
        result.set(DataComponents.CUSTOM_DATA, ingredients(a, b));
        return result;
    }

    private static @Nullable Portion portion(CompoundTag tag, String key) {
        int tier = tag.contains(key + "_tier") ? tag.getInt(key + "_tier") : 1;
        if (tier < 1 || tier > FoodTier.MAX) return null;
        String id = tag.getString(key + "_meal");
        for (Meal meal : KitchenRules.get().meals) {
            if (meal.id().equals(id)) return new Portion(meal, tier);
        }
        return null;
    }

    static List<Portion> meals(ItemStack stack) {
        var tag = stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
        var first = portion(tag, "first");
        var second = portion(tag, "second");
        if (first == null || second == null || first.id().equals(second.id())) return List.of();
        return List.of(first, second);
    }

    @Override public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        var pair = meals(stack);
        if (pair.isEmpty()) return stack;
        var result = super.finishUsingItem(stack,level,entity);
        if (entity instanceof ServerPlayer player) {
            KitchenRuntime.rememberMeal(player);
            for (var portion : pair) KitchenFoodItem.serve(player, portion.meal(), portion.tier());
        }
        return result;
    }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        for (var portion : meals(stack)) {
            lines.add(FoodTier.name(portion.tier(), KitchenContent.item(portion.id()).getDescription()));
            lines.add(KitchenFoodItem.effectText(portion.meal(), portion.tier()));
        }
    }
}
