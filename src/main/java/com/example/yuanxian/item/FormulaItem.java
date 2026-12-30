package com.example.yuanxian.item;

import com.example.yuanxian.alchemy.AlchemyRules;
import com.example.yuanxian.alchemy.AlchemyKnowledge;
import com.example.yuanxian.sim.runtime.player.MentorCopies;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/** Read once to permanently learn a recipe; duplicate copies are not consumed. */
public final class FormulaItem extends Item {
    private final String recipeId;

    public FormulaItem(Properties properties, String recipeId) {
        super(properties);
        this.recipeId = recipeId;
    }

    public String recipeId() { return recipeId; }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer server) {
            if (!MentorCopies.canReadRecipe(server, stack)) return InteractionResultHolder.fail(stack);
            if (AlchemyKnowledge.knows(server, recipeId)) {
                player.displayClientMessage(Component.translatable("message.yuanxian.alchemy.formula_known", getDescription()), true);
            } else if (AlchemyKnowledge.learn(server, recipeId)) {
                if (!player.getAbilities().instabuild) stack.shrink(1);
                player.displayClientMessage(Component.translatable("message.yuanxian.alchemy.formula_learned", getDescription()), true);
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        super.appendHoverText(stack, context, lines, flag);
        AlchemyRules.get().recipe(recipeId).ifPresent(recipe -> {
            lines.add(Component.translatable("tooltip.yuanxian.alchemy.formula_learn").withStyle(ChatFormatting.GRAY));
            for (int i=0;i<recipe.ingredients().size();i++) {
                lines.add(BuiltInRegistries.ITEM.get(ResourceLocation.parse(recipe.ingredients().get(i))).getDescription().copy()
                    .append(" ×"+recipe.count(i)).withStyle(ChatFormatting.DARK_GREEN));
            }
            lines.add(Component.literal("炼丹资质 ≥ "+recipe.requiredAptitude()+" · 丹方难度 "+recipe.difficulty()));
            lines.add(Component.literal("最低炉体：" + recipe.furnaceName() + " · 每炉 " + recipe.durationTicks() / 20.0 + " 秒"));
            if (recipe.qualityCap() < 4)
                lines.add(Component.literal("品质上限：").append(com.example.yuanxian.alchemy.PillQuality.name(recipe.qualityCap())));

        });
    }
}
