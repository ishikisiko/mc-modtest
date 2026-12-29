package com.example.yuanxian.housing;

import com.example.yuanxian.housing.HousingOffer.Operation;
import com.example.yuanxian.housing.HousingSavedData.Island;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.common.world.chunk.RegisterTicketControllersEvent;
import net.neoforged.neoforge.common.world.chunk.TicketController;
import org.slf4j.LoggerFactory;

/** 存档只决定是否申请，实际运转的区块由在线岛主和服主限额决定。 */
final class IslandLoading {
    private static final TicketController TICKETS = new TicketController(
            ResourceLocation.parse("yuanxian:online_island"), (level, helper) -> {
                // 即使上次异常关服，也不能在岛主上线前恢复旧票。
                helper.getEntityTickets().keySet().forEach(helper::removeAllTickets);
            });
    private static final Map<UUID, List<ChunkPos>> ACTIVE = new LinkedHashMap<>();

    private IslandLoading() {}

    static void register(RegisterTicketControllersEvent event) {
        event.register(TICKETS);
    }

    static Operation status(UUID owner, Island island) {
        if (HousingConfig.ONLINE_ISLAND_LIMIT.get() == 0)
            return island.keepRunning ? Operation.SUSPENDED : Operation.DISABLED;
        if (!island.keepRunning) return Operation.OFF;
        return ACTIVE.containsKey(owner) ? Operation.ON : Operation.QUEUED;
    }

    static void sync(ServerLevel level, HousingSavedData data) {
        var players = level.getServer().getPlayerList();
        int limit = HousingConfig.ONLINE_ISLAND_LIMIT.get();
        int retained = 0;
        // 先保留已在运转的岛，避免新申请挤掉原来的名额。
        for (var owner : List.copyOf(ACTIVE.keySet())) {
            var island = data.islands.get(owner);
            if (players.getPlayer(owner) == null || island == null || !island.keepRunning || retained == limit)
                release(level, owner);
            else retained++;
        }
        for (var player : players.getPlayers()) {
            if (ACTIVE.size() == limit) break;
            var owner = player.getUUID();
            var island = data.islands.get(owner);
            if (island == null || !island.keepRunning || !island.ready() || ACTIVE.containsKey(owner)) continue;
            var chunks = IslandPlan.get().flatChunks(island.index);
            try {
                for (var chunk : chunks) TICKETS.forceChunk(level, owner, chunk.x, chunk.z, true, true);
                ACTIVE.put(owner, chunks);
            } catch (RuntimeException failure) {
                // 加载方块时可能在登记部分票后抛错，整组回收，避免每秒重复失败。
                for (var chunk : chunks) TICKETS.forceChunk(level, owner, chunk.x, chunk.z, false, true);
                island.keepRunning = false;
                data.setDirty();
                LoggerFactory.getLogger(IslandLoading.class).error("洞天区块加载失败 {}", owner, failure);
                player.displayClientMessage(Component.literal("浮岛加载失败，已关闭离岛运转。请稍后在石坪重试。"), false);
            }
        }
    }

    static void release(ServerLevel level, UUID owner) {
        var chunks = ACTIVE.remove(owner);
        if (chunks == null) return;
        for (var chunk : chunks) TICKETS.forceChunk(level, owner, chunk.x, chunk.z, false, true);
    }

    static void stop(ServerLevel level) {
        if (level != null) for (var owner : List.copyOf(ACTIVE.keySet())) release(level, owner);
        ACTIVE.clear();
    }
}
