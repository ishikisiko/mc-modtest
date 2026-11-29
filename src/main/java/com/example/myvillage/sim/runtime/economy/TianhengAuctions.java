package com.example.myvillage.sim.runtime.economy;

import com.example.myvillage.cultivation.time.CultivationServerConfig;
import com.example.myvillage.sim.WorldSim;
import com.example.myvillage.sim.life.LifeResidentView;
import com.example.myvillage.sim.life.LifeSite;
import com.example.myvillage.sim.runtime.WorldSimRuntime;
import com.example.myvillage.sim.runtime.WorldSimSavedData;
import com.example.myvillage.sim.runtime.economy.TianhengAuctionData.Bidder;
import com.example.myvillage.sim.runtime.economy.TianhengAuctionData.Lot;
import com.example.myvillage.sim.runtime.economy.TianhengAuctionData.Run;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

public final class TianhengAuctions {
    public static final String OPEN = "start", CLAIM = "claim", REGULAR = "regular", THEME = "theme", ACTIVE = "active";
    public static final String SCHOOL_PREFIX = "school/", LOT_PREFIX = "lot/";
    public static final int IDLE = 0, PREVIEW = 1, LIVE = 2, SOLD = 3, PASSED = 4, STARTABLE = 5, CLAIMABLE = 6;
    public static final int QUEUED = 7, SKIPPED = 8, PICK_THEME = 9, RESUME_THEME = 10, THEME_ELSEWHERE = 11;
    public static final int YOU = 1, OTHER_PLAYER = 2, NPC = 3, FORMER_NPC = 5;
    static final long DEFAULT_VIEW = 0, REGULAR_VIEW = -1;
    private static final Set<String> BUYER_ROLES = Set.of("herbalist", "smith", "innkeeper", "alchemist",
            "rogue", "visitor", "spirit_grower");

    record Opening(long run, List<String> bidders, List<EconomyMenu.Row> rows) { }

    public record Quote(int state, int price, int next, int seconds, int leader, boolean passed) {
        private static Quote status(int state) { return new Quote(state, 0, 0, 0, 0, false); }
        static final Quote NONE = status(IDLE);
    }

    private TianhengAuctions() { }

    static Opening opening(ServerPlayer player, String siteId, long requested) {
        var server = player.getServer();
        var data = TianhengAuctionData.get(server);
        update(server, data, data.running(siteId));
        var run = requested == DEFAULT_VIEW ? data.running(siteId) : data.run(siteId, requested);
        if (run == null || run.owner != null && run.active < 0 && !run.owner.equals(player.getUUID())) {
            run = regular(player, data, siteId);
        }
        var rows = new ArrayList<EconomyMenu.Row>();
        for (int i = 0; i < run.lots.size(); i++) {
            var row = run.lots.get(i).goods.row();
            rows.add(new EconomyMenu.Row(LOT_PREFIX + i, row.name(), row.item(), row.count(), 0, row.cost(), row.detail()));
        }
        String name = run.school == null ? "普通场" : TianhengMarkets.schoolName(player.registryAccess(), run.school) + "专场";
        rows.add(action(OPEN, name, ""));
        rows.add(action(CLAIM, "领取拍卖款物", "先领取退回的灵石，再逐件领取成交拍品。"));
        rows.add(action(REGULAR, "普通场", ""));
        var reserved = data.theme(player.getUUID());
        String reservation = reserved == null || reserved.month < month(player) ? ""
                : "本月专场设在" + WorldSimRuntime.sim().flatMap(sim -> sim.lifeSite(reserved.site))
                        .map(LifeSite::name).orElse(reserved.site) + "。";
        rows.add(action(THEME, "流派专场", reservation));
        rows.add(action(ACTIVE, "正在拍卖", ""));
        String region = WorldSimRuntime.sim().orElseThrow().lifeSite(siteId).orElseThrow().regionId();
        for (var school : TianhengMarkets.schools(player.registryAccess(), region)) {
            if (rows.size() == EconomyMenu.MAX_ROWS) break;
            rows.add(action(SCHOOL_PREFIX + school, TianhengMarkets.schoolName(player.registryAccess(), school), ""));
        }
        return new Opening(run.id, names(run), List.copyOf(rows));
    }

    private static EconomyMenu.Row action(String id, String name, String detail) {
        return new EconomyMenu.Row(id, name, "minecraft:air", 0, 0, 0, detail);
    }

    private static Run regular(ServerPlayer player, TianhengAuctionData data, String site) {
        var run = data.regular(site);
        long day = EconomyRuntime.day(player);
        if (run != null && (run.active >= 0 || day <= run.day)) return run;
        return prepare(player, data, site, day, null);
    }

    private static Run prepare(ServerPlayer player, TianhengAuctionData data, String site, long day, ResourceLocation school) {
        var location = WorldSimRuntime.sim().orElseThrow().lifeSite(site).orElseThrow();
        long month = month(player);
        long seed = player.serverLevel().getSeed() ^ site.hashCode();
        var goods = TianhengMarkets.lots(player.registryAccess(), location.regionId(), seed, school == null ? day : month, school);
        if (goods.size() != TianhengMarkets.LOTS) throw new IllegalArgumentException("unavailable");
        var run = data.prepare(site, day, month, school == null ? null : player.getUUID(), school, goods);
        EconomyRuntime.dirty(player);
        return run;
    }

    static String act(ServerPlayer player, EconomyMenu menu, String action, EconomyIntentPayload intent) {
        var server = player.getServer();
        var data = TianhengAuctionData.get(server);
        var site = menu.site;
        update(server, data, data.running(site));
        var run = data.run(site, menu.day);
        int operation = intent.operation();
        if (operation >= EconomyIntentPayload.ONLY_LOT) {
            int index = lotIndex(action);
            if (intent.quote() != 0 || index < 0) return "stale";
            return operation == EconomyIntentPayload.ONLY_LOT
                    ? start(player, data, run, index, false) : pass(player, data, run, index);
        }
        int index = lotIndex(action);
        if (index >= 0) return bid(player, data, run, index, intent.quote());
        if (intent.quote() != 0) return "stale";
        if (action.startsWith(SCHOOL_PREFIX)) {
            var previous = data.theme(player.getUUID());
            if (themeUsed(previous, month(player))) return "theme_used";
            var school = ResourceLocation.tryParse(action.substring(SCHOOL_PREFIX.length()));
            if (school == null) return "stale";
            var newRun = prepare(player, data, site, EconomyRuntime.day(player), school);
            return show(player, menu, newRun.id);
        }
        return switch (action) {
            case OPEN -> start(player, data, run, run == null ? -1 : run.firstUnsettled(), true);
            case CLAIM -> claim(player, data, site);
            case REGULAR -> show(player, menu, REGULAR_VIEW);
            case ACTIVE -> data.running(site) == null ? "stale" : show(player, menu, DEFAULT_VIEW);
            case THEME -> {
                var reserved = data.theme(player.getUUID());
                yield reserved != null && reserved.site.equals(site) && themeUsed(reserved, month(player))
                        ? show(player, menu, reserved.id) : "theme_used";
            }
            default -> "stale";
        };
    }

    private static String show(ServerPlayer player, EconomyMenu menu, long requested) {
        EconomyRuntime.open(player, menu.pos, requested);
        return "ok";
    }

    private static boolean themeUsed(Run run, long month) {
        return run != null && (run.month >= month || run.active >= 0);
    }

    private static long month(ServerPlayer player) {
        return EconomyRuntime.day(player) / CultivationServerConfig.scale().daysPerMonth();
    }

    private static boolean canStart(ServerPlayer player, TianhengAuctionData data, Run run) {
        if (run == null || run.active >= 0 || run.firstUnsettled() < 0 || data.running(run.site) != null) return false;
        return run.owner == null ? run.day == EconomyRuntime.day(player)
                : run.owner.equals(player.getUUID()) && run.month == month(player);
    }

    private static String start(ServerPlayer player, TianhengAuctionData data, Run run, int index, boolean continuous) {
        if (run != null && data.running(run.site) != null) return "auction_in_progress";
        if (!canStart(player, data, run) || index < 0 || index >= run.lots.size() || run.lots.get(index).settled) return "stale";
        var sim = WorldSimRuntime.sim().orElseThrow();
        var bidders = invite(sim, player.registryAccess(), run, run.lots.get(index));
        long opensAt = player.serverLevel().getGameTime() + TianhengMarkets.rules().previewTicks();
        if (!data.start(run, index, continuous, opensAt, bidders)) return "stale";
        EconomyRuntime.dirty(player);
        return "auction_started";
    }

    private static List<Bidder> invite(WorldSim sim, RegistryAccess registry, Run run, Lot lot) {
        LifeSite site = sim.lifeSite(run.site).orElseThrow();
        var entrance = site.place(TianhengMarkets.AUCTION).orElseThrow();
        var roster = sim.lifeResidents().stream().filter(r -> r.siteId().equals(site.id()))
                .filter(r -> BUYER_ROLES.contains(r.role()))
                .sorted(Comparator.comparingDouble((LifeResidentView r) -> {
                    double dx = r.x() - entrance.x(), dz = r.z() - entrance.z();
                    return dx * dx + dz * dz;
                }).thenComparingInt(LifeResidentView::personId)).toList();
        var bidders = new ArrayList<Bidder>();
        for (var resident : roster) {
            var person = sim.person(resident.personId()).filter(p -> p.alive()).orElse(null);
            if (person == null || !TianhengNpcBidders.eligible(sim, registry,
                    TianhengNpcBidders.purchase(run.site, person.id(), lot.goods), lot.goods.price())) continue;
            String seat = seat(bidders.size());
            if (!hasSeat(resident, run.site, seat) && !sim.visitAuction(person.id(), run.site, seat)) continue;
            bidders.add(new Bidder(person.id(), person.name()));
            // All buyers of a material draw on the same city shop account.
            if (bidders.size() == 2 || !lot.goods.kind().equals("manual")) break;
        }
        return List.copyOf(bidders);
    }

    private static String bid(ServerPlayer player, TianhengAuctionData data, Run run, int index, int price) {
        long now = player.serverLevel().getGameTime();
        if (!live(run, index, now)) return "stale";
        var lot = run.lots.get(index);
        int cost = next(lot);
        if (price != cost || cost <= 0 || player.getUUID().equals(lot.player)) return "stale";
        var payment = EconomyInventory.tianhengPayment(player, cost, ItemStack.EMPTY);
        if (!payment.ready()) return payment.result();
        if (!payment.commit()) return "stale";
        releasePrevious(WorldSimRuntime.sim().orElseThrow(), data, run.site, lot);
        lot.price = cost;
        lot.player = player.getUUID();
        lot.npc = 0;
        lot.lastBidAt = now;
        run.passes.clear();
        EconomyRuntime.dirty(player);
        return "bid_placed";
    }

    private static String pass(ServerPlayer player, TianhengAuctionData data, Run run, int index) {
        long now = player.serverLevel().getGameTime();
        if (!live(run, index, now) || run.lots.get(index).price > 0 || !run.passes.add(player.getUUID())) return "stale";
        return trySkip(player.getServer(), data, run, now) ? "lot_skipped" : "pass_marked";
    }

    private static boolean trySkip(MinecraftServer server, TianhengAuctionData data, Run run, long now) {
        if (run.passes.isEmpty()) return false;
        var players = server.getPlayerList().getPlayers().stream()
                .filter(p -> p.containerMenu instanceof EconomyMenu menu && menu.auction() && menu.day == run.id
                        && menu.site.equals(run.site) && menu.stillValid(p)).map(ServerPlayer::getUUID).toList();
        if (!run.canSkip(players, false)) return false;
        var sim = WorldSimRuntime.sim().orElseThrow();
        var lot = run.lots.get(run.active);
        for (int i = 0; i < run.bidders.size(); i++) {
            var bidder = run.bidders.get(i);
            String seat = seat(i);
            if (sim.life(bidder.person()).filter(resident -> hasSeat(resident, run.site, seat)).isPresent()
                    && TianhengNpcBidders.eligible(sim, server.registryAccess(),
                            TianhengNpcBidders.purchase(run.site, bidder.person(), lot.goods), lot.goods.price())) return false;
        }
        lot.skipped = true;
        finish(server, sim, data, run, now);
        return true;
    }

    static List<String> names(Run run) {
        return run == null ? List.of() : run.bidders.stream().map(Bidder::name).toList();
    }

    record View(ServerPlayer player, TianhengAuctionData data, String site, Run run, boolean startable,
                int regularState, int themeState, int activeState, long now) {
        Quote quote(String id) {
            switch (id) {
                case CLAIM -> {
                    return data.receipt(site, player.getUUID(), false) == null ? Quote.NONE : Quote.status(CLAIMABLE);
                }
                case OPEN -> { return Quote.status(startable ? STARTABLE : IDLE); }
                case REGULAR -> { return Quote.status(regularState); }
                case THEME -> { return Quote.status(themeState); }
                case ACTIVE -> { return Quote.status(activeState); }
                default -> { }
            }
            int index = lotIndex(id);
            if (run == null || index < 0 || index >= run.lots.size()) return Quote.NONE;
            var lot = run.lots.get(index);
            int leader = leader(run, lot, player);
            if (lot.settled) {
                int state = lot.price > 0 ? SOLD : lot.skipped ? SKIPPED : PASSED;
                return new Quote(state, lot.price, 0, 0, leader, false);
            }
            if (index != run.active) return new Quote(startable ? STARTABLE : QUEUED, 0, lot.goods.price(), 0, 0, false);
            if (now < run.opensAt) return new Quote(PREVIEW, 0, lot.goods.price(), seconds(run.opensAt - now), 0, false);
            return new Quote(LIVE, lot.price, next(lot), seconds(ends(run) - now), leader,
                    run.passes.contains(player.getUUID()));
        }
    }

    static View view(ServerPlayer player, String site, long id) {
        var data = TianhengAuctionData.get(player.getServer());
        var run = data.run(site, id);
        var reserved = data.theme(player.getUUID());
        var running = data.running(site);
        long day = EconomyRuntime.day(player);
        int regularState = run == null || run.owner != null || run.day < day && run.active < 0 ? STARTABLE : IDLE;
        int themeState = !themeUsed(reserved, month(player)) ? PICK_THEME
                : reserved == run ? IDLE : reserved.site.equals(site) ? RESUME_THEME : THEME_ELSEWHERE;
        return new View(player, data, site, run, canStart(player, data, run), regularState, themeState,
                running != null && running != run ? STARTABLE : IDLE, player.serverLevel().getGameTime());
    }

    private static int leader(Run run, Lot lot, ServerPlayer player) {
        if (lot.player != null) return lot.player.equals(player.getUUID()) ? YOU : OTHER_PLAYER;
        if (lot.npc == 0) return 0;
        if (!lot.settled) {
            for (int i = 0; i < run.bidders.size(); i++) if (run.bidders.get(i).person() == lot.npc) return NPC + i;
        }
        return FORMER_NPC;
    }

    static void tick(ServerTickEvent.Post event) {
        var server = event.getServer();
        if (server.getTickCount() % 20 != 0 || WorldSimRuntime.sim().isEmpty()) return;
        var data = TianhengAuctionData.get(server);
        for (var run : data.running()) update(server, data, run);
    }

    private static void update(MinecraftServer server, TianhengAuctionData data, Run run) {
        if (run == null) return;
        long now = server.overworld().getGameTime();
        if (now < run.opensAt) return;
        var sim = WorldSimRuntime.sim().orElseThrow();
        if (now >= ends(run)) {
            finish(server, sim, data, run, now);
        } else if (!trySkip(server, data, run, now) && npcBids(sim, server.registryAccess(), data, run, now)) {
            WorldSimSavedData.get(server.overworld()).setDirty();
        }
    }

    private static void finish(MinecraftServer server, WorldSim sim, TianhengAuctionData data, Run run, long now) {
        settleLot(sim, data, run.site, run.lots.get(run.active));
        var previous = run.bidders;
        int next = run.continuous ? run.firstUnsettled() : -1;
        if (next < 0) data.stop(run);
        else run.select(next, now, invite(sim, server.registryAccess(), run, run.lots.get(next)));
        for (var bidder : previous) {
            if (!run.bidders.contains(bidder)) sim.leaveAuction(bidder.person(), run.site);
        }
        WorldSimSavedData.get(server.overworld()).setDirty();
    }

    private static boolean npcBids(WorldSim sim, RegistryAccess registry, TianhengAuctionData data, Run run, long now) {
        var lot = run.lots.get(run.active);
        var rules = TianhengMarkets.rules();
        for (int i = 0; i < run.bidders.size(); i++) {
            var bidder = run.bidders.get(i);
            long delay = 20L * (rules.npcReactionMin() + Math.floorMod(bidder.person() + run.day,
                    rules.npcReactionMax() - rules.npcReactionMin() + 1));
            if (now - Math.max(run.opensAt, lot.lastBidAt) < delay) continue;
            String seat = seat(i);
            if (sim.life(bidder.person()).filter(resident -> hasSeat(resident, run.site, seat)
                    && resident.phase().equals("working")).isEmpty()) continue;
            if (bidNpc(sim, registry, data, run.site, lot, bidder.person(), now)) {
                run.passes.clear();
                return true;
            }
        }
        return false;
    }

    private static boolean hasSeat(LifeResidentView resident, String site, String seat) {
        return resident.siteId().equals(site) && resident.reason().equals(TianhengMarkets.AUCTION)
                && resident.targetId().equals(seat);
    }

    private static String seat(int index) { return "tianheng_seat_" + index; }
    private static long ends(Run run) { return run.opensAt + TianhengMarkets.rules().lotTicks(); }
    private static int seconds(long ticks) { return (int) Math.max(0, (ticks + 19) / 20); }

    private static boolean live(Run run, int index, long now) {
        return run != null && index >= 0 && run.active == index && now >= run.opensAt && now < ends(run);
    }

    private static int lotIndex(String id) {
        if (id.length() != LOT_PREFIX.length() + 1 || !id.startsWith(LOT_PREFIX)) return -1;
        int index = id.charAt(LOT_PREFIX.length()) - '0';
        return index >= 0 && index < TianhengMarkets.LOTS ? index : -1;
    }

    private static void releasePrevious(WorldSim sim, TianhengAuctionData data, String site, Lot lot) {
        if (lot.player != null) {
            var receipt = data.receipt(site, lot.player, true);
            receipt.refund = Math.addExact(receipt.refund, lot.price);
        } else if (lot.npc != 0) {
            sim.refundAuctionFunds(TianhengNpcBidders.purchase(site, lot.npc, lot.goods), lot.price);
        }
    }

    private static String claim(ServerPlayer player, TianhengAuctionData data, String site) {
        var receipt = data.receipt(site, player.getUUID(), false);
        if (receipt == null) return "not_ready";
        if (receipt.refund > 0) {
            var refund = EconomyInventory.tianhengReceipt(player, receipt.refund, ItemStack.EMPTY);
            if (!refund.ready()) return refund.result();
            if (!refund.commit()) return "stale";
            receipt.refund = 0;
        } else if (!receipt.awards.isEmpty()) {
            var prize = EconomyInventory.tianhengReceipt(player, 0, receipt.awards.getFirst());
            if (!prize.ready()) return prize.result();
            if (!prize.commit()) return "stale";
            receipt.awards.removeFirst();
        }
        if (receipt.refund == 0 && receipt.awards.isEmpty()) data.receipts.get(site).remove(player.getUUID());
        EconomyRuntime.dirty(player);
        return "claimed";
    }

    static void settleLot(WorldSim sim, TianhengAuctionData data, String site, Lot lot) {
        if (lot.settled) return;
        if (lot.player != null) {
            data.receipt(site, lot.player, true).awards.add(lot.goods.stack().copy());
        } else if (lot.npc != 0 && !sim.deliverAuctionPurchase(TianhengNpcBidders.purchase(site, lot.npc, lot.goods))) {
            releasePrevious(sim, data, site, lot);
            lot.price = 0;
            lot.npc = 0;
        }
        if (lot.price > 0) data.proceeds.merge(site, BigInteger.valueOf(lot.price), BigInteger::add);
        lot.settled = true;
    }

    static boolean bidNpc(WorldSim sim, RegistryAccess registry, TianhengAuctionData data, String site,
                          Lot lot, int person, long now) {
        if (lot.settled || lot.npc == person || lot.npc != 0 && !lot.goods.kind().equals("manual")) return false;
        int price = next(lot);
        var purchase = TianhengNpcBidders.purchase(site, person, lot.goods);
        if (!TianhengNpcBidders.eligible(sim, registry, purchase, price)
                || !TianhengNpcBidders.hold(sim, purchase, price)) return false;
        releasePrevious(sim, data, site, lot);
        lot.price = price;
        lot.player = null;
        lot.npc = person;
        lot.lastBidAt = now;
        return true;
    }

    static int next(Lot lot) {
        if (lot.price == 0) return lot.goods.price();
        long step = Math.max(1, (lot.goods.price() * (long) TianhengMarkets.rules().stepPercent() + 99) / 100);
        long cost = lot.price + step;
        return cost <= TianhengAuctionData.PRICE_LIMIT ? (int) cost : 0;
    }

}
