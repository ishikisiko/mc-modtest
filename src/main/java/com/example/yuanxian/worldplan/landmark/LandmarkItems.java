package com.example.yuanxian.worldplan.landmark;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.block.SpiritCropBlock;
import com.example.yuanxian.cultivation.CultivationService;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class LandmarkItems {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(YuanxianMod.MOD_ID);
    static final DeferredItem<Item> DEW = ITEMS.registerItem("heavenly_dew", Dew::new);
    static final DeferredItem<Item> TIDE = ITEMS.registerItem("tide_spirit_water", TideWater::new);
    static final DeferredItem<WarmMealItem> STEW = ITEMS.registerItem("double_warm_meal", WarmMealItem::new);

    private LandmarkItems() {}

    static void register(IEventBus bus) {
        ITEMS.register(bus);
        LandmarkProgress.register(bus);
    }

    public static void creative(CreativeModeTab.Output output) {
        output.accept(DEW.get());
        output.accept(TIDE.get());
        output.accept(STEW.get());
    }

    private static ItemStack returnBottle(Player player, ItemStack stack) {
        return player.getAbilities().instabuild ? stack :
                ItemUtils.createFilledResult(stack,player,new ItemStack(Items.GLASS_BOTTLE));
    }

    private static final class Dew extends Item {
        Dew(Properties properties) { super(properties.stacksTo(16)); }

        @Override public InteractionResult useOn(UseOnContext context) {
            var world = context.getLevel();
            var pos = context.getClickedPos();
            var state = world.getBlockState(pos);
            var player = context.getPlayer();
            if (!(state.getBlock() instanceof SpiritCropBlock crop) || player == null) return InteractionResult.PASS;
            if (crop.isMaxAge(state)) {
                if (!world.isClientSide()) player.displayClientMessage(Component.literal("这株灵植已经成熟。"),true);
                return InteractionResult.FAIL;
            }
            if (player.isSpectator() || !world.mayInteract(player,pos)
                    || !player.mayUseItemAt(pos,context.getClickedFace(),context.getItemInHand())
                    || !crop.isValidBonemealTarget(world,pos,state)) return InteractionResult.FAIL;
            if (!world.isClientSide()) {
                if (!world.setBlock(pos,crop.getStateForAge(crop.getAge(state)+1),Block.UPDATE_CLIENTS))
                    return InteractionResult.FAIL;
                player.setItemInHand(context.getHand(),returnBottle(player,context.getItemInHand()));
            }
            return InteractionResult.sidedSuccess(world.isClientSide());
        }

        @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            lines.add(Component.literal("浇在未成熟的灵植上，使它生长一个阶段。").withStyle(ChatFormatting.GREEN));
        }
    }

    private static final class TideWater extends Item {
        TideWater(Properties properties) { super(properties.stacksTo(16)); }

        @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            var stack = player.getItemInHand(hand);
            if (player instanceof ServerPlayer server && !canRecover(server)) return InteractionResultHolder.fail(stack);
            player.startUsingItem(hand);
            return InteractionResultHolder.consume(stack);
        }

        private boolean canRecover(ServerPlayer player) {
            if (player.isSpectator() || !player.isAlive()) return false;
            var profile = CultivationService.getProfile(player);
            if (profile.awakened() && profile.currentSpiritualPower() < CultivationService.spiritualPowerCap(player)) return true;
            player.displayClientMessage(Component.literal(profile.awakened() ? "灵力已满。" : "先觉醒灵根才能恢复灵力。"),true);
            return false;
        }

        @Override public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.DRINK; }

        @Override public int getUseDuration(ItemStack stack, LivingEntity entity) {
            return LandmarkRules.INSTANCE.drinkTicks;
        }

        @Override public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
            if (stack.isEmpty() || !(entity instanceof ServerPlayer player) || !canRecover(player)) return stack;
            long amount = LandmarkRules.INSTANCE.recovery(CultivationService.spiritualPowerCap(player));
            if (!CultivationService.recoverSpiritualPower(player,amount).success()) return stack;
            return returnBottle(player,stack);
        }

        @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            lines.add(Component.literal("饮用后恢复灵力上限的 " + LandmarkRules.INSTANCE.recoveryPercent
                    + "%，回灵丹冷却时也能喝。").withStyle(ChatFormatting.AQUA));
        }
    }
}
