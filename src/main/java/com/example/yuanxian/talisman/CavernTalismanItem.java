package com.example.yuanxian.talisman;

import com.example.yuanxian.worldplan.runtime.WorldPlanRuntime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import org.slf4j.LoggerFactory;

/** 一张符只提供去程。只为落点和石碑申请临时区块票，加载期间不扣符、不阻塞服务器。 */
public final class CavernTalismanItem extends Item {
    private static final int TIMEOUT = TalismanRules.get().ticks("mine", "load_timeout_ticks");
    private static final TicketType<Integer> TICKET = TicketType.create("yuanxian_mine_arrival", Integer::compare, TIMEOUT);
    private static final Map<ServerPlayer, Trip> PENDING = new HashMap<>();

    private record Trip(ServerLevel from, InteractionHand hand, ItemStack stack, TravelPoint point,
                        List<ChunkPos> chunks, long expires) {}

    CavernTalismanItem(Properties properties) { super(properties); }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> out, TooltipFlag flag) {
        out.add(Component.literal("右键前往东荒矿场，单程使用，到达后消耗"));
    }

    @Override public InteractionResult useOn(UseOnContext context) {
        if (context.getPlayer() == null) return InteractionResult.PASS;
        return use(context.getLevel(), context.getPlayer(), context.getHand()).getResult();
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (level.isClientSide()) return InteractionResultHolder.success(stack);
        if (!(player instanceof ServerPlayer p) || !TalismanTravel.usable(p) || !stack.is(this))
            return InteractionResultHolder.fail(stack);
        if (PENDING.containsKey(p)) return InteractionResultHolder.consume(stack);
        var server = p.serverLevel().getServer();
        var target = server.overworld();
        var site = WorldPlanRuntime.generator(target).flatMap(g -> g.starterMine().cavern()).orElse(null);
        if (site == null || !server.getWorldData().worldGenOptions().generateStructures()) {
            p.displayClientMessage(Component.literal("这个世界没有东荒矿场"), true);
            return InteractionResultHolder.fail(stack);
        }
        var at = site.arrival();
        if (!target.getWorldBorder().isWithinBounds(at)) {
            p.displayClientMessage(Component.literal("矿场位于世界边界外，已保留入矿符"), true);
            return InteractionResultHolder.fail(stack);
        }
        var point = new TravelPoint(target.dimension().location(), at.getX()+.5, at.getY(), at.getZ()+.5,
                site.facing().toYRot(), 0);
        var chunks = Stream.of(at, site.waystone()).map(ChunkPos::new).distinct().toList();
        var trip = new Trip(p.serverLevel(), hand, stack, point, chunks, target.getGameTime() + TIMEOUT);
        PENDING.put(p, trip);
        try {
            for (var chunk : chunks) target.getChunkSource().addRegionTicket(TICKET, chunk, 0, p.getId());
            p.displayClientMessage(Component.literal("正在加载东荒矿场，请保持手持入矿符"), true);
            return InteractionResultHolder.consume(stack);
        } catch (RuntimeException failure) {
            release(target, p, trip);
            failed(p, failure);
            return InteractionResultHolder.fail(stack);
        }
    }

    static void tick(MinecraftServer server) {
        if (PENDING.isEmpty()) return;
        ServerLevel target = server.overworld();
        for (var p : List.copyOf(PENDING.keySet())) {
            var trip = PENDING.get(p);
            if (trip == null || trip.from.getServer() != server) continue;
            if (server.getPlayerList().getPlayer(p.getUUID()) != p || !TalismanTravel.usable(p)
                    || p.hasDisconnected() || p.serverLevel() != trip.from || p.getItemInHand(trip.hand) != trip.stack
                    || !trip.stack.is(TalismanContent.MINE.get())) {
                release(target, p, trip);
                continue;
            }
            if (target.getGameTime() >= trip.expires) {
                release(target, p, trip);
                p.displayClientMessage(Component.literal("矿场加载超时，已保留入矿符"), true);
                continue;
            }
            if (trip.chunks.stream().anyMatch(c -> target.getChunkSource().getChunkNow(c.x, c.z) == null)) continue;
            try {
                TalismanTravel.enterMine(p, trip.hand, target, trip.point);
            } catch (RuntimeException failure) {
                failed(p, failure);
            } finally {
                release(target, p, trip);
            }
        }
    }

    static void stop(MinecraftServer server) {
        for (var p : List.copyOf(PENDING.keySet())) {
            var trip = PENDING.get(p);
            if (trip.from.getServer() == server) release(server.overworld(), p, trip);
        }
    }

    private static void release(ServerLevel level, ServerPlayer player, Trip trip) {
        PENDING.remove(player);
        for (var chunk : trip.chunks)
            level.getChunkSource().removeRegionTicket(TICKET, chunk, 0, player.getId());
    }

    private static void failed(ServerPlayer player, RuntimeException error) {
        LoggerFactory.getLogger(CavernTalismanItem.class).error("入矿符传送出错 player={}", player.getUUID(), error);
        player.displayClientMessage(Component.literal("矿场传送失败"), true);
    }
}
