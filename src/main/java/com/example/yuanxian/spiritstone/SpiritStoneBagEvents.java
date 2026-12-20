package com.example.yuanxian.spiritstone;

import com.example.yuanxian.YuanxianMod;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

@EventBusSubscriber(modid = YuanxianMod.MOD_ID)
public final class SpiritStoneBagEvents {
    private SpiritStoneBagEvents() { }
    // With a second automatic bag equipped, leave manually withdrawn stacks alone until moved.
    private static final Set<ItemStack> WITHDRAWN = Collections.newSetFromMap(new WeakHashMap<>());
    static void keepLoose(SpiritStoneSources.Access access) {
        for (int i = 0; i < 36; i++) {
            ItemStack stack = access.currentStack(i);
            if (SpiritStoneStorage.collectible(stack) && access.replaced(i)) WITHDRAWN.add(stack);
        }
    }
    public static void resume(net.minecraft.world.entity.player.Player player) {
        player.getInventory().items.forEach(WITHDRAWN::remove);
    }
    @SubscribeEvent public static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.isAlive() || player.isSpectator()
                || player.tickCount % SpiritStoneBagRules.get().collectionIntervalTicks() != 0) return;
        var access = SpiritStoneSources.open(player); var copies = access.copies();
        if (SpiritStoneStorage.collect(copies, i -> !WITHDRAWN.contains(access.currentStack(i)))
                && access.commit(copies)) player.containerMenu.broadcastChanges();
    }
    @SubscribeEvent(priority = EventPriority.LOWEST) public static void pickup(ItemEntityPickupEvent.Pre event) {
        if (!(event.getPlayer() instanceof ServerPlayer player) || !player.isAlive() || player.isSpectator() || event.canPickup().isFalse()) return;
        var entity = event.getItemEntity(); var source = entity.getItem();
        if (!SpiritStoneStorage.collectible(source) || entity.isRemoved()
                || !event.canPickup().isTrue() && (entity.hasPickUpDelay() || entity.getTarget() != null && !entity.getTarget().equals(player.getUUID()))) return;
        var original = source.copy();
        var access = SpiritStoneSources.open(player); var copies = access.copies();
        int remaining = SpiritStoneStorage.insertBags(copies, source, source.getCount(), true);
        int moved = source.getCount() - remaining;
        if (moved == 0 || !access.commit(copies)) return;
        player.take(entity, moved); player.awardStat(Stats.ITEM_PICKED_UP.get(source.getItem()), moved);
        source.setCount(remaining);
        net.neoforged.neoforge.event.EventHooks.fireItemPickupPost(entity, player, original);
        player.onItemPickup(entity); player.containerMenu.broadcastChanges();
        if (source.isEmpty()) { event.setCanPickup(TriState.FALSE); entity.discard(); }
    }
}
