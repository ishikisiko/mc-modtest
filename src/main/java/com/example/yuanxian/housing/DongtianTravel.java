package com.example.yuanxian.housing;

import com.example.yuanxian.compat.waystones.WaystonesBootstrap;
import com.example.yuanxian.housing.HousingSavedData.Island;
import com.example.yuanxian.talisman.TalismanContent;
import com.example.yuanxian.talisman.TalismanTravel;
import com.example.yuanxian.talisman.TravelPoint;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.slf4j.LoggerFactory;

/** 归府符只在入岛成功后结算。离岛读服务器存下的来处，不借用闪回符的标记。 */
public final class DongtianTravel {
    public static final ResourceKey<Level> LEVEL = ResourceKey.create(Registries.DIMENSION,
            ResourceLocation.fromNamespaceAndPath("yuanxian", "dongtian"));
    private static final Map<UUID, Trip> PENDING = new HashMap<>();
    private record Trip(ServerPlayer player, ServerLevel from, ServerLevel target, Island island,
                        InteractionHand hand, ItemStack stack, ChunkLease lease, long deadline) {
        boolean entering() { return hand != null; }
    }
    private DongtianTravel() {}

    public static boolean enter(ServerPlayer player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (!TalismanTravel.usable(player) || !stack.is(TalismanContent.DONGTIAN.get())) return false;
        if (player.level().dimension() == LEVEL) {
            message(player, WaystonesBootstrap.isLoaded()
                    ? "已在洞天，右键洞天管家可选房或返回出发地，也可使用一旁的传送石碑。"
                    : "已在洞天，右键洞天管家可选房或返回出发地。");
            return false;
        }
        if (PENDING.containsKey(player.getUUID())) return true;
        var server = player.getServer();
        var target = server.getLevel(LEVEL);
        if (target == null || !TalismanTravel.safe(player, player.serverLevel(), TravelPoint.at(player))) {
            message(player, target == null ? "洞天尚未加载，已保留归府符。" : "请在安全的地面上使用归府符，以便原路返回。");
            return false;
        }
        var island = HousingSavedData.get(server).reserve(player.getUUID());
        var plan = IslandPlan.get();
        var base = island.origin();
        var pad = plan.landing();
        var min = base.offset(island.ready() ? new BlockPos(pad.minX(), -1, pad.minZ()) : plan.low());
        var max = base.offset(island.ready() ? new BlockPos(pad.maxX() - 1, 2, pad.maxZ() - 1) : plan.high());
        if (!target.getWorldBorder().isWithinBounds(min) || !target.getWorldBorder().isWithinBounds(max)) {
            message(player, "浮岛超出世界边界，已保留归府符。");
            return false;
        }
        PENDING.put(player.getUUID(), new Trip(player, player.serverLevel(), target, island, hand, stack,
                new ChunkLease(target, min, max), player.serverLevel().getGameTime() + plan.timeout()));
        message(player, island.ready() ? "正在打开洞天，请保持手持归府符。" : "正在生成浮岛，请保持手持归府符。");
        return true;
    }

    static void leave(ServerPlayer player, Island island) {
        if (!atLanding(player, island) || PENDING.containsKey(player.getUUID())) return;
        var point = island.outside;
        var target = point == null ? player.getServer().overworld()
                : player.getServer().getLevel(ResourceKey.create(Registries.DIMENSION, point.dimension()));
        if (target == null || target.dimension() == LEVEL) {
            message(player, "无法找到出发地，已保留回程位置。");
            return;
        }
        // 在岛上重生、没有本次来处时，石坪允许返回主世界出生点。
        BlockPos center = point == null ? target.getSharedSpawnPos() : BlockPos.containing(point.position());
        if (!target.getWorldBorder().isWithinBounds(center)) {
            message(player, "出发地已在世界边界外，已保留回程位置。");
            return;
        }
        int range = point == null ? 5 : 1;
        var lease = new ChunkLease(target, center.offset(-range, 0, -range), center.offset(range, 0, range));
        PENDING.put(player.getUUID(), new Trip(player, player.serverLevel(), target, island, null, ItemStack.EMPTY,
                lease, player.serverLevel().getGameTime() + IslandPlan.get().timeout()));
        message(player, "正在检查回程落点。");
    }

    static boolean atLanding(ServerPlayer p, Island island) {
        return p.level().dimension() == LEVEL && island != null && island.ready() && TalismanTravel.usable(p)
                && IslandPlan.get().nearLanding(island.origin(), p.blockPosition());
    }

    static void tick(MinecraftServer server) {
        for (var trip : List.copyOf(PENDING.values())) {
            var p = trip.player;
            try {
                if (server.getPlayerList().getPlayer(p.getUUID()) != p || p.hasDisconnected() || !TalismanTravel.usable(p)
                        || p.serverLevel() != trip.from || p.serverLevel().getGameTime() > trip.deadline
                        || (trip.entering() ? p.getItemInHand(trip.hand) != trip.stack
                            || !trip.stack.is(TalismanContent.DONGTIAN.get()) : !atLanding(p, trip.island))) {
                    finish(trip, trip.entering() ? "归府已取消，未消耗符箓。" : "回程已取消。");
                    continue;
                }
                if (!trip.lease.ready()) continue;
                if (!trip.entering()) {
                    depart(trip);
                } else if (trip.island.ready() || generate(trip)) {
                    arrive(trip);
                }
            } catch (RuntimeException failure) {
                LoggerFactory.getLogger(DongtianTravel.class).error("洞天传送失败 {}", p.getUUID(), failure);
                finish(trip, "传送中断，请重试。");
            }
        }
        var level = server.getLevel(LEVEL);
        if (level == null || level.players().isEmpty()) return;
        for (var player : List.copyOf(level.players())) {
            if (player.isAlive() && !player.isSpectator() && player.getY() < IslandPlan.get().rescueY()) rescue(player);
        }
    }

    private static boolean generate(Trip trip) {
        var island = trip.island;
        var plan = IslandPlan.get();
        var data = HousingSavedData.get(trip.player.getServer());
        if (island.terrainCursor == 0 && !trip.lease.empty()) {
            data.skipOccupied(trip.player.getUUID());
            finish(trip, "");
            enter(trip.player, trip.hand);
            return false;
        }
        var base = island.origin();
        var pos = new BlockPos.MutableBlockPos();
        int budget = plan.blocksPerTick();
        while (!island.ready()) {
            var run = plan.runs().get(island.terrainCursor);
            if (run.to() - run.from() > budget) return false;
            for (int y = run.from(); y < run.to(); y++) {
                pos.setWithOffset(base, run.x(), y, run.z());
                var previous = trip.target.getBlockState(pos);
                if (previous.equals(run.state())) continue;
                if (!previous.isAir() || !trip.target.isUnobstructed(run.state(), pos,
                        net.minecraft.world.phys.shapes.CollisionContext.empty())) {
                    finish(trip, "岛位受阻，已保留生成进度和符箓：" + pos.toShortString());
                    return false;
                }
                if (!trip.target.setBlock(pos, run.state(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE))
                    throw new IllegalStateException("浮岛写入失败 " + pos.toShortString());
            }
            budget -= run.to() - run.from();
            island.terrainCursor++;
            data.setDirty();
        }
        return true;
    }

    private static void arrive(Trip trip) {
        var player = trip.player;
        var outside = TravelPoint.at(player);
        var destination = landing(player, trip.target, trip.island);
        if (destination == null || !TalismanTravel.safe(player, trip.from, outside)) {
            finish(trip, "石坪或脚下没有安全落点，已保留归府符。");
            return;
        }
        if (!move(player, trip.target, destination)) {
            finish(trip, "未能进入洞天，已保留归府符。");
            return;
        }
        trip.island.outside = outside;
        HousingSavedData.get(player.getServer()).setDirty();
        if (!player.getAbilities().instabuild) trip.stack.shrink(1);
        player.getInventory().setChanged();
        player.containerMenu.broadcastChanges();
        boolean waystone = HousingRuntime.ensureFacility(trip.target, player.getUUID(), trip.island, player);
        finish(trip, "");
        player.displayClientMessage(Component.literal(waystone
                ? "已抵达洞天。右键洞天管家可选房、设置离岛运转或返回来处，一旁的传送石碑已激活。"
                : "已抵达洞天。右键洞天管家可选房、设置离岛运转或返回来处。"), false);
    }

    private static void depart(Trip trip) {
        var point = trip.island.outside;
        if (point == null) point = spawn(trip.player, trip.target);
        if (point == null || !TalismanTravel.safe(trip.player, trip.target, point)
                || !move(trip.player, trip.target, point)) {
            finish(trip, "回程落点不安全或无法到达，原位置已保留。");
            return;
        }
        trip.island.outside = null;
        HousingSavedData.get(trip.player.getServer()).setDirty();
        finish(trip, "");
    }

    private static TravelPoint landing(ServerPlayer p, ServerLevel level, Island island) {
        var plan = IslandPlan.get();
        var base = island.origin();
        var pad = plan.landing();
        for (var at : BlockPos.withinManhattan(base.offset(plan.arrival()), pad.maxX() - pad.minX(),
                0, pad.maxZ() - pad.minZ())) {
            if (!pad.contains(at.getX() - base.getX(), at.getZ() - base.getZ())) continue;
            var point = new TravelPoint(LEVEL.location(), at.getX() + .5, at.getY(), at.getZ() + .5, 0, 0);
            if (TalismanTravel.safe(p, level, point)) return point;
        }
        return null;
    }

    private static TravelPoint spawn(ServerPlayer p, ServerLevel level) {
        for (var at : BlockPos.withinManhattan(level.getSharedSpawnPos(), 4, 0, 4)) {
            var surface = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at);
            var point = new TravelPoint(level.dimension().location(), at.getX() + .5, surface.getY(), at.getZ() + .5, 0, 0);
            if (TalismanTravel.safe(p, level, point)) return point;
        }
        return null;
    }

    private static void rescue(ServerPlayer player) {
        var server = player.getServer();
        var island = HousingSavedData.get(server).islands.get(player.getUUID());
        var level = player.serverLevel();
        var point = island != null && island.ready() ? landing(player, level, island) : null;
        if (point == null) {
            level = server.overworld();
            point = spawn(player, level);
        }
        if (point != null && move(player, level, point)) {
            message(player, level.dimension() == LEVEL ? "已回到洞天石坪。" : "石坪无法落脚，已送回主世界出生点。");
        }
    }

    private static boolean move(ServerPlayer player, ServerLevel target, TravelPoint point) {
        if (!player.teleportTo(target, point.x(), point.y(), point.z(), Set.of(), point.yaw(), point.pitch())
                || player.serverLevel() != target || player.position().distanceToSqr(point.position()) > .01)
            return false;
        player.fallDistance = 0;
        player.setDeltaMovement(Vec3.ZERO);
        return true;
    }

    private static void message(ServerPlayer player, String text) {
        if (!text.isEmpty()) player.displayClientMessage(Component.literal(text), true);
    }

    private static void finish(Trip trip, String text) {
        if (PENDING.remove(trip.player.getUUID(), trip)) {
            trip.lease.close();
            message(trip.player, text);
        }
    }

    static void clear() {
        PENDING.values().forEach(trip -> trip.lease.close());
        PENDING.clear();
    }
}
