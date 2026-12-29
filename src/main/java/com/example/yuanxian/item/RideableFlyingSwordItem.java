package com.example.yuanxian.item;

import com.example.yuanxian.entity.RideableFlyingSwordEntity;
import com.example.yuanxian.entity.flight.*;
import com.example.yuanxian.forging.ForgingQualityDisplay;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public final class RideableFlyingSwordItem extends Item {
    private static final String TOOLTIP = "tooltip.yuanxian.flying_sword.";
    private final SwordTier tier;

    public RideableFlyingSwordItem(Properties properties, SwordTier tier) {
        super(properties);
        this.tier = tier;
    }

    public SwordTier tier() { return tier; }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, java.util.List<Component> lines,
                                net.minecraft.world.item.TooltipFlag flag) {
        int quality = ForgingQualityDisplay.quality(stack);
        if (quality > 0) lines.add(ForgingQualityDisplay.name(quality));
        var levels = SwordRefinement.of(stack);
        var flight = FlyingSwordRules.get().flight(tier, levels, 0);
        lines.add(Component.translatable(TOOLTIP + "realm", Component.translatable(
                "cultivation.realm.yuanxian." + tier.rules().realm())).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable(TOOLTIP + "speed", number(flight.cruise() * 20), number(flight.boost() * 20),
                number(flight.vertical() * 20)).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable(TOOLTIP + "cost", number(flight.cruiseCost()), number(flight.boostCost()))
                .withStyle(ChatFormatting.GRAY));
        var refined = Component.translatable(TOOLTIP + "refining", levels.total(), SwordRefinement.slots(stack));
        for (var line : SwordRefinement.Line.values()) {
            if (levels.level(line) > 0) refined.append(" ").append(Component.translatable(
                    "screen.yuanxian.ingot_forge.sword." + line.key())).append(" " + levels.level(line));
        }
        lines.add(refined.withStyle(ChatFormatting.GRAY));
    }

    /** 最多一位小数，整数不带小数点。 */
    public static String number(double value) {
        long tenths = Math.round(value * 10);
        return tenths % 10 == 0 ? Long.toString(tenths / 10) : tenths / 10 + "." + tenths % 10;
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(player instanceof ServerPlayer p)) return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
        if (p.getVehicle() instanceof RideableFlyingSwordEntity sword && sword.isOwnedBy(p)) {
            sword.requestLanding(); return InteractionResultHolder.success(stack);
        }
        if (FlyingSwordInventory.occupied(p)) {
            RideableFlyingSwordEntity.recallOwned(p); return InteractionResultHolder.success(stack);
        }
        var refused = FlyingSwordLaunch.launch(p, stack);
        p.displayClientMessage(refused != null ? refused
                : Component.translatable("message.yuanxian.flying_sword.controls"), true);
        return refused == null ? InteractionResultHolder.success(p.getItemInHand(hand)) : InteractionResultHolder.fail(stack);
    }
}
