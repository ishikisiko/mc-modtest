package com.example.yuanxian.exploration.treasure;

import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.data.TechniqueDefinition;
import com.example.yuanxian.item.ModDataComponents;
import com.example.yuanxian.item.ModItems;
import com.example.yuanxian.item.TechniqueManualItem;
import com.example.yuanxian.journey.JourneyTriggers;
import com.example.yuanxian.journey.MilestoneTrigger;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

public final class TechniqueFragmentItem extends Item {
    public TechniqueFragmentItem(Properties properties) { super(properties); }

    public static boolean eligible(ResourceLocation id, TechniqueDefinition definition) {
        return !com.example.yuanxian.combat.definition.BasicCombat.manual(id) && TechniqueManualItem.hasManual(id, definition) && (definition.grade() == 3 || definition.grade() == 4);
    }

    public static ItemStack of(ResourceLocation id) {
        var stack = new ItemStack(ModItems.TECHNIQUE_FRAGMENT.get());
        stack.set(ModDataComponents.TECHNIQUE.get(), id);
        return stack;
    }

    @Override public Component getName(ItemStack stack) {
        var id = stack.get(ModDataComponents.TECHNIQUE.get());
        return id == null ? super.getName(stack) : Component.translatable("item.yuanxian.technique_fragment.named",
                Component.translatable(id.toLanguageKey("cultivation.technique")));
    }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        var id = stack.get(ModDataComponents.TECHNIQUE.get());
        if (context.level() != null && id != null) {
            ModCultivationRegistries.technique(context.level().registryAccess(), id).ifPresent(d -> {
                lines.add(Component.translatable("screen.yuanxian.cultivation.grade_name." + d.grade())
                        .withStyle(d.grade() == 4 ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.GOLD));
                d.requirements().minimumRealm().ifPresent(realm -> lines.add(Component.translatable(realm.toLanguageKey("cultivation.realm"))));
            });
        }
        lines.add(Component.translatable("item.yuanxian.technique_fragment.use", TreasureRules.INSTANCE.fragments()).withStyle(ChatFormatting.GRAY));
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer owner && !owner.isSpectator()) {
            var id = stack.get(ModDataComponents.TECHNIQUE.get());
            if (id == null || !eligible(id, ModCultivationRegistries.technique(level.registryAccess(), id).orElse(null)))
                return InteractionResultHolder.fail(stack);
            int needed = TreasureRules.INSTANCE.fragments();
            if (stack.getCount() < needed) {
                owner.displayClientMessage(Component.translatable("item.yuanxian.technique_fragment.missing", needed - stack.getCount()), true);
                return InteractionResultHolder.fail(stack);
            }
            ItemStack book = TechniqueManualItem.manualFor(level.registryAccess(), id);
            if (book.isEmpty()) return InteractionResultHolder.fail(stack);
            stack.shrink(needed);
            if (stack.isEmpty()) owner.setItemInHand(hand, book);
            else if (!owner.getInventory().add(book)) owner.drop(book, false);
            JourneyTriggers.milestone(owner, MilestoneTrigger.Event.MANUAL_ASSEMBLED);
        }
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }
}
