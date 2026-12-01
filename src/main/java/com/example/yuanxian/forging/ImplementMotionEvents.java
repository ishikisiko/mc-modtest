package com.example.yuanxian.forging;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.network.ImplementMotionPayload;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = YuanxianMod.MOD_ID)
public final class ImplementMotionEvents {
    private static final Map<UUID, Integer> LAST = new HashMap<>();

    private ImplementMotionEvents() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void hit(LivingDamageEvent.Post event) {
        if (!(event.getSource().getDirectEntity() instanceof ServerPlayer player)
                || !event.getSource().is(DamageTypes.PLAYER_ATTACK)
                || !(event.getNewDamage() > 0) || event.getEntity() == player) return;
        emit(player, InteractionHand.MAIN_HAND, player.getMainHandItem(), true);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void broken(BlockDropsEvent event) {
        if (event.getBreaker() instanceof ServerPlayer player && !event.isCanceled()
                && event.getTool().getItem() instanceof WorkshopTool
                && event.getTool().isCorrectToolForDrops(event.getState())) {
            worked(player, InteractionHand.MAIN_HAND, event.getTool());
        }
    }

    static void worked(ServerPlayer player, InteractionHand hand, ItemStack stack) {
        emit(player, hand, stack, false);
    }

    private static void emit(ServerPlayer player, InteractionHand hand, ItemStack stack, boolean hit) {
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        var profile = ImplementMotion.get(id);
        if (profile == null || profile.weapon() != hit || player.isSpectator()) return;
        var server = player.getServer();
        if (server == null) return;
        var actor = player.getUUID();
        int now = server.getTickCount();
        Integer last = LAST.get(actor);
        if (last != null && now - last < Math.max(6, profile.ticks() / 3)) return;
        LAST.put(actor, now);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new ImplementMotionPayload(player.getId(), hand, id));
    }

    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        LAST.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent public static void stopped(ServerStoppedEvent event) {
        LAST.clear();
    }
}
