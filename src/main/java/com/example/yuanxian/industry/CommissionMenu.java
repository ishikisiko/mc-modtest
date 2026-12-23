package com.example.yuanxian.industry;

import com.example.yuanxian.entity.npc.NpcEntity;
import com.example.yuanxian.forging.ForgingIngredients;
import com.example.yuanxian.sim.commerce.ProductionOrderRules;
import com.example.yuanxian.sim.runtime.WorldSimRuntime;
import com.example.yuanxian.sim.runtime.commerce.NpcCommerce;
import java.util.List;
import java.util.Objects;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Read-only quotes plus bounded server actions. Every settlement consumes one displayed revision. */
public final class CommissionMenu extends AbstractContainerMenu {
    public enum Field {
        SEQUENCE, HERBALIST, LIMIT, RECIPE, BATCHES, QUALITY, SUIT, CONTRIBUTE, MANAGED, SEGMENT,
        MATERIALS, POWER, LABOR, FINISH, TOTAL, DURATION, DISCOUNT, CREDIT, MISSING,
        PENDING, COUNT, TIMER, CANCEL, WITHHELD, OWNED, DEBT, UNIT, MOVING, HARDWARE, ALLOWANCE,
        FEE, OFFSET, PURCHASE, DEPOSIT, REPAY, FREIGHT_KIND, DESTINATION, OPEN, PRICE, DAYS, LOAD,
        ACCEPTED, TOKENS, SPECIALTY, SPECIALTY_COST, QUANTITY, SUPPLIED, ELIGIBLE, ORDER_SUIT
    }
    public enum Command {
        SUBMIT, CANCEL, CLAIM, BUY, FINANCE, PAYOFF, EXIT, MOVE, RESUME, DRAW,
        ACCEPT, HAND_IN, RUSH, PURCHASE, SUPPLIER
    }
    public static final int SELECT = 1000, MORE = 1, LESS = 2, QUALITY = 3, SUIT = 4, MATERIALS = 5, MANAGED = 6,
            SEGMENT = 7, DESTINATION = 8, FREIGHT = 9, INSTALLED = 10;
    private static final int REDEEM = 10_000, DETAIL = 2 * Field.values().length;
    private static final TradeRates RATES = TradeRates.RATES;
    private final SimpleContainerData data = new SimpleContainerData(DETAIL + 36 * 2);
    private final List<IndustrialRecipe> book = IndustryRules.recipes();
    private final Inventory inventory;
    private final NpcEntity npc;
    private final String region;
    private final WorkshopLedger.Account account;
    private final boolean herbalist;
    private int selection, batches = 1, quality = 1, kind, destination;
    private boolean suit, contribute, managed, segment;
    private int revision = 1;
    private int inventoryRevision;
    private WorkshopQuote quote;
    private WorkshopContracts.Bid bid;

    public CommissionMenu(int id, Inventory inventory) { this(id, inventory, null, "", "", false); }

    private CommissionMenu(int id, Inventory inventory, NpcEntity npc, String site, String region, boolean herbalist) {
        super(IndustryContent.COMMISSION.get(), id);
        this.inventory = inventory;
        this.npc = npc;
        this.region = region;
        this.herbalist = herbalist;
        account = inventory.player instanceof ServerPlayer player
                ? WorkshopLedger.get(player.serverLevel()).account(site, player.getUUID()) : null;
        for (int i = 0; i < 36; i++)
            addSlot(new Slot(inventory, (i + 9) % 36, 78 + i % 9 * 18, i < 27 ? 159 + i / 9 * 18 : 217));
        addDataSlots(data);
        if (account != null) {
            for (int i = 0; i < book.size(); i++) {
                if (book.get(i).equipment() && book.get(i).realm() == 0 && book.get(i).product().endsWith("_sword")) {
                    selection = i;
                    break;
                }
            }
            if (account.installed() != null) selection = book.indexOf(account.installed());
            refresh((ServerPlayer)inventory.player, true);
        }
    }

    public static boolean open(ServerPlayer player, NpcEntity npc) {
        var sim = WorldSimRuntime.sim().orElse(null);
        if (!NpcCommerce.valid(player, npc, sim)) return false;
        var life = sim.life(npc.ledgerPersonId()).orElseThrow();
        var site = sim.lifeSite(life.siteId()).orElseThrow();
        boolean herb = life.role().equals("herbalist");
        if (!herb && !life.role().equals("smith") || ProductionOrderRules.realm(site.regionId()) < 0) return false;
        NpcCommerce.pause(player, npc, sim);
        player.openMenu(new SimpleMenuProvider((id, inv, ignored) ->
                new CommissionMenu(id, inv, npc, site.id(), site.regionId(), herb), Component.literal(site.name())));
        return true;
    }

    public static boolean offered(IndustrialRecipe step) { return WorkshopQuote.available(step); }
    public int value(Field field) {
        int i = field.ordinal() * 2;
        return (data.get(i) & 65535) | (data.get(i + 1) << 16);
    }
    private void put(Field field, int value) {
        int i = field.ordinal() * 2;
        data.set(i, value & 65535);
        data.set(i + 1, value >>> 16);
    }
    public boolean flag(Field key) { return value(key) > 0; }
    public IndustrialRecipe selected() { return book.get(value(Field.RECIPE)); }
    public int action(Command action) { return REDEEM + value(Field.SEQUENCE) * 32 + action.ordinal(); }
    public ItemStack supplied(int index) {
        int i = DETAIL + 2 * index;
        return new ItemStack(BuiltInRegistries.ITEM.byId(data.get(i) & 65535), data.get(i + 1));
    }

    @Override public boolean stillValid(Player player) {
        if (player != inventory.player) return false;
        if (player.level().isClientSide()) return true;
        var sim = WorldSimRuntime.sim().orElse(null);
        if (!(player instanceof ServerPlayer server) || !NpcCommerce.valid(server, npc, sim)) return false;
        var life = sim.life(npc.ledgerPersonId()).orElseThrow();
        return life.siteId().equals(account.site) && life.role().equals(herbalist ? "herbalist" : "smith");
    }

    private int limit(ServerPlayer player) {
        return Math.min(IndustryRules.realm(player), ProductionOrderRules.realm(region));
    }

    private void refresh(ServerPlayer player, boolean recalculate) {
        put(Field.HERBALIST, herbalist ? 1 : 0);
        put(Field.LIMIT, limit(player));
        if (!herbalist) {
            if (recalculate || inventoryRevision != inventory.getTimesChanged()) {
                inventoryRevision = inventory.getTimesChanged();
                var items = contribute ? inventory.items : List.<ItemStack>of();
                var step = book.get(selection);
                var candidate = WorkshopQuote.create(step, batches, quality, suit, managed, items);
                var estimate = WorkshopContracts.price(account, step, items, segment);
                if (!Objects.equals(quote, candidate) || !Objects.equals(bid, estimate)) revision++;
                quote = candidate;
                bid = estimate;
            }
            displayWorkshop();
        }
        displayFreight(player);
        put(Field.SEQUENCE, revision);
    }

    private void displayWorkshop() {
        put(Field.RECIPE, selection);
        put(Field.BATCHES, batches);
        put(Field.QUALITY, quality);
        put(Field.SUIT, suit ? 1 : 0);
        put(Field.CONTRIBUTE, contribute ? 1 : 0);
        put(Field.MANAGED, managed ? 1 : 0);
        put(Field.SEGMENT, segment ? 1 : 0);
        put(Field.CREDIT, account.credit());
        put(Field.PENDING, account.pending() ? book.indexOf(account.commissioned()) + 1 : 0);
        put(Field.ORDER_SUIT, account.order().getBoolean("Suit") ? 1 : 0);
        put(Field.COUNT, account.order().getInt("Count"));
        put(Field.TIMER, account.secondsLeft());
        put(Field.CANCEL, account.cancellable() ? 1 : 0);
        put(Field.WITHHELD, account.order().getInt("Withheld"));
        put(Field.OWNED, account.owned() ? book.indexOf(account.installed()) + 1 : 0);
        put(Field.DEBT, account.debt());
        put(Field.UNIT, account.line().getInt("Unit"));
        put(Field.MOVING, account.moving() ? 1 : 0);
        put(Field.HARDWARE, bid.value());
        put(Field.ALLOWANCE, bid.allowance());
        put(Field.FEE, bid.installation());
        put(Field.OFFSET, bid.credit());
        put(Field.PURCHASE, bid.cash(false));
        boolean finance = bid.unit() > 0 && bid.debt() > 0
                && account.remaining("Demand:" + book.get(selection).product()) >= bid.demand();
        put(Field.DEPOSIT, finance ? bid.cash(true) : 0);
        put(Field.REPAY, bid.unit());
        put(Field.ELIGIBLE, 0);
        put(Field.MISSING, 0);
        put(Field.SUPPLIED, 0);
        if (quote == null) return;
        put(Field.MATERIALS, quote.materials());
        put(Field.POWER, quote.power());
        put(Field.LABOR, quote.labor());
        put(Field.FINISH, quote.finishing());
        put(Field.TOTAL, quote.total());
        put(Field.DURATION, quote.seconds() + (int)Math.ceilDiv(account.start() - account.now(), 20));
        put(Field.DISCOUNT, quote.credit());
        boolean canRun = !managed || account.owned() && !account.moving() && WorkshopContracts.layout(account).serves(quote.plan());
        put(Field.ELIGIBLE, canRun && quote.product().realm() <= value(Field.LIMIT) ? 1 : 0);
        for (var e : quote.plan().missing().entrySet()) if (account.remaining(e.getKey()) < e.getValue()) {
            put(Field.MISSING, BuiltInRegistries.ITEM.getId(ForgingIngredients.display(e.getKey(), List.of()).getItem()));
            break;
        }
        int count = 0;
        for (var e : quote.plan().supplied().entrySet()) {
            if (count >= 36) break;
            var item = ForgingIngredients.display(e.getKey(), inventory.items);
            data.set(DETAIL + 2 * count, BuiltInRegistries.ITEM.getId(item.getItem()));
            data.set(DETAIL + 2 * count + 1, e.getValue());
            count++;
        }
        put(Field.SUPPLIED, count);
    }

    private String destination() { return WorkshopFreight.destination(region, destination); }

    private void displayFreight(ServerPlayer player) {
        var job = WorkshopFreight.current(account);
        int cargo = job.isEmpty() ? kind : job.getInt("Kind");
        String route = job.isEmpty() ? destination() : job.getString("Destination");
        int quota = cargo == 0 ? WorkshopFreight.remaining(account, true) : WorkshopFreight.remaining(player, route);
        put(Field.FREIGHT_KIND, cargo);
        put(Field.DESTINATION, RATES.freightDestinations().indexOf(route));
        put(Field.OPEN, quota);
        put(Field.PRICE, job.isEmpty() ? WorkshopFreight.price(cargo) : job.getInt("Price"));
        put(Field.ACCEPTED, job.isEmpty() ? 0 : 1);
        put(Field.DAYS, job.isEmpty() ? cargo == 0 ? RATES.shortOrderDays() : RATES.freightDays()
                : (int)Math.max(0, Math.ceilDiv(job.getLong("Deadline") - account.now(), WorkshopLedger.DAY)));
        put(Field.LOAD, job.contains("Ready") ? (int)Math.max(0, Math.ceilDiv(job.getLong("Ready") - account.now(), 20)) : -1);
        put(Field.TOKENS, WorkshopFreight.allowance(player, route));
        String id = RATES.specialties().get(route);
        put(Field.SPECIALTY, BuiltInRegistries.ITEM.getId(IndustryRules.stack(id, 1).getItem()));
        put(Field.SPECIALTY_COST, RATES.rawPrices().get(id) * RATES.allowanceUnits());
        put(Field.QUANTITY, RATES.allowanceUnits());
    }

    @Override public void broadcastChanges() {
        if (account != null && inventory.player instanceof ServerPlayer player && player.tickCount % 20 == 0)
            refresh(player, false);
        super.broadcastChanges();
    }

    private boolean select(int index) {
        if (index < 0 || index >= book.size() || !offered(book.get(index))) return false;
        selection = index;
        batches = quality = 1;
        suit = false;
        return true;
    }

    @Override public boolean clickMenuButton(Player player, int code) {
        if (!(player instanceof ServerPlayer server) || player.containerMenu != this || !stillValid(server) || code < 0)
            return false;
        var sim = WorldSimRuntime.sim().orElseThrow();
        if (revision >= 30000) { server.closeContainer(); return false; }
        if (code >= REDEEM) {
            int command = (code - REDEEM) % 32;
            if (command >= Command.values().length || (code - REDEEM) / 32 != revision) return false;
            int before = revision;
            refresh(server, true);
            String message = before == revision ? execute(server, Command.values()[command]) : "报价已变化，请重新确认";
            if (!message.isEmpty()) server.displayClientMessage(Component.literal(message), true);
        } else if (code == DESTINATION || code == FREIGHT) {
            if (!WorkshopFreight.current(account).isEmpty()) return false;
            if (code == DESTINATION) destination++;
            else kind = (kind + 1) % WorkshopFreight.GOODS.size();
        } else if (herbalist) return false;
        else if (code >= SELECT) {
            if (!select(code - SELECT)) return false;
        } else {
            switch (code) {
                case MORE -> { if (!book.get(selection).equipment()) batches = Math.min(16, batches + 1); }
                case LESS -> batches = Math.max(1, batches - 1);
                case QUALITY -> { if (book.get(selection).equipment()) quality = quality % 4 + 1; }
                case SUIT -> { if (IndustryRules.suit(book.get(selection)).size() == 4) suit = !suit; }
                case MATERIALS -> contribute = !contribute;
                case MANAGED -> managed = account.owned() && !account.moving() && !managed;
                case SEGMENT -> segment = !segment;
                case INSTALLED -> { if (!account.owned() || !select(book.indexOf(account.installed()))) return false; }
                default -> { return false; }
            }
        }
        NpcCommerce.pause(server, npc, sim);
        revision++;
        if (account.moving() || !account.owned()) managed = false;
        refresh(server, true);
        super.broadcastChanges();
        return true;
    }

    private String execute(ServerPlayer player, Command action) {
        var current = WorkshopFreight.current(account);
        String route = current.isEmpty() ? destination() : current.getString("Destination");
        switch (action) {
            case ACCEPT -> { return WorkshopFreight.accept(player, account, kind, route); }
            case HAND_IN, RUSH -> { return WorkshopFreight.handIn(player, account, action == Command.RUSH); }
            case PURCHASE -> { return WorkshopFreight.purchase(player, route); }
        }
        if (herbalist) return "请找铁匠办理";
        switch (action) {
            case CLAIM, CANCEL -> { return account.settle(player, action == Command.CANCEL); }
            case PAYOFF, EXIT -> { return WorkshopContracts.settle(player, account, action == Command.EXIT); }
            case SUPPLIER -> {
                WorkshopLedger.get(player.serverLevel()).selectSupplier(account.site, player.getUUID());
                return "已选定本店，四阶傀儡可在主机授权采购";
            }
            case MOVE -> { return WorkshopContracts.move(player, account); }
            case RESUME -> {
                if (account.moving()) { account.line().remove("Moving"); account.changed(); }
                return "";
            }
        }
        var item = book.get(selection);
        if (item.realm() > limit(player)) return "本人或本地工坊境界不足";
        return switch (action) {
            case SUBMIT -> quote == null ? "缺少报价" : account.submit(player, quote);
            case BUY, FINANCE -> WorkshopContracts.buy(player, account, item, bid, action == Command.FINANCE, segment);
            case DRAW -> WorkshopBlueprint.writeBlank(player, item, item.count() * batches,
                    segment ? LinePlanner.Route.MANUAL : LinePlanner.Route.DEEP) ? "图纸已写入" : "背包中需要一张空白工坊图纸";
            default -> "无效操作";
        };
    }

    @Override public ItemStack quickMoveStack(Player player, int index) { return ItemStack.EMPTY; }
}
