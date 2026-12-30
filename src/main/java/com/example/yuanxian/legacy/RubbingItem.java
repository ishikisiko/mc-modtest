package com.example.yuanxian.legacy;

import com.example.yuanxian.item.TechniqueManualItem;
import com.example.yuanxian.sim.runtime.player.MentorCopies;
import com.example.yuanxian.talisman.TalismanContent;
import com.example.yuanxian.talisman.TalismanDeskBlock;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;

/** 碑文拓本。拿着它右键制符案，用素符纸和朱砂灵墨誊写成对应的秘籍。 */
public final class RubbingItem extends Item {
    public static final int PAPER = 3, INK = 1;

    public RubbingItem(Properties properties) { super(properties); }

    /** 能誊写成这本秘籍的拓本，没有就返回 null。 */
    public static Item of(ResourceLocation technique) {
        return switch (technique.toString()) {
            case "yuanxian:huifeng_yujian_jue" -> LegacyContent.item("sword_rubbing");
            case "yuanxian:zhenyue_jue" -> LegacyContent.item("mountain_rubbing");
            default -> null;
        };
    }

    private static ResourceLocation technique(ItemStack rubbing) {
        return ResourceLocation.parse(BuiltInRegistries.ITEM.getKey(rubbing.getItem()).getPath().equals("sword_rubbing")
                ? "yuanxian:huifeng_yujian_jue" : "yuanxian:zhenyue_jue");
    }

    // 制符案自己会打开界面，誊写要抢在方块之前处理。
    @Override public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        var level = context.getLevel();
        if (context.getHand() != InteractionHand.MAIN_HAND
                || !(level.getBlockState(context.getClickedPos()).getBlock() instanceof TalismanDeskBlock)) return InteractionResult.PASS;
        if (!(context.getPlayer() instanceof ServerPlayer player)) return InteractionResult.sidedSuccess(level.isClientSide());
        boolean free = player.getAbilities().instabuild;
        var inventory = player.getInventory();
        if (!free && (blankPaper(inventory) < PAPER || inventory.countItem(TalismanContent.INK.get()) < INK)) {
            player.displayClientMessage(Component.translatable("legacy.yuanxian.transcribe_materials", PAPER, INK), true);
            return InteractionResult.FAIL;
        }
        var manual = TechniqueManualItem.manualFor(player.registryAccess(), technique(stack));
        if (manual.isEmpty()) return InteractionResult.FAIL;
        if (!free) {
            take(inventory, TalismanContent.PAPER.get(), PAPER);
            take(inventory, TalismanContent.INK.get(), INK);
            stack.shrink(1);
        }
        player.displayClientMessage(Component.translatable("legacy.yuanxian.transcribed", manual.getHoverName()), true);
        level.playSound(null, context.getClickedPos(), SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, SoundSource.BLOCKS, 1, 1);
        if (!inventory.add(manual)) player.drop(manual, false);
        return InteractionResult.CONSUME;
    }

    private static int blankPaper(Inventory inventory) {
        int count = 0;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            var stack = inventory.getItem(slot);
            if (stack.is(TalismanContent.PAPER.get()) && !MentorCopies.bound(stack)) count += stack.getCount();
        }
        return count;
    }

    private static void take(Inventory inventory, Item item, int count) {
        inventory.clearOrCountMatchingItems(held -> held.is(item) && !MentorCopies.bound(held),
                count, inventory.player.inventoryMenu.getCraftSlots());
    }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        super.appendHoverText(stack, context, lines, flag);
        lines.add(Component.translatable("legacy.yuanxian.rubbing_use", PAPER, INK));
    }
}
