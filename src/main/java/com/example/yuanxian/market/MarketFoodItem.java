package com.example.yuanxian.market;

import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.kitchen.FoodTier;
import com.example.yuanxian.kitchen.KitchenRuntime;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

final class MarketFoodItem extends Item {
    // amount 为攻击点数或百分数，level 为玩家看到的效果等级（从 1 起）。
    record Grade(int nutrition, int seconds, int level, int amount, int qi) {
        Grade {
            if (nutrition < 1 || nutrition > 20 || seconds < 0 || seconds > 3600
                    || level < 0 || level > 2 || amount < 0 || amount > 100 || qi < 0)
                throw new IllegalArgumentException("街市食饮数值无效");
        }
    }

    record Food(String name, String kind, String tint, String effect, List<String> remove, boolean thaw,
                String attribute, String operation, List<Grade> tiers) {
        Food {
            tiers = List.copyOf(tiers);
            remove = List.copyOf(remove);
            if (tiers.size() != FoodTier.MAX) throw new IllegalArgumentException("食饮缺少品阶：" + name);
            if (kind.equals("meal") && (attribute == null || operation == null
                    || tiers.stream().anyMatch(g -> g.amount() == 0 || g.seconds() == 0)))
                throw new IllegalArgumentException("街铺热食缺少属性：" + name);
            if (effect.startsWith("minecraft:") && tiers.stream().anyMatch(g -> g.level() == 0 || g.seconds() == 0))
                throw new IllegalArgumentException("食饮缺少药水效果：" + name);
        }

        boolean meal() { return kind.equals("meal"); }

        FoodProperties properties(Grade grade) {
            var builder = new FoodProperties.Builder().nutrition(grade.nutrition()).saturationModifier(0.3F).alwaysEdible();
            if (meal()) builder.usingConvertsTo(Items.BOWL);
            if (kind.equals("tea")) builder.usingConvertsTo(Items.GLASS_BOTTLE);
            return builder.build();
        }

        MobEffect createEffect() {
            var result = new MobEffect(MobEffectCategory.BENEFICIAL, Integer.parseInt(tint.substring(1), 16)) {
                @Override public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) { return thaw; }
                @Override public boolean applyEffectTick(LivingEntity entity, int amplifier) {
                    entity.setTicksFrozen(0);
                    return true;
                }
            };
            if (meal()) {
                var type = BuiltInRegistries.ATTRIBUTE.getHolderOrThrow(
                        ResourceKey.create(Registries.ATTRIBUTE, ResourceLocation.parse(attribute)));
                var op = AttributeModifier.Operation.valueOf(operation.toUpperCase(Locale.ROOT));
                result.addAttributeModifier(type, ResourceLocation.parse(effect), op, amplifier -> {
                    int amount = tiers.get(FoodTier.fromAmplifier(amplifier) - 1).amount();
                    return op == AttributeModifier.Operation.ADD_VALUE ? amount : amount / 100.0;
                });
            }
            return result;
        }
    }

    private final Food food;
    private final List<FoodProperties> properties;

    MarketFoodItem(Properties properties, Food food) {
        super(properties.stacksTo(16).food(food.properties(food.tiers().getFirst())));
        this.food = food;
        this.properties = food.tiers().stream().map(food::properties).toList();
    }

    @Override public Component getName(ItemStack stack) {
        return FoodTier.name(FoodTier.get(stack), super.getName(stack));
    }

    @Override public FoodProperties getFoodProperties(ItemStack stack, @Nullable LivingEntity eater) {
        return properties.get(FoodTier.get(stack) - 1);
    }

    @Override public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity eater) {
        int tier = FoodTier.get(stack);
        var grade = food.tiers().get(tier - 1);
        ItemStack result = super.finishUsingItem(stack, level, eater);
        if (level.isClientSide()) return result;
        if (eater instanceof ServerPlayer player) {
            if (food.meal()) KitchenRuntime.rememberMeal(player);
            if (grade.qi() > 0) CultivationService.recoverSpiritualPower(player, grade.qi());
        }
        for (String effect : food.remove())
            BuiltInRegistries.MOB_EFFECT.getHolder(ResourceLocation.parse(effect)).ifPresent(eater::removeEffect);
        if (food.thaw()) eater.setTicksFrozen(0);
        if (grade.seconds() > 0) {
            int amplifier = food.meal() ? tier - 1 : Math.max(0, grade.level() - 1);
            var effect = BuiltInRegistries.MOB_EFFECT.getHolder(ResourceLocation.parse(food.effect())).orElseThrow();
            int duration = grade.seconds() * 20;
            if (eater instanceof ServerPlayer player) duration = com.example.yuanxian.tempering.BodyTempering.of(player).digest(duration);
            eater.addEffect(new MobEffectInstance(effect, duration, amplifier));
        }
        return result;
    }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        var grade = food.tiers().get(FoodTier.get(stack) - 1);
        if (food.meal()) {
            lines.add(Component.translatable("tooltip.yuanxian." + ResourceLocation.parse(food.effect()).getPath(),
                    grade.amount(), grade.seconds()));
        } else if (grade.level() > 0) {
            var effect = BuiltInRegistries.MOB_EFFECT.get(ResourceLocation.parse(food.effect()));
            lines.add(Component.translatable("tooltip.yuanxian.market.effect", effect.getDisplayName(),
                    grade.level() == 1 ? "I" : "II", grade.seconds()));
        } else if (food.thaw() || !food.remove().isEmpty()) {
            String key = "tooltip.yuanxian." + ResourceLocation.parse(food.effect()).getPath();
            lines.add(Component.translatable(key));
            if (grade.seconds() > 0) lines.add(Component.translatable(key + ".protection", grade.seconds()));
        }
        if (grade.qi() > 0) lines.add(Component.translatable("tooltip.yuanxian.market.qi", grade.qi()));
    }
}
