package com.example.yuanxian.housing;

import com.example.yuanxian.command.ModCommands;
import com.example.yuanxian.housing.HousingSavedData.Build;
import com.example.yuanxian.housing.HousingSavedData.Island;
import com.example.yuanxian.spiritstone.SpiritStoneSources;
import com.example.yuanxian.spiritstone.SpiritStoneStorage;
import java.util.*;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.LoggerFactory;

/** 石坪只给本人报价。建房事务在服务器预检后扣款，已付款的施工单可以跨重启续建。 */
public final class HousingRuntime {
    private record Session(UUID nonce, long expires, int cost, String currency, HousingOffer.Operation operation) {}
    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    private static final Map<UUID, HouseConstruction> JOBS = new LinkedHashMap<>();

    private HousingRuntime() {}
    public static void register() {
        NeoForge.EVENT_BUS.addListener(HousingRuntime::tick);
        NeoForge.EVENT_BUS.addListener(HousingRuntime::breakBlock);
        NeoForge.EVENT_BUS.addListener(HousingRuntime::placeBlock);
        NeoForge.EVENT_BUS.addListener(HousingRuntime::rightClick);
        NeoForge.EVENT_BUS.addListener(HousingRuntime::explode);
        NeoForge.EVENT_BUS.addListener(HousingRuntime::commands);
        NeoForge.EVENT_BUS.addListener(HousingRuntime::logout);
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent e) -> IslandLoading.stop(e.getServer().getLevel(DongtianTravel.LEVEL)));
        NeoForge.EVENT_BUS.addListener(HousingRuntime::stopped);
    }

    private static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        SESSIONS.remove(player.getUUID());
        var level = player.serverLevel().getServer().getLevel(DongtianTravel.LEVEL);
        if (level != null) IslandLoading.release(level, player.getUUID());
    }

    private static void offer(ServerPlayer p, Island island, boolean open, String message) {
        var session = new Session(UUID.randomUUID(), p.serverLevel().getGameTime() + 6000,
                HousingConfig.BUILD_COST.get(), HousingConfig.CURRENCY.get(), IslandLoading.status(p.getUUID(), island));
        SESSIONS.put(p.getUUID(), session);
        var plan = IslandPlan.get();
        var pad = plan.landing();
        var build = island.build;
        String status = build == null ? (JOBS.containsKey(p.getUUID()) ? "preparing" : "empty") : build.status;
        String error = message.isEmpty() && build != null ? build.error : message;
        Item item = currency(session.currency);
        PacketDistributor.sendToPlayer(p, new HousingOffer(session.nonce, open, island.outside != null,
                plan.width(), plan.depth(), plan.houseZ(), pad.minX(), pad.minZ(), pad.maxX(), pad.maxZ(),
                status, session.cost, item == null ? "无效灵石配置" : item.getDescriptionId(), error,
                build == null ? "" : build.house, build == null ? 0 : build.turn,
                build == null ? 0 : build.offsetX, build == null ? 0 : build.offsetZ, session.operation));
    }

    private static Item currency(String id) {
        ResourceLocation key = ResourceLocation.tryParse(id);
        if (key == null || !BuiltInRegistries.ITEM.containsKey(key)) return null;
        var item = BuiltInRegistries.ITEM.get(key);
        return item == Items.AIR ? null : item;
    }

    private static boolean pay(ServerPlayer player, int count, String id) {
        if (count == 0) return true;
        Item item = currency(id);
        if (item == null) return false;
        var access = SpiritStoneSources.open(player);
        var copies = access.copies();
        if (!SpiritStoneStorage.remove(copies, s -> s.is(item), count) || !access.commit(copies)) return false;
        player.containerMenu.broadcastChanges();
        return true;
    }

    public static void choose(ServerPlayer p, HousingIntent intent) {
        var owner = p.getUUID();
        var session = SESSIONS.get(owner);
        if (session == null || !session.nonce.equals(intent.nonce())) return;
        SESSIONS.remove(owner);
        var data = HousingSavedData.get(p.getServer());
        var island = data.islands.get(owner);
        if (!DongtianTravel.atLanding(p, island)) return;
        if (session.expires < p.serverLevel().getGameTime()) {
            p.displayClientMessage(Component.literal("请重新右键石坪。"), true);
            return;
        }
        switch (intent.action()) {
            case LEAVE -> {
                DongtianTravel.leave(p, island);
                return;
            }
            case ENABLE_TICKING, DISABLE_TICKING -> {
                boolean enable = intent.action() == HousingIntent.Action.ENABLE_TICKING;
                if (enable && HousingConfig.ONLINE_ISLAND_LIMIT.get() == 0) {
                    offer(p, island, false, "服主已停用离岛运转。");
                    return;
                }
                island.keepRunning = enable;
                data.setDirty();
                IslandLoading.sync(p.serverLevel(), data);
                offer(p, island, false, "");
                return;
            }
            case BUILD -> { }
        }
        var build = island.build;
        if (JOBS.containsKey(owner) || build != null && !build.status.equals("blocked")) {
            offer(p, island, false, "这座浮岛已有施工单。");
            return;
        }
        if (build != null) {
            JOBS.put(owner, new HouseConstruction(p.serverLevel(), owner, island, build, 0, ""));
            build.status = "building";
            build.error = "";
            data.setDirty();
            offer(p, island, false, "已继续原来的施工，不重复收费。");
            return;
        }
        if (session.cost != HousingConfig.BUILD_COST.get() || !session.currency.equals(HousingConfig.CURRENCY.get())) {
            offer(p, island, false, "费用已更新，请重新确认。");
            return;
        }
        var info = HousingTemplates.players().stream().filter(h -> h.id().equals(intent.house())).findFirst().orElse(null);
        if (info == null || !IslandPlan.get().fits(info, intent.turn(), intent.x(), intent.z())) {
            offer(p, island, false, "请在石坪后面的平地内选择住宅和朝向。");
            return;
        }
        var order = new Build(info.id(), intent.turn(), intent.x(), intent.z());
        JOBS.put(owner, new HouseConstruction(p.serverLevel(), owner, island, order, session.cost, session.currency));
        offer(p, island, false, "");
    }

    private static void advance(ServerLevel level, HouseConstruction job) {
        if (level.getGameTime() > job.deadline) {
            finish(level, job, job.island.build == null ? "施工范围加载超时，未扣款。" : "施工暂停，请清空场地后继续。");
            return;
        }
        if (!job.lease.ready()) return;
        var data = HousingSavedData.get(level.getServer());
        if (job.island.build == null) {
            var p = level.getServer().getPlayerList().getPlayer(job.owner);
            if (p == null || !DongtianTravel.atLanding(p, job.island)
                    || job.cost != HousingConfig.BUILD_COST.get() || !job.currency.equals(HousingConfig.CURRENCY.get())) {
                finish(level, job, "离开石坪或费用发生变化，已取消建房，未扣款。");
                return;
            }
            String error = job.preflight(level);
            if (error != null) {
                finish(level, job, error);
                return;
            }
            if (!pay(p, job.cost, job.currency)) {
                finish(level, job, "建房灵石不足，尚未开始施工。");
                return;
            }
            job.island.build = job.build;
            data.setDirty();
        }
        int before = job.build.cursor;
        String result = job.advance(level);
        if (job.build.cursor != before) data.setDirty();
        if (result != null) finish(level, job, result);
    }

    private static void finish(ServerLevel level, HouseConstruction job, String error) {
        JOBS.remove(job.owner);
        job.lease.close();
        if (job.island.build != null) {
            job.build.status = error.isEmpty() ? "built" : "blocked";
            job.build.error = error;
            if (error.isEmpty()) job.island.edits.clear();
            HousingSavedData.get(level.getServer()).setDirty();
        }
        var owner = level.getServer().getPlayerList().getPlayer(job.owner);
        if (owner == null) return;
        owner.displayClientMessage(Component.literal(error.isEmpty() ? "洞天住宅已建好。" : error), false);
        if (SESSIONS.containsKey(job.owner) && DongtianTravel.atLanding(owner, job.island))
            offer(owner, job.island, false, error);
    }

    private static boolean locked(ServerLevel level, BlockPos pos) {
        return level.dimension() == DongtianTravel.LEVEL && JOBS.values().stream().anyMatch(j -> j.contains(pos));
    }

    private static void changed(ServerLevel level, BlockPos pos, boolean placed) {
        // 只有平地原本的草方块与泥土可能和玩家材料相同，其他非空气方块均会在预检中拦下。
        var plan = IslandPlan.get();
        if (pos.getY() < plan.height() - 2 || pos.getY() >= plan.height()) return;
        var data = HousingSavedData.get(level.getServer());
        for (var island : data.islands.values()) {
            if (!island.ready() || island.build != null && island.build.status.equals("built")) continue;
            var local = pos.subtract(island.origin());
            if (local.getX() < 0 || local.getX() >= plan.width() || local.getZ() < 0 || local.getZ() >= plan.depth()) continue;
            if (placed ? island.edits.add(pos.asLong()) : island.edits.remove(pos.asLong())) data.setDirty();
            return;
        }
    }

    private static void breakBlock(BlockEvent.BreakEvent e) {
        if (!(e.getLevel() instanceof ServerLevel level) || level.dimension() != DongtianTravel.LEVEL || e.isCanceled()) return;
        if (locked(level, e.getPos())) e.setCanceled(true);
        else changed(level, e.getPos(), false);
    }

    private static void placeBlock(BlockEvent.EntityPlaceEvent e) {
        if (!(e.getLevel() instanceof ServerLevel level) || level.dimension() != DongtianTravel.LEVEL || e.isCanceled()) return;
        var positions = e instanceof BlockEvent.EntityMultiPlaceEvent multi
                ? multi.getReplacedBlockSnapshots().stream().map(snapshot -> snapshot.getPos()).toList()
                : List.of(e.getPos());
        if (positions.stream().anyMatch(pos -> locked(level, pos))) e.setCanceled(true);
        else positions.forEach(pos -> changed(level, pos, true));
    }

    private static void rightClick(PlayerInteractEvent.RightClickBlock e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || p.level().dimension() != DongtianTravel.LEVEL || e.isCanceled()) return;
        if (locked(p.serverLevel(), e.getPos())) {
            e.setCanceled(true);
            return;
        }
        if (e.getHand() != InteractionHand.MAIN_HAND || !p.getMainHandItem().isEmpty() || p.isShiftKeyDown()) return;
        var island = HousingSavedData.get(p.getServer()).islands.get(p.getUUID());
        if (!DongtianTravel.atLanding(p, island)) return;
        var local = e.getPos().subtract(island.origin());
        if (local.getY() != -1 || !IslandPlan.get().landing().contains(local.getX(), local.getZ())) return;
        e.setCancellationResult(InteractionResult.SUCCESS);
        e.setCanceled(true);
        offer(p, island, true, "");
    }

    private static void explode(ExplosionEvent.Detonate e) {
        if (e.getLevel() instanceof ServerLevel l && l.dimension() == DongtianTravel.LEVEL)
            e.getAffectedBlocks().removeIf(p -> locked(l, p));
    }

    private static void tick(ServerTickEvent.Post e) {
        var server = e.getServer();
        DongtianTravel.tick(server);
        var level = server.getLevel(DongtianTravel.LEVEL);
        if (server.getTickCount() % 20 == 0) {
            CityResidency.tick(server.overworld());
            SESSIONS.entrySet().removeIf(entry -> entry.getValue().expires < server.overworld().getGameTime());
            if (level == null) return;
            var data = HousingSavedData.get(server);
            IslandLoading.sync(level, data);
            data.islands.forEach((owner, island) -> {
                if (island.build != null && island.build.status.equals("building") && !JOBS.containsKey(owner))
                    JOBS.put(owner, new HouseConstruction(level, owner, island, island.build, 0, ""));
                var session = SESSIONS.get(owner);
                if (session != null && session.operation != IslandLoading.status(owner, island)) {
                    var player = server.getPlayerList().getPlayer(owner);
                    if (player != null && DongtianTravel.atLanding(player, island)) offer(player, island, false, "");
                }
            });
        }
        if (level == null) return;
        for (var job : List.copyOf(JOBS.values())) {
            try { advance(level, job); }
            catch (RuntimeException failure) {
                LoggerFactory.getLogger(HousingRuntime.class).error("洞天住宅施工失败 {}", job.owner, failure);
                finish(level, job, "施工出现错误，请检查场地后重试。");
            }
        }
    }

    private static void commands(RegisterCommandsEvent e) {
        e.getDispatcher().register(ModCommands.root().then(Commands.literal("housing").executes(c -> {
            var source = c.getSource();
            if (source.getEntity() instanceof ServerPlayer player && source.getLevel().dimension() == DongtianTravel.LEVEL) {
                var island = HousingSavedData.get(source.getServer()).islands.get(player.getUUID());
                if (DongtianTravel.atLanding(player, island)) offer(player, island, true, "");
                else if (island != null) source.sendSuccess(() -> Component.literal("你的洞天石坪位于 "
                        + island.origin().offset(IslandPlan.get().arrival()).toShortString()), false);
                return 1;
            }
            source.sendSuccess(() -> Component.literal("使用归府符进入洞天，空手右键石坪可选房、设置离岛运转或返回来处。"), false);
            for (var site : CityResidency.sites(source.getServer().overworld())) {
                source.sendSuccess(() -> Component.literal(site.city().bundle().displayName + "：户籍执事 "
                        + site.steward().toShortString() + "，留地 " + site.origin().toShortString()
                        + "（" + site.plot().width() + "×" + site.plot().depth() + "）。"), false);
            }
            return 1;
        })));
    }

    private static void stopped(ServerStoppedEvent e) {
        CityResidency.clear();
        DongtianTravel.clear();
        SESSIONS.clear();
        JOBS.values().forEach(job -> job.lease.close());
        JOBS.clear();
    }
}
