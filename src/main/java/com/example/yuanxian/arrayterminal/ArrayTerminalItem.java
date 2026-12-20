package com.example.yuanxian.arrayterminal;

import com.example.yuanxian.qiankun.QiankunCoreBlock;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;

import java.util.List;

public final class ArrayTerminalItem extends Item {
    public ArrayTerminalItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        var level = context.getLevel();
        var pos = context.getClickedPos();
        var state = level.getBlockState(pos);
        if (context.getPlayer() != null && context.getPlayer().isCreative() && FixedAssembly.isCore(state)) {
            if (context.getPlayer() instanceof ServerPlayer server) FixedAssembly.build(server, context.getHand(), pos);
            return InteractionResult.sidedSuccess(level.isClientSide());
        }
        if (state.getBlock() instanceof QiankunCoreBlock) {
            if (level.isClientSide()) return InteractionResult.SUCCESS;
            if (!(context.getPlayer() instanceof ServerPlayer player)) return InteractionResult.FAIL;
            var hand = context.getHand();
            var core = QiankunTerminalMenu.findCore(player, hand, pos);
            if (core == null) return InteractionResult.FAIL;
            if (player.isShiftKeyDown()) {
                QiankunTerminalMark.write(stack, player.serverLevel(), core);
                player.getInventory().setChanged();
                player.inventoryMenu.broadcastChanges();
                player.displayClientMessage(Component.translatable(QiankunTerminalMenu.TEXT + "marked"), true);
                return InteractionResult.CONSUME;
            }
            return QiankunTerminalMenu.open(player, hand, core) ? InteractionResult.CONSUME : InteractionResult.FAIL;
        }
        if (ArrayBlueprint.Family.fromController(state) == null) return InteractionResult.PASS;
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        if (context.getPlayer() instanceof ServerPlayer player && ArrayTerminalMenu.open(player, context.getHand(), pos))
            return InteractionResult.CONSUME;
        return InteractionResult.FAIL;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.yuanxian.array_terminal").withStyle(ChatFormatting.GRAY));
        var mark = QiankunTerminalMark.data(stack);
        if (mark.hasUUID("id")) {
            var pos = BlockPos.of(mark.getLong("root"));
            tooltip.add(Component.translatable(QiankunTerminalMenu.TEXT + "mark_location",
                    pos.getX(), pos.getY(), pos.getZ()).withStyle(ChatFormatting.AQUA));
        }
    }
}
