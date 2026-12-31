package com.example.yuanxian.talisman;

import com.example.yuanxian.housing.DongtianTravel;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

public final class DongtianTalismanItem extends Item {
    DongtianTalismanItem(Properties properties) { super(properties); }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> out, TooltipFlag flag) {
        out.add(Component.literal("右键回到自己的洞天，到达后消耗一张"));
        out.add(Component.literal("右键洞天管家可选房或免费返回出发地，也可用岛上传送石碑往返"));
    }

    @Override public InteractionResult useOn(UseOnContext context) {
        if (context.getPlayer() == null) return InteractionResult.PASS;
        return use(context.getLevel(), context.getPlayer(), context.getHand()).getResult();
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (level.isClientSide()) return InteractionResultHolder.success(stack);
        return player instanceof ServerPlayer p && DongtianTravel.enter(p, hand)
                ? InteractionResultHolder.consume(stack) : InteractionResultHolder.fail(stack);
    }
}
