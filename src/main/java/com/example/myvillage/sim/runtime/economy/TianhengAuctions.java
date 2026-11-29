package com.example.myvillage.sim.runtime.economy;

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
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.RegistryAccess;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

public final class TianhengAuctions {
    public static final String OPEN = "start";
    public static final String CLAIM = "claim";
    public static final int IDLE = 0, PREVIEW = 1, LIVE = 2, SOLD = 3, PASSED = 4, STARTABLE = 5, CLAIMABLE = 6;
    public static final int YOU = 1, OTHER_PLAYER = 2, NPC = 3;
    record Opening(long run, List<String> bidders, List<EconomyMenu.Row> rows) { }
    public record Quote(int state, int price, int next, int seconds, int leader) {
        static final Quote NONE = new Quote(IDLE, 0, 0, 0, 0);
    }

    private TianhengAuctions() { }

    static Opening opening(ServerPlayer player, String site) {
        var server = player.getServer();
        var data = TianhengAuctionData.get(server);
        update(server, data, site);
        var run = data.runs.get(site);
        var rows = new ArrayList<EconomyMenu.Row>();
        if (run == null || finished(run) && run.day() < EconomyRuntime.day(player)) {
            rows.add(action(OPEN, "开始本场拍卖", "开场后先看拍品，随后按顺序竞价。每座城每天开一场。"));
            run = null;
        } else {
            for (int i = 0; i < run.lots().size(); i++) {
                var row = run.lots().get(i).goods.row();
                rows.add(new EconomyMenu.Row("lot/" + i, row.name(), row.item(), row.count(), 0, row.cost(), row.detail()));
            }
        }
        rows.add(action(CLAIM, "领取成交物和退款", "未领拍品和被超价退回的灵石会留在本城。"));
        return new Opening(run == null ? 0 : run.start(), run == null ? List.of()
                : run.bidders().stream().map(Bidder::name).toList(), List.copyOf(rows));
    }

    private static EconomyMenu.Row action(String id, String name, String detail) {
        return new EconomyMenu.Row(id, name, "minecraft:air", 0, 0, 0, detail);
    }

    static String act(ServerPlayer player, String site, long start, String action, int price) {
        var server = player.getServer();
        var data = TianhengAuctionData.get(server);
        update(server, data, site);
        return switch (action) {
            case OPEN -> start(player, data, site);
            case CLAIM -> claim(player, data, site);
            default -> bid(player, data, site, start, lotIndex(action), price);
        };
    }

    private static String start(ServerPlayer player, TianhengAuctionData data, String siteId) {
        long day = EconomyRuntime.day(player);
        var old = data.runs.get(siteId);
        if (old != null && !finished(old)) return "started";
        if (old != null && day <= old.day()) return "stale";
        var sim = WorldSimRuntime.sim().orElseThrow();
        var site = sim.lifeSite(siteId).orElseThrow();
        long now = player.serverLevel().getGameTime();
        var goods = TianhengMarkets.lots(player.registryAccess(), site.regionId(),
                player.serverLevel().getSeed() ^ Long.rotateLeft(day, 17) ^ siteId.hashCode());
        if (goods.size() != 3) return "unavailable";
        var bidders = invite(sim, player.registryAccess(), site, goods);
        data.runs.put(siteId, new Run(day, now, goods.stream().map(Lot::new).toList(), bidders));
        EconomyRuntime.dirty(player);
        return "started";
    }

    private static List<Bidder> invite(WorldSim sim, RegistryAccess registry, LifeSite site,
                                       List<TianhengMarkets.Goods> goods) {
        var entrance = site.place("tianheng_auction").orElseThrow();
        var roster = sim.lifeResidents().stream().filter(r -> r.siteId().equals(site.id()))
                .filter(r -> Set.of("herbalist", "smith", "innkeeper", "alchemist", "rogue", "visitor", "spirit_grower")
                        .contains(r.role()))
                .sorted(Comparator.comparingDouble((LifeResidentView r) -> {
                    double dx = r.x() - entrance.x(), dz = r.z() - entrance.z();
                    return dx * dx + dz * dz;
                }).thenComparingInt(LifeResidentView::personId)).toList();
        var bidders = new ArrayList<Bidder>();
        var invitedShops = new HashSet<String>();
        for (var resident : roster) {
            var person = sim.person(resident.personId()).filter(p -> p.alive()).orElse(null);
            if (person == null) continue;
            var selected = goods.stream().filter(lot -> !invitedShops.contains(lot.kind()))
                    .filter(lot -> TianhengNpcBidders.eligible(sim, registry,
                            TianhengNpcBidders.purchase(site.id(), person.id(), lot), lot.price()))
                    .min(Comparator.comparing(lot -> lot.kind().equals("manual"))).orElse(null);
            if (selected == null || !sim.visitAuction(person.id(), site.id(), "tianheng_seat_" + bidders.size())) continue;
            if (!selected.kind().equals("manual")) invitedShops.add(selected.kind());
            bidders.add(new Bidder(person.id(), person.name(), selected.kind()));
            if (bidders.size() == 2) break;
        }
        return List.copyOf(bidders);
    }

    private static String bid(ServerPlayer player, TianhengAuctionData data, String site, long start, int index, int price) {
        var run = data.runs.get(site);
        if (run == null || run.start() != start || index < 0 || index >= run.lots().size()) return "stale";
        var lot = run.lots().get(index);
        int cost = next(lot);
        long now = player.serverLevel().getGameTime();
        if (now < begins(run, index) || now >= ends(run, index) || lot.settled || cost <= 0
                || price != cost || player.getUUID().equals(lot.player)) return "stale";
        var payment = EconomyInventory.tianhengPayment(player, cost, ItemStack.EMPTY);
        if (!payment.ready()) return payment.result();
        if (!payment.commit()) return "stale";
        releasePrevious(WorldSimRuntime.sim().orElseThrow(), data, site, lot);
        lot.price = cost;
        lot.player = player.getUUID();
        lot.npc = 0;
        lot.lastBidAt = now;
        EconomyRuntime.dirty(player);
        return "bid_placed";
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

    static Quote quote(ServerPlayer player, String site, long start, String id) {
        var data = TianhengAuctionData.get(player.getServer());
        var run = data.runs.get(site);
        if (id.equals(CLAIM)) {
            var pending = data.receipt(site, player.getUUID(), false);
            return pending == null ? Quote.NONE : new Quote(CLAIMABLE, 0, 0, 0, 0);
        }
        if (id.equals(OPEN)) {
            return run == null || !finished(run) || run.day() < EconomyRuntime.day(player)
                    ? new Quote(STARTABLE, 0, 0, 0, 0) : Quote.NONE;
        }
        int i = lotIndex(id);
        if (run == null || run.start() != start || i < 0 || i >= run.lots().size()) return Quote.NONE;
        var lot = run.lots().get(i);
        long now = player.serverLevel().getGameTime();
        int leader = 0;
        if (lot.player != null) leader = lot.player.equals(player.getUUID()) ? YOU : OTHER_PLAYER;
        else if (lot.npc != 0) {
            for (int k = 0; k < run.bidders().size(); k++) if (run.bidders().get(k).person() == lot.npc) leader = NPC + k;
        }
        if (lot.settled || now >= ends(run, i))
            return new Quote(lot.price > 0 ? SOLD : PASSED, lot.price, 0, 0, leader);
        if (now < begins(run, i))
            return new Quote(PREVIEW, 0, lot.goods.price(), seconds(begins(run, i) - now), 0);
        return new Quote(LIVE, lot.price, next(lot), seconds(ends(run, i) - now), leader);
    }

    static void tick(ServerTickEvent.Post event) {
        var server = event.getServer();
        if (server.getTickCount() % 20 != 0 || WorldSimRuntime.sim().isEmpty()) return;
        var data = TianhengAuctionData.get(server);
        for (String site : data.runs.keySet()) update(server, data, site);
    }

    private static void update(MinecraftServer server, TianhengAuctionData data, String site) {
        var run = data.runs.get(site);
        if (run == null || finished(run)) return;
        long now = server.overworld().getGameTime();
        var sim = WorldSimRuntime.sim().orElse(null);
        if (sim == null) return;
        boolean changed = false;
        for (int i = 0; i < run.lots().size(); i++) {
            var lot = run.lots().get(i);
            if (lot.settled || now < begins(run, i)) continue;
            if (now >= ends(run, i)) {
                settleLot(sim, data, site, lot);
                changed = true;
            } else {
                changed |= npcBids(sim, server.registryAccess(), data, site, run, i, lot, now);
            }
        }
        if (finished(run)) {
            for (var bidder : run.bidders()) changed |= sim.leaveAuction(bidder.person(), site);
        }
        if (changed) WorldSimSavedData.get(server.overworld()).setDirty();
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

    private static boolean npcBids(WorldSim sim, RegistryAccess registry, TianhengAuctionData data,
                                   String site, Run run, int i, Lot lot, long now) {
        var rules = TianhengMarkets.rules();
        for (int j = 0; j < run.bidders().size(); j++) {
            var bidder = run.bidders().get(j);
            long delay = 20L * (rules.npcReactionMin() + Math.floorMod(bidder.person() + run.day(),
                    rules.npcReactionMax() - rules.npcReactionMin() + 1));
            if (!bidder.preference().equals(lot.goods.kind())
                    || now - Math.max(begins(run, i), lot.lastBidAt) < delay) continue;
            String seat = "tianheng_seat_" + j;
            if (sim.life(bidder.person()).filter(resident -> resident.siteId().equals(site)
                    && resident.reason().equals(TianhengMarkets.AUCTION) && resident.targetId().equals(seat)
                    && resident.phase().equals("working")).isEmpty()) continue;
            if (bidNpc(sim, registry, data, site, lot, bidder.person(), now)) return true;
        }
        return false;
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

    private static int lotIndex(String id) {
        return switch (id) {
            case "lot/0" -> 0;
            case "lot/1" -> 1;
            case "lot/2" -> 2;
            default -> -1;
        };
    }

    private static boolean finished(Run run) { return run.lots().stream().allMatch(lot -> lot.settled); }
    private static long begins(Run run, int i) {
        return run.start() + TianhengMarkets.rules().previewTicks() + (long) i * TianhengMarkets.rules().lotTicks();
    }
    private static long ends(Run run, int i) { return begins(run, i) + TianhengMarkets.rules().lotTicks(); }
    private static int seconds(long ticks) { return (int) ((ticks + 19) / 20); }
}
