package com.example.yuanxian.housing;

import com.example.yuanxian.housing.HousingOffer.Operation;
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

/** 按世界存档中的申请顺序和服主限额保持浮岛运转，与在线玩家列表无关。 */
final class IslandLoading {
    private static final TicketController TICKETS = new TicketController(
            ResourceLocation.parse("yuanxian:running_island"), (level, helper) -> {
                // 清除异常关服遗留的票，启动后按存档和当前限额重新核发。
                helper.getEntityTickets().keySet().forEach(helper::removeAllTickets);
            });
    private static final Map<UUID, List<ChunkPos>> ACTIVE = new LinkedHashMap<>();

    private IslandLoading() {}

    static void register(RegisterTicketControllersEvent event) {
        event.register(TICKETS);
    }

    static Operation status(UUID owner, HousingSavedData data) {
        if (HousingConfig.RUNNING_ISLAND_LIMIT.get() == 0)
            return data.requested(owner) ? Operation.SUSPENDED : Operation.DISABLED;
        if (!data.requested(owner)) return Operation.OFF;
        return ACTIVE.containsKey(owner) ? Operation.ON : Operation.QUEUED;
    }

    static void sync(ServerLevel level, HousingSavedData data) {
        var selected = data.selected(HousingConfig.RUNNING_ISLAND_LIMIT.get());
        for (var owner : List.copyOf(ACTIVE.keySet())) {
            if (!selected.contains(owner)) release(level, owner);
        }
        for (var owner : selected) {
            if (ACTIVE.containsKey(owner)) continue;
            var island = data.islands.get(owner);
            var chunks = IslandPlan.get().flatChunks(island.index);
            try {
                for (var chunk : chunks) TICKETS.forceChunk(level, owner, chunk.x, chunk.z, true, true);
                ACTIVE.put(owner, chunks);
            } catch (RuntimeException failure) {
                // 加载方块时可能在登记部分票后抛错，整组回收，避免每秒重复失败。
                for (var chunk : chunks) TICKETS.forceChunk(level, owner, chunk.x, chunk.z, false, true);
                data.setRunning(owner, false);
                LoggerFactory.getLogger(IslandLoading.class).error("洞天区块加载失败 {}", owner, failure);
                var player = level.getServer().getPlayerList().getPlayer(owner);
                if (player != null) player.displayClientMessage(Component.literal("浮岛加载失败，已关闭离岛运转。请稍后在洞天管家处重试。"), false);
            }
        }
    }

    private static void release(ServerLevel level, UUID owner) {
        var chunks = ACTIVE.remove(owner);
        if (chunks == null) return;
        for (var chunk : chunks) TICKETS.forceChunk(level, owner, chunk.x, chunk.z, false, true);
    }

    static void stop(ServerLevel level) {
        if (level != null) for (var owner : List.copyOf(ACTIVE.keySet())) release(level, owner);
        ACTIVE.clear();
    }
}
