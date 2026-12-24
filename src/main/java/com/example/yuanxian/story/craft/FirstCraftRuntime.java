package com.example.yuanxian.story.craft;

import static com.example.yuanxian.story.StoryAttachments.FIRST_CRAFTS;

import com.example.yuanxian.journey.JourneyTriggers;
import com.example.yuanxian.story.StoryRewards;
import com.example.yuanxian.story.net.FirstCraftIntentPayload;
import com.example.yuanxian.story.net.FirstCraftViewPayload;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** All progress writes and reward transactions run on the owning server thread. */
@EventBusSubscriber(modid = "yuanxian")
public final class FirstCraftRuntime {
    private static final Map<ServerPlayer, CraftHint> LAST_HINT = new WeakHashMap<>();

    private FirstCraftRuntime() { }

    private static boolean eligible(ServerPlayer player) {
        return player.isAlive() && !player.isRemoved() && !player.isSpectator() && player.getServer() != null
                && player.getServer().getPlayerList().getPlayer(player.getUUID()) == player;
    }

    public static void handle(ServerPlayer player, FirstCraftIntentPayload intent) {
        if (!eligible(player) || player.containerMenu != player.inventoryMenu) return;
        var before = player.getData(FIRST_CRAFTS);
        var task = intent.task();
        var after = switch (intent.action()) {
            case TRACK -> before.track(task);
            case STOP -> before.stop(task);
            case CLAIM -> before.claim(task);
        };
        if (before == after) return;
        if (intent.action() == FirstCraftIntentPayload.Action.CLAIM) {
            var inventory = player.getInventory();
            var reward = StoryRewards.plan(inventory.items, task.rewards());
            if (!reward.ready()) {
                PacketDistributor.sendToPlayer(player, new FirstCraftViewPayload(before,
                        LAST_HINT.getOrDefault(player, CraftHint.NONE), true));
                return;
            }
            for (int i = 0; i < reward.items().size(); i++) {
                var stack = reward.items().get(i);
                if (!ItemStack.matches(stack, inventory.items.get(i))) inventory.items.set(i, stack);
            }
            inventory.setChanged();
        }
        player.setData(FIRST_CRAFTS, after);
        if (intent.action() == FirstCraftIntentPayload.Action.CLAIM) player.inventoryMenu.broadcastChanges();
        sync(player);
    }

    static void finish(ServerPlayer player, FirstCraft task) {
        if (!eligible(player)) return;
        var before = player.getData(FIRST_CRAFTS);
        var after = before.finish(task);
        if (before == after) return;
        player.setData(FIRST_CRAFTS, after);
        sync(player);
        JourneyTriggers.firstCraft(player, task);
    }

    private static void sync(ServerPlayer player) {
        var progress = player.getData(FIRST_CRAFTS);
        var hint = CraftGuidance.next(player, progress.tracked());
        if (progress.tracked() == null) LAST_HINT.remove(player);
        else LAST_HINT.put(player, hint);
        PacketDistributor.sendToPlayer(player, new FirstCraftViewPayload(progress, hint, false));
    }

    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        sync(player);
        var progress = player.getData(FIRST_CRAFTS);
        for (var task : FirstCraft.values()) if (progress.done(task)) JourneyTriggers.firstCraft(player, task);
    }
    @SubscribeEvent public static void respawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) sync(player);
    }
    @SubscribeEvent public static void dimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) sync(player);
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) LAST_HINT.remove(player);
    }

    @SubscribeEvent public static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 5 != 0
                || !LAST_HINT.containsKey(player) || !eligible(player)) return;
        var progress = player.getData(FIRST_CRAFTS);
        var hint = CraftGuidance.next(player, progress.tracked());
        if (!hint.equals(LAST_HINT.put(player, hint)))
            PacketDistributor.sendToPlayer(player, new FirstCraftViewPayload(progress, hint, false));
    }
}
