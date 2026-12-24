package com.example.yuanxian.sim.runtime.economy;

import com.example.yuanxian.block.ModBlocks;
import com.example.yuanxian.sect.SectBlueprint;
import com.example.yuanxian.sim.WorldSim;
import com.example.yuanxian.sim.runtime.*;
import com.example.yuanxian.sim.runtime.avatar.GateRealizations;
import com.example.yuanxian.region.runtime.RegionRuntimeService;
import com.example.yuanxian.worldplan.runtime.WorldPlanRuntime;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

/** 实体柜台与命簿的适配层，不在靠近或交互时营造建筑。 */
public final class EconomyRuntime {
    public record Context(boolean linlang, String site, int sect, String title) { }
    static final int TOWN_STORE = -2;
    static final int AUCTION = -3;
    private EconomyRuntime() { }
    public static void register() {
        NeoForge.EVENT_BUS.addListener(EconomyRuntime::death);
        NeoForge.EVENT_BUS.addListener(TianhengAuctions::tick);
    }
    public static long day(ServerPlayer player) { return WorldSimRuntime.calendarDay(player.getServer()); }
    public static void dirty(ServerPlayer player) { WorldSimSavedData.get(player.getServer().overworld()).setDirty(); }
    public static Optional<Context> resolve(ServerPlayer player, BlockPos pos) {
        var sim = WorldSimRuntime.sim().orElse(null); var level = player.serverLevel();
        if (sim == null || level.dimension() != Level.OVERWORLD || !level.isLoaded(pos)) return Optional.empty();
        var state = level.getBlockState(pos);
        if (state.is(ModBlocks.LINLANG_COUNTER.get())) {
            var plan = WorldPlanRuntime.generator(level).map(g -> g.plan()).orElse(null);
            if (plan != null) for (var city : plan.cities()) {
                var site = sim.lifeSite(city.cityId()).orElse(null);
                if (site == null || !site.dimension().equals(level.dimension().location().toString())) continue;
                for (String facility : List.of(TianhengMarkets.STORE, TianhengMarkets.AUCTION)) {
                    var place = site.place(facility).orElse(null);
                    if (place == null || !place.block().equals("yuanxian:linlang_counter")
                            || !new BlockPos(place.blockX(), place.blockY(), place.blockZ()).equals(pos)) continue;
                    boolean store = facility.equals(TianhengMarkets.STORE);
                    return Optional.of(new Context(true, site.id(), store ? TOWN_STORE : AUCTION,
                            site.name() + (store ? " · 琳琅阁" : " · 天衡殿拍卖厅")));
                }
            }
            for (var gate : GateRealizations.get(level).all()) {
                var sect = sim.sect(gate.sectId()).orElse(null);
                if (sect == null || !sect.state().equals("active") || !sect.gateRealized() || sect.gateX() != gate.anchor().getX()
                        || sect.gateZ() != gate.anchor().getZ() || !gate.matchesCurrentBlueprint()) continue;
                var blueprint = SectBlueprint.get(gate.variant());
                if (blueprint.world(gate.anchor(), blueprint.linlangCounter).equals(pos))
                    return Optional.of(new Context(true, "sect_" + sect.id(), sect.id(), sect.name() + " · 琳琅阁"));
            }
        } else if (state.is(ModBlocks.JIANGHU_BOARD.get())) {
            for (var site : sim.lifeSites()) for (var place : site.places())
                if (site.dimension().equals(level.dimension().location().toString()) && place.id().equals("jianghu_board")
                        && place.block().equals("yuanxian:jianghu_board") && new BlockPos(place.blockX(), place.blockY(), place.blockZ()).equals(pos))
                    return Optional.of(new Context(false, site.id(), -1, site.name() + " · 千机阁委托"));
        }
        return Optional.empty();
    }
    public static boolean valid(ServerPlayer player, BlockPos pos, boolean linlang, String site, int sect) {
        if (!player.isAlive() || player.isRemoved() || player.isSpectator()) return false;
        var sim = WorldSimRuntime.sim().orElse(null); if (sim == null) return false;
        int range = sim.playerEconomyRules().interactionRange();
        if (player.distanceToSqr(Vec3.atCenterOf(pos)) > range * range) return false;
        var hit = player.level().clip(new ClipContext(player.getEyePosition(), Vec3.atCenterOf(pos), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (!hit.getBlockPos().equals(pos)) return false;
        return resolve(player, pos).filter(c -> c.linlang() == linlang && c.site().equals(site) && c.sect() == sect).isPresent();
    }
    public static void open(ServerPlayer player, BlockPos pos) {
        open(player, pos, TianhengAuctions.DEFAULT_VIEW);
    }
    static void open(ServerPlayer player, BlockPos pos, long auctionView) {
        open(player, pos, auctionView, "");
    }
    /** 琳琅阁各页签的货单，开启和就地更换都从这里取。 */
    static List<EconomyMenu.Row> counterRows(ServerPlayer player, WorldSim sim, String site, int sect, String view, long day) {
        return sect == TOWN_STORE ? SupplyCounters.townRows(player, sim, site, view, day)
                : SupplyCounters.sectRows(player, sim, sect, view, day);
    }
    static void open(ServerPlayer player, BlockPos pos, long auctionView, String view) {
        if (!player.serverLevel().isLoaded(pos)) return;
        if (player.serverLevel().getBlockState(pos).is(ModBlocks.JIANGHU_BOARD.get())) SettlementNoticeBoard.bindAt(player, pos);
        var context = resolve(player, pos).orElse(null);
        if (context == null || !valid(player, pos, context.linlang(), context.site(), context.sect())) {
            player.displayClientMessage(Component.literal("此处尚未登记为宗门或城镇的事务设施。"), true); return;
        }
        var sim = WorldSimRuntime.sim().orElseThrow(); String owner = player.getUUID().toString(); long day = day(player);
        var rows = new ArrayList<EconomyMenu.Row>();
        final long today = day;
        List<String> bidders = List.of();
        String marketView;
        if (context.sect() == TOWN_STORE) {
            marketView = view.isEmpty() ? "store" : view;
            rows.addAll(counterRows(player, sim, context.site(), context.sect(), marketView, day));
        } else if (context.sect() == AUCTION) {
            marketView = "";
            try {
                var opening = TianhengAuctions.opening(player, context.site(), auctionView);
                rows.addAll(opening.rows());
                bidders = opening.bidders();
                day = opening.run();
            } catch (IllegalArgumentException unavailable) {
                player.displayClientMessage(Component.literal("本城暂时无法准备拍卖清单。"), true);
                return;
            }
        } else if (context.linlang()) {
            marketView = view.isEmpty() ? SupplyCounters.PROCURE : view;
            if (sim.sectSupplyAccount(owner, context.sect()).hostile()) {
                player.displayClientMessage(Component.literal("该宗门当前拒绝与你交易。"), true);
                return;
            }
            rows.addAll(counterRows(player, sim, context.site(), context.sect(), marketView, day));
        } else {
            marketView = "";
            var active = sim.townTask(owner);
            if (active.isPresent() && !active.get().siteId().equals(context.site())) {
                player.displayClientMessage(Component.literal("你还有其他城镇的事务，请先回" + sim.lifeSite(active.get().siteId()).map(s -> s.name()).orElse(active.get().siteId()) + "江湖榜交付。远征可另行办理。"), false);
            }
            for (var task : sim.playerEconomyRules().townTasks()) {
                var assignment = active.filter(a -> a.taskId().equals(task.id())).orElseGet(() -> sim.townTaskOffer(owner, context.site(), task.id(), today));
                rows.add(new EconomyMenu.Row(task.id(), task.name(), task.item(), task.count(), 0, 0,
                        task.brief() + " 奖励：" + EconomyInventory.describe(assignment.reward()) + "。"));
            }
            var source = sim.lifeSite(context.site()).orElseThrow();
            if (com.example.yuanxian.wilderness.WildernessRules.bundled().region(source.regionId()).isPresent()) {
                for (String id : com.example.yuanxian.quest.QuestRules.get().maps()) {
                    var map = com.example.yuanxian.quest.QuestMap.get(id);
                    rows.add(new EconomyMenu.Row("expedition/" + id, map.name(), "minecraft:iron_sword", 1, 0, 0,
                            "1至4人。 " + com.example.yuanxian.quest.QuestRuntime.rangeLabel(source.regionId(), map.realmPool())
                            + "。接取后从行迹菜单进入。完成后获得下品灵石 " + map.stones() + "、江湖声望 " + map.reputation() + "。"));
                }
            }
        }
        long token = UUID.randomUUID().getLeastSignificantBits();
        long openingId = day;
        List<String> openingBidders = bidders;
        player.openMenu(new SimpleMenuProvider((id, inventory, p) -> new EconomyMenu(id, inventory, pos, context.linlang(), context.site(), context.sect(), openingId, token, rows, openingBidders, marketView), Component.literal(context.title())),
                buf -> EconomyMenu.writeOpening(buf, pos, context.linlang(), context.site(), context.sect(), openingId, token, rows, openingBidders, marketView));
    }
    private static void death(LivingDeathEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)
                || !(event.getEntity() instanceof Enemy || event.getEntity() instanceof com.example.yuanxian.entity.beast.BeastEntity)) return;
        var sim = WorldSimRuntime.sim().orElse(null);
        if (sim != null && sim.advanceTownHunt(player.getUUID().toString(), RegionRuntimeService.currentRegion(player).orElse(""))) {
            dirty(player); var task = sim.townTask(player.getUUID().toString()).orElseThrow();
            player.displayClientMessage(Component.literal("江湖事务进度：" + task.progress() + "/" + sim.playerEconomyRules().task(task.taskId()).count()), true);
        }
    }
}
