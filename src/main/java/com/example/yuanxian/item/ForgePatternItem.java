package com.example.yuanxian.item;

import com.example.yuanxian.forging.ForgingRules;
import com.example.yuanxian.forging.ForgingKnowledge;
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

import java.util.ArrayList;
import java.util.List;

/** Read once to permanently learn a recipe; duplicate copies are not consumed. */
public final class ForgePatternItem extends Item {
    private final String recipeId;

    public ForgePatternItem(Properties properties, String recipeId) {
        super(properties);
        this.recipeId = recipeId;
    }

    public String recipeId() { return recipeId; }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer server) {
            if (!MentorCopies.canReadRecipe(server, stack)) return InteractionResultHolder.fail(stack);
            boolean learned = ForgingKnowledge.learn(server, recipeId);
            if (learned && !player.getAbilities().instabuild) stack.shrink(1);
            player.displayClientMessage(Component.translatable("message.yuanxian.forging." +
                    (learned ? "formula_learned" : "formula_known"), getDescription()), true);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        super.appendHoverText(stack, context, lines, flag);
        ForgingRules.get().recipe(recipeId).ifPresent(recipe -> {
            lines.add(Component.translatable("tooltip.yuanxian.forging.pattern_learn").withStyle(ChatFormatting.GRAY));
            lines.addAll(costHints(recipeId));
        });
    }

    /** Same material components used by the real item tooltip; no registry item is allocated. */
    public static List<Component> costHints(String recipeId) {
        List<Component> lines = new ArrayList<>();
        ForgingRules.get().recipe(recipeId).ifPresent(recipe -> recipe.costs().keySet().forEach(ingredient ->
                lines.add(Component.translatable("tooltip.yuanxian.alchemy.ingredient",
                        com.example.yuanxian.forging.ForgingIngredients.description(ingredient))
                        .withStyle(ChatFormatting.DARK_GREEN))));
        return List.copyOf(lines);
    }
}
