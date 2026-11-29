package com.example.myvillage.sim.runtime.economy;

import com.example.myvillage.sim.runtime.WorldSimSavedData;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;

/** Stored alongside the world ledger so a bid and its NPC debit share one checkpoint. */
public final class TianhengAuctionData {
    static final int PRICE_LIMIT = 20_000_000;

    record Bidder(int person, String name, String preference) { }
    static final class Lot {
        final TianhengMarkets.Goods goods;
        int price;
        UUID player;
        int npc;
        long lastBidAt;
        boolean settled;

        Lot(TianhengMarkets.Goods goods) { this.goods = goods; }
    }
    record Run(long day, long start, List<Lot> lots, List<Bidder> bidders) { }

    static final class Receipt {
        long refund;
        final List<ItemStack> awards = new ArrayList<>();
    }

    final Map<String, Run> runs = new LinkedHashMap<>();
    final Map<String, Map<UUID, Receipt>> receipts = new LinkedHashMap<>();
    final Map<String, BigInteger> proceeds = new LinkedHashMap<>();

    static TianhengAuctionData get(MinecraftServer server) {
        return WorldSimSavedData.get(server.overworld()).auctions();
    }

    Receipt receipt(String site, UUID player, boolean create) {
        if (!create) return receipts.getOrDefault(site, Map.of()).get(player);
        return receipts.computeIfAbsent(site, key -> new LinkedHashMap<>())
                .computeIfAbsent(player, key -> new Receipt());
    }

    public static TianhengAuctionData load(CompoundTag root, HolderLookup.Provider registries) {
        if (root.getInt("format") != 2) throw new IllegalArgumentException("拍卖档案格式无效");
        var data = new TianhengAuctionData();
        for (Tag value : root.getList("runs", Tag.TAG_COMPOUND)) {
            var tag = (CompoundTag) value;
            var bidders = new ArrayList<Bidder>();
            for (Tag entry : tag.getList("bidders", Tag.TAG_COMPOUND)) {
                var bidder = (CompoundTag) entry;
                bidders.add(new Bidder(bidder.getInt("person"), bidder.getString("name"),
                        bidder.getString("preference")));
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
                if (stack.isEmpty() || lot.goods.price() < 1 || lot.goods.price() > PRICE_LIMIT
                        || !List.of("manual", "herb", "metal").contains(lot.goods.kind())
                        || lot.lastBidAt < 0
                        || lot.price < 0 || lot.price > PRICE_LIMIT
                        || (lot.price > 0) != (lot.player != null || lot.npc != 0)
                        || lot.player != null && lot.npc != 0
                        || lot.npc != 0 && bidders.stream().noneMatch(bidder ->
                                bidder.person() == lot.npc && bidder.preference().equals(lot.goods.kind())))
                    throw new IllegalArgumentException("拍品档案无效");
                lots.add(lot);
            }
            if (tag.getLong("day") < 0 || tag.getLong("start") < 0 || lots.isEmpty() || lots.size() > 3 || bidders.size() > 2)
                throw new IllegalArgumentException("拍卖场次档案无效");
            if (data.runs.put(tag.getString("site"), new Run(tag.getLong("day"), tag.getLong("start"),
                    List.copyOf(lots), List.copyOf(bidders))) != null) throw new IllegalArgumentException("重复拍卖场次");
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

    public CompoundTag save(CompoundTag root, HolderLookup.Provider registries) {
        root.putInt("format", 2);
        var all = new ListTag();
        runs.forEach((site, run) -> {
            var tag = new CompoundTag();
            tag.putString("site", site);
            tag.putLong("day", run.day());
            tag.putLong("start", run.start());
            var bidders = new ListTag();
            for (var bidder : run.bidders()) {
                var row = new CompoundTag();
                row.putInt("person", bidder.person());
                row.putString("name", bidder.name());
                row.putString("preference", bidder.preference());
                bidders.add(row);
            }
            tag.put("bidders", bidders);
            var lots = new ListTag();
            for (var lot : run.lots()) {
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
                lots.add(row);
            }
            tag.put("lots", lots);
            all.add(tag);
        });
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
