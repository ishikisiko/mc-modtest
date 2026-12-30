package com.example.yuanxian.sim.runtime.commerce;

import com.example.yuanxian.aptitude.AptitudeContent;
import com.example.yuanxian.entity.npc.NpcEntity;
import com.example.yuanxian.journey.JourneyTriggers;
import com.example.yuanxian.journey.MilestoneTrigger;
import com.example.yuanxian.sim.commerce.CommerceRules;
import com.example.yuanxian.sim.commerce.ProductionOrders;
import com.example.yuanxian.sim.commerce.SupplyRules;
import com.example.yuanxian.sim.runtime.economy.EconomyInventory;
import com.example.yuanxian.sim.runtime.WorldSimRuntime;
import com.example.yuanxian.sim.runtime.avatar.WorldSimAvatars;
import java.util.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

/** Private view of a shared merchant. No temporary item storage and no close-time duplication. */
public final class CommerceMenu extends AbstractContainerMenu {
    public static final List<String> STATUS=List.of("ok","bought","sold","rested","off_duty","unavailable",
            "out_of_stock","cannot_buy","insufficient_funds","missing_items","inventory_full","rest_cooldown",
            "no_recovery","stale","paused","treasury_full","no_room","hostile","busy","invalid_quantity","reputation_low",
            "purchase_limit","order_filled","order_expired","order_delivered","supply_locked","missing_core");
    /** stock 的特殊值：个人限购已用完。 */
    public static final int LIMITED = -2;
    private final Inventory inventory;
    private final NpcEntity npc;
    private final long token;
    private final String currency;
    private final int maxQuantity;
    private final List<CommerceRules.Offer> offers;
    private Merchant merchant;
    private List<Integer> reputationRequired;
    private List<ProductionOrders.Order> orders;
    private List<SupplyRules.Offer> supply;
    private final ContainerData data;
    private int lastActionTick = Integer.MIN_VALUE;
    public CommerceMenu(int id,Inventory inventory,RegistryFriendlyByteBuf buf) {
        this(id,inventory,null,buf.readLong(),buf.readUtf(160),buf.readVarInt(),readOffers(buf),List.of(),List.of());
        var required = new ArrayList<Integer>();
        for(int i=0;i<offers.size();i++) { int value=buf.readVarInt();if(value<0||value>1_000_000_000)throw new IllegalArgumentException("声望门槛无效");required.add(value); }
        reputationRequired=List.copyOf(required);
        orders = readOrders(buf);
        supply = readSupply(buf);
        merchant = Merchant.read(buf);
    }
    public CommerceMenu(int id, Inventory inventory, NpcEntity npc, long token, String currency, int maxQuantity,
                        List<CommerceRules.Offer> offers, List<ProductionOrders.Order> orders) {
        this(id, inventory, npc, token, currency, maxQuantity, offers, orders, List.of());
    }
    public CommerceMenu(int id,Inventory inventory,NpcEntity npc,long token,String currency,int maxQuantity,
                        List<CommerceRules.Offer> offers, List<ProductionOrders.Order> orders, List<SupplyRules.Offer> supply) {
        super(CommerceMenus.SHOP.get(),id);this.inventory=inventory;this.npc=npc;this.token=token;
        this.currency=currency;this.offers=List.copyOf(offers);
        this.orders = List.copyOf(orders);
        this.supply = List.copyOf(supply);
        reputationRequired=offers.stream().map(o->WorldSimRuntime.sim().map(s->s.commerceReputationRequired(o.id())).orElse(0)).toList();
        if(maxQuantity<1||maxQuantity>CommerceIntentPayload.MAX_QUANTITY)throw new IllegalArgumentException("Quantity limit");
        this.maxQuantity=maxQuantity;
        if(!inventory.player.level().isClientSide()&&npc==null)throw new IllegalArgumentException("Server commerce requires a real NPC");
        if(offers.isEmpty()||offers.size()>CommerceRules.MAX_OFFERS)throw new IllegalArgumentException("Offer limit");
        data=new SimpleContainerData(offers.size()+5+ProductionOrders.MAX_ORDERS+SupplyRules.MAX_TOWN_OFFERS);addDataSlots(data);
        for(int row=0;row<3;row++)for(int col=0;col<9;col++)addSlot(new HiddenSlot(inventory,9+row*9+col));
        for(int col=0;col<9;col++)addSlot(new HiddenSlot(inventory,col));
    }
    public List<CommerceRules.Offer> offers(){return offers;}
    public List<ProductionOrders.Order> orders() { return orders; }
    public int orderDays(int index) { return data.get(offers.size() + 4 + index); }
    public List<SupplyRules.Offer> supply() { return supply; }
    private int supplyOffset() { return offers.size() + 4 + ProductionOrders.MAX_ORDERS; }
    public int supplyPoints() { return data.get(supplyOffset()); }
    public int supplyTier() { return SupplyRules.townTier(supplyPoints()); }
    public int supplyRemaining(int index) { return data.get(supplyOffset() + 1 + index); }
    /** 店主的画像、名字和岗位，只在客户端有值。 */
    public Merchant merchant() { return merchant; }
    public String currency(){return currency;}
    public int maxQuantity(){return maxQuantity;}
    public long token(){return token;}
    public int sequence(){return data.get(0);}
    public String status(){return STATUS.get(Math.clamp(data.get(1),0,STATUS.size()-1));}
    public int stock(int index){return data.get(index+2);}
    public int reputationRequired(int index){return reputationRequired.get(index);}
    public int reputation(){return (data.get(offers.size()+2)&65535)|((data.get(offers.size()+3)&65535)<<16);}
    private void result(String value){int i=STATUS.indexOf(value);data.set(1,i<0?STATUS.indexOf("unavailable"):i);}
    @Override public boolean stillValid(Player player){return player==inventory.player&&(player.level().isClientSide()
            ||player instanceof ServerPlayer server&&NpcCommerce.valid(server,npc,WorldSimRuntime.sim().orElse(null)));}
    public boolean smith() { return offers.getFirst().role().equals("smith"); }
    public boolean workshopAvailable() { return smith() || offers.getFirst().role().equals("herbalist"); }

    @Override public boolean clickMenuButton(Player player, int id) {
        return id == 0 && player instanceof ServerPlayer server && player.containerMenu == this
                && workshopAvailable() && stillValid(player)
                && com.example.yuanxian.industry.CommissionMenu.open(server, npc);
    }

    public void act(ServerPlayer player,CommerceIntentPayload intent) {
        if(player!=inventory.player||player.containerMenu!=this||intent.menuId()!=containerId
                ||intent.token()!=token||intent.sequence()!=sequence()||intent.offer()>=offers.size()+orders.size()+supply.size() || intent.quantity()>maxQuantity)return;
        if(sequence()>=30_000){player.closeContainer();return;}
        // Each received intent is single-use even when it fails. Replays cannot spend or recover twice.
        data.set(0,sequence()+1);
        var sim=WorldSimRuntime.sim().orElse(null);
        if(!NpcCommerce.valid(player,npc,sim)){result("unavailable");player.closeContainer();return;}
        if ((long)player.tickCount-lastActionTick < sim.commerceRules().actionIntervalTicks()) {
            result("busy");broadcastChanges();return;
        }
        lastActionTick=player.tickCount;
        if (intent.offer() >= offers.size() + orders.size()) {
            actSupply(player, sim, intent.offer() - offers.size() - orders.size(), intent.quantity());
            broadcastChanges();
            return;
        }
        if (intent.offer() >= offers.size()) {
            actOrder(player, sim, intent.offer() - offers.size(), intent.quantity() - 1);
            broadcastChanges();
            return;
        }
        var offer=offers.get(intent.offer());
        var quote=sim.quoteCommerce(npc.ledgerPersonId(),WorldSimAvatars.lifeEpoch(npc),offer.id(),player.getUUID().toString(),intent.quantity());
        if(!quote.ready()){result(quote.result());broadcastChanges();return;}
        if (quote.price() != offer.price() * intent.quantity()) {
            result("stale");
            broadcastChanges();
            return;
        }
        if(offer.kind().equals("rest")) {
            String refusal=NpcCommerce.restRefusal(player,npc,sim);
            if(!refusal.equals("ok")){result(refusal);broadcastChanges();return;}
        }
        var payment=com.example.yuanxian.spiritstone.SpiritStoneSources.open(player);
        var planned=CommerceInventory.plan(payment.copies(),currency,offer,intent.quantity(),36);
        if(!planned.ready()){result(planned.result());broadcastChanges();return;}
        if(!payment.current()){result("stale");broadcastChanges();return;}
        if(!sim.commitCommerce(quote,player.getUUID().toString())){result("stale");broadcastChanges();return;}
        // Server thread, no event callbacks between ledger commit and copying the prepared inventory.
        if(!payment.commit(planned.items()))throw new IllegalStateException("Commerce inventory changed inside ledger commit");
        inventory.setChanged();NpcCommerce.dirty(player);
        if(offer.kind().equals("rest"))NpcCommerce.restore(player,sim);
        result(switch(offer.kind()){case "buy"->"bought";case "sell"->"sold";default->"rested";});
        broadcastChanges();
    }
    private void actOrder(ServerPlayer player, com.example.yuanxian.sim.WorldSim sim, int index, int choice) {
        var order = orders.get(index);
        if (orderDays(index) <= 0) {
            result(orderDays(index) == -1 ? "order_filled" : "order_expired");
            return;
        }
        var payment = com.example.yuanxian.spiritstone.SpiritStoneSources.open(player);
        var planned = CommerceInventory.planOrder(payment.copies(), currency, order, choice, 36);
        if (!planned.ready()) { result(planned.result()); return; }
        var site = sim.life(npc.ledgerPersonId()).orElseThrow().siteId();
        var bonus = ProductionOrders.bonus(sim.seed(), site, order, planned.received());
        var items = new ArrayList<>(planned.items());
        if (bonus.isPresent()) {
            var reward = bonus.get();
            var stack = AptitudeContent.create(reward.kind(), reward.aptitude(), reward.tier());
            if (!EconomyInventory.insert(items, stack, 1, false)) { result("inventory_full"); return; }
        }
        if (!sim.deliverProductionOrder(npc.ledgerPersonId(), WorldSimAvatars.lifeEpoch(npc),
                player.getUUID().toString(), order, planned.received(), () -> payment.commit(items))) { result("stale"); return; }
        inventory.setChanged();
        NpcCommerce.dirty(player);
        JourneyTriggers.milestone(player, MilestoneTrigger.Event.TOWN_ORDER);
        result("order_delivered");
    }
    private void actSupply(ServerPlayer player, com.example.yuanxian.sim.WorldSim sim, int index, int count) {
        var offer = supply.get(index);
        String owner = player.getUUID().toString();
        int tier = sim.townSupplyTier(owner);
        if (!offer.accessible(tier, sim.jianghuReputation(owner))) { result("supply_locked"); return; }
        if (count > supplyRemaining(index)) { result("purchase_limit"); return; }
        var goods = offer.goods();
        String core = offer.requiredCore(tier);
        var payment = com.example.yuanxian.spiritstone.SpiritStoneSources.open(player);
        var copies = payment.copies();
        if (core != null && !CommerceInventory.takeCores(copies, core, count)) { result("missing_core"); return; }
        String debit = EconomyInventory.collectStones(copies, Math.multiplyExact(goods.price(), count));
        if (!debit.equals("ok")) { result(debit.equals("missing_items") ? "insufficient_funds" : debit); return; }
        if (!EconomyInventory.insert(copies, supplyStack(goods), count, false)) { result("inventory_full"); return; }
        if (!sim.buyTownSupply(owner, npc.ledgerPersonId(), WorldSimAvatars.lifeEpoch(npc), index, offer, count,
                core, () -> payment.commit(copies))) { result("stale"); return; }
        NpcCommerce.dirty(player);
        result("bought");
    }
    public static ItemStack supplyStack(SupplyRules.Goods goods) {
        if (goods.aptitude() != null)
            return AptitudeContent.create(goods.trainingKind(), goods.aptitude(), goods.aptitudeTier());
        var stack = new ItemStack(CommerceInventory.item(goods.item()));
        if (goods.quality() > 0) stack.set(com.example.yuanxian.item.ModDataComponents.PILL_QUALITY.get(), goods.quality());
        return stack;
    }
    @Override public void broadcastChanges() {
        if(inventory.player instanceof ServerPlayer player) {
            var sim=WorldSimRuntime.sim().orElse(null);
            if(NpcCommerce.valid(player,npc,sim)) {
                int reputation=sim.jianghuReputation(player.getUUID().toString());data.set(offers.size()+2,reputation&65535);data.set(offers.size()+3,reputation>>>16);
                for(int i=0;i<offers.size();i++) {
                    var quote=sim.quoteCommerce(npc.ledgerPersonId(),WorldSimAvatars.lifeEpoch(npc),offers.get(i).id(),player.getUUID().toString());
                    int count=quote.ready()?quote.available():0;
                    if(offers.get(i).kind().equals("rest")&&!NpcCommerce.restRefusal(player,npc,sim).equals("ok"))count=0;
                    // -1 denotes an unlimited catalogue offer, not a quantity the client may submit.
                    data.set(i+2,quote.result().equals("purchase_limit")?LIMITED
                            :(offers.get(i).unlimited()||offers.get(i).recycling())&&quote.ready()?-1:Math.clamp(count,0,30_000));
                }
                if (!orders.isEmpty()) {
                    var life = sim.life(npc.ledgerPersonId()).orElseThrow();
                    var current = sim.productionOrders(life.siteId(), life.role());
                    for (int i = 0; i < orders.size(); i++) {
                        var order = orders.get(i);
                        var live = current.stream().filter(o -> o.slot() == order.slot()
                                && o.round() == order.round() && o.day() == order.day()).findFirst().orElse(null);
                        int remaining = live == null ? 0 : live.filled() ? -1 : (int) Math.clamp(live.expires() - sim.commerceDay(), 0, 365);
                        data.set(offers.size() + 4 + i, remaining);
                    }
                }
                if (!supply.isEmpty()) {
                    String owner = player.getUUID().toString();
                    int points = sim.townSupplyPoints(owner);
                    data.set(supplyOffset(), points);
                    var life = sim.life(npc.ledgerPersonId()).orElseThrow();
                    var region = sim.lifeSite(life.siteId()).orElseThrow().regionId();
                    var live = SupplyRules.get().townOffers(region, life.role(), SupplyRules.townTier(points));
                    for (int i = 0; i < supply.size(); i++) {
                        int left = i < live.size() && live.get(i).sameListing(supply.get(i))
                                ? sim.townSupplyRemaining(owner, live.get(i), sim.commerceDay()) : 0;
                        data.set(supplyOffset() + 1 + i, left);
                    }
                }
                NpcCommerce.pause(player,npc,sim);
            } else for(int i=0;i<offers.size();i++)data.set(i+2,0);
        }
        super.broadcastChanges();
    }
    @Override public ItemStack quickMoveStack(Player player,int index) {
        if(index<0||index>=slots.size())return ItemStack.EMPTY;
        var slot=slots.get(index);if(!slot.hasItem())return ItemStack.EMPTY;
        ItemStack stack=slot.getItem(),copy=stack.copy();
        if(index<27?!moveItemStackTo(stack,27,36,false):!moveItemStackTo(stack,0,27,false))return ItemStack.EMPTY;
        if(stack.getCount()==copy.getCount())return ItemStack.EMPTY;
        if(stack.isEmpty())slot.setByPlayer(ItemStack.EMPTY);else slot.setChanged();slot.onTake(player,stack);return copy;
    }
    public static void writeOpening(RegistryFriendlyByteBuf buf,long token,String currency,int maxQuantity,List<CommerceRules.Offer> offers) {
        buf.writeLong(token);buf.writeUtf(currency,160);buf.writeVarInt(maxQuantity);buf.writeVarInt(offers.size());
        for(var o:offers) {
            buf.writeUtf(o.id(),96);buf.writeUtf(o.role(),32);buf.writeUtf(o.kind(),16);buf.writeUtf(o.item(),160);
            buf.writeVarInt(o.quantity());buf.writeVarInt(o.price());buf.writeVarInt(o.pillQuality());
        }
        for(var o:offers)buf.writeVarInt(WorldSimRuntime.sim().map(s->s.commerceReputationRequired(o.id())).orElse(0));
    }
    public static void writeSupply(RegistryFriendlyByteBuf buf, List<SupplyRules.Offer> offers) {
        buf.writeVarInt(offers.size());
        var gson = new com.google.gson.Gson();
        for (var offer : offers) buf.writeUtf(gson.toJson(offer), 512);
    }
    static List<SupplyRules.Offer> readSupply(RegistryFriendlyByteBuf buf) {
        int size = buf.readVarInt();
        if (size < 0 || size > SupplyRules.MAX_TOWN_OFFERS) throw new IllegalArgumentException("特供货架越界");
        var gson = new com.google.gson.Gson();
        var offers = new ArrayList<SupplyRules.Offer>();
        for (int i = 0; i < size; i++) offers.add(gson.fromJson(buf.readUtf(512), SupplyRules.Offer.class));
        return List.copyOf(offers);
    }
    public static void writeOrders(RegistryFriendlyByteBuf buf, List<ProductionOrders.Order> orders) {
        buf.writeVarInt(orders.size());
        for (var order : orders) buf.writeUtf(new com.google.gson.Gson().toJson(order), 8192);
    }
    private static List<ProductionOrders.Order> readOrders(RegistryFriendlyByteBuf buf) {
        int size = buf.readVarInt();
        if (size < 0 || size > ProductionOrders.MAX_ORDERS) throw new IllegalArgumentException("Production order opening limit");
        var gson = new com.google.gson.Gson();
        var orders = new ArrayList<ProductionOrders.Order>();
        for (int i = 0; i < size; i++) orders.add(gson.fromJson(buf.readUtf(8192), ProductionOrders.Order.class));
        return List.copyOf(orders);
    }
    static List<CommerceRules.Offer> readOffers(RegistryFriendlyByteBuf buf) {
        int size=buf.readVarInt();if(size<1||size>CommerceRules.MAX_OFFERS)throw new IllegalArgumentException("Commerce opening limit");
        List<CommerceRules.Offer> result=new ArrayList<>();
        for(int i=0;i<size;i++) {
            String id=buf.readUtf(96),role=buf.readUtf(32),kind=buf.readUtf(16),item=buf.readUtf(160);
            int quantity=buf.readVarInt(),price=buf.readVarInt(),quality=buf.readVarInt();
            if(!Set.of("buy","sell","rest").contains(kind)||quantity<0||quantity>64||price<1||price>CommerceRules.MAX_PRICE||quality<0||quality>4
                    ||kind.equals("rest")&&quality!=0)
                throw new IllegalArgumentException("Invalid offer snapshot");
            // Client receives display data only, not the ledger settlement contract.
            result.add(new CommerceRules.Offer(id,role,kind,item,quantity,price,"",0,0,1,0,quality,0,0));
        }
        return List.copyOf(result);
    }
}
