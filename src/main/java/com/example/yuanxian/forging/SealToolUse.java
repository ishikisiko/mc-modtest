package com.example.yuanxian.forging;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.block.SpiritCropBlock;
import com.example.yuanxian.enchanting.SealRune;
import com.example.yuanxian.enchanting.SealTreasury;
import com.example.yuanxian.qiankun.QiankunContent;
import com.example.yuanxian.qiankun.QiankunCoreEntity;
import java.util.Comparator;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.event.entity.player.UseItemOnBlockEvent;

@EventBusSubscriber(modid = YuanxianMod.MOD_ID)
public final class SealToolUse {
    private SealToolUse() {}

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void use(UseItemOnBlockEvent event) {
        if (event.getUsePhase() != UseItemOnBlockEvent.UsePhase.ITEM_BEFORE_BLOCK
                || event.getHand() != InteractionHand.MAIN_HAND) return;
        var player = event.getPlayer();
        if (player == null || !player.isAlive() || player.isSpectator() || !player.isShiftKeyDown()
                || !player.getAbilities().mayBuild) return;
        var tool = event.getItemStack();
        var pos = event.getPos();
        var state = event.getLevel().getBlockState(pos);
        boolean bind = state.is(QiankunContent.CORE.get()) && SealRune.GUIKU.level(tool) > 0;
        boolean grow = state.getBlock() instanceof SpiritCropBlock crop && !crop.isMaxAge(state) && SealRune.CUISHU.level(tool) > 0;
        if (!bind && !grow) return;
        if (player instanceof ServerPlayer server) {
            if (!WorkshopToolWork.accessible(server, pos) || tool != server.getMainHandItem()) return;
            if (bind && server.level().getBlockEntity(pos) instanceof QiankunCoreEntity core) SealTreasury.bind(server, tool, core);
            if (grow) catalyze(server, pos, tool);
        }
        event.cancelWithResult(ItemInteractionResult.sidedSuccess(event.getLevel().isClientSide()));
    }

    static int catalyze(ServerPlayer player, BlockPos center, ItemStack tool) {
        if (!tool.isDamageableItem()) return 0;
        var level = player.serverLevel();
        int cost = SealRune.growthDurability();
        int payable = (tool.getMaxDamage() - tool.getDamageValue()) / cost;
        int maximum = Math.min(payable, SealRune.CUISHU.integer(tool));
        if (maximum <= 0) return 0;

        int radius = SealRune.growthRadius();
        var area = BlockPos.betweenClosedStream(center.offset(-radius, 0, -radius), center.offset(radius, 0, radius))
                .map(BlockPos::immutable).sorted(Comparator.comparingDouble(center::distSqr)).toList();
        int modified = 0;
        for (BlockPos pos : area) {
            if (modified == maximum) break;
            if (!WorkshopToolWork.accessible(player, pos)) continue;
            var state = level.getBlockState(pos);
            if (!(state.getBlock() instanceof SpiritCropBlock crop) || crop.isMaxAge(state)
                    || !crop.isValidBonemealTarget(level, pos, state) || !CommonHooks.canCropGrow(level, pos, state, true)) continue;
            if (level.setBlock(pos, crop.getStateForAge(crop.getAge(state) + 1), 2)) {
                modified++;
                CommonHooks.fireCropGrowPost(level, pos, state);
                level.levelEvent(1505, pos, 0);
            }
        }
        if (modified == 0) return 0;
        // Pay the actual durability for the successful growths, independently of Unbreaking.
        int worn = tool.getDamageValue() + modified * cost;
        CriteriaTriggers.ITEM_DURABILITY_CHANGED.trigger(player, tool, worn);
        tool.setDamageValue(worn);
        if (worn >= tool.getMaxDamage()) {
            var item = tool.getItem();
            tool.shrink(1);
            player.onEquippedItemBroken(item, EquipmentSlot.MAINHAND);
        }
        player.getInventory().setChanged();
        return modified;
    }
}
