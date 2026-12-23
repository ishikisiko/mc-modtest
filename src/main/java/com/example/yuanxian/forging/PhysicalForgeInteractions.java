package com.example.yuanxian.forging;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.block.ModBlocks;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** 让潜行时的主手操作到达工位，手持方块时仍按原版规则贴着工位搭建。 */
@EventBusSubscriber(modid=YuanxianMod.MOD_ID)
public final class PhysicalForgeInteractions {
    private PhysicalForgeInteractions() {}
    static boolean requestsDirectUse(boolean sneaking, InteractionHand hand, ItemStack held) {
        return sneaking && hand == InteractionHand.MAIN_HAND && !(held.getItem() instanceof BlockItem);
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void rightClick(PlayerInteractEvent.RightClickBlock event) {
        if (event.isCanceled() || event.getUseBlock() == TriState.FALSE || event.getEntity().isSpectator()) return;
        if (!requestsDirectUse(event.getEntity().isShiftKeyDown(), event.getHand(), event.getItemStack())) return;
        var state = event.getLevel().getBlockState(event.getPos());
        if (state.is(ModBlocks.FORGING_ANVIL.get()) || state.is(ModBlocks.FORGING_TABLE.get())
                || state.getBlock() instanceof FoundryStationBlock
                || state.getBlock() instanceof com.example.yuanxian.industry.MachineBlock)
            event.setUseBlock(TriState.TRUE);
    }
}
