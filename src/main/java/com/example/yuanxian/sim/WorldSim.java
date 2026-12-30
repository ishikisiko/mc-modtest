package com.example.yuanxian.sim;

import com.example.yuanxian.region.runtime.GenRegion;
import com.example.yuanxian.region.runtime.RegionGraph;
import com.example.yuanxian.region.runtime.RegionQueries;
import com.example.yuanxian.sim.data.ContentTables;
import com.example.yuanxian.sim.data.Rules;
import com.example.yuanxian.sim.data.SimDataLoader;
import com.example.yuanxian.sim.engine.AdminActs;
import com.example.yuanxian.sim.engine.Engine;
import com.example.yuanxian.sim.engine.PlayerAffairs;
import com.example.yuanxian.sim.engine.SimContext;
import com.example.yuanxian.sim.engine.SectTournaments;
import com.example.yuanxian.sim.life.LifeCodec;
import com.example.yuanxian.sim.life.LifeEngine;
import com.example.yuanxian.sim.life.LifePlace;
import com.example.yuanxian.sim.life.LifeResidentView;
import com.example.yuanxian.sim.life.LifeRules;
import com.example.yuanxian.sim.life.LifeSite;
import com.example.yuanxian.sim.life.LifeSupplyView;
import com.example.yuanxian.sim.life.LifeState;
import com.example.yuanxian.sim.profession.PhysicalGardenWork;
import com.example.yuanxian.sim.profession.ProfessionEngine;
import com.example.yuanxian.sim.profession.ProfessionState;
import com.example.yuanxian.sim.commerce.AuctionPurchases;
import com.example.yuanxian.sim.social.ActorRef;
import com.example.yuanxian.sim.social.ActorView;
import com.example.yuanxian.sim.social.ConversationView;
import com.example.yuanxian.sim.social.SocialEngine;
import com.example.yuanxian.sim.social.SocialRelationView;
import com.example.yuanxian.sim.model.Person;
import com.example.yuanxian.sim.model.PlayerMember;
import com.example.yuanxian.sim.commerce.SupplyRules;
import com.example.yuanxian.sim.commerce.TownSupplyEngine;
import com.example.yuanxian.sim.economy.SectSupplyEngine;
import com.example.yuanxian.sim.sect.PromotionBook;
import com.example.yuanxian.sim.model.Relation;
import com.example.yuanxian.sim.model.Sect;
import com.example.yuanxian.sim.model.SectRelation;
import com.example.yuanxian.sim.model.StateCodec;
import com.example.yuanxian.sim.model.Tombstone;
import com.example.yuanxian.sim.model.WorldState;
import com.example.yuanxian.sim.sect.SectTournament.Enrollment;
import com.example.yuanxian.sim.sect.SectTournament.Fixture;
import com.example.yuanxian.sim.sect.SectTournament.Outcome;
import com.example.yuanxian.sim.sect.SectTournament.Standing;
import com.example.yuanxian.sim.sect.SectTournament.Ticket;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.function.BooleanSupplier;

/**
 * The world ledger (命簿): the only authority on who lives, where sects stand and what happened.
 * This facade and the view records are all the runtime and tools use (design §2.1). Pure: no
 * Minecraft types; deterministic in (seed, graph, data, tier, daysPerYear).
 */
public final class WorldSim {
    private final SimContext ctx;
    private final com.example.yuanxian.sim.mentorship.Mentorship mentorship;
    private SimObserver observer;
    private transient boolean physicalGardenCommitActive;

    private WorldSim(SimContext ctx, SimObserver observer) {
        this.ctx = ctx;
        this.mentorship = new com.example.yuanxian.sim.mentorship.Mentorship(ctx);
        this.observer = observer;
        ctx.setObserver(observer);
    }

    /** Loads rules/realms/encounters/names/techniques/lore through an opener. */
    public static SimData loadData(SimData.ResourceOpener opener) {
        return SimDataLoader.load(opener);
    }

    public static SimData loadData(SimData.ResourceOpener opener, com.example.yuanxian.sim.fate.NpcFatePool npcFates) {
        return SimDataLoader.load(opener, npcFates);
    }

    /** 只读天赋出生结果；化身和诊断入口不拥有抽取权。 */
    public Optional<com.example.yuanxian.sim.fate.NpcFateRoll> npcFates(int personId) {
        Person person = ctx.state.persons.get(personId);
        if (person != null) return Optional.of(person.fates);
        Tombstone dead = ctx.state.tombstones.get(personId);
        return dead == null ? Optional.empty() : Optional.of(dead.fates);
    }

    public Optional<String> npcFateRuntime(int personId) {
        Person person = ctx.state.persons.get(personId);
        return person == null ? Optional.empty() : Optional.of(person.fateRuntime);
    }

    /** 与伤害回写使用同一身体租约，旧化身不能覆盖当前人物的天赋状态。 */
    public boolean replaceNpcFateRuntime(int personId, long epoch, String expected, String replacement) {
        if (replacement == null || replacement.length() > 65536)
            throw new IllegalArgumentException("NPC 天赋运行状态超出范围");
        if (!com.example.yuanxian.sim.engine.NpcCombatLedger.owns(ctx, personId, epoch)) return false;
        Person person = ctx.state.persons.get(personId);
        if (!person.fateRuntime.equals(expected)) return false;
        person.fates.validateRuntime(replacement);
        person.fateRuntime = replacement;
        return true;
    }

    /** Creates the world and runs the prehistory. Deterministic in (seed, graph, data, tier, daysPerYear). */
    public static WorldSim genesis(long seed, RegionGraph graph, SimData data, String tierId, int daysPerYear) {
        return genesis(seed, graph, data, tierId, daysPerYear, null);
    }

    /**
     * As {@link #genesis(long, RegionGraph, SimData, String, int)}, with an observer that sees every
     * event (prehistory included) and the world at the end of day 0 and of every settled day.
     */
    public static WorldSim genesis(long seed, RegionGraph graph, SimData data, String tierId, int daysPerYear,
                                   SimObserver observer) {
        requireDaysPerYear(daysPerYear);
        data.rules().tier(tierId);
        WorldState state = new WorldState();
        state.seed = seed;
        state.tierId = tierId;
        state.genesisDaysPerYear = daysPerYear;
        state.prehistoryDays = (long) data.rules().time().prehistoryYears() * daysPerYear;
        WorldSim sim = new WorldSim(new SimContext(state, data, graph, daysPerYear), observer);
        Engine.genesis(sim.ctx);
        com.example.yuanxian.sim.mentorship.Mentorship.reconcile(sim.ctx);
        if (observer != null) {
            observer.onDayEnd(sim);
        }
        for (long d = 0; d < state.prehistoryDays; d++) {
            sim.step(daysPerYear);
        }
        return sim;
    }

    /** Restores a saved world. Throws SimFormatException on a bad or newer-format payload. */
    public static WorldSim fromBytes(byte[] saved, RegionGraph graph, SimData data) {
        WorldState state = StateCodec.fromBytes(saved, data.realms(), data.npcFates(), data.npcHearts());
        if (!data.rules().tiers().containsKey(state.tierId)) {
            throw new SimFormatException("tier \"" + state.tierId + "\" is not in the loaded rules");
        }
        SimContext ctx = new SimContext(state, data, graph, Math.max(1, state.genesisDaysPerYear));
        for (Person p : state.persons.values()) {
            requireRegion(ctx, p.regionId, "person " + p.id);
        }
        for (Sect s : state.sects.values()) {
            requireRegion(ctx, s.homeRegionId, "sect " + s.id);
        }
        for (LifeSite site : state.life.sites.values()) requireRegion(ctx, site.regionId(), "life site " + site.id());
        LifeCodec.validate(state, data.lifeRules());
        LifeCodec.validateProfessions(state, data.professionRules());
        com.example.yuanxian.sim.engine.Genesis.allocateOpeningRoster(ctx);
        com.example.yuanxian.sim.mentorship.Mentorship.reconcile(ctx);
        com.example.yuanxian.sim.commerce.CommerceEngine.reconcileOffers(ctx);
        com.example.yuanxian.sim.economy.PlayerEconomy.validate(ctx);
        return new WorldSim(ctx, null);
    }

    private static void requireRegion(SimContext ctx, String regionId, String owner) {
        if (!ctx.hasRegion(regionId)) {
            throw new SimFormatException(owner + " is in region \"" + regionId
                    + "\", which the region graph for this seed does not have");
        }
    }

    private static void requireDaysPerYear(int daysPerYear) {
        if (daysPerYear <= 0) {
            throw new IllegalArgumentException("daysPerYear must be positive, got " + daysPerYear);
        }
    }

    /** Canonical: equal states give equal bytes. */
    public byte[] toBytes() {
        return StateCodec.toBytes(ctx.state, ctx.realms);
    }

    /**
     * Sets the days per year the ledger counts with between steps (player task years, offers),
     * as {@link #step} does. A restored world starts with the genesis value; the runtime calls this
     * with the current calendar right after {@link #fromBytes}.
     */
    public void setDaysPerYear(int daysPerYear) {
        requireDaysPerYear(daysPerYear);
        ctx.dpy = daysPerYear;
    }

    /** Advances exactly one sim day; returns the events of that day in order. */
    public List<SimEvent> step(int daysPerYear) {
        requireDaysPerYear(daysPerYear);
        ctx.dpy = daysPerYear;
        mentorship.beforeDay();
        List<SimEvent> events = Engine.step(ctx);
        com.example.yuanxian.sim.mentorship.Mentorship.reconcile(ctx);
        if (observer != null) {
            observer.onDayEnd(this);
        }
        return events;
    }

    /** Replaces the observer (null to remove). Not saved. */
    public void setObserver(SimObserver observer) {
        this.observer = observer;
        ctx.setObserver(observer);
    }

    /** The settlement scheduler; its state is saved with the world. */
    public SettlementScheduler scheduler() {
        return ctx.state.scheduler;
    }

    /** Sim days since genesis (prehistory included). */
    public long day() {
        return ctx.state.day;
    }

    public long prehistoryDays() {
        return ctx.state.prehistoryDays;
    }

    public long seed() {
        return ctx.state.seed;
    }

    public SimDate date(int daysPerYear) {
        requireDaysPerYear(daysPerYear);
        return SimDate.of(ctx.state.day, ctx.state.prehistoryDays, daysPerYear);
    }

    public String tierId() {
        return ctx.state.tierId;
    }

    // ------------------------------------------------------------------ social identities and town life

    public boolean registerPlayerActor(String playerId, String playerName) {
        return SocialEngine.registerPlayerActor(ctx.state.social, ctx.state, playerId, playerName);
    }

    public Optional<ActorView> actor(ActorRef ref) { return SocialEngine.actor(ctx.state.social, ctx.state, ref); }

    public Optional<SocialRelationView> socialRelation(ActorRef observer, ActorRef other) {
        return SocialEngine.relation(ctx.state.social, observer, other);
    }

    public ConversationView conversationContext(int npcId, String playerId) {
        return SocialEngine.conversationContext(ctx.state.social, ctx.state, npcId, playerId);
    }

    public boolean rememberConversation(int npcId, String playerId) {
        return SocialEngine.rememberConversation(ctx.state.social, ctx.state, npcId, playerId,
                lifeRules().socialMemoryLimit(), lifeRules().socialFamiliarityGain(), lifeRules().socialStandingMax());
    }

    public com.example.yuanxian.aptitude.AptitudeValues aptitudes(int personId) {
        Person person = ctx.state.persons.get(personId);
        if (person == null) return com.example.yuanxian.aptitude.AptitudeValues.EMPTY;
        var result = person.aptitudes;
        for (int i = 0; i < Person.ELEMENTS.size(); i++) result = result.with(Person.ELEMENTS.get(i), person.root[i]);
        return result;
    }
    public boolean setAptitude(int personId, String aptitude, int value) {
        Person person = ctx.state.persons.get(personId);
        if (person == null || !com.example.yuanxian.aptitude.AptitudeRules.get().valid(aptitude) || value < 0) return false;
        int element = Person.ELEMENTS.indexOf(aptitude);
        if (element >= 0) person.root[element] = value;
        else person.aptitudes = person.aptitudes.with(aptitude, value);
        return true;
    }

    public com.example.yuanxian.sim.commerce.CommerceRules commerceRules() { return ctx.data.commerceRules(); }
    public boolean initializeCommerce(String site) { return com.example.yuanxian.sim.commerce.CommerceEngine.initialize(ctx, site); }
    public long commerceDay() { return com.example.yuanxian.sim.commerce.ProductionOrders.day(ctx); }
    public java.util.List<com.example.yuanxian.sim.commerce.ProductionOrders.Order> productionOrders(String site, String role) {
        var market = ctx.state.commerce.markets.get(site);
        return market == null ? java.util.List.of() : market.orders.values().stream().filter(o -> o.role().equals(role)).toList();
    }
    public boolean refreshProductionOrders() {
        return !ctx.state.scheduler.paused() && com.example.yuanxian.sim.commerce.ProductionOrders.refresh(ctx);
    }
    public boolean deliverProductionOrder(int person, long epoch, String player,
            com.example.yuanxian.sim.commerce.ProductionOrders.Order order, java.util.Map<String, Integer> received) {
        return deliverProductionOrder(person, epoch, player, order, received, () -> true);
    }

    public boolean deliverProductionOrder(int person, long epoch, String player,
            com.example.yuanxian.sim.commerce.ProductionOrders.Order order, java.util.Map<String, Integer> received,
            BooleanSupplier inventoryCommit) {
        return com.example.yuanxian.sim.commerce.ProductionOrders.commit(ctx, person, epoch, player, order, received, inventoryCommit);
    }
    public int townSupplyPoints(String player) { return TownSupplyEngine.points(ctx, player); }
    public int townSupplyTier(String player) { return SupplyRules.townTier(townSupplyPoints(player)); }

    public int townSupplyRemaining(String player, SupplyRules.Offer offer, long day) {
        return TownSupplyEngine.remaining(ctx.state.playerMembers.get(player), offer.townQuotaKey(), offer, day);
    }

    public boolean buyTownSupply(String player, int person, long epoch, int index, SupplyRules.Offer expected,
                                 int count, String coreRealm, BooleanSupplier commit) {
        var resident = ctx.state.life.residents.get(person);
        if (ctx.state.scheduler.paused() || resident == null || resident.epoch != epoch || !resident.embodied
                || !resident.activity.equals("work") || !resident.phase.equals("working")
                || !resident.targetId.equals(resident.workId) || ctx.state.combat.engaged.contains(person)
                || !com.example.yuanxian.sim.life.LifeEngine.merchantDaytime(ctx)
                || com.example.yuanxian.sim.commerce.CommerceEngine.hostile(ctx, person, player)) return false;
        var site = ctx.state.life.sites.get(resident.siteId);
        if (site == null || !ctx.state.commerce.markets.containsKey(resident.siteId)
                || !"available".equals(ctx.state.life.availability.get(
                        com.example.yuanxian.sim.life.LifeState.placeKey(resident.siteId, resident.workId)))) return false;
        int tier = townSupplyTier(player);
        var offers = SupplyRules.get().townOffers(site.regionId(), resident.role, tier);
        if (index < 0 || index >= offers.size()) return false;
        var offer = offers.get(index);
        if (!offer.sameListing(expected) || !offer.accessible(tier, jianghuReputation(player))
                || !java.util.Objects.equals(coreRealm, offer.requiredCore(tier))) return false;
        return buySupply(player, offer.townQuotaKey(), offer, commerceDay(), count, commit);
    }

    private boolean buySupply(String player, String key, SupplyRules.Offer offer, long day, int count,
                              BooleanSupplier commit) {
        var member = ctx.state.playerMembers.get(player);
        if (member == null) {
            member = new PlayerMember();
            member.playerId = player;
        }
        if (!TownSupplyEngine.purchase(member, key, offer, day, count, commit)) return false;
        ctx.state.playerMembers.putIfAbsent(player, member);
        return true;
    }

    public java.util.Optional<TownSupplyEngine.BookOrder> townBookOrder(String player) {
        var member = ctx.state.playerMembers.get(player);
        return java.util.Optional.ofNullable(member == null ? null : member.bookOrder);
    }

    public boolean supplyManualCommissioned(String player, String id) {
        var member = ctx.state.playerMembers.get(player);
        return member != null && member.commissionedManuals.contains(id);
    }

    public boolean placeTownBookOrder(String player, TownSupplyEngine.BookOrder order, int tier, BooleanSupplier commit) {
        if (ctx.state.scheduler.paused() || townSupplyTier(player) < tier || townBookOrder(player).isPresent()
                || !order.mode().equals("search") && supplyManualCommissioned(player, order.manuals().getFirst())
                || !commit.getAsBoolean()) return false;
        TownSupplyEngine.ensure(ctx, player).bookOrder = order;
        return true;
    }

    public boolean settleTownBookOrder(String player, String site, TownSupplyEngine.BookOrder order,
                                       int choice, long day, BooleanSupplier commit) {
        var member = ctx.state.playerMembers.get(player);
        if (ctx.state.scheduler.paused() || member == null || !order.equals(member.bookOrder) || !order.site().equals(site)
                || choice >= order.manuals().size() || choice < -1
                || (choice == -1 ? !order.mode().equals("search") : day < order.readyDay())
                || !commit.getAsBoolean()) return false;
        if (choice >= 0 && !order.mode().equals("search")) member.commissionedManuals.add(order.manuals().get(choice));
        member.bookOrder = null;
        return true;
    }

    public SectSupplyEngine.Account sectSupplyAccount(String player, int sect) {
        return SectSupplyEngine.account(ctx, player, sect);
    }

    public SectSupplyEngine.Procurement sectProcurement(int sect) { return SectSupplyEngine.procurement(ctx, sect); }

    public boolean deliverSectProcurement(String player, int sect, long month, int slot, java.util.Map<String, Integer> received,
                                          BooleanSupplier commit) {
        return SectSupplyEngine.deliver(ctx, player, sect, month, slot, received, commit);
    }

    public java.util.List<SupplyRules.Offer> sectSupplyOffers(String player, int sect) {
        var s = ctx.sect(sect);
        if (s == null || !s.active()) return java.util.List.of();
        var account = sectSupplyAccount(player, sect);
        return SupplyRules.get().sectOffers(s.tierId, s.homeRegionId, account.tier(), account.member());
    }

    private static String sectSupplyKey(int sect, SupplyRules.Offer offer) {
        // 同宗的破境丹共用各品质限额；换身份只改变价格与门槛，不刷新回执。
        if (SupplyRules.get().restrictedSectGoods(offer.goods())) return sect + ":" + offer.townQuotaKey();
        return sect + ":" + offer.tier() + ":" + offer.goods().stockKey();
    }

    public int sectSupplyRemaining(String player, int sect, SupplyRules.Offer offer, long day) {
        return TownSupplyEngine.remaining(ctx.state.playerMembers.get(player), sectSupplyKey(sect, offer), offer, day);
    }

    public boolean buySectSupply(String player, int sect, int index, long day, int count, BooleanSupplier commit) {
        var account = sectSupplyAccount(player, sect);
        if (ctx.state.scheduler.paused() || account.hostile() || account.standing() < 0) return false;
        var offers = sectSupplyOffers(player, sect);
        if (index < 0 || index >= offers.size()) return false;
        var offer = offers.get(index);
        long merit = account.member() ? (long) offer.goods().contribution() * count : 0;
        if (account.tier() < offer.tier() || account.contribution() < merit
                || !buySupply(player, sectSupplyKey(sect, offer), offer, day, count, commit)) return false;
        if (account.member()) ctx.state.playerMembers.get(player).setContribution(account.contribution() - (int) merit);
        return true;
    }

    public java.util.Optional<SupplyRules.Offer> sectBarter(String player, int sect) {
        var target = ctx.sect(sect);
        if (target == null || !target.active() || !target.tierId.equals("main")) return java.util.Optional.empty();
        var barter = SupplyRules.get().sectBarter();
        int multiplier = sectSupplyAccount(player, sect).tier() >= barter.tier() ? 2 : 1;
        return java.util.Optional.of(new SupplyRules.Offer(barter.tier(), barter.goods(), barter.goods().limit() * multiplier));
    }

    public boolean tradeSectBarter(String player, int sect, long day, BooleanSupplier commit) {
        var account = sectSupplyAccount(player, sect);
        var offer = sectBarter(player, sect).orElse(null);
        return !ctx.state.scheduler.paused() && !account.hostile() && account.standing() >= 0 && offer != null
                && account.tier() >= offer.tier() && buySupply(player, sectSupplyKey(sect, offer), offer, day, 1, commit);
    }

    public java.util.List<SectSupplyEngine.Guest> sectGuestManuals(int sect) {
        return SectSupplyEngine.manuals(ctx, sect);
    }

    public boolean guestManualClaimed(String player, String id) {
        var member = ctx.state.playerMembers.get(player);
        return member != null && member.guestManuals.contains(id);
    }

    public boolean claimGuestManual(String player, int sect, SectSupplyEngine.Guest guest,
                                    SectSupplyEngine.Qualifications qualifications, BooleanSupplier commit) {
        var account = sectSupplyAccount(player, sect);
        if (ctx.state.scheduler.paused() || account.hostile() || account.member() || account.standing() < guest.standing()
                || account.tier() < guest.tier() || guestManualClaimed(player, guest.technique())
                || !sectGuestManuals(sect).contains(guest) || !qualifications.qualifies(guest) || !commit.getAsBoolean()) return false;
        TownSupplyEngine.ensure(ctx, player).guestManuals.add(guest.technique());
        return true;
    }

    public java.util.List<Integer> staffCommerce(String site) { return com.example.yuanxian.sim.commerce.CommerceEngine.staff(ctx, site); }
    public java.util.Optional<com.example.yuanxian.sim.commerce.CommerceView> commerce(String site) { return com.example.yuanxian.sim.commerce.CommerceEngine.view(ctx, site); }
    public com.example.yuanxian.sim.commerce.CommerceEngine.Quote quoteCommerce(int person,long epoch,String offer,String player) {
        return com.example.yuanxian.sim.commerce.CommerceEngine.quote(ctx,person,epoch,offer,player);
    }
    public boolean commitCommerce(com.example.yuanxian.sim.commerce.CommerceEngine.Quote quote,String player) {
        return com.example.yuanxian.sim.commerce.CommerceEngine.commit(ctx,quote,player);
    }
    public com.example.yuanxian.sim.commerce.CommerceEngine.Quote quoteCommerce(int person,long epoch,String offer,String player,int quantity) {
        return com.example.yuanxian.sim.commerce.CommerceEngine.quote(ctx,person,epoch,offer,player,quantity);
    }

    public boolean canBidAtAuction(AuctionPurchases.Purchase purchase) {
        return AuctionPurchases.canBid(ctx, purchase);
    }

    public java.util.Map<String, java.math.BigInteger> auctionBalance(AuctionPurchases.Purchase purchase) {
        return AuctionPurchases.balance(ctx, purchase);
    }

    public boolean holdAuctionFunds(AuctionPurchases.Purchase purchase, int price,
                                    List<AuctionPurchases.Denomination> denominations) {
        return AuctionPurchases.hold(ctx, purchase, price, denominations);
    }

    public void refundAuctionFunds(AuctionPurchases.Purchase purchase, int price) {
        AuctionPurchases.refund(ctx, purchase, price);
    }

    public boolean deliverAuctionPurchase(AuctionPurchases.Purchase purchase) {
        return AuctionPurchases.deliver(ctx, purchase);
    }

    public java.util.Map<String, Boolean> npcPurchasedManuals(int id) {
        var person = ctx.state.persons.get(id);
        return person == null ? java.util.Map.of() : java.util.Map.copyOf(person.purchasedManuals);
    }

    public boolean npcHeartManual(String id) { return ctx.data.npcHearts().get(id) != null; }

    /** Read-only validation, including existing identities; does not register a site or allocate people. */
    public void validateStoryCast(com.example.yuanxian.sim.life.StoryCastDefinition definition) {
        com.example.yuanxian.sim.life.StoryActors.preflight(ctx, definition);
    }
    public boolean ensureStoryCast(com.example.yuanxian.sim.life.StoryCastDefinition definition) {
        return com.example.yuanxian.sim.life.StoryActors.ensure(ctx, definition);
    }
    public Optional<com.example.yuanxian.sim.life.StoryActorBinding> storyActor(String story, String actor) {
        return Optional.ofNullable(ctx.state.life.storyActors.get(com.example.yuanxian.sim.life.StoryActorBinding.key(story, actor)));
    }
    public Optional<com.example.yuanxian.sim.life.StoryActorBinding> storyActorForPerson(int personId) {
        return com.example.yuanxian.sim.life.StoryActors.forPerson(ctx.state, personId);
    }
    /** Immutable bindings, including tombstones, for owner-filtered presentation. */
    public List<com.example.yuanxian.sim.life.StoryActorBinding> storyActors() {
        return List.copyOf(ctx.state.life.storyActors.values());
    }
    public boolean storyDamageProtected(int personId) {
        return com.example.yuanxian.sim.life.StoryActors.protectedPerson(ctx.state, personId);
    }
    public boolean returnStoryActor(String story, String actor, long expectedRevision) {
        return com.example.yuanxian.sim.life.StoryActors.returnActor(ctx, story, actor, expectedRevision);
    }
    public boolean combatLeased(int personId) { return ctx.state.combat.leases.containsKey(personId); }

    public com.example.yuanxian.sim.profession.ProfessionRules professionRules() { return ctx.data.professionRules(); }
    public Optional<com.example.yuanxian.sim.profession.ProfessionView> profession(int personId) {
        return com.example.yuanxian.sim.profession.ProfessionEngine.view(ctx, personId);
    }
    public Optional<com.example.yuanxian.sim.profession.ProfessionSupplyView> professionSupply(String site) {
        return com.example.yuanxian.sim.profession.ProfessionEngine.supplyView(ctx, site);
    }
    public boolean registerHerbGathering(String site, String place, String herb, int dailyQuota) {
        return com.example.yuanxian.sim.profession.ProfessionEngine.registerGathering(ctx, site, place, herb, dailyQuota);
    }
    public boolean configureHerbGarden(String site, String place, String herb) {
        return com.example.yuanxian.sim.profession.ProfessionEngine.configureGarden(ctx, site, place, herb);
    }
    public boolean bindPhysicalGarden(String siteId, String placeId, String herb, int cropX, int cropY, int cropZ) {
        if (physicalGardenCommitActive) throw new IllegalStateException("physical_garden_commit_active");
        return ProfessionEngine.bindPhysicalGarden(ctx, siteId, placeId, herb, cropX, cropY, cropZ);
    }
    /** Runtime observation of one loaded plot: -2 unknown, -1 empty, 0/1 growing, 2 mature. */
    public boolean observePhysicalGarden(String siteId, String placeId, int age) {
        if (physicalGardenCommitActive) throw new IllegalStateException("physical_garden_commit_active");
        if (age < -2 || age > 2) throw new IllegalArgumentException("invalid_crop_age");
        ProfessionState.Garden garden = ctx.state.life.gardens.get(LifeState.placeKey(siteId, placeId));
        if (garden == null || !garden.physical) throw new IllegalArgumentException("not_physical_garden");
        boolean changed = garden.observedAge != age || age == -1 && garden.tended;
        garden.observedAge = age;
        if (age == -1) garden.tended = false;
        for (var r : ctx.state.life.residents.values())
            if (r.siteId.equals(siteId) && r.targetId.equals(placeId)) changed |= LifeEngine.replanPhysical(ctx, r);
        return changed;
    }
    /** Read-only proposal; a receipt still requires fresh validation and a world mutation callback. */
    public Optional<PhysicalGardenWork> physicalGardenWork(int personId, long epoch) {
        if (physicalGardenCommitActive || ctx.state.scheduler.paused()
                || ctx.state.combat.engaged.contains(personId)) return Optional.empty();
        var r = ctx.state.life.residents.get(personId);
        if (r == null || !ctx.state.persons.containsKey(personId) || !r.embodied || !r.observed
                || r.epoch != epoch || epoch <= 0 || r.pauseTicks > 0 || !"working".equals(r.phase)
                || r.requiredTicks <= 0 || r.progressTicks < r.requiredTicks || r.completedRevision == r.revision
                || r.completedActivities == Long.MAX_VALUE) return Optional.empty();
        var site = ctx.state.life.sites.get(r.siteId);
        var place = site == null ? null : site.place(r.targetId).orElse(null);
        if (place == null || !place.kind().equals("garden")
                || !"available".equals(ctx.state.life.availability.get(LifeState.placeKey(r.siteId, r.targetId))))
            return Optional.empty();
        var garden = ctx.state.life.gardens.get(LifeState.placeKey(r.siteId, r.targetId));
        if (garden == null || !garden.physical || garden.observedAge == -2 || garden.harvestSerial == Long.MAX_VALUE
                || !r.activity.equals(ProfessionEngine.gardenActivity(ctx, r, place, ctx.state.life.clockTicks)))
            return Optional.empty();
        return Optional.of(new PhysicalGardenWork(personId, epoch, r.revision, r.siteId, r.targetId,
                garden.herb, garden.cropX, garden.cropY, garden.cropZ, r.activity, garden.observedAge, garden.harvestSerial));
    }
    /** Server thread only. The callback must recheck the actual block before changing it. */
    public boolean commitPhysicalGardenWork(PhysicalGardenWork work, int harvestUnits, BooleanSupplier mutateWorld) {
        if (work == null || mutateWorld == null || physicalGardenCommitActive) return false;
        if (!physicalGardenWork(work.personId(), work.epoch()).filter(work::equals).isPresent()) return false;
        var r = ctx.state.life.residents.get(work.personId());
        var supply = ctx.state.life.supplies.get(work.siteId());
        if (supply == null) return false;
        if (work.activity().equals("harvest")) {
            if (harvestUnits <= 0 || harvestUnits > ProfessionEngine.stockCapacity(ctx, work.siteId()) - supply.stock)
                return false;
        } else if (harvestUnits != 0) return false;
        if (work.activity().equals("plant") && supply.herbStock.getOrDefault(work.herb(), 0) < ctx.data.professionRules().seedUnits())
            return false;
        physicalGardenCommitActive = true;
        boolean changed;
        try { changed = mutateWorld.getAsBoolean(); }
        finally { physicalGardenCommitActive = false; }
        if (!changed) return false;
        ProfessionEngine.creditPhysicalWork(ctx, r, harvestUnits);
        LifeEngine.finishPhysical(ctx, r);
        return true;
    }
    public boolean staffProfession(int person, String site, String role, String home, String work) {
        if (!com.example.yuanxian.sim.profession.ProfessionEngine.ROLES.contains(role))
            throw new IllegalArgumentException("unknown_profession");
        return LifeEngine.assign(ctx, person, site, role, home, work);
    }
    public LifeRules lifeRules() { return ctx.data.lifeRules(); }
    public long lifeClockTicks() { return ctx.state.life.clockTicks; }
    public void observeLifeDaylight(double fraction) { LifeEngine.observeDaylight(ctx, fraction); }
    public boolean commerceDaytime() { return LifeEngine.merchantDaytime(ctx); }
    public List<LifeSite> lifeSites() { return List.copyOf(ctx.state.life.sites.values()); }
    public int staffTownGuide(String site, String home, String work) { return LifeEngine.staffGuide(ctx, site, home, work); }
    public boolean awaitingCapitalHome(int personId) {
        var person = ctx.state.persons.get(personId);
        return person != null && person.awaitingCapitalHome;
    }

    public int staffHousehold(String site,String home,String work){return LifeEngine.staffHousehold(ctx,site,home,work);}
    public Optional<Integer> townGuide(String site) { return Optional.ofNullable(ctx.state.life.guideAssignments.get(site)); }
    public Optional<LifeSite> lifeSite(String id) { return Optional.ofNullable(ctx.state.life.sites.get(id)); }

    public List<LifeResidentView> lifeResidents() {
        return ctx.state.life.residents.values().stream().filter(r -> ctx.state.persons.containsKey(r.personId))
                .map(r -> r.view()).toList();
    }

    public Optional<LifeResidentView> life(int id) {
        var resident = ctx.state.life.residents.get(id);
        return resident == null || !ctx.state.persons.containsKey(id) ? Optional.empty() : Optional.of(resident.view());
    }

    public Optional<LifeSupplyView> lifeSupply(String siteId) {
        var supply = ctx.state.life.supplies.get(siteId);
        return supply == null ? Optional.empty() : Optional.of(new LifeSupplyView(supply.stock, supply.medicine,
                supply.treasury, supply.gatheredToday, supply.services));
    }

    public boolean registerLifeSite(LifeSite site) { return LifeEngine.registerSite(ctx, site); }
    public boolean ensureCapitalResidents(String site, List<com.example.yuanxian.sim.life.CapitalResidentDefinition> definitions) {
        return com.example.yuanxian.sim.life.CapitalResidents.ensure(ctx, site, definitions);
    }
    public Optional<Integer> capitalResident(String site, String role) {
        return Optional.ofNullable(ctx.state.life.capitalResidents.get(com.example.yuanxian.sim.life.CapitalResidents.key(site, role)));
    }
    public boolean addLifePlace(String siteId, LifePlace place) { return LifeEngine.addPlace(ctx, siteId, place); }
    public boolean assignLife(int id, String siteId, String role, String home, String work) {
        return LifeEngine.assign(ctx, id, siteId, role, home, work);
    }
    public boolean unassignLife(int id) { return LifeEngine.unassign(ctx, id); }
    public boolean setLifePlaceAvailability(String siteId, String placeId, String status) {
        return LifeEngine.availability(ctx, siteId, placeId, status);
    }
    public long activateLife(int id) { return LifeEngine.activate(ctx, id); }
    public boolean checkpointLife(int id, long epoch, int x, int y, int z) {
        return LifeEngine.checkpoint(ctx, id, epoch, x, y, z);
    }
    public boolean releaseLife(int id, long epoch, int x, int y, int z) {
        return LifeEngine.release(ctx, id, epoch, x, y, z);
    }
    public boolean arriveLife(int id, long epoch, long revision) { return LifeEngine.arrive(ctx, id, epoch, revision); }
    public boolean failLife(int id, long epoch, long revision, String reason) {
        return LifeEngine.fail(ctx, id, epoch, revision, reason);
    }
    public boolean visitAuction(int id, String site, String seat) { return LifeEngine.visitAuction(ctx, id, site, seat); }
    public boolean leaveAuction(int id, String site) { return LifeEngine.leaveAuction(ctx, id, site); }
    public boolean pauseLife(int id, long ticks) { return LifeEngine.pause(ctx, id, ticks); }
    public boolean setLifeObserved(int id, boolean observed) { return LifeEngine.observed(ctx, id, observed); }

    /** Effective shared-calendar ticks only. Paused intervals are rebased without payouts. */
    public boolean advanceLife(long calendarTicks, int ticksPerDay) {
        return LifeEngine.clock(ctx, calendarTicks, ticksPerDay, ctx.state.scheduler.paused());
    }

    public boolean rebaseLifeClock(long calendarTicks, int ticksPerDay) {
        return LifeEngine.clock(ctx, calendarTicks, ticksPerDay, true);
    }

    // Near-field leases are shared by sect, wilderness and resident projections.
    public long claimCombat(int id, com.example.yuanxian.sim.combat.NpcCombatProfile initial) {
        return com.example.yuanxian.sim.engine.NpcCombatLedger.claim(ctx, id, initial);
    }
    public boolean ownsCombat(int id, long epoch) {
        return com.example.yuanxian.sim.engine.NpcCombatLedger.owns(ctx, id, epoch);
    }
    public Optional<com.example.yuanxian.sim.combat.NpcCombatProfile> combatProfile(int id) {
        return Optional.ofNullable(ctx.state.combat.profiles.get(id));
    }
    public boolean trySpendSpiritualPower(int id, long cost) {
        return com.example.yuanxian.sim.engine.NpcCultivation.spend(ctx, id, cost);
    }
    public boolean recoverSpiritualPower(int id, long amount) {
        return com.example.yuanxian.sim.engine.NpcCultivation.recover(ctx, id, amount);
    }
    public int spiritualPowerRecoveryFactor(int id) {
        return com.example.yuanxian.sim.engine.NpcCultivation.recoveryFactor(ctx, id);
    }

    public Optional<com.example.yuanxian.sim.cultivation.NpcHeartLoadout> npcHearts(int id) {
        Person person = ctx.state.persons.get(id);
        return person == null ? Optional.empty() : Optional.of(person.hearts);
    }
    public boolean checkpointCombat(int id, long epoch, com.example.yuanxian.sim.combat.NpcCombatProfile profile) {
        return com.example.yuanxian.sim.engine.NpcCombatLedger.checkpoint(ctx, id, epoch, profile);
    }
    public boolean engageCombat(int id, long epoch, boolean fighting) {
        return com.example.yuanxian.sim.engine.NpcCombatLedger.engage(ctx, id, epoch, fighting);
    }
    public boolean releaseCombat(int id, long epoch) {
        return com.example.yuanxian.sim.engine.NpcCombatLedger.release(ctx, id, epoch);
    }
    public boolean combatEngaged(int id) { return ctx.state.combat.engaged.contains(id); }
    public boolean combatGrudge(int id, ActorRef actor) {
        var grudges = ctx.state.combat.grievances.get(id);
        var person = ctx.state.persons.get(id);
        var sectGrudges = person == null ? null : ctx.state.combat.sectGrievances.get(person.sectId);
        return (grudges != null && grudges.containsKey(actor.stableKey()))
                || (sectGrudges != null && sectGrudges.containsKey(actor.stableKey()));
    }
    public boolean sectCombatGrudge(int sectId, String playerId) {
        var grievances = ctx.state.combat.sectGrievances.get(sectId);
        return grievances != null && grievances.containsKey("player:" + playerId);
    }
    public String killerName(int id) {
        var tomb = ctx.state.tombstones.get(id);
        if (tomb == null) return "";
        if (!tomb.killerName.isEmpty()) return tomb.killerName;
        return person(tomb.killerId).map(PersonView::name).orElse("");
    }
    public boolean giveReformationLotus(int id, long epoch, String giver) {
        return com.example.yuanxian.sim.engine.NpcNascent.give(ctx, id, epoch, giver);
    }

    public boolean combatDeath(int id, long epoch, String killer, String name, String cause, int standingPenalty) {
        return com.example.yuanxian.sim.engine.NpcCombatLedger.die(ctx, id, epoch, killer, name, cause, standingPenalty);
    }

    // ------------------------------------------------------------------ views

    public Overview overview(int daysPerYear) {
        Map<String, Integer> byRealm = new LinkedHashMap<>();
        for (var realm : ctx.realms.realms()) {
            byRealm.put(realm.id(), 0);
        }
        for (Person p : ctx.state.persons.values()) {
            byRealm.merge(ctx.realm(p).id(), 1, Integer::sum);
        }
        int active = 0;
        int destroyed = 0;
        for (Sect s : ctx.state.sects.values()) {
            if (s.active()) {
                active++;
            } else {
                destroyed++;
            }
        }
        List<Person> top = new ArrayList<>(ctx.state.persons.values());
        top.sort(Comparator.comparingDouble(SimContext::standing).reversed().thenComparingInt(p -> p.id));
        List<Integer> topIds = new ArrayList<>();
        for (int i = 0; i < Math.min(5, top.size()); i++) {
            topIds.add(top.get(i).id);
        }
        return new Overview(ctx.state.day, date(daysPerYear), ctx.state.tierId, ctx.state.persons.size(),
                ctx.populationTier().population(), byRealm, active, destroyed,
                ctx.state.tombstones.size(), ctx.state.nextEventId - 1, topIds);
    }

    public List<SectView> sects(boolean includeDestroyed) {
        List<SectView> out = new ArrayList<>();
        for (Sect s : ctx.state.sects.values()) {
            if (includeDestroyed || s.active()) {
                out.add(sectView(s));
            }
        }
        return out;
    }

    /** Ids of the heritages lost with their sects and not yet rekindled, in the order they were lost. */
    public List<String> lostHeritageIds() {
        List<String> out = new ArrayList<>();
        ctx.state.lostHeritages.forEach(h -> out.add(h.heritageId()));
        return out;
    }

    public Optional<SectView> sect(int sectId) {
        Sect s = ctx.state.sects.get(sectId);
        return s == null ? Optional.empty() : Optional.of(sectView(s));
    }

    private SectView sectView(Sect s) {
        List<Person> members = ctx.members(s.id);
        Person top = null;
        for (Person p : members) {
            if (top == null || SimContext.standing(p) > SimContext.standing(top)) {
                top = p;
            }
        }
        List<SectView.Relation> relations = new ArrayList<>();
        for (SectRelation r : s.relations.values()) {
            relations.add(new SectView.Relation(r.other, r.value, r.state, r.causeEventId));
        }
        Sect source = ctx.heritageSource(s);
        ContentTables.Technique sig = ctx.data.technique(source.signatureTechniqueId);
        ContentTables.Heritage heritage = ctx.data.heritage(source.heritageId);
        return new SectView(s.id, s.name, s.homeRegionId, s.gateX, s.gateZ, s.gateRealized, s.founderId,
                ctx.nameOf(s.founderId), s.foundedDay, s.masterId, ctx.nameOf(s.masterId), members.size(),
                top == null ? "" : ctx.realm(top).id(), s.resources, s.prestige, source.basicTechniqueId, source.signatureTechniqueId,
                sig == null ? "" : sig.name(), heritage == null ? "" : heritage.id(),
                heritage == null ? "" : heritage.name(), s.state, s.destroyedDay, s.parentSectId,
                List.copyOf(relations), s.tierId);
    }

    /** Living first, then the dead, each in id order; matches name or Daoist title. */
    public List<PersonView> findPersons(String nameFragment, int limit) {
        List<PersonView> out = new ArrayList<>();
        for (Person p : ctx.state.persons.values()) {
            if (out.size() >= limit) {
                return out;
            }
            if (p.name().contains(nameFragment) || ctx.title(p).contains(nameFragment)) {
                out.add(personView(p));
            }
        }
        for (Tombstone t : ctx.state.tombstones.values()) {
            if (out.size() >= limit) {
                return out;
            }
            if (t.name.contains(nameFragment) || t.title.contains(nameFragment)) {
                out.add(tombView(t));
            }
        }
        return out;
    }

    public Optional<PersonView> person(int personId) {
        Person p = ctx.state.persons.get(personId);
        if (p != null) {
            return Optional.of(personView(p));
        }
        Tombstone t = ctx.state.tombstones.get(personId);
        return t == null ? Optional.empty() : Optional.of(tombView(t));
    }

    /** Living members whose status is "at the sect", in id order. */
    public List<PersonView> membersAt(int sectId) {
        List<PersonView> out = new ArrayList<>();
        for (Person p : ctx.members(sectId)) {
            if (p.status.equals("at_sect")) {
                out.add(personView(p));
            }
        }
        return out;
    }

    /** The latest {@code limit} kept events of at least {@code minImportance}, oldest first. */
    public List<SimEvent> recentEvents(int minImportance, int limit) {
        return recentEvents(minImportance, limit, e -> true);
    }

    /**
     * The latest {@code limit} kept events of at least {@code minImportance} that pass
     * {@code filter}, oldest first.
     */
    public List<SimEvent> recentEvents(int minImportance, int limit, Predicate<SimEvent> filter) {
        List<SimEvent> out = new ArrayList<>();
        List<SimEvent> all = ctx.state.chronicle;
        for (int i = all.size() - 1; i >= 0 && out.size() < limit; i--) {
            SimEvent e = all.get(i);
            if (e.importance() >= minImportance && filter.test(e)) {
                out.add(e);
            }
        }
        java.util.Collections.reverse(out);
        return out;
    }

    /** The kept event with this id, or empty when there is none or it has been pruned. */
    public Optional<SimEvent> event(long id) {
        List<SimEvent> all = ctx.state.chronicle;
        int lo = 0;
        int hi = all.size() - 1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            long midId = all.get(mid).id();
            if (midId < id) {
                lo = mid + 1;
            } else if (midId > id) {
                hi = mid - 1;
            } else {
                return Optional.of(all.get(mid));
            }
        }
        return Optional.empty();
    }

    /** The sim's realm ids, weakest first. */
    public List<String> realmIds() {
        List<String> out = new ArrayList<>();
        for (var realm : ctx.realms.realms()) {
            out.add(realm.id());
        }
        return List.copyOf(out);
    }

    /** The name of a person, living or dead, or "" when the id is unknown. */
    public String nameOf(int personId) {
        return ctx.nameOf(personId);
    }

    /** The sect a person, living or dead, belongs (or last belonged) to, or -1. */
    public int sectOf(int personId) {
        Person p = ctx.state.persons.get(personId);
        if (p != null) {
            return p.sectId;
        }
        Tombstone t = ctx.state.tombstones.get(personId);
        return t == null ? -1 : t.sectId;
    }

    /** Living people now in a region, in id order. */
    public List<PersonView> livingIn(String regionId) {
        List<PersonView> out = new ArrayList<>();
        for (Person p : ctx.state.persons.values()) {
            if (p.regionId.equals(regionId)) {
                out.add(personView(p));
            }
        }
        return out;
    }

    /** True when the region graph has this region (so {@link #region} will not throw). */
    public boolean hasRegion(String regionId) {
        return ctx.hasRegion(regionId);
    }

    public RegionView region(String regionId, int daysPerYear) {
        GenRegion r = ctx.region(regionId);
        int living = 0;
        for (Person p : ctx.state.persons.values()) {
            if (p.regionId.equals(regionId)) {
                living++;
            }
        }
        List<Integer> sectIds = new ArrayList<>();
        for (Sect s : ctx.state.sects.values()) {
            if (s.active() && s.homeRegionId.equals(regionId)) {
                sectIds.add(s.id);
            }
        }
        List<SimEvent> recent = new ArrayList<>();
        List<SimEvent> all = ctx.state.chronicle;
        for (int i = all.size() - 1; i >= 0 && recent.size() < 10; i--) {
            SimEvent e = all.get(i);
            if (e.importance() >= 2 && e.regionId().equals(regionId)) {
                recent.add(e);
            }
        }
        java.util.Collections.reverse(recent);
        return new RegionView(r.id(), r.displayName(), r.tier(), r.qi().lo(), r.qi().hi(), r.danger().lo(),
                r.danger().hi(), SimContext.admitsSects(r), living, sectIds, recent);
    }

    private PersonView personView(Person p) {
        List<PersonView.Relation> relations = new ArrayList<>();
        for (Relation r : p.relations) {
            relations.add(new PersonView.Relation(r.other, r.kind, r.strength, r.causeEventId));
        }
        ContentTables.Technique t = ctx.technique(p);
        return new PersonView(p.id, p.name(), ctx.title(p), p.gender, true, p.birthDay, -1, "", -1,
                rootList(p.root), ctx.rootGrade(p).id(), ctx.realm(p).id(), p.stage, p.progress, p.sectId,
                ctx.sectName(p.sectId), p.rank, p.masterId, p.regionId, p.status, p.techniqueId,
                t == null ? "" : t.name(), p.injury,
                List.of(p.ambition, p.aggression, p.caution, p.wanderlust, p.loyalty), List.copyOf(relations),
                p.prodigy, p.foundationQuality, p.goldenCoreQuality, p.spiritualPower,
                com.example.yuanxian.sim.engine.NpcCultivation.powerCap(ctx,p));
    }

    private PersonView tombView(Tombstone t) {
        return new PersonView(t.id, t.name, t.title, t.gender, false, t.birthDay, t.deathDay, t.cause, t.killerId,
                List.of(), t.rootGrade, ctx.realms.get(t.realm).id(), t.stage, 0.0, t.sectId, ctx.sectName(t.sectId),
                t.rank, t.masterId, "", "dead", t.techniqueId, techniqueName(t.techniqueId), 0, List.of(), List.of(),
                t.prodigy, t.foundationQuality, t.goldenCoreQuality, 0, 0);
    }

    private String techniqueName(String id) {
        ContentTables.Technique t = ctx.data.technique(id);
        return t == null ? "" : t.name();
    }

    private static List<Integer> rootList(int[] root) {
        List<Integer> out = new ArrayList<>(root.length);
        for (int v : root) {
            out.add(v);
        }
        return List.copyOf(out);
    }

    // ------------------------------------------------------------------ players (sect entry, slice 1)
    //
    // The player-membership interface. A player is never a person: players are kept in
    // WorldState.playerMembers by UUID string, are not in members()/membersAt(), and never count
    // as a sect's people. The runtime (sim.runtime.player.WorldSimPlayers) is the only caller that
    // mutates; it refreshes the qualification snapshot and marks the saved data dirty.

    /** The ledger record of a player (by UUID string), or empty when the player never joined a sect. */
    public Optional<PlayerMemberView> playerMember(String playerId) {
        PlayerMember m = ctx.state.playerMembers.get(playerId);
        return m == null ? Optional.empty() : Optional.of(playerMemberView(m));
    }

    /** Every player record, current members and former ones, in player-id order. */
    public List<PlayerMemberView> playerMembers() {
        List<PlayerMemberView> out = new ArrayList<>();
        for (PlayerMember m : ctx.state.playerMembers.values()) {
            out.add(playerMemberView(m));
        }
        return out;
    }

    /**
     * The sect's steward (守山执事), derived and never stored. The gate is guarded by the strongest
     * inner disciple or elder at the sect ({@link #membersAt}); without one by the strongest outer
     * disciple, and by the sect master only when alone. Equals go to the lower rank, then the lowest
     * id. Empty when nobody is at the sect.
     */
    public Optional<PersonView> stewardOf(int sectId) {
        List<String> realms = realmIds();
        var order = java.util.Comparator.comparingInt((PersonView p) -> stewardOrder(p.rank()))
                .thenComparingInt(p -> -realms.indexOf(p.realmId())).thenComparingInt(p -> -p.stage())
                .thenComparingInt(p -> p.rank().equals("elder") ? 1 : 0).thenComparingInt(PersonView::id);
        PersonView best = null;
        for (PersonView p : membersAt(sectId)) {
            if (ctx.state.life.residents.containsKey(p.id())) continue;
            if (best == null || order.compare(p, best) < 0) best = p;
        }
        return Optional.ofNullable(best);
    }

    private static int stewardOrder(String rank) {
        return switch (rank) {
            case "inner", "elder" -> 0;
            case "outer" -> 1;
            case "sect_master" -> 2;
            default -> 3;
        };
    }

    /**
     * Whether this player may join this sect now, judged from the ledger record, the sect, the
     * qualification and {@code rules.player.admission}/{@code leave}. Does not change the ledger.
     */
    public Admission admission(String playerId, int sectId, PlayerQualification q) {
        return PlayerAffairs.admission(ctx, playerId, sectId, q);
    }

    public Rules.PlayerRealmStage minimumAdmissionRealm(String tierId) {
        return ctx.rules.player().admission().minimumByTier().get(tierId);
    }

    /**
     * Joins the player to the sect as an outer disciple and records a {@code player_join} event.
     * Throws IllegalArgumentException with the {@link Admission} reason when the player may not
     * join.
     *
     * <p>Called between settled days: the event is dated {@link #day()} (the day the next
     * {@link #step} settles), is in the chronicle at once ({@link #recentEvents}), and is not
     * returned again by the next {@link #step}.
     */
    public SimEvent joinSect(String playerId, String playerName, int sectId, PlayerQualification q) {
        return joinSect(playerId, playerName, sectId, q, false);
    }

    /**
     * As {@link #joinSect(String, String, int, PlayerQualification)}; {@code force} (admin commands
     * only) needs just an active sect the player is not already in (else IllegalArgumentException
     * "sect_inactive" or "already_member") and skips cooldown, standing, awakening, realm and the
     * selective bar. A forced player in another sect leaves it first with no standing penalty and no
     * {@code player_leave} event. The join standing, snapshot and {@code player_join} event apply.
     */
    public SimEvent joinSect(String playerId, String playerName, int sectId, PlayerQualification q, boolean force) {
        return joinSect(playerId,playerName,sectId,q,force,false);
    }

    public SimEvent joinSect(String playerId, String playerName, int sectId, PlayerQualification q, boolean force, boolean kinship) {
        SimEvent event = PlayerAffairs.join(ctx, playerId, playerName, sectId, q, force, kinship);
        SocialEngine.backfillMembers(ctx.state.social, ctx.state);
        return event;
    }

    /**
     * The player leaves their sect (standing penalty, rejoin cooldown); records {@code player_leave}
     * (timed like {@link #joinSect}). Throws IllegalArgumentException("not_member") when the player
     * is in no sect.
     */
    public SimEvent leaveSect(String playerId, String playerName) {
        return PlayerAffairs.leave(ctx, playerId, playerName);
    }

    /**
     * Admin: sets a member's rank ({@code outer}, {@code inner} or {@code elder}). A rise records
     * {@code player_promotion} (timed like {@link #joinSect}); empty when the rank is unchanged or
     * lowered. Throws IllegalArgumentException for an unknown rank or ("not_member") a player in no
     * sect.
     */
    public Optional<SimEvent> promotePlayer(String playerId, String playerName, String rank) {
        return PlayerAffairs.promote(ctx, playerId, playerName, rank);
    }

    // ------------------------------------------------------------------ scripture hall (sect entry, slice 2)

    /**
     * The techniques (ledger ids, paths without namespace) this player may borrow from their sect's
     * scripture hall at their rank, in chain order without duplicates: outer the heritage chain's
     * first technique (no heritage: the sect's basic technique), inner the first two (no heritage:
     * basic and signature), elder the whole chain (no heritage: basic and signature). Empty ids and
     * {@code basic_breathing} (mortal grade, no manual) are left out. Empty when the player is in
     * no sect.
     */
    public List<String> borrowable(String playerId) {
        return PlayerAffairs.borrowable(ctx, playerId);
    }

    /** Whether the player has borrowed this technique's manual (the record outlives membership). */
    public boolean hasBorrowed(String playerId, String techniqueId) {
        PlayerMember m = ctx.state.playerMembers.get(playerId);
        return m != null && m.borrowed.contains(techniqueId);
    }

    /**
     * Records that the player borrowed this technique's manual and a {@code player_borrow} event
     * (timed like {@link #joinSect}). Throws IllegalArgumentException with the reason
     * {@code not_member}, {@code not_borrowable} or {@code already_borrowed}, checked in that order.
     */
    public SimEvent recordBorrow(String playerId, String playerName, String techniqueId) {
        return PlayerAffairs.borrow(ctx, playerId, playerName, techniqueId);
    }

    public int manualContributionCost(String player, String techniqueId) {
        return PlayerAffairs.manualCost(ctx, player, techniqueId);
    }

    public boolean earlyManual(String player, String techniqueId) {
        return PlayerAffairs.earlyManuals(ctx, player).contains(techniqueId);
    }

    public int manualContributionCost(String techniqueId) { return com.example.yuanxian.sim.economy.PlayerEconomy.manualCost(ctx, techniqueId); }
    public boolean exchangeManual(String player, String name, String technique, BooleanSupplier inventoryCommit) {
        return PlayerAffairs.borrow(ctx, player, name, technique, inventoryCommit) != null;
    }
    public com.example.yuanxian.sim.economy.PlayerEconomyRules playerEconomyRules() { return ctx.data.playerEconomy(); }
    public int jianghuReputation(String player) { return com.example.yuanxian.sim.economy.PlayerEconomy.reputation(ctx, player); }
    public boolean rewardExpedition(String player, String name, com.example.yuanxian.sim.economy.TaskReward reward, BooleanSupplier inventoryCommit) {
        return com.example.yuanxian.sim.economy.PlayerEconomy.rewardExpedition(ctx, player, name, reward, inventoryCommit);
    }
    public com.example.yuanxian.sim.commerce.TownProsperity townProsperity(String site) {
        var market = ctx.state.commerce.markets.get(site);
        return market == null ? com.example.yuanxian.sim.commerce.TownProsperity.EMPTY : market.prosperity;
    }
    public boolean townReserve(String site, String kind, int delta, BooleanSupplier commit) {
        var market = ctx.state.commerce.markets.get(site);
        return market != null && com.example.yuanxian.sim.commerce.TownProsperity.changeReserve(market, kind, delta, commit);
    }
    public void settleBeastTide(String site, boolean victory, long damagedUntil) {
        var market = ctx.state.commerce.markets.get(site);
        if (market == null) return;
        if (victory) market.prosperity = market.prosperity.develop(com.example.yuanxian.tide.TideRules.get().victoryGrowth());
        if (damagedUntil > 0) market.prosperity = market.prosperity.damage(damagedUntil);
    }
    public int commerceReputationRequired(String offer) {
        var row = ctx.data.commerceRules().offer(offer); return row == null ? 0 : ctx.data.playerEconomy().reputationFor(row);
    }
    public com.example.yuanxian.sim.economy.TaskReward sectTaskReward(String player) { return com.example.yuanxian.sim.economy.PlayerEconomy.openSectReward(ctx, player); }
    public com.example.yuanxian.sim.economy.TaskReward sectTaskOfferReward(String player) {
        var task = offerTask(player).orElseThrow(() -> new IllegalArgumentException("no_task"));
        return com.example.yuanxian.sim.economy.PlayerEconomy.sectReward(ctx, player, task.id(), task.year(), ctx.data.sectTask(task.id()).contribution());
    }
    public boolean completeSectTask(String player, String name, TaskView expected, BooleanSupplier inventoryCommit) {
        if (!task(player).filter(expected::equals).isPresent()) return false;
        return PlayerAffairs.completeTask(ctx, player, name, inventoryCommit) != null;
    }
    public Optional<com.example.yuanxian.sim.economy.TownAssignment> townTask(String player) {
        var m = ctx.state.playerMembers.get(player); return m == null ? Optional.empty() : Optional.ofNullable(m.townTask);
    }
    public boolean townTaskAvailable(String player, String site, long day) {
        var m = ctx.state.playerMembers.get(player); return ctx.state.life.sites.containsKey(site) && day >= 0
                && (m == null || m.townTask == null && m.townTaskDays.getOrDefault(site, -1L) < day);
    }
    public com.example.yuanxian.sim.economy.TownAssignment townTaskOffer(String player, String site, String task, long day) {
        return com.example.yuanxian.sim.economy.PlayerEconomy.offerTown(ctx, player, site, task, day);
    }
    public com.example.yuanxian.sim.economy.TownAssignment acceptTownTask(String player, String name, String site, String task, long day) {
        return com.example.yuanxian.sim.economy.PlayerEconomy.acceptTown(ctx, player, name, site, task, day);
    }
    public boolean advanceTownHunt(String player, String region) { return com.example.yuanxian.sim.economy.PlayerEconomy.advanceTown(ctx, player, region); }
    public boolean completeTownTask(String player, String site, com.example.yuanxian.sim.economy.TownAssignment expected, BooleanSupplier inventoryCommit) {
        return com.example.yuanxian.sim.economy.PlayerEconomy.completeTown(ctx, player, site, expected, inventoryCommit);
    }

    /** Refreshes a player's name and qualification snapshot; does nothing when the player has no record. */
    public void updatePlayerQualification(String playerId, String playerName, PlayerQualification q) {
        PlayerMember m = ctx.state.playerMembers.get(playerId);
        if (m == null) {
            return;
        }
        m.playerName = playerName;
        m.realmId = q.realmId();
        m.stageIndex = q.stageIndex();
        m.awakened = q.awakened();
        m.rootPeak = q.rootPeak();
    }

    // ------------------------------------------------------------------ tasks and masters (sect entry, slice 3)

    /**
     * The player's open sect task joined with its row of {@code sect_tasks.json}, or empty when the
     * player has no record, no open task, or a task id the data no longer has. {@code ready} is
     * {@code progress >= count}, except tribute, which the ledger never calls ready (the runtime
     * checks the inventory at turn-in).
     */
    public Optional<TaskView> task(String playerId) {
        PlayerMember m = ctx.state.playerMembers.get(playerId);
        if (m == null || m.taskId.isEmpty()) {
            return Optional.empty();
        }
        ContentTables.SectTask t = ctx.data.sectTask(m.taskId);
        if (t == null) {
            return Optional.empty();
        }
        boolean ready = !ContentTables.TASK_TRIBUTE.equals(t.kind()) && m.taskProgress >= t.count();
        String target = m.taskTargetSectId < 0 ? "" : ctx.sectName(m.taskTargetSectId);
        return Optional.of(new TaskView(t.id(), t.kind(), t.count(), sectTaskReward(playerId).contribution(), m.taskProgress,
                m.taskTargetSectId, target, m.taskYear, ready));
    }

    /**
     * The task the steward would hand this player now; computed, never recorded. One task a sim
     * year: empty for a player in no sect, with an open task, who already took one this year, or
     * when there is nothing to give. The pick is {@code SimRng.at(seed, first day of the year,
     * hash(playerId), Purpose.PLAYER_TASK, year)} over {@code sect_tasks.json}, so it holds for the
     * whole year; a courier's destination is another active sect from the same rng (no other active
     * sect: no courier). {@link #acceptTask} records it.
     */
    public Optional<TaskView> offerTask(String playerId) {
        return PlayerAffairs.offerTask(ctx, playerId);
    }

    /**
     * Records the task {@link #offerTask} gives (progress 0, {@code taskYear} this year) and its
     * event (timed like {@link #joinSect}). Throws IllegalArgumentException with the reason
     * {@code not_member}, {@code task_active}, {@code task_done_this_year} or {@code no_task}.
     */
    public SimEvent acceptTask(String playerId, String playerName) {
        return PlayerAffairs.acceptTask(ctx, playerId, playerName);
    }

    /**
     * Adds {@code amount} to the open task's progress, capped at its count. False (nothing changes)
     * when the player has no open task or its kind is not {@code kind}.
     */
    public boolean advanceTask(String playerId, String kind, int amount) {
        return PlayerAffairs.advanceTask(ctx, playerId, kind, amount);
    }

    /**
     * Turns in the open task: contribution += its contribution, a {@code player_task_done} event
     * (timed like {@link #joinSect}), the task cleared but {@code taskYear} kept. Tribute is judged
     * by the caller, who has already checked and taken the stones. Throws IllegalArgumentException
     * with the reason {@code no_task} or {@code not_ready}.
     */
    public SimEvent completeTask(String playerId, String playerName) {
        return PlayerAffairs.completeTask(ctx, playerId, playerName);
    }

    /**
     * Takes {@code masterId} (an elder or the sect master at the sect) as the player's master and
     * records {@code player_apprentice} (timed like {@link #joinSect}). Throws
     * IllegalArgumentException with the reason {@code not_member}, {@code rank_too_low},
     * {@code has_master} or {@code master_not_here}.
     */
    public SimEvent apprentice(String playerId, String playerName, int masterId) {
        return PlayerAffairs.apprentice(ctx, playerId, playerName, masterId);
    }

    public SimEvent apprentice(String playerId, String playerName, int masterId, String path) {
        return PlayerAffairs.apprentice(ctx, playerId, playerName, masterId, path);
    }

    public com.example.yuanxian.sim.mentorship.Mentorship mentorship() { return mentorship; }
    public long masterGuidancePercent() { return Math.round(ctx.rules.cultivation().masterGuidance() * 100); }
    public boolean hasFreeLesson(String player) { return mentorship.hasFreeLesson(player); }
    public boolean consumeFreeLesson(String player, int master) { return mentorship.consumeFreeLesson(player, master); }
    public boolean validMentorCopy(String player, String key, long serial) {
        return mentorship.validCopy(player, key, serial);
    }
    public boolean learnedMentorSeal(String player, String key) { return mentorship.learnedSeal(player, key); }
    public boolean learnMentorSeal(String player, String key, long serial) {
        return mentorship.learnSeal(player, key, serial);
    }

    private PlayerMemberView playerMemberView(PlayerMember m) {
        return new PlayerMemberView(m.playerId, m.playerName, m.sectId, m.sectId < 0 ? "" : ctx.sectName(m.sectId),
                m.rank, m.joinedDay, m.masterId, m.masterId < 0 ? "" : ctx.nameOf(m.masterId), m.contribution(),
                m.borrowed, m.standings, m.leftSectId, m.leftDay, m.realmId, m.stageIndex, m.awakened,
                m.rootPeak, m.taskId, m.taskProgress, m.taskTargetSectId, m.taskYear);
    }

    public com.example.yuanxian.sim.data.SectProgressionRules sectProgression() { return ctx.rules.sectProgression(); }
    public long tournamentMonth() { return ctx.state.tournaments.month; }
    public boolean advanceTournamentMonth(long month) { return SectTournaments.advanceMonth(ctx, month); }
    public boolean arrangeNpcTournamentGroup(int sect) { return SectTournaments.arrangeNpc(ctx, sect); }
    public Enrollment tournamentEligibility(int sect, String player) { return SectTournaments.eligibility(ctx, sect, player); }
    public Rules.PlayerThreshold tournamentThreshold(int sect) {
        return ctx.rules.sectProgression().promotion(ctx.sect(sect).tierId, ctx.rules.player().promotion()).inner();
    }
    public Enrollment enterTournament(int sect, String player) { return SectTournaments.enroll(ctx, sect, player); }
    public Optional<Standing> tournamentStanding(int sect, String player) { return SectTournaments.standing(ctx, sect, player); }
    public List<Fixture> tournamentFixtures(int sect) { return SectTournaments.fixtures(ctx, sect); }
    public boolean validTournamentFixture(Fixture fixture) { return SectTournaments.eligibleFixture(ctx, fixture); }
    public boolean recordTournamentResult(Ticket ticket, Outcome outcome) { return SectTournaments.record(ctx, ticket, outcome); }
    public boolean simulateTournamentFixture(Fixture fixture) { return SectTournaments.simulate(ctx, fixture); }
    public boolean settleSectMonth(long month) {
        boolean changed = com.example.yuanxian.sim.engine.SectBenefits.observeMonth(ctx, month);
        return SectSupplyEngine.refresh(ctx) || changed;
    }

    public Optional<PromotionBook> pendingPromotionBook(String playerId) {
        var member = ctx.state.playerMembers.get(playerId);
        return member == null || member.promotionBooks.isEmpty()
                ? Optional.empty() : Optional.of(member.promotionBooks.getFirst());
    }

    public boolean claimPromotionBook(String playerId, PromotionBook expected, BooleanSupplier commit) {
        var member = ctx.state.playerMembers.get(playerId);
        if (member == null || member.promotionBooks.isEmpty()
                || !member.promotionBooks.getFirst().equals(expected) || !commit.getAsBoolean()) return false;
        member.promotionBooks.removeFirst();
        return true;
    }

    public java.util.Map<String, java.math.BigInteger> pendingStipend(String playerId) {
        return com.example.yuanxian.sim.engine.SectBenefits.pending(ctx, playerId);
    }
    public java.util.Map<String, java.math.BigInteger> npcStipend(int personId) {
        var p = ctx.state.persons.get(personId);
        return p == null ? java.util.Map.of() : p.stipend.balance();
    }
    public boolean claimStipend(String playerId, int sectId, java.util.Map<String, java.math.BigInteger> expected, java.util.Map<String, java.math.BigInteger> paid,
                                 java.util.function.BooleanSupplier commit) {
        return com.example.yuanxian.sim.engine.SectBenefits.claim(ctx, playerId, sectId, expected, paid, commit);
    }
    public java.util.Optional<com.example.yuanxian.sim.sect.ElderAssessment.Trial> elderTrial(String playerId) {
        var m = ctx.state.playerMembers.get(playerId);
        return java.util.Optional.ofNullable(m == null ? null : m.elderTrial);
    }
    public String elderTrialRefusal(String playerId) { return PlayerAffairs.elderTrialRefusal(ctx, playerId); }
    public void startElderTrial(String playerId, com.example.yuanxian.sim.sect.ElderAssessment.Trial trial) {
        PlayerAffairs.startElderTrial(ctx, playerId, trial);
    }
    public boolean cancelElderTrial(String playerId) { return PlayerAffairs.cancelElderTrial(ctx, playerId); }
    public boolean completeElderTrial(String playerId, String attempt, String target, long now) {
        return PlayerAffairs.completeElderTrial(ctx, playerId, attempt, target, now);
    }

    // ------------------------------------------------------------------ mutations

    /**
     * Admin: {@code sectA} declares war on {@code sectB} now. Both relations are at war from today
     * and the {@code war} event (the declarer's master speaks, as in a war of the yearly politics)
     * is recorded, timed like {@link #joinSect}; the war then runs its yearly course. Throws
     * IllegalArgumentException with the reason {@code no_sect}, {@code same_sect},
     * {@code sect_inactive} or {@code already_at_war}.
     */
    public SimEvent declareWar(int sectA, int sectB) {
        return AdminActs.declareWar(ctx, sectA, sectB);
    }

    /**
     * Admin: the sect is destroyed now, as by ruin: the {@code sect_destroyed} event (the ruin
     * line) and then the dissolution's own (members become rogues, its players are released with
     * {@code player_leave} lines, a held heritage is lost), timed like {@link #joinSect}. Returns the
     * {@code sect_destroyed} event; the others follow it in the chronicle with it as their cause.
     * Throws IllegalArgumentException with the reason {@code no_sect} or {@code sect_inactive}.
     */
    public SimEvent destroySect(int sectId) {
        return AdminActs.destroySect(ctx, sectId);
    }

    public void markGateRealized(int sectId, boolean realized) {
        requireSect(sectId).gateRealized = realized;
    }

    /** Admin/test only; rejects a point outside any region. Moves the sect's seat with its gate. */
    public void moveGate(int sectId, int worldX, int worldZ) {
        Sect s = requireSect(sectId);
        if(ctx.graph.geometry()!=null&&!ctx.graph.geometry().sectSites().isEmpty()
                &&(worldX!=s.gateX||worldZ!=s.gateZ))
            throw new IllegalArgumentException("修仙世界宗门只能使用创建世界时认领的预留地块");
        Optional<String> region = RegionQueries.regionAt(ctx.graph, worldX, worldZ);
        if (region.isEmpty()) {
            throw new IllegalArgumentException("(" + worldX + ", " + worldZ + ") is outside every region");
        }
        String old = s.homeRegionId;
        s.gateX = worldX;
        s.gateZ = worldZ;
        s.homeRegionId = region.get();
        for (Person p : ctx.members(sectId)) {
            if (p.homeRegionId.equals(old)) {
                p.homeRegionId = s.homeRegionId;
            }
            if (p.status.equals("at_sect")) {
                p.regionId = s.homeRegionId;
            }
        }
    }

    private Sect requireSect(int sectId) {
        Sect s = ctx.state.sects.get(sectId);
        if (s == null) {
            throw new IllegalArgumentException("no sect with id " + sectId);
        }
        return s;
    }
}
