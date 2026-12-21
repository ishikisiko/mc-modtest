package com.example.yuanxian.talisman;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;

public final class TalismanItem extends Item {
    private final TalismanContent.Variant variant;
    public TalismanItem(Properties properties, TalismanContent.Variant variant) {
        super(properties);
        this.variant = variant;
    }
    @Override public InteractionResultHolder<ItemStack> use(Level level, Player p, InteractionHand hand) {
        ItemStack stack = p.getItemInHand(hand);
        if (level.isClientSide()) return InteractionResultHolder.success(stack);
        if (!(p instanceof ServerPlayer server)) return InteractionResultHolder.fail(stack);
        boolean accepted = variant.form() == TalismanForm.RECALL && p.isShiftKeyDown()
                ? TalismanTravel.mark(server, hand)
                : activate(server, TalismanTravel.Source.hand(hand));
        return accepted ? InteractionResultHolder.consume(stack) : InteractionResultHolder.fail(stack);
    }

    public boolean useFromSlot(ServerPlayer player, int slot) {
        return activate(player, TalismanTravel.Source.slot(slot));
    }

    private boolean activate(ServerPlayer player, TalismanTravel.Source source) {
        var stack = source.read(player);
        if (!stack.is(this)) return false;
        return switch (variant.form()) {
            case HOME -> TalismanTravel.openHome(player, source, 0);
            case RECALL -> TalismanTravel.recall(player, source);
            default -> TalismanRuntime.use(player, stack, variant);
        };
    }
    @Override public InteractionResult useOn(net.minecraft.world.item.context.UseOnContext context) {
        if (context.getPlayer() == null || variant.form() != TalismanForm.HOME && variant.form() != TalismanForm.RECALL)
            return super.useOn(context);
        return use(context.getLevel(), context.getPlayer(), context.getHand()).getResult();
    }
    @Override public Component getName(ItemStack stack) {
        return Component.empty().append(TalismanQuality.name(TalismanQuality.get(stack))).append(" ").append(super.getName(stack));
    }

    public static String effectText(TalismanContent.Variant variant, int quality) {
        var r = TalismanRules.get();
        var form = variant.form();
        var value = (java.util.function.Function<String, Double>) key -> r.battle(form, key, variant.realm(), quality);
        return switch (form) {
            case LIGHTNING -> "落雷伤害 " + number(value.apply("amount")) + "，半径 " + number(value.apply("radius")) + " 格";
            case SNARE -> "地符触发一次，定身 " + r.rootTicks(quality) + " 刻";
            case WARD -> "护盾 " + number(value.apply("amount")) + " 点，持续 " + number(r.ticks("ward", "duration_ticks") / 20d) + " 秒";
            case HOME -> "传送至一处已激活的 Waystones 石碑";
            case RECALL -> "右键返回，Shift＋右键标记脚下位置";
            case BLADE -> "单体伤害 " + number(value.apply("amount")) + "，射程 " + number(value.apply("range")) + " 格";
            case FLAME -> "火伤 " + number(value.apply("amount")) + "，扇面距离 " + number(value.apply("range")) + " 格";
            case FROST -> "减速 " + number(r.setting("frost_slow", .01, .95) * 100) + "%，持续 "
                    + number(value.apply("ticks") / 20) + " 秒，半径 " + number(value.apply("radius")) + " 格";
            case REPEL -> "推开 " + number(value.apply("radius")) + " 格内的敌人";
            case BREAK_SHIELD -> "削去至多 " + number(value.apply("amount")) + " 点灵力护盾";
            case BREAK_ARMOR -> "降低 " + number(value.apply("amount")) + " 点护甲，持续 " + number(r.settingTicks("attribute_ticks") / 20d) + " 秒";
            case IRON_SKIN -> "增加 " + number(value.apply("amount")) + " 点肉身防御，持续 " + number(r.settingTicks("attribute_ticks") / 20d) + " 秒";
            case POISE -> "抵抗受击打断，持续 " + number(value.apply("ticks") / 20) + " 秒";
            case UNBIND -> "缩短定身和减速各 " + number(value.apply("ticks") / 20) + " 秒";
            case HEAL -> "立即回复 " + number(value.apply("amount")) + " 点生命";
            case REGENERATION -> "每秒回复 " + number(value.apply("amount")) + " 点生命，持续 "
                    + number(r.settingTicks("healing_pulses") * r.settingTicks("healing_interval") / 20d) + " 秒";
        };
    }

    private static String number(double n) { return java.math.BigDecimal.valueOf(n).stripTrailingZeros().toPlainString(); }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> out, TooltipFlag flag) {
        var r = TalismanRules.get();
        out.add(Component.literal(effectText(variant, TalismanQuality.get(stack))));
        if (variant.form() == TalismanForm.SNARE)
            out.add(Component.literal("潜行空手右击收回未触发的地符，强敌可能免控"));
        if (variant.form() == TalismanForm.HOME)
            out.add(Component.literal("传送成功时付费，需要安装 Waystones"));
        if (variant.form() == TalismanForm.RECALL)
            out.add(Component.literal("每人保留一个标记，标记免费，传送后保留"));
        out.add(Component.literal("消耗 " + r.use("activation_power") + " 点灵力，同种符箓冷却 "
                + number(r.use("cooldown_ticks") / 20d) + " 秒"));
    }
}
