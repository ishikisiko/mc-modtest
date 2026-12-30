package com.example.yuanxian.item;

import com.example.yuanxian.alchemy.*;
import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.cultivation.meditation.*;
import com.example.yuanxian.cultivation.tribulation.TribulationManager;
import com.example.yuanxian.cultivation.tribulation.TribulationPillRules;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;

/** Consumes one dose only after the server has accepted a breakthrough or a better foundation. */
public final class FoundationPillItem extends Item {
    private record Dose(InteractionHand hand, int slot, ResourceKey<Level> dimension, ItemStack pill, boolean crush) {
        boolean matches(ServerPlayer player, ItemStack stack, boolean crushing) {
            return crush == crushing && dimension.equals(player.level().dimension()) && hand == player.getUsedItemHand()
                    && (hand != InteractionHand.MAIN_HAND || slot == player.getInventory().selected)
                    && player.getItemInHand(hand) == stack && ItemStack.isSameItemSameComponents(pill, stack);
        }
    }
    private final Map<ServerPlayer, Dose> pending = new WeakHashMap<>();
    private final boolean repair;
    public FoundationPillItem(Properties props,boolean repair){super(props.stacksTo(16));this.repair=repair;}
    private String medicineId(){return repair?"buji":"zhuji";}
    public boolean allows(int q){return q>=1&&q<=4;}
    private String rejection(ServerPlayer player,int q){
        if(!allows(q))return "此丹品质不适用";
        if(!player.isAlive()||player.isSpectator()||!CultivationService.getProfile(player).awakened())return "需存活并已觉醒灵根";
        if(MeditationManager.active(player))return "请先结束当前修炼或突破";
        var state=MedicineRuntime.state(player,medicineId());
        if(state.cooldownTicks()>0||state.effectTicks()>0)return "尚未达到下次服药时间";
        var p=CultivationService.getProfile(player);var rules=FoundationRules.get();
        if(repair)return rules.canRepair(p,q)?null:"需已筑基，且补基丹品质高于当前根基；无境界上限";
        if (com.example.yuanxian.cultivation.CultivationRecovery.canRestore(player.registryAccess(), p))
            return "打坐补满修为即可恢复原境界。";
        return rules.source(p)?null:"筑基丹仅用于炼气九层突破筑基";
    }
    private boolean crushing(LivingEntity entity) {
        return !repair && entity != null && entity.isShiftKeyDown();
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer server) {
            if (server.isUsingItem()) return InteractionResultHolder.fail(stack);
            String why = rejection(server, PillQuality.get(stack));
            if (why != null) {
                server.displayClientMessage(Component.literal(why), true);
                return InteractionResultHolder.fail(stack);
            }
            boolean crush = crushing(server);
            if (crush && !TribulationManager.checkHeaven(server, stack)) return InteractionResultHolder.fail(stack);
            pending.put(server, new Dose(hand, server.getInventory().selected, level.dimension(), stack.copyWithCount(1), crush));
        }
        player.startUsingItem(hand);
        if (player instanceof ServerPlayer server && !server.isUsingItem()) {
            pending.remove(server);
            return InteractionResultHolder.fail(stack);
        }
        return InteractionResultHolder.consume(stack);
    }

    @Override public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return crushing(entity) ? TribulationPillRules.get().chargeTicks() : AlchemyRules.get().useTicks();
    }

    public static void tickUse(LivingEntityUseItemEvent.Tick event) {
        if (!(event.getEntity() instanceof ServerPlayer player)
                || !(event.getItem().getItem() instanceof FoundationPillItem item)) return;
        var dose = item.pending.get(player);
        if (dose != null && dose.matches(player, event.getItem(), item.crushing(player))) return;
        if (dose != null) {
            item.pending.remove(player);
            player.displayClientMessage(Component.literal("已取消用丹，请松开右键后重试。"), true);
        }
        // 原版在本回调后递减并在归零时完成使用。等到松键再退出，避免仍按住右键时自动发起另一种用法。
        event.setDuration(2);
    }

    @Override public void onStopUsing(ItemStack stack, LivingEntity entity, int count) {
        if (entity instanceof ServerPlayer player) pending.remove(player);
    }
    @Override public UseAnim getUseAnimation(ItemStack stack){return UseAnim.EAT;}
    @Override public ItemStack finishUsingItem(ItemStack stack,Level level,LivingEntity entity){
        if (!(entity instanceof ServerPlayer p)) return stack;
        var dose = pending.remove(p);
        if (dose == null || stack.isEmpty() || p.getUseItemRemainingTicks() != 0 || !dose.matches(p, stack, crushing(p))) return stack;
        int q=PillQuality.get(stack);String why=rejection(p,q);
        if(why!=null){p.displayClientMessage(Component.literal(why),true);return stack;}
        if (dose.crush()) {
            if (TribulationManager.finishHeaven(p, stack)) MedicineRuntime.beginCooldown(p, medicineId());
            return stack;
        }
        p.stopUsingItem();
        boolean accepted;
        if(repair){accepted=CultivationService.replaceProfile(p,CultivationService.getProfile(p).withFoundationQuality(FoundationRules.get().pillFoundationQuality(q))).success();}
        else {accepted=MeditationManager.requestFoundationAdvancement(p,FoundationRules.get().pillFoundationQuality(q)).reason()==MeditationStopReason.ADVANCEMENT_ACCEPTED;}
        if(accepted){if(!p.getAbilities().instabuild)stack.shrink(1);MedicineRuntime.beginCooldown(p,medicineId());
            p.displayClientMessage(Component.literal(repair?"根基已补全至":"服丹开始筑基：").append(PillQuality.name(q)),false);}
        return stack;
    }
    @Override public Component getName(ItemStack stack){int q=PillQuality.get(stack);return PillQuality.name(q).copy().append(super.getName(stack)).withColor(QualityDisplay.color(q));}
    @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag){
        int actual=PillQuality.get(stack);var rules=FoundationRules.get();int q=rules.pillFoundationQuality(actual);
        if(!lines.isEmpty())lines.set(0,lines.getFirst().copy().withColor(QualityDisplay.color(actual)));
        if(actual==4)lines.add(Component.literal("服用时按地道上品结算。"));
        if(stack.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME)||stack.has(net.minecraft.core.component.DataComponents.ITEM_NAME))
            lines.add(Component.literal("品质：").append(PillQuality.name(actual)));
        lines.add(Component.literal(repair?"补全至对应根基，无境界上限；同档或降档不消耗":"长按右键服丹后静坐，地道筑基成功率："+rules.successPercent(q)+"%"));
        var reward = com.example.yuanxian.stats.CultivationStatsRules.bundled().foundationBonus(q);
        lines.add(Component.literal((repair ? "目标根基总增量：生命 +" : "地道筑基增量：生命 +") + reward.health() + "、攻击 +" + reward.attack()
                + "、肉身防御 +" + reward.defense() + "、灵力 +" + reward.power()));
        lines.add(Component.literal(repair?"只补当前根基与目标根基的差额，不增加修为，不回满生命或灵力":"地道筑基失败保留修为，稳定度减半；中断不退丹。"));
        if (!repair && actual >= 2) {
            var effect = TribulationPillRules.get().heaven(actual);
            lines.add(Component.literal("在露天平地潜行并长按右键，捏碎此丹引动天道雷劫。"));
            String reduction = effect.reductionPercent() == 0 ? "" : "雷伤降低 " + effect.reductionPercent() + "%，";
            lines.add(Component.literal(reduction + "渡劫失败损失 " + effect.failurePercent() + "% 稳定度，取消不退丹。"));
        }
        lines.add(Component.translatable("tooltip.yuanxian.alchemy.interval",AlchemyRules.get().cooldownTicks()/20));
    }
}
