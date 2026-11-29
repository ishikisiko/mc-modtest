package com.example.myvillage.sim.runtime.economy;

import com.example.myvillage.sim.runtime.WorldSimSavedData;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;

/** Stored alongside the world ledger so a bid and its NPC debit share one checkpoint. */
public final class TianhengAuctionData {
    static final int PRICE_LIMIT = 20_000_000;
    private static final int FORMAT = 3;

    record Bidder(int person, String name) { }

    static final class Lot {
        final TianhengMarkets.Goods goods;
        int price;
        UUID player;
        int npc;
        long lastBidAt;
        boolean settled, skipped;

        Lot(TianhengMarkets.Goods goods) { this.goods = goods; }
    }

    static final class Run {
        final long id, day, month;
        final String site;
        final UUID owner;
        final ResourceLocation school;
        final List<Lot> lots;
        final Set<UUID> passes = new HashSet<>();
        int active = -1;
        long opensAt;
        boolean continuous;
        List<Bidder> bidders = List.of();

        Run(long id, String site, long day, long month, UUID owner, ResourceLocation school, List<Lot> lots) {
            this.id = id;
            this.site = site;
            this.day = day;
            this.month = month;
            this.owner = owner;
            this.school = school;
            this.lots = List.copyOf(lots);
        }

        int firstUnsettled() {
            for (int i = 0; i < lots.size(); i++) if (!lots.get(i).settled) return i;
            return -1;
        }

        void select(int index, long opensAt, List<Bidder> bidders) {
            active = index;
            this.opensAt = opensAt;
            this.bidders = List.copyOf(bidders);
            passes.clear();
        }

        boolean canSkip(Collection<UUID> players, boolean npcInterested) {
            return active >= 0 && lots.get(active).price == 0 && !npcInterested
                    && !players.isEmpty() && passes.containsAll(players);
        }
    }

    static final class Receipt {
        long refund;
        final List<ItemStack> awards = new ArrayList<>();
    }

    private long nextId = 1;
    private final Map<Long, Run> runs = new LinkedHashMap<>();
    private final Map<String, Run> regular = new LinkedHashMap<>();
    private final Map<UUID, Run> themed = new LinkedHashMap<>();
    private final Map<String, Run> running = new LinkedHashMap<>();
    final Map<String, Map<UUID, Receipt>> receipts = new LinkedHashMap<>();
    final Map<String, BigInteger> proceeds = new LinkedHashMap<>();

    static TianhengAuctionData get(MinecraftServer server) {
        return WorldSimSavedData.get(server.overworld()).auctions();
    }

    Run run(String site, long id) {
        var run = runs.get(id);
        return run == null || !run.site.equals(site) ? null : run;
    }

    Run regular(String site) { return regular.get(site); }
    Run theme(UUID owner) { return themed.get(owner); }
    Run running(String site) { return running.get(site); }

    List<Run> running() { return List.copyOf(running.values()); }

    Run prepare(String site, long day, long month, UUID owner, ResourceLocation school, List<TianhengMarkets.Goods> goods) {
        var previous = owner == null ? regular(site) : theme(owner);
        if (previous != null && (previous.active >= 0 || (owner == null ? previous.day >= day : previous.month >= month))) {
            throw new IllegalArgumentException(owner == null ? "auction_in_progress" : "theme_used");
        }
        var run = new Run(nextId, site, day, month, owner, school, goods.stream().map(Lot::new).toList());
        validate(run);
        nextId = Math.incrementExact(nextId);
        if (previous != null) runs.remove(previous.id);
        runs.put(run.id, run);
        if (owner == null) regular.put(site, run);
        else themed.put(owner, run);
        return run;
    }

    boolean start(Run run, int index, boolean continuous, long opensAt, List<Bidder> bidders) {
        if (runs.get(run.id) != run || running(run.site) != null || index < 0
                || index >= run.lots.size() || run.lots.get(index).settled) return false;
        run.continuous = continuous;
        run.select(index, opensAt, bidders);
        running.put(run.site, run);
        return true;
    }

    void stop(Run run) {
        running.remove(run.site, run);
        run.continuous = false;
        run.select(-1, 0, List.of());
    }

    Receipt receipt(String site, UUID player, boolean create) {
        if (!create) return receipts.getOrDefault(site, Map.of()).get(player);
        return receipts.computeIfAbsent(site, key -> new LinkedHashMap<>())
                .computeIfAbsent(player, key -> new Receipt());
    }

    public static TianhengAuctionData load(CompoundTag root, HolderLookup.Provider registries) {
        if (root.getInt("format") != FORMAT) throw new IllegalArgumentException("拍卖档案格式无效");
        var data = new TianhengAuctionData();
        data.nextId = root.getLong("next_id");
        if (data.nextId < 1) throw new IllegalArgumentException("拍卖场次编号无效");
        for (Tag value : root.getList("runs", Tag.TAG_COMPOUND)) {
            var run = readRun((CompoundTag) value, registries);
            if (run.id >= data.nextId || data.runs.putIfAbsent(run.id, run) != null
                    || (run.owner == null ? data.regular.putIfAbsent(run.site, run) : data.themed.putIfAbsent(run.owner, run)) != null
                    || run.active >= 0 && data.running.putIfAbsent(run.site, run) != null)
                throw new IllegalArgumentException("重复拍卖场次");
        }
        for (Tag entry : root.getList("receipts", Tag.TAG_COMPOUND)) {
            var row = (CompoundTag) entry;
            var receipt = data.receipt(row.getString("site"), row.getUUID("player"), true);
            receipt.refund = row.getLong("refund");
            if (receipt.refund < 0) throw new IllegalArgumentException("拍卖退款档案无效");
            for (Tag award : row.getList("awards", Tag.TAG_COMPOUND)) {
                var stack = ItemStack.parseOptional(registries, (CompoundTag) award);
                if (stack.isEmpty()) throw new IllegalArgumentException("拍卖领取档案无效");
                receipt.awards.add(stack);
            }
        }
        var sales = root.getCompound("proceeds");
        for (String site : sales.getAllKeys()) {
            String value = sales.getString(site);
            if (!value.matches("0|[1-9][0-9]*")) throw new IllegalArgumentException("拍卖货款档案无效");
            data.proceeds.put(site, new BigInteger(value));
        }
        return data;
    }

    private static Run readRun(CompoundTag tag, HolderLookup.Provider registries) {
        var bidders = new ArrayList<Bidder>();
        for (Tag entry : tag.getList("bidders", Tag.TAG_COMPOUND)) {
            var bidder = (CompoundTag) entry;
            bidders.add(new Bidder(bidder.getInt("person"), bidder.getString("name")));
        }
        var lots = new ArrayList<Lot>();
        for (Tag entry : tag.getList("lots", Tag.TAG_COMPOUND)) {
            var row = (CompoundTag) entry;
            var stack = ItemStack.parseOptional(registries, row.getCompound("item"));
            var lot = new Lot(new TianhengMarkets.Goods(row.getString("id"), row.getString("name"),
                    row.getString("detail"), row.getString("kind"), stack, row.getInt("opening")));
            lot.price = row.getInt("price");
            lot.player = row.hasUUID("player") ? row.getUUID("player") : null;
            lot.npc = row.getInt("npc");
            lot.lastBidAt = row.getLong("last_bid_at");
            lot.settled = row.getBoolean("settled");
            lot.skipped = row.getBoolean("skipped");
            lots.add(lot);
        }
        var school = tag.contains("school", Tag.TAG_STRING) ? ResourceLocation.parse(tag.getString("school")) : null;
        var owner = tag.hasUUID("owner") ? tag.getUUID("owner") : null;
        var run = new Run(tag.getLong("id"), tag.getString("site"), tag.getLong("day"), tag.getLong("month"), owner, school, lots);
        run.select(tag.getInt("active"), tag.getLong("opens_at"), bidders);
        run.continuous = tag.getBoolean("continuous");
        validate(run);
        return run;
    }

    private static void validate(Run run) {
        if (run.id < 1 || run.site.isBlank() || run.day < 0 || run.month < 0 || (run.owner == null) != (run.school == null)
                || run.lots.size() != TianhengMarkets.LOTS || run.active < -1 || run.active >= run.lots.size()
                || run.opensAt < 0 || run.bidders.size() > 2
                || run.active < 0 && (run.opensAt != 0 || run.continuous || !run.bidders.isEmpty())
                || run.bidders.stream().anyMatch(bidder -> bidder.person() < 1 || bidder.name().length() > 64)
                || run.bidders.stream().map(Bidder::person).distinct().count() != run.bidders.size()) {
            throw new IllegalArgumentException("拍卖场次档案无效");
        }
        var ids = new HashSet<String>();
        for (int i = 0; i < run.lots.size(); i++) {
            var lot = run.lots.get(i);
            boolean active = run.active == i;
            if (!ids.add(lot.goods.id()) || lot.goods.stack().isEmpty()
                    || !List.of("manual", "herb", "metal").contains(lot.goods.kind())
                    || lot.goods.price() < 1 || lot.goods.price() > PRICE_LIMIT
                    || lot.lastBidAt < 0 || lot.price < 0 || lot.price > PRICE_LIMIT
                    || lot.price > 0 && (lot.price < lot.goods.price() || !active && !lot.settled)
                    || (lot.price > 0) != (lot.player != null || lot.npc != 0)
                    || lot.npc < 0 || lot.player != null && lot.npc != 0 || active && lot.settled
                    || lot.skipped && (!lot.settled || lot.price != 0)
                    || active && lot.npc != 0 && run.bidders.stream().noneMatch(bidder -> bidder.person() == lot.npc))
                throw new IllegalArgumentException("拍品档案无效");
        }
    }

    public CompoundTag save(CompoundTag root, HolderLookup.Provider registries) {
        root.putInt("format", FORMAT);
        root.putLong("next_id", nextId);
        var all = new ListTag();
        for (var run : runs.values()) {
            var tag = new CompoundTag();
            tag.putLong("id", run.id);
            tag.putString("site", run.site);
            tag.putLong("day", run.day);
            tag.putLong("month", run.month);
            if (run.owner != null) {
                tag.putUUID("owner", run.owner);
                tag.putString("school", run.school.toString());
            }
            tag.putInt("active", run.active);
            tag.putLong("opens_at", run.opensAt);
            tag.putBoolean("continuous", run.continuous);
            var bidders = new ListTag();
            for (var bidder : run.bidders) {
                var row = new CompoundTag();
                row.putInt("person", bidder.person());
                row.putString("name", bidder.name());
                bidders.add(row);
            }
            tag.put("bidders", bidders);
            var lots = new ListTag();
            for (var lot : run.lots) {
                var row = new CompoundTag();
                row.put("item", lot.goods.stack().save(registries));
                row.putString("id", lot.goods.id());
                row.putString("name", lot.goods.title());
                row.putString("detail", lot.goods.description());
                row.putString("kind", lot.goods.kind());
                row.putInt("opening", lot.goods.price());
                row.putInt("price", lot.price);
                if (lot.player != null) row.putUUID("player", lot.player);
                row.putInt("npc", lot.npc);
                row.putLong("last_bid_at", lot.lastBidAt);
                row.putBoolean("settled", lot.settled);
                row.putBoolean("skipped", lot.skipped);
                lots.add(row);
            }
            tag.put("lots", lots);
            all.add(tag);
        }
        root.put("runs", all);
        var pending = new ListTag();
        receipts.forEach((site, owners) -> owners.forEach((owner, receipt) -> {
            var row = new CompoundTag();
            row.putString("site", site);
            row.putUUID("player", owner);
            row.putLong("refund", receipt.refund);
            var awards = new ListTag();
            for (var item : receipt.awards) awards.add(item.save(registries));
            row.put("awards", awards);
            pending.add(row);
        }));
        root.put("receipts", pending);
        var sales = new CompoundTag();
        proceeds.forEach((site, value) -> sales.putString(site, value.toString()));
        root.put("proceeds", sales);
        return root;
    }
}
