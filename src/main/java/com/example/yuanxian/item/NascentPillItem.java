package com.example.yuanxian.item;

import com.example.yuanxian.alchemy.AlchemyRules;
import com.example.yuanxian.alchemy.PillQuality;
import com.example.yuanxian.cultivation.nascent.NascentRules;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

public final class NascentPillItem extends Item {
    public NascentPillItem(Properties properties) { super(properties.stacksTo(16)); }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer server) {
            server.displayClientMessage(Component.literal("主手持凝婴丹，按 ")
                    .append(Component.keybind("key.yuanxian.open_cultivation_profile"))
                    .append("，在「自身 → 突破」中选择下品结婴。"), true);
        }
        return InteractionResultHolder.fail(player.getItemInHand(hand));
    }

    @Override
    public Component getName(ItemStack stack) {
        int quality = PillQuality.get(stack);
        return PillQuality.name(quality).copy().append(super.getName(stack)).withColor(QualityDisplay.color(quality));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.literal("金丹后期圆满后，主手持丹，按 ")
                .append(Component.keybind("key.yuanxian.open_cultivation_profile"))
                .append("，在「自身 → 突破」中选择下品结婴。"));
        lines.add(Component.literal("护住神魂，静坐 " + NascentRules.get().pillTicks(PillQuality.get(stack)) / 20
                + " 秒可结下品元婴。"));
        lines.add(Component.literal("开始结婴时消耗一枚。中断后损失四分之一稳定度。"));
        lines.add(Component.translatable("tooltip.yuanxian.alchemy.interval", AlchemyRules.get().cooldownTicks() / 20));
    }
}
