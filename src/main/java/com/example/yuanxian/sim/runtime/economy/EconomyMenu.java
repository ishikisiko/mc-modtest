package com.example.yuanxian.sim.runtime.economy;

import com.example.yuanxian.sim.WorldSim;
import com.example.yuanxian.sim.runtime.WorldSimRuntime;
import com.example.yuanxian.sim.runtime.commerce.*;
import com.example.yuanxian.sim.economy.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/** 无临时物品槽；每个菜单拥有独立 nonce 和一次性请求序号。 */
public final class EconomyMenu extends AbstractContainerMenu {
    /** 开启界面的数据包限 32600 字节，开场货单按这个行数封顶。换页签后的长货单另走一包。 */
    static final int OPENING_ROWS = 48;
    static final int MAX_ROWS = 512;
    /** 预览只用于展示。指名交易给出一本，按条件寻访给出候选范围，成交仍按服务端行号核对。 */
    public record Row(String id, String name, String item, int count, int quality, int cost, String detail,
                      int requiredTier, List<ResourceLocation> techniques) {
        public Row(String id, String name, String item, int count, int quality, int cost, String detail, int requiredTier) {
            this(id, name, item, count, quality, cost, detail, requiredTier, List.of());
        }
        public Row(String id, String name, String item, int count, int quality, int cost, String detail) {
            this(id, name, item, count, quality, cost, detail, 0);
        }
        public Row {
            techniques = List.copyOf(techniques);
            if (id.length() > 96 || name.length() > 96 || item.length() > 160 || detail.length() > 320
                    || count < 0 || count > 10000 || quality < 0 || quality > 4 || cost < 0
                    || requiredTier < 0 || requiredTier > 20 || techniques.size() > MAX_ROWS)
                throw new IllegalArgumentException("兑换行越界");
        }
    }
    public static final List<String> STATUS = List.of("ok", "accepted", "completed", "exchanged", "not_member", "rank_too_low", "insufficient_contribution", "inventory_full", "missing_items", "task_active", "task_done_today", "not_ready", "wrong_board", "stale", "busy", "unavailable", "purchased", "bid_placed", "claimed",
            "auction_started", "auction_in_progress", "theme_used", "supply_locked", "supply_limit", "supply_hostile",
            "supply_standing", "manual_requirements", "tribute_missing", "book_ordered", "book_cancelled", "already_known");
    private final Inventory inventory;
    public final BlockPos pos;
    public final boolean linlang;
    public final String site;
    public final int sectId;
    public final long token;
    long day;
    public List<Row> rows;
    public String marketView;
    private List<String> bidders;
    private static final List<String> SECT_BANDS = List.of("", "branch", "headquarters", "main");
    private static final int BASE_SLOTS = 14;
    private static final int QUOTE_SLOTS = 7;
    private final ContainerData data;
    private int lastAction = Integer.MIN_VALUE;
    public EconomyMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buf) {
        this(id, inventory, buf.readBlockPos(), buf.readBoolean(), buf.readUtf(96), buf.readVarInt(), buf.readVarLong(), buf.readLong(), readRows(buf), readBidders(buf), buf.readUtf(96));
    }
    public EconomyMenu(int id, Inventory inventory, BlockPos pos, boolean linlang, String site, int sectId, long day, long token, List<Row> rows, List<String> bidders, String marketView) {
        super(com.example.yuanxian.sim.runtime.commerce.CommerceMenus.ECONOMY.get(), id);
        this.inventory = inventory; this.pos = pos.immutable(); this.linlang = linlang; this.site = site; this.sectId = sectId; this.day = day; this.token = token; this.rows = List.copyOf(rows);
        if (rows.size() > OPENING_ROWS || rows.isEmpty() || site.length() > 96 || day < 0) throw new IllegalArgumentException("兑换菜单无效");
        this.marketView = marketView;
        this.bidders = List.copyOf(bidders);
        if (bidders.size() > 2) throw new IllegalArgumentException("拍卖菜单无效");
        data = new SimpleContainerData(BASE_SLOTS + (auction() ? QUOTE_SLOTS * rows.size() : 0));
        addDataSlots(data);
        for (int slot = 0; slot < 36; slot++) addSlot(new HiddenSlot(inventory, slot));
    }

    void receiveRows(EconomyRowsPayload payload) {
        if (auction() || payload.menuId() != containerId || payload.token() != token) return;
        rows = payload.rows();
        marketView = payload.view();
    }

    /** 先送新货单，再由 broadcastChanges 推进序号，按旧货单发来的意图会因序号不符被拒。 */
    private void show(ServerPlayer player, WorldSim sim, String view) {
        day = EconomyRuntime.day(player);
        rows = List.copyOf(EconomyRuntime.counterRows(player, sim, site, sectId, view, day));
        marketView = view;
        PacketDistributor.sendToPlayer(player, new EconomyRowsPayload(containerId, token, rows, view));
    }
    public boolean townStore() { return sectId == EconomyRuntime.TOWN_STORE; }
    public boolean auction() { return sectId == EconomyRuntime.AUCTION; }
    public List<String> bidders() { return bidders; }

    void receiveAuctionBidders(AuctionRosterPayload payload) {
        if (auction() && payload.menuId() == containerId && payload.token() == token) bidders = payload.bidders();
    }

    public TianhengAuctions.Quote auctionQuote(int row) {
        int base = BASE_SLOTS + row * QUOTE_SLOTS;
        return new TianhengAuctions.Quote(data.get(base), intAt(base + 1), intAt(base + 3),
                data.get(base + 5), data.get(base + 6));
    }

    private int intAt(int slot) { return (data.get(slot) & 65535) | (data.get(slot + 1) & 65535) << 16; }
    private void putInt(int slot, int value) { data.set(slot, value & 65535); data.set(slot + 1, value >>> 16); }

    private void updateAuction(ServerPlayer player) {
        var view = TianhengAuctions.view(player, site, day);
        var names = TianhengAuctions.names(view.run());
        if (!bidders.equals(names)) {
            bidders = names;
            PacketDistributor.sendToPlayer(player,
                    new AuctionRosterPayload(containerId, token, names));
        }
        for (int i = 0; i < rows.size(); i++) {
            var quote = view.quote(rows.get(i).id());
            int base = BASE_SLOTS + i * QUOTE_SLOTS;
            data.set(base, quote.state());
            putInt(base + 1, quote.price());
            putInt(base + 3, quote.next());
            data.set(base + 5, quote.seconds());
            data.set(base + 6, quote.leader());
        }
    }

    public int supplyTier() { return data.get(9); }
    public int standing() { return data.get(10); }
    public boolean ownSect() { return data.get(11) != 0; }
    public int supplyPoints() { return data.get(12); }
    public String sectSupplyLabel() {
        int band = data.get(13);
        if (band < 1 || band >= SECT_BANDS.size()) return "供货 0 档";
        String name = List.of("", "分宗", "总舵", "主宗").get(band);
        int tier = supplyTier();
        var tiers = com.example.yuanxian.sim.commerce.SupplyRules.get().sectTiers().get(SECT_BANDS.get(band));
        return name + " " + tier + " 档" + (tier > 0 ? " · " + tiers.get(tier - 1).name() : "");
    }
    public boolean sectSupply() { return linlang && sectId >= 0; }
    /** 升到这一档要的信誉，超过最高档时为 0。 */
    public int supplyTarget(int tier) {
        var rules = com.example.yuanxian.sim.commerce.SupplyRules.get();
        int band = data.get(13);
        if (!townStore() && (band < 1 || band >= SECT_BANDS.size())) return 0;
        var tiers = townStore() ? rules.townTiers() : rules.sectTiers().get(SECT_BANDS.get(band));
        int at = townStore() ? tier : tier - 1;
        return at < 0 || at >= tiers.size() ? 0 : tiers.get(at).points();
    }
    public static String supplyStatus(String reason) {
        return switch (reason) {
            case "supply_locked" -> "供货档位未达要求";
            case "supply_limit" -> "已达当前限额";
            case "supply_hostile" -> "该宗门当前拒绝与你交易";
            case "supply_standing" -> "与该宗门的交情未达要求";
            case "manual_requirements" -> "需达到修炼境界并习得前置功法";
            case "tribute_missing" -> "背包缺少指定的极品贡品";
            case "book_ordered" -> "寻书订单已受理";
            case "book_cancelled" -> "已取消寻访并退还半数定金";
            case "already_known" -> "你已习得这本功法";
            default -> "";
        };
    }
    public int sequence() { return data.get(0); }
    public String status() { return STATUS.get(Math.clamp(data.get(1), 0, STATUS.size() - 1)); }
    public int contribution() { return (data.get(2) & 65535) | (data.get(3) & 65535) << 16; }
    public int reputation() { return (data.get(4) & 65535) | (data.get(5) & 65535) << 16; }
    public int progress() { return data.get(6); }
    public boolean activeTask() { return data.get(7) != 0; }
    public int activeRow() { return data.get(7) - 1; }
    public boolean canAccept() { return data.get(8) == 1; }
    private void result(String reason) { int index = STATUS.indexOf(reason); data.set(1, index < 0 ? STATUS.indexOf("unavailable") : index); }
    @Override public boolean stillValid(Player player) { return player == inventory.player && (player.level().isClientSide() || player instanceof ServerPlayer p && EconomyRuntime.valid(p, pos, linlang, site, sectId)); }
    @Override public ItemStack quickMoveStack(Player player, int slot) { return ItemStack.EMPTY; }
    public void act(ServerPlayer player, EconomyIntentPayload intent) {
        if (player != inventory.player || player.containerMenu != this || intent.menuId() != containerId || intent.token() != token || intent.sequence() != sequence() || intent.row() >= rows.size()) return;
        if (sequence() >= 30000) { player.closeContainer(); return; }
        data.set(0, sequence() + 1);
        if (!stillValid(player)) { player.closeContainer(); return; }
        if (!auction() && intent.operation() != EconomyIntentPayload.DEFAULT) { result("stale"); broadcastChanges(); return; }
        var sim = WorldSimRuntime.sim().orElseThrow();
        if ((long) player.tickCount - lastAction < sim.playerEconomyRules().actionIntervalTicks()) { result("busy"); broadcastChanges(); return; }
        lastAction = player.tickCount;
        String owner = player.getUUID().toString(); var row = rows.get(intent.row());
        try {
            boolean counted = row.id().startsWith("proc/") || row.id().startsWith("shelf/");
            if (!auction() && !counted && intent.quote() != 0) {
                result("stale");
                broadcastChanges();
                return;
            }
            if ((townStore() || sectSupply()) && row.id().startsWith(SupplyCounters.NAV)) {
                show(player, sim, row.id().substring(SupplyCounters.NAV.length()));
                result("ok");
                broadcastChanges();
                return;
            }
            if (townStore()) {
                String outcome = marketView.equals("store") ? TianhengMarkets.buy(player, site, day, row)
                        : SupplyCounters.townAct(player, sim, this, row);
                result(outcome);
                boolean ordered = List.of("book_ordered", "claimed", "book_cancelled").contains(outcome);
                show(player, sim, ordered ? SupplyCounters.BOOKS : marketView);
            } else if (auction()) {
                String outcome = TianhengAuctions.act(player, this, row.id(), intent);
                if (player.containerMenu != this) return;
                result(outcome);
            } else if (!linlang && row.id().startsWith("expedition/")) {
                com.example.yuanxian.quest.QuestRuntime.atBoard(player, pos, site, row.id().substring("expedition/".length()));
                result("ok");
            } else if (sectSupply()) {
                result(SupplyCounters.sectAct(player, sim, this, row, intent.quote()));
                show(player, sim, marketView);
            } else {
                var active = sim.townTask(owner);
                if (active.isEmpty()) {
                    if (EconomyRuntime.day(player) != day) { result("stale"); broadcastChanges(); return; }
                    sim.acceptTownTask(owner, player.getGameProfile().getName(), site, row.id(), day); result("accepted");
                } else {
                    var a = active.get();
                    if (!a.taskId().equals(row.id()) || !a.siteId().equals(site)) throw new IllegalArgumentException("wrong_board");
                    var task = sim.playerEconomyRules().task(a.taskId());
                    var required = task.kind().equals("supply") ? new ItemStack(CommerceInventory.item(task.item())) : ItemStack.EMPTY;
                    var plan = EconomyInventory.reward(player, a.reward(), required, task.kind().equals("supply") ? task.count() : 0, false,
                            task.gift().isEmpty() ? ItemStack.EMPTY : new ItemStack(CommerceInventory.item(task.gift())));
                    if (!plan.ready()) result(plan.result());
                    else result(sim.completeTownTask(owner, site, a, plan::commit) ? "completed" : "stale");
                }
            }
            if (!auction()) EconomyRuntime.dirty(player);
            player.getInventory().setChanged();
        } catch (IllegalArgumentException error) { result(error.getMessage()); }
        broadcastChanges();
    }
    @Override public void broadcastChanges() {
        if (inventory.player instanceof ServerPlayer player) {
            var sim = WorldSimRuntime.sim().orElse(null);
            if (sim != null && (townStore() || auction())) {
                String owner = player.getUUID().toString();
                data.set(9, sim.townSupplyTier(owner));
                data.set(12, sim.townSupplyPoints(owner));
                if (auction()) updateAuction(player);
            } else if (sim != null && sectSupply()) {
                var account = sim.sectSupplyAccount(player.getUUID().toString(), sectId);
                data.set(9, account.tier());
                data.set(10, account.standing());
                data.set(11, account.member() ? 1 : 0);
                data.set(12, account.points());
                data.set(13, SECT_BANDS.indexOf(account.band()));
                putInt(2, account.contribution());
            } else if (sim != null) {
                int merit = sim.playerMember(player.getUUID().toString()).map(m -> m.contribution()).orElse(0), rep = sim.jianghuReputation(player.getUUID().toString());
                data.set(2, merit & 65535); data.set(3, merit >>> 16); data.set(4, rep & 65535); data.set(5, rep >>> 16);
                var task = sim.townTask(player.getUUID().toString()); data.set(6, task.map(TownAssignment::progress).orElse(0));
                int active = 0; if (task.isPresent()) { active = -1; for (int i = 0; i < rows.size(); i++) if (rows.get(i).id().equals(task.get().taskId()) && task.get().siteId().equals(site)) active = i + 1; }
                data.set(7, active); data.set(8, sim.townTaskAvailable(player.getUUID().toString(), site, EconomyRuntime.day(player)) ? 1 : 0);
                if (!linlang && active == 0 && data.get(8) == 0 && status().equals("ok")) result("task_done_today");
            }
        }
        super.broadcastChanges();
    }
    public static void writeOpening(RegistryFriendlyByteBuf buf, BlockPos pos, boolean linlang, String site, int sect, long day, long token, List<Row> rows, List<String> bidders, String marketView) {
        if (rows.size() > OPENING_ROWS) throw new IllegalArgumentException("开场货单行数越界");
        buf.writeBlockPos(pos); buf.writeBoolean(linlang); buf.writeUtf(site, 96); buf.writeVarInt(sect); buf.writeVarLong(day); buf.writeLong(token); writeRows(buf, rows);
        buf.writeVarInt(bidders.size());
        for (String bidder : bidders) buf.writeUtf(bidder, 64);
        buf.writeUtf(marketView, 96);
    }
    static void writeRows(RegistryFriendlyByteBuf buf, List<Row> rows) {
        if (rows.isEmpty() || rows.size() > MAX_ROWS || rows.stream().mapToInt(row -> row.techniques().size()).sum() > MAX_ROWS)
            throw new IllegalArgumentException("兑换行数或书目越界");
        buf.writeVarInt(rows.size());
        for (var row : rows) {
            buf.writeUtf(row.id(), 96);
            buf.writeUtf(row.name(), 96);
            buf.writeUtf(row.item(), 160);
            buf.writeVarInt(row.count());
            buf.writeVarInt(row.quality());
            buf.writeVarInt(row.cost());
            buf.writeUtf(row.detail(), 320);
            buf.writeVarInt(row.requiredTier());
            buf.writeVarInt(row.techniques().size());
            for (var technique : row.techniques()) buf.writeUtf(technique.toString(), 96);
        }
    }
    private static List<String> readBidders(RegistryFriendlyByteBuf buf) {
        int size = buf.readVarInt();
        if (size < 0 || size > 2) throw new IllegalArgumentException("竞拍者人数越界");
        var bidders = new ArrayList<String>(size);
        for (int i = 0; i < size; i++) bidders.add(buf.readUtf(64));
        return bidders;
    }
    static List<Row> readRows(RegistryFriendlyByteBuf buf) {
        int size = buf.readVarInt();
        if (size < 1 || size > MAX_ROWS) throw new IllegalArgumentException("兑换行数越界");
        var rows = new ArrayList<Row>(size);
        int remaining = MAX_ROWS;
        for (int i = 0; i < size; i++) {
            String id = buf.readUtf(96), name = buf.readUtf(96), item = buf.readUtf(160);
            int count = buf.readVarInt(), quality = buf.readVarInt(), cost = buf.readVarInt();
            String detail = buf.readUtf(320);
            int tier = buf.readVarInt(), books = buf.readVarInt();
            if (books < 0 || books > remaining) throw new IllegalArgumentException("书目越界");
            remaining -= books;
            var techniques = new ArrayList<ResourceLocation>(books);
            for (int j = 0; j < books; j++) techniques.add(ResourceLocation.parse(buf.readUtf(96)));
            rows.add(new Row(id, name, item, count, quality, cost, detail, tier, techniques));
        }
        return rows;
    }
}
