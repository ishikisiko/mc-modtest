package com.example.yuanxian.cultivation.meditation;

import com.example.yuanxian.alchemy.AlchemyRules;
import com.example.yuanxian.alchemy.PillQuality;
import com.example.yuanxian.item.QualityDisplay;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

public final class StageBreakthroughPillItem extends Item {
    private record DoseUse(AdvancementContext advancement, ResourceKey<Level> dimension, ItemStack pill) {}

    private final Map<ServerPlayer, DoseUse> doses = new WeakHashMap<>();

    public StageBreakthroughPillItem(Properties properties) {
        super(properties.stacksTo(16));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer server) {
            var context = MeditationManager.checkStagePill(server, stack);
            if (context.isEmpty()) return InteractionResultHolder.fail(stack);
            doses.put(server, new DoseUse(context.orElseThrow(), level.dimension(), stack.copyWithCount(1)));
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return AlchemyRules.get().useTicks();
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.EAT;
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeLeft) {
        if (entity instanceof ServerPlayer server) doses.remove(server);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (!(entity instanceof ServerPlayer server)) return stack;
        var dose = doses.remove(server);
        if (dose == null || stack.isEmpty()) return stack;
        if (!level.dimension().equals(dose.dimension()) || !ItemStack.isSameItemSameComponents(dose.pill(), stack)) {
            server.displayClientMessage(Component.translatable("message.yuanxian.alchemy.stage_pill_changed"), true);
            return stack;
        }
        // The eligibility check treats any ongoing item use as busy.
        server.stopUsingItem();
        MeditationManager.finishStagePill(server, stack, dose.advancement());
        return stack;
    }

    @Override
    public Component getName(ItemStack stack) {
        int quality = PillQuality.get(stack);
        return Component.translatable("item.yuanxian.alchemy.quality_name", PillQuality.name(quality),
                super.getName(stack)).withColor(QualityDisplay.color(quality));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable(getDescriptionId() + ".stages"));
        lines.add(Component.translatable("tooltip.yuanxian.alchemy.stage_pill_use"));
        lines.add(Component.translatable("tooltip.yuanxian.alchemy.stage_pill_quality", PillQuality.name(PillQuality.get(stack))));
    }
}
