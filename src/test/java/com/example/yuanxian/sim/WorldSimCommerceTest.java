package com.example.yuanxian.sim;

import static org.junit.jupiter.api.Assertions.*;
import com.example.yuanxian.region.runtime.RegionGraph;
import com.example.yuanxian.sim.commerce.*;
import com.example.yuanxian.sim.combat.NpcCombatProfile;
import com.example.yuanxian.sim.life.*;
import com.example.yuanxian.sim.model.*;
import com.example.yuanxian.worldplan.WorldPlan;
import com.example.yuanxian.worldplan.WorldPlanRules;
import com.google.gson.*;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;

/** Ledger receipts and real life callbacks, not a claim of native inventory or client testing. */
class WorldSimCommerceTest {
    static final long SEED=42;
    static final int DAY=24_000;
    static final String A="00000000-0000-0000-0000-00000000000a",B="00000000-0000-0000-0000-00000000000b";
    static final String SITE="shop_town",PILL="yuanxian:pill_huiling",BUY="buy_pill_huiling";
    @Test void everyTownMerchantSellsTheStarterManualWithoutDrawingFromStock() {
        var sim=fresh();var stock=market(sim).items();
        for(var role:CommerceRules.ROLES) {
            var offer=sim.commerceRules().offers(role).getFirst();
            assertEquals("yuanxian:basic_breathing_manual",offer.item());
            assertEquals("buy",offer.kind());assertTrue(offer.unlimited());
            var quote=quote(sim,offer.id(),A);
            assertTrue(quote.ready());assertEquals(10,quote.price());
            assertTrue(sim.commitCommerce(quote,A));assertEquals(stock,market(sim).items());
        }
    }
    @Test void beastRecyclingNeverFillsWarehouseAndUsesSingleUsePersistentReceipts() {
        var sim=fresh();String id="recycle_beast_core_water_spirit_transformation_legendary";
        assertEquals(120,sim.commerceRules().offers().stream().filter(CommerceRules.Offer::recycling).count());
        var before=market(sim);
        for(int i=0;i<3;i++) {
            var quote=bulk(sim,id,A,sim.commerceRules().stockLimit());
            assertTrue(quote.ready());assertEquals(25_600*sim.commerceRules().stockLimit(),quote.price());
            assertTrue(sim.commitCommerce(quote,A));assertFalse(sim.commitCommerce(quote,A));
            assertEquals(before.items(),market(sim).items());assertEquals(before.treasury(),market(sim).treasury());
        }
        assertEquals(before.transactions()+3,market(sim).transactions());
        sim=reload(sim);
        assertTrue(bulk(sim,id,B,1).ready());assertEquals(before.items(),market(sim).items());
    }
    WorldSim fresh() {
        var graph = SimFixtures.graph(SEED);
        return fresh(graph, graph.regions().getFirst().id());
    }

    WorldSim fresh(RegionGraph graph, String region) {
        var state=new WorldState();state.seed=SEED;state.tierId="small";state.genesisDaysPerYear=24;
        for(var r:graph.regions())state.regions.put(r.id(),new RegionState(r.id()));
        for(int id=1;id<=4;id++) {
            var p=new Person();p.id=id;p.surname="林";p.given="商"+id;p.regionId=region;p.homeRegionId=region;
            p.birthDay=-480;p.root=new int[]{2000,2000,2000,2000,2000};com.example.yuanxian.sim.fate.NpcFateFixtures.assign(p); state.persons.put(id,p);
        }
        state.nextPersonId=5;
        var sim=WorldSim.fromBytes(StateCodec.toBytes(state,SimFixtures.data().realms()),graph,SimFixtures.data());
        List<LifePlace> places=new ArrayList<>();int x=0;
        for(var job:sim.commerceRules().staff()) {
            places.add(LifePlace.free(job.home(),"rest",x,64,0));
            places.add(LifePlace.free(job.work(),"work",x+2,64,0));x+=10;
        }
        places.add(LifePlace.free("social","social",5,64,5));
        sim.registerLifeSite(new LifeSite(SITE,"试镇","minecraft:overworld",region,0,64,0,places));
        for(var place:places)sim.setLifePlaceAvailability(SITE,place.id(),"available");
        sim.registerPlayerActor(A,"Alice");sim.registerPlayerActor(B,"Bob");
        assertTrue(sim.initializeCommerce(SITE));assertEquals(3,sim.staffCommerce(SITE).size());
        sim.advanceLife(0,DAY);
        for(var r:sim.lifeResidents())sim.activateLife(r.personId());
        sim.advanceLife(20,DAY);
        for(var r:sim.lifeResidents()) {
            assertEquals("work",r.activity());var work=sim.lifeSite(SITE).orElseThrow().place(r.workId()).orElseThrow();
            assertTrue(sim.checkpointLife(r.personId(),r.epoch(),work.x(),work.y(),work.z()));
            assertTrue(sim.arriveLife(r.personId(),r.epoch(),r.revision()));
        }
        return sim;
    }
    LifeResidentView worker(WorldSim sim,String role){return sim.lifeResidents().stream().filter(r->r.role().equals(role)).findFirst().orElseThrow();}
    CommerceEngine.Quote quote(WorldSim sim,String id,String player) {
        var o=sim.commerceRules().offer(id);var r=worker(sim,o.role());
        return sim.quoteCommerce(r.personId(),r.epoch(),id,player);
    }
    CommerceView market(WorldSim sim){return sim.commerce(SITE).orElseThrow();}
    CommerceEngine.Quote bulk(WorldSim sim,String id,String player,int count) {
        var r=worker(sim,sim.commerceRules().offer(id).role());
        return sim.quoteCommerce(r.personId(),r.epoch(),id,player,count);
    }
    @Test void provincialRequestsSurviveSaveAndOnlyOnePlayerCanDeliverThem() {
        var sim = fresh();
        sim.refreshProductionOrders();
        var orders = sim.productionOrders(SITE, "herbalist");
        var order = orders.stream().filter(o -> o.kind().equals("material")).findFirst().orElseThrow();
        var required = order.choices().getFirst().getFirst();
        var npc = worker(sim, "herbalist");
        assertEquals(2, order.expires()-order.day());
        assertEquals(30_000, required.prices().getFirst());
        assertFalse(sim.deliverProductionOrder(npc.personId(), npc.epoch(), A, order, Map.of(required.item(), 1)));
        var delivery = Map.of(required.item(), order.quantity());
        assertTrue(sim.deliverProductionOrder(npc.personId(), npc.epoch(), A, order, delivery));
        assertFalse(sim.deliverProductionOrder(npc.personId(), npc.epoch(), B, order, delivery));
        var loaded = reload(sim);
        var spent = loaded.productionOrders(SITE, "herbalist").stream().filter(o -> o.slot()==order.slot()).findFirst().orElseThrow();
        assertTrue(spent.filled());
        assertEquals(order.expires(), spent.expires());
        loaded.advanceLife(DAY+1, DAY);
        assertTrue(loaded.productionOrders(SITE,"herbalist").stream().anyMatch(o -> o.slot()==order.slot() && !o.filled() && o.day()==1));
    }
    @Test void prescriptionQuotaCrossesQualityAndPersistsAfterReload() {
        var sim = fresh();
        assertTrue(sim.commitCommerce(bulk(sim, BUY, A, 2), A));
        assertTrue(sim.commitCommerce(quote(sim, "sell_pill_huiling_q2", B), B));
        var loaded = reload(sim);
        assertEquals("purchase_limit", quote(loaded, BUY, A).result());
        assertEquals(1, market(loaded).items().get(PILL+"#2"));
        assertTrue(quote(loaded, BUY, B).ready());
    }
    @Test void batchIsOneReceiptAndCompetingBatchCannotPartiallyCommit() {
        var sim=fresh();var before=market(sim);
        var alice=bulk(sim,BUY,A,2);var bob=bulk(sim,BUY,B,2);
        assertTrue(alice.ready());assertEquals(28,alice.price());assertTrue(bob.ready());
        assertTrue(sim.commitCommerce(alice,A));var after=market(sim);
        assertEquals(2,after.items().get(PILL));assertEquals(before.treasury(),after.treasury());
        assertEquals(before.transactions()+1,after.transactions());
        assertFalse(sim.commitCommerce(bob,B));assertFalse(sim.commitCommerce(alice,A));assertEquals(after,market(sim));
        assertEquals("purchase_limit",quote(sim,BUY,A).result());
        assertTrue(bulk(sim,BUY,B,2).ready());
        assertEquals(after,reload(sim).commerce(SITE).orElseThrow());
    }

    @Test void theAlchemistBuysAnIngredientForAnyKnownRecipeWithActualShopReceipts() {
        var sim = fresh();
        for (var place : List.of(LifePlace.free("alchemy_home", "rest", 32, 64, 0),
                LifePlace.free("alchemy_work", "work", 34, 64, 0))) {
            assertTrue(sim.addLifePlace(SITE, place));
            sim.setLifePlaceAvailability(SITE, place.id(), "available");
        }
        assertTrue(sim.staffProfession(4, SITE, "alchemist", "alchemy_home", "alchemy_work"));
        var lotus = new AuctionPurchases.Purchase(SITE, 4, AuctionPurchases.Kind.HERB, "yuanxian:calm_lotus", 1);
        var spore = new AuctionPurchases.Purchase(SITE, 4, AuctionPurchases.Kind.HERB, "yuanxian:lantern_spore", 1);
        var clerk = new AuctionPurchases.Purchase(SITE, worker(sim, "herbalist").personId(), AuctionPurchases.Kind.HERB,
                "yuanxian:calm_lotus", 1);
        var denominations = List.of(new AuctionPurchases.Denomination("low", BigInteger.ONE));
        assertTrue(sim.professionSupply(SITE).orElseThrow().herbs().isEmpty());
        assertTrue(sim.canBidAtAuction(lotus)); // no next batch, no other ingredients
        assertFalse(sim.canBidAtAuction(spore));
        assertFalse(sim.canBidAtAuction(clerk));
        assertFalse(sim.holdAuctionFunds(lotus, 12, denominations));

        var receipt = bulk(sim, BUY, A, 2);
        assertEquals(28, receipt.price());
        assertTrue(sim.commitCommerce(receipt, A));
        assertEquals(Map.of("low", BigInteger.valueOf(28)), sim.auctionBalance(lotus));
        assertTrue(sim.holdAuctionFunds(lotus, 12, denominations));
        sim = reload(sim);
        assertEquals(Map.of("low", BigInteger.valueOf(16)), sim.auctionBalance(lotus));
        assertFalse(sim.holdAuctionFunds(lotus, 17, denominations));
        sim.refundAuctionFunds(lotus, 12);
        assertEquals(Map.of("low", BigInteger.valueOf(28)), sim.auctionBalance(lotus));
        assertTrue(sim.holdAuctionFunds(lotus, 14, denominations));
        assertTrue(sim.deliverAuctionPurchase(lotus));
        sim = reload(sim);
        assertEquals(Map.of("yuanxian:calm_lotus", 1), sim.professionSupply(SITE).orElseThrow().herbs());
        assertEquals(Map.of("low", BigInteger.valueOf(14)), sim.auctionBalance(lotus));
        assertTrue(sim.npcStipend(4).isEmpty());
    }

    @Test void personalEscrowMakesExactChangeAndRefundsTheSameOwner() {
        var source = fresh();
        var tree = JsonParser.parseString(new String(source.toBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
        var stipend = tree.getAsJsonArray("persons").get(0).getAsJsonObject().getAsJsonObject("stipend");
        stipend.addProperty("low", "5");
        stipend.addProperty("middle", "1");
        var sim = WorldSim.fromBytes(tree.toString().getBytes(StandardCharsets.UTF_8), SimFixtures.graph(SEED), SimFixtures.data());
        var manual = new AuctionPurchases.Purchase(SITE, 1, AuctionPurchases.Kind.MANUAL, "yuanxian:canglang_chong", 1);
        var denominations = List.of(new AuctionPurchases.Denomination("low", BigInteger.ONE),
                new AuctionPurchases.Denomination("middle", BigInteger.valueOf(100)));
        assertFalse(sim.holdAuctionFunds(manual, 106, denominations));
        assertEquals(Map.of("low", BigInteger.valueOf(5), "middle", BigInteger.ONE), sim.auctionBalance(manual));
        assertTrue(sim.holdAuctionFunds(manual, 12, denominations));
        assertEquals(Map.of("low", BigInteger.valueOf(93)), sim.auctionBalance(manual));
        sim.refundAuctionFunds(manual, 12);
        assertEquals(Map.of("low", BigInteger.valueOf(105)), sim.auctionBalance(manual));
        assertTrue(sim.holdAuctionFunds(manual, 14, denominations));
        assertTrue(sim.deliverAuctionPurchase(manual));
        assertFalse(sim.holdAuctionFunds(manual, 14, denominations));
        var restored = reload(sim);
        assertEquals(Map.of("yuanxian:canglang_chong", false), restored.npcPurchasedManuals(1));
        assertEquals(Map.of("low", BigInteger.valueOf(91)), restored.npcStipend(1));
        assertTrue(restored.npcStipend(2).isEmpty());
    }
    @Test void smithSellsArmorPatternsWithoutConsumingStockAcrossReloads() {
        var sim=fresh();var pills=market(sim).items().get(PILL);
        for(String slot:List.of("helmet","chestplate","leggings","boots")) {
            String id="buy_pattern_xuantie_"+slot;var offer=sim.commerceRules().offer(id);
            assertEquals("smith",offer.role());assertEquals("buy",offer.kind());
            assertEquals("yuanxian:pattern_xuantie_"+slot,offer.item());
            assertTrue(offer.unlimited());assertEquals(0,offer.initialStock());assertEquals(0,offer.medicineCost());
            var before=market(sim);var q=bulk(sim,id,A,8);var competing=bulk(sim,id,B,8);
            assertTrue(q.ready());assertEquals(offer.price()*8,q.price());
            assertTrue(sim.commitCommerce(q,A));assertFalse(sim.commitCommerce(q,A));
            assertFalse(sim.commitCommerce(competing,B));
            assertEquals(before.treasury(),market(sim).treasury());
            assertEquals(before.transactions()+1,market(sim).transactions());
            assertEquals(before.items(),market(sim).items());
            sim=reload(sim);
            assertTrue(sim.commitCommerce(bulk(sim,id,B,8),B));
            assertEquals(before.items(),market(sim).items());
        }
        assertEquals(pills,market(sim).items().get(PILL));
        assertEquals("invalid_quantity",bulk(sim,"buy_pattern_xuantie_helmet",A,sim.commerceRules().stockLimit()+1).result());
    }
    @Test void legacySoldOutArmorPatternsRemainPurchasableWithoutRefillingSavedInventory() {
        for(int legacyStock:new int[]{0,4}) {
            var original=fresh();assertTrue(original.commitCommerce(bulk(original,BUY,A,2),A));
            assertTrue(original.commitCommerce(bulk(original,BUY,B,2),B));
            var before=market(original);
            var root=JsonParser.parseString(new String(original.toBytes(),StandardCharsets.UTF_8)).getAsJsonObject();
            var items=root.getAsJsonObject("commerce").getAsJsonObject("markets").getAsJsonObject(SITE).getAsJsonObject("items");
            for(String slot:List.of("helmet","chestplate","leggings","boots"))items.addProperty("yuanxian:pattern_xuantie_"+slot,legacyStock);
            var sim=WorldSim.fromBytes(root.toString().getBytes(StandardCharsets.UTF_8),SimFixtures.graph(SEED),SimFixtures.data());
            for(var r:sim.lifeResidents())sim.activateLife(r.personId());
            assertEquals(before.revision(),market(sim).revision());
            assertEquals(before.transactions(),market(sim).transactions());assertEquals(before.treasury(),market(sim).treasury());
            assertEquals(before.staffedRoles(),market(sim).staffedRoles());assertEquals(0,market(sim).items().get(PILL));
            for(String slot:List.of("helmet","chestplate","leggings","boots")) {
                String id="buy_pattern_xuantie_"+slot;var offer=sim.commerceRules().offer(id);
                assertTrue(sim.commitCommerce(bulk(sim,id,A,8),A));
                assertEquals(legacyStock,market(sim).items().get(offer.item()));
            }
            var after=market(sim);sim=reload(sim);
            assertFalse(sim.initializeCommerce(SITE));assertEquals(after,market(sim));
            assertTrue(bulk(sim,"buy_pattern_xuantie_helmet",B,8).ready());
        }
    }
    @Test void unlimitedCatalogueMustBeBuyOnlyAndHaveNoFiniteStockOrMedicineProduction() throws Exception {
        String source=Files.readString(Path.of("src/main/resources/data/yuanxian/world_sim/commerce_rules.json"));
        for(String field:List.of("kind","initial_stock","capacity","medicine_cost")) {
            var root=JsonParser.parseString(source).getAsJsonObject();
            var offer=java.util.stream.StreamSupport.stream(root.getAsJsonArray("offers").spliterator(),false)
                    .map(JsonElement::getAsJsonObject).filter(o->o.get("id").getAsString().equals("buy_pattern_xuantie_helmet"))
                    .findFirst().orElseThrow();
            assertEquals("buy_pattern_xuantie_helmet",offer.get("id").getAsString());
            if(field.equals("kind"))offer.addProperty(field,"sell");
            else offer.addProperty(field,field.equals("capacity")?2:1);
            assertThrows(SimDataException.class,()->CommerceRules.parse("test",root),field);
        }
    }
    @Test void batchSalesRespectSharedHerbCapacityWithoutUsingTownTreasury() {
        var sim=fresh();var initial=market(sim);int available=quote(sim,"sell_spirit_leaf",A).available();
        assertTrue(available>=3);assertTrue(sim.commitCommerce(bulk(sim,"sell_spirit_leaf",A,3),A));
        assertEquals(initial.treasury(),market(sim).treasury());assertEquals(3,sim.lifeSupply(SITE).orElseThrow().stock());
        var before=market(sim);var supplies=sim.lifeSupply(SITE).orElseThrow();
        var q=bulk(sim,"sell_dew_blossom",A,available);
        assertEquals("cannot_buy",q.result());assertFalse(sim.commitCommerce(q,A));
        assertEquals(before,market(sim));assertEquals(supplies,sim.lifeSupply(SITE).orElseThrow());
    }
    @Test void eachPlayerHerbSalePreservesItsKindAcrossSaveAndCannotConsumeLegacyCapacity() {
        var sim=fresh();
        for(String herb:sim.professionRules().herbs()) {
            String offer="sell_"+herb.substring(herb.indexOf(':')+1);
            assertTrue(sim.commitCommerce(bulk(sim,offer,A,2),A));
        }
        var kinds=sim.professionSupply(SITE).orElseThrow();assertEquals(6,kinds.herbs().size());
        for(String herb:sim.professionRules().herbs())assertEquals(2,kinds.herbs().get(herb));
        assertEquals(0,kinds.legacyStock());assertEquals(12,sim.lifeSupply(SITE).orElseThrow().stock());
        assertEquals(kinds,reload(sim).professionSupply(SITE).orElseThrow());
        var root=JsonParser.parseString(new String(sim.toBytes(),StandardCharsets.UTF_8)).getAsJsonObject();
        root.getAsJsonObject("life").getAsJsonObject("supplies").getAsJsonObject(SITE).addProperty("stock",31);
        var loaded=WorldSim.fromBytes(root.toString().getBytes(StandardCharsets.UTF_8),SimFixtures.graph(SEED),SimFixtures.data());
        for(var resident:loaded.lifeResidents())loaded.activateLife(resident.personId());
        assertEquals(19,loaded.professionSupply(SITE).orElseThrow().legacyStock());
        assertEquals("cannot_buy",bulk(loaded,"sell_dew_blossom",A,2).result());
        assertTrue(loaded.commitCommerce(quote(loaded,"sell_dew_blossom",A),A));
        assertEquals(32,loaded.lifeSupply(SITE).orElseThrow().stock());
        assertEquals(3,loaded.professionSupply(SITE).orElseThrow().herbs().get("yuanxian:dew_blossom"));
        assertEquals(19,loaded.professionSupply(SITE).orElseThrow().legacyStock());
        assertEquals("cannot_buy",quote(loaded,"sell_spirit_leaf",A).result());
    }
    @Test void malformedOrBulkServiceRequestsNeverChangeLedger() {
        var sim=fresh();var before=market(sim);
        for(int count:new int[]{0,-1,sim.commerceRules().stockLimit()+1,Integer.MAX_VALUE}) {
            var q=bulk(sim,BUY,A,count);assertEquals("invalid_quantity",q.result());assertFalse(sim.commitCommerce(q,A));
        }
        var q=bulk(sim,"inn_rest",A,2);assertEquals("invalid_quantity",q.result());assertFalse(sim.commitCommerce(q,A));
        assertEquals(before,market(sim));assertTrue(quote(sim,"inn_rest",A).ready());
    }
    @Test void emptyAndFullTownTreasuryNeverLimitPlayerPurchasesSalesOrServices() {
        var original=fresh();
        for(int treasury:new int[]{0,1,original.lifeRules().maxInventory()-1,original.lifeRules().maxInventory()}) {
            var root=JsonParser.parseString(new String(original.toBytes(),StandardCharsets.UTF_8)).getAsJsonObject();
            root.getAsJsonObject("life").getAsJsonObject("supplies").getAsJsonObject(SITE).addProperty("treasury",treasury);
            var sim=WorldSim.fromBytes(root.toString().getBytes(StandardCharsets.UTF_8),SimFixtures.graph(SEED),SimFixtures.data());
            for(var r:sim.lifeResidents())sim.activateLife(r.personId());
            assertEquals(2,quote(sim,BUY,A).available());
            assertTrue(sim.commitCommerce(bulk(sim,BUY,A,2),A));
            assertTrue(sim.commitCommerce(bulk(sim,"sell_spirit_leaf",A,3),A));
            assertTrue(sim.commitCommerce(quote(sim,"sell_pill_huiling_q4",B),B));
            assertTrue(sim.commitCommerce(quote(sim,"inn_rest",A),A));
            assertEquals(treasury,market(sim).treasury());
            assertEquals(treasury,market(reload(sim)).treasury());
            assertEquals(4,market(sim).transactions());
            assertEquals(2,market(sim).items().get(PILL));
            assertEquals(1,market(sim).items().get(PILL+"#4"));
            assertEquals(3,sim.lifeSupply(SITE).orElseThrow().stock());
        }
    }
    WorldSim reload(WorldSim sim) {
        var loaded=WorldSim.fromBytes(sim.toBytes(),SimFixtures.graph(SEED),SimFixtures.data());
        for(var r:loaded.lifeResidents())loaded.activateLife(r.personId());
        return loaded;
    }
    @Test void seedAndRecruitmentAreOneTimeAndNeverCreatePeople() {
        var sim=fresh();assertEquals(4,sim.overview(24).population());var before=market(sim);
        assertFalse(sim.initializeCommerce(SITE));assertTrue(sim.staffCommerce(SITE).isEmpty());assertEquals(before,market(sim));
        var loaded=reload(sim);assertFalse(loaded.initializeCommerce(SITE));assertTrue(loaded.staffCommerce(SITE).isEmpty());
        assertEquals(before,market(loaded));
    }
    @Test void lastItemCanOnlyBeCommittedOnceAcrossTwoPlayers() {
        var sim=fresh();
        assertTrue(sim.commitCommerce(bulk(sim,BUY,A,2),A));
        assertTrue(sim.commitCommerce(quote(sim,BUY,B),B));
        String third="00000000-0000-0000-0000-00000000000c";
        sim.registerPlayerActor(third,"Chen");
        var chen=quote(sim,BUY,third);var bob=quote(sim,BUY,B);assertEquals(1,chen.available());
        assertFalse(sim.commitCommerce(chen,B),"a quote also binds its registered player");
        assertTrue(sim.commitCommerce(chen,third));assertFalse(sim.commitCommerce(bob,B));assertFalse(sim.commitCommerce(chen,third));
        assertEquals(0,market(sim).items().get(PILL));assertEquals(3,market(sim).transactions());
        assertEquals("out_of_stock",quote(sim,BUY,A).result());
    }
    @Test void playerTradesPreserveTownLifeTreasuryAndRespectFiniteHerbStorage() {
        var sim=fresh();int before=sim.lifeSupply(SITE).orElseThrow().treasury();
        assertTrue(sim.commitCommerce(quote(sim,"sell_spirit_leaf",A),A));
        assertEquals(before,sim.lifeSupply(SITE).orElseThrow().treasury());
        assertEquals(1,sim.lifeSupply(SITE).orElseThrow().stock());
        assertTrue(sim.commitCommerce(quote(sim,BUY,A),A));
        assertEquals(before,sim.lifeSupply(SITE).orElseThrow().treasury());
    }
    @Test void shopClerkNeverManufacturesPillsEvenAfterPaidHerbDelivery() {
        var empty=fresh();var initial=market(empty).items();empty.advanceLife(420,DAY);
        assertEquals(0,empty.lifeSupply(SITE).orElseThrow().stock());assertEquals(0,empty.lifeSupply(SITE).orElseThrow().medicine());
        assertEquals(initial,market(empty).items(),"opening hours must not manufacture pills");
        var sim=fresh();assertTrue(sim.commitCommerce(quote(sim,"sell_spirit_leaf",A),A));
        sim.advanceLife(420,DAY);
        assertEquals(1,sim.lifeSupply(SITE).orElseThrow().stock());
        assertEquals(0,sim.lifeSupply(SITE).orElseThrow().medicine());
        assertEquals(initial,market(sim).items(),"herbalist wages never authorize production");
        assertEquals(1,sim.professionSupply(SITE).orElseThrow().herbs().get("yuanxian:spirit_leaf"));
        var before=market(sim);sim.advanceLife(420,DAY);assertEquals(before,market(sim));
    }
    @Test void legacyMedicineAndClassifiedHerbsCannotMakeClerkAProducer() {
        var original=fresh();var root=JsonParser.parseString(new String(original.toBytes(),StandardCharsets.UTF_8)).getAsJsonObject();
        root.getAsJsonObject("life").getAsJsonObject("supplies").getAsJsonObject(SITE).addProperty("medicine",20);
        var sim=WorldSim.fromBytes(root.toString().getBytes(StandardCharsets.UTF_8),SimFixtures.graph(SEED),SimFixtures.data());
        for(var r:sim.lifeResidents())sim.activateLife(r.personId());
        assertTrue(sim.commitCommerce(quote(sim,"sell_spirit_leaf",A),A));
        assertTrue(sim.commitCommerce(quote(sim,"sell_dew_blossom",A),A));
        var items=market(sim).items();sim.advanceLife(1220,DAY);
        assertEquals(items,market(sim).items());assertEquals(20,sim.lifeSupply(SITE).orElseThrow().medicine());
        assertEquals(2,sim.lifeSupply(SITE).orElseThrow().stock());
        assertEquals(0,sim.profession(worker(sim,"herbalist").personId()).orElseThrow().alchemyExperience());
    }
    @Test void removalOrCombatRejectsThePreviousLiveBody() {
        var sim=fresh();var r=worker(sim,"herbalist");var old=quote(sim,BUY,A);
        assertTrue(sim.releaseLife(r.personId(),r.epoch(),r.x(),r.y(),r.z()));assertFalse(sim.commitCommerce(old,A));
        long newEpoch=sim.activateLife(r.personId());assertTrue(newEpoch>r.epoch());assertFalse(sim.commitCommerce(old,A));
        var profile=new NpcCombatProfile(20,20,"{}",0,0,"",0,null);long combat=sim.claimCombat(r.personId(),profile);
        assertTrue(sim.engageCombat(r.personId(),combat,true));assertEquals("unavailable",quote(sim,BUY,A).result());
    }
    @Test void realProprietorDeathDoesNotRecruitAnotherPersonOrRefreshGoods() {
        var sim=fresh();var r=worker(sim,"smith");var before=market(sim);
        long epoch=sim.claimCombat(r.personId(),new NpcCombatProfile(20,20,"{}",0,0,"",0,null));
        assertTrue(sim.combatDeath(r.personId(),epoch,"environment:fall","","fall",40));
        assertTrue(sim.staffCommerce(SITE).isEmpty());assertEquals(before,market(sim));
        var restored=reload(sim);assertTrue(restored.staffCommerce(SITE).isEmpty());
        assertTrue(restored.lifeResidents().stream().noneMatch(p->p.role().equals("smith")));assertEquals(before,market(restored));
    }
    @Test void facilityDamageAndOffDutyFailClosedWithoutAReceipt() {
        var sim=fresh();var r=worker(sim,"herbalist");var old=quote(sim,BUY,A);var before=market(sim);
        sim.setLifePlaceAvailability(SITE,r.workId(),"blocked");assertEquals("off_duty",quote(sim,BUY,A).result());
        assertFalse(sim.commitCommerce(old,A));assertEquals(before,market(sim));
    }
    static RegionGraph provincialGraph() throws Exception {
        try (var rules = WorldPlanRules.class.getResourceAsStream(WorldPlanRules.RESOURCE)) {
            assertNotNull(rules);
            return new WorldPlan(SEED, new WorldPlanRules(new String(rules.readAllBytes(), StandardCharsets.UTF_8))).graph();
        }
    }
    @Test void innRestUsesTheSiteProvinceAndSharedProgressionTiers() throws Exception {
        var graph = provincialGraph();
        var prices = Map.of("donghuang", 5, "lingyue", 21, "beiyuan", 41, "donghai", 69,
                "ximo", 69, "nanjiang", 105, "moyu", 105, "zhongzhou", 149);
        for (var entry : prices.entrySet()) {
            var sim = fresh(graph, entry.getKey());
            var rest = quote(sim, "inn_rest", A);
            assertTrue(rest.ready(), entry.getKey());
            assertEquals(entry.getValue().intValue(), rest.price(), entry.getKey());
            assertTrue(sim.commitCommerce(rest, A), entry.getKey());
            assertEquals("rest_cooldown", quote(sim, "inn_rest", A).result(), entry.getKey());
            var manuals = sim.commerceRules().offers("innkeeper").getFirst();
            assertEquals(10, quote(sim, manuals.id(), A).price(), entry.getKey());
        }
    }

    @Test void innCooldownSurvivesNormalSaveAndIsSharedPerPlayer() {
        var sim=fresh();String rest=sim.commerceRules().offers("innkeeper").stream().filter(o->o.kind().equals("rest")).findFirst().orElseThrow().id();
        assertTrue(sim.commitCommerce(quote(sim,rest,A),A));assertEquals("rest_cooldown",quote(sim,rest,A).result());
        var loaded=reload(sim);assertEquals("rest_cooldown",quote(loaded,rest,A).result());
        assertTrue(quote(loaded,rest,B).ready());
        assertTrue(loaded.commitCommerce(quote(loaded,rest,B),B));assertEquals(2,market(loaded).transactions());
    }
    @Test void oldPayloadsAndCurrentMissingStateAreRejected() {
        var sim=fresh();var root=JsonParser.parseString(new String(sim.toBytes(),StandardCharsets.UTF_8)).getAsJsonObject();
        root.remove("commerce");
        assertThrows(SimFormatException.class,()->WorldSim.fromBytes(root.toString().getBytes(StandardCharsets.UTF_8),SimFixtures.graph(SEED),SimFixtures.data()));
        root.addProperty("version",5);
        assertThrows(SimFormatException.class,()->WorldSim.fromBytes(root.toString().getBytes(StandardCharsets.UTF_8),SimFixtures.graph(SEED),SimFixtures.data()));
    }
    @Test void malformedBalancesAndFutureComponentFailWithoutReplenishment() {
        var sim=fresh();var root=JsonParser.parseString(new String(sim.toBytes(),StandardCharsets.UTF_8)).getAsJsonObject();
        var commerce=root.getAsJsonObject("commerce");commerce.getAsJsonObject("markets").getAsJsonObject(SITE).getAsJsonObject("items").addProperty(PILL,-1);
        assertThrows(SimFormatException.class,()->WorldSim.fromBytes(root.toString().getBytes(StandardCharsets.UTF_8),SimFixtures.graph(SEED),SimFixtures.data()));
        commerce.getAsJsonObject("markets").getAsJsonObject(SITE).getAsJsonObject("items").addProperty(PILL,4);commerce.addProperty("schema",5);
        assertThrows(SimFormatException.class,()->WorldSim.fromBytes(root.toString().getBytes(StandardCharsets.UTF_8),SimFixtures.graph(SEED),SimFixtures.data()));
    }
    @Test void pausedWorldDoesNotTrade() {
        var sim=fresh();sim.scheduler().setPaused(true);var before=market(sim);var q=quote(sim,BUY,A);
        assertEquals("paused",q.result());assertFalse(sim.commitCommerce(q,A));assertEquals(before,market(sim));
    }
    @Test void configurationRejectsNegativePricesAndUnknownFields() throws Exception {
        var source=Files.readString(Path.of("src/main/resources/data/yuanxian/world_sim/commerce_rules.json"));
        var root=JsonParser.parseString(source).getAsJsonObject();root.getAsJsonArray("offers").get(0).getAsJsonObject().addProperty("price",-1);
        assertThrows(SimDataException.class,()->CommerceRules.parse("test",root));
        var extra=JsonParser.parseString(source).getAsJsonObject();extra.addProperty("typo",true);
        assertThrows(SimDataException.class,()->CommerceRules.parse("test",extra));
    }
    @Test void commodityUnitsMustMatchPhysicalQuantityIncludingHerbs() throws Exception {
        var source=Files.readString(Path.of("src/main/resources/data/yuanxian/world_sim/commerce_rules.json"));
        var offers=JsonParser.parseString(source).getAsJsonObject().getAsJsonArray("offers");
        int checked=0;
        for(int i=0;i<offers.size();i++) {
            var original=offers.get(i).getAsJsonObject();
            if(original.get("kind").getAsString().equals("rest"))continue;
            var changed=JsonParser.parseString(source).getAsJsonObject();
            changed.getAsJsonArray("offers").get(i).getAsJsonObject()
                    .addProperty("units",original.get("quantity").getAsInt()+1);
            assertThrows(SimDataException.class,()->CommerceRules.parse("test",changed),original.get("id").getAsString());
            checked++;
        }
        assertEquals(offers.size()-1,checked);
    }
    @Test void herbOffersMustAgreeOnSharedCapacity() throws Exception {
        var source=Files.readString(Path.of("src/main/resources/data/yuanxian/world_sim/commerce_rules.json"));
        var root=JsonParser.parseString(source).getAsJsonObject();
        int herbSeen=0;
        for(var value:root.getAsJsonArray("offers")) {
            var offer=value.getAsJsonObject();
            if(offer.get("pool").getAsString().equals("herbs")&&++herbSeen==2)
                offer.addProperty("capacity",offer.get("capacity").getAsInt()-1);
        }
        assertTrue(herbSeen>=2);
        assertThrows(SimDataException.class,()->CommerceRules.parse("test",root));
    }
}
