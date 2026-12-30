package com.example.yuanxian.sim.runtime.economy;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import com.example.yuanxian.cultivation.data.TechniqueDefinition;
import com.example.yuanxian.sim.commerce.ProductionOrderRules;
import com.example.yuanxian.sim.commerce.SupplyRules;
import com.example.yuanxian.sim.runtime.WorldSimSavedData;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.connection.ConnectionType;
import io.netty.buffer.Unpooled;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TianhengAuctionTest {
    private static final String FIRST_CITY = "capital_donghuang";
    private static final String SECOND_CITY = "capital_ximo";
    private static final ResourceLocation WATER = ResourceLocation.parse("yuanxian:water_arts");

    @BeforeAll static void bootstrap() {
        if (LoadingModList.get() == null) LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static TianhengAuctionData.Lot lot(int opening) {
        return new TianhengAuctionData.Lot(new TianhengMarkets.Goods("sample", "拍品", "测试", "metal",
                new ItemStack(Items.IRON_INGOT, 2), opening));
    }

    private static List<TianhengMarkets.Goods> catalogue() {
        return IntStream.range(0, TianhengMarkets.LOTS)
                .mapToObj(i -> new TianhengMarkets.Goods("sample_" + i, "拍品 " + i, "测试", "metal",
                        new ItemStack(Items.IRON_INGOT, i + 1), 91)).toList();
    }

    @Test void auctionMaterialsCannotBeBoughtBelowTheRecyclingPrice() {
        var core = "yuanxian:beast_core_water_nascent_soul_rare";
        assertEquals(3201, TianhengMarkets.materialOpening(core, 160));
        assertEquals(4000, TianhengMarkets.materialOpening(core, 4000));
        assertEquals(160, TianhengMarkets.materialOpening("yuanxian:calm_lotus", 160));
    }

    @Test void auctionAndBookOrderPreviewsKeepTheirIdentityAcrossTheWire() {
        var first = ResourceLocation.parse("yuanxian:huifeng_jianzhen");
        var second = ResourceLocation.parse("yuanxian:qinglian_jiange");
        var book = new TianhengMarkets.Goods(first.toString(), "回风剑阵", "炼气 · 玄品 · 绝技",
                "manual", new ItemStack(Items.BOOK), 12);
        var lot = book.row("lot/2", 2);
        assertEquals("lot/2", lot.id());
        assertEquals(List.of(first), lot.techniques());
        var metal = catalogue().getFirst().row("lot/3", 0);
        assertTrue(metal.techniques().isEmpty());
        var search = new EconomyMenu.Row("book/search", "寻访", "minecraft:book", 1, 0, 20,
                "支付定金", 1, List.of(first, second));
        var payload = new EconomyRowsPayload(3, Long.MIN_VALUE, List.of(lot, metal, search), "books/search");
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY, ConnectionType.NEOFORGE);
        try {
            EconomyRowsPayload.STREAM_CODEC.encode(buf, payload);
            assertEquals(payload, EconomyRowsPayload.STREAM_CODEC.decode(buf));
            assertEquals(0, buf.readableBytes());
            buf.clear();
            EconomyMenu.writeOpening(buf, net.minecraft.core.BlockPos.ZERO, false, FIRST_CITY, 0, 1, 2,
                    java.util.Collections.nCopies(EconomyMenu.OPENING_ROWS, lot), List.of(), "store");
            assertTrue(buf.readableBytes() < 32600);
            buf.clear();
            assertThrows(IllegalArgumentException.class, () -> EconomyMenu.writeOpening(buf,
                    net.minecraft.core.BlockPos.ZERO, false, FIRST_CITY, 0, 1, 2,
                    java.util.Collections.nCopies(EconomyMenu.OPENING_ROWS + 1, lot), List.of(), "store"));
            assertEquals(0, buf.readableBytes());
            var page = new EconomyRowsPayload(3, 2, java.util.Collections.nCopies(EconomyMenu.MAX_ROWS, lot), "books/named");
            EconomyRowsPayload.STREAM_CODEC.encode(buf, page);
            assertEquals(page, EconomyRowsPayload.STREAM_CODEC.decode(buf));
            assertEquals(0, buf.readableBytes());
        } finally {
            buf.release();
        }
    }

    @Test void aBookListCannotExceedItsSharedReadBudget() {
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY, ConnectionType.NEOFORGE);
        try {
            buf.writeVarInt(1);
            buf.writeUtf("book/search");
            buf.writeUtf("品类寻访");
            buf.writeUtf("minecraft:book");
            buf.writeVarInt(1);
            buf.writeVarInt(0);
            buf.writeVarInt(20);
            buf.writeUtf("定金");
            buf.writeVarInt(1);
            buf.writeVarInt(EconomyMenu.MAX_ROWS + 1);
            assertThrows(IllegalArgumentException.class, () -> EconomyMenu.readRows(buf));
        } finally {
            buf.release();
        }
    }

    @Test void aptitudeRotationUsesTheRegionalShelfPriceAndTier() {
        int interval = TianhengMarkets.rules().aptitudeAuctionDays();
        assertEquals(3, interval);
        assertTrue(TianhengMarkets.aptitudeLot("donghuang", 0, 0).isEmpty());
        for (var region : TianhengMarkets.rules().regions().keySet()) {
            int realm = ProductionOrderRules.realm(region);
            if (realm == 0) continue;
            var keys = new java.util.HashSet<String>();
            for (int i = 0; i < 14; i++) {
                long day = (long) i * interval;
                var goods = TianhengMarkets.aptitudeLot(region, 0, day).orElseThrow();
                assertTrue(keys.add(goods.stockKey()));
                assertEquals(Math.min(4, realm + 1), goods.aptitudeTier());
                assertFalse(goods.trainingKind().isEmpty());
                assertTrue(TianhengMarkets.aptitudeLot(region, 0, day + 1).isEmpty());
                var lot = new TianhengMarkets.Goods(goods.stockKey(), "测试", "", "aptitude", new ItemStack(Items.BOOK), goods.price());
                assertEquals(SupplyRules.tierOf(realm, 3), TianhengMarkets.required(RegistryAccess.EMPTY, region, lot));
                assertFalse(ProductionOrderRules.get().materials().containsKey(goods.item()));
                assertFalse(ProductionOrderRules.get().pills().containsKey(goods.item()));
                assertFalse(ProductionOrderRules.get().equipment().containsKey(goods.item()));
            }
            assertEquals(TianhengMarkets.aptitudeLot(region, 0, 0), TianhengMarkets.aptitudeLot(region, 0, 14L * interval));
        }
    }

    @Test void aPlayerOnlyLotPreservesItsComponentsAndSettlesOnceAcrossReload() {
        var data = new TianhengAuctionData();
        var winner = UUID.randomUUID();
        // 单测只有原版物品注册表，用带同格式组件的书验证拍卖存档和回执。
        var stack = new ItemStack(Items.BOOK);
        var payload = new CompoundTag();
        payload.putString("aptitude", "alchemy");
        payload.putInt("tier", 3);
        var root = new CompoundTag();
        root.put("yuanxian_aptitude", payload);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(root));
        var goods = new java.util.ArrayList<>(catalogue());
        goods.set(0, new TianhengMarkets.Goods("sample", "测试", "", "aptitude", stack, 1125));
        var run = data.prepare(SECOND_CITY, 0, 0, null, null, goods);
        assertTrue(data.start(run, 0, false, 200, List.of()));
        var lot = run.lots.getFirst();
        assertFalse(TianhengAuctions.bidNpc(null, RegistryAccess.EMPTY, data, SECOND_CITY, lot, 17, 201));
        lot.price = lot.goods.price();
        lot.player = winner;
        TianhengAuctions.settleLot(null, data, SECOND_CITY, lot);
        data.stop(run);
        var loaded = TianhengAuctionData.load(data.save(new CompoundTag(), RegistryAccess.EMPTY), RegistryAccess.EMPTY);
        var settled = loaded.regular(SECOND_CITY).lots.getFirst();
        TianhengAuctions.settleLot(null, loaded, SECOND_CITY, settled);
        var awards = loaded.receipt(SECOND_CITY, winner, false).awards;
        assertEquals(1, awards.size());
        assertTrue(ItemStack.isSameItemSameComponents(stack, awards.getFirst()));
        assertEquals(BigInteger.valueOf(1125), loaded.proceeds.get(SECOND_CITY));
    }

    @Test void anOpeningBidAndSubsequentIncrementsUseTheAdvertisedPrice() {
        var lot = lot(91);
        assertEquals(91, TianhengAuctions.next(lot));
        lot.price = 91;
        assertEquals(101, TianhengAuctions.next(lot));
        lot.price = 101;
        assertEquals(111, TianhengAuctions.next(lot));
        lot.price = TianhengAuctionData.PRICE_LIMIT;
        assertEquals(0, TianhengAuctions.next(lot));
    }

    @Test void aReloadPreservesTheCurrentBidAndUnclaimedItemsByCityAndOwner() {
        var data = new TianhengAuctionData();
        var winner = UUID.randomUUID();
        var outbid = UUID.randomUUID();
        var runBefore = data.prepare(FIRST_CITY, 3, 0, winner, WATER, catalogue());
        var bidder = new TianhengAuctionData.Bidder(17, "张石");
        assertTrue(data.start(runBefore, 6, false, 1234, List.of(bidder)));
        var lot = runBefore.lots.get(6);
        lot.player = winner;
        lot.price = 101;
        lot.lastBidAt = 1640;
        data.receipt(FIRST_CITY, outbid, true).refund = 91;
        data.receipt(SECOND_CITY, winner, true).awards.add(new ItemStack(Items.GOLD_INGOT));
        data.proceeds.put(SECOND_CITY, BigInteger.valueOf(94));

        var loaded = TianhengAuctionData.load(data.save(new CompoundTag(), RegistryAccess.EMPTY), RegistryAccess.EMPTY);
        var run = loaded.running(FIRST_CITY);
        assertSame(run, loaded.theme(winner));
        assertEquals(WATER, run.school);
        assertEquals(3, run.day);
        assertEquals(1234, run.opensAt);
        assertEquals(6, run.active);
        assertEquals(8, run.lots.size());
        assertEquals(winner, run.lots.get(6).player);
        assertEquals(1640, run.lots.get(6).lastBidAt);
        assertEquals(111, TianhengAuctions.next(run.lots.get(6)));
        assertEquals(bidder, run.bidders.getFirst());
        assertEquals(91, loaded.receipt(FIRST_CITY, outbid, false).refund);
        assertNull(loaded.receipt(FIRST_CITY, winner, false));
        assertTrue(loaded.receipt(SECOND_CITY, winner, false).awards.getFirst().is(Items.GOLD_INGOT));
        assertEquals(BigInteger.valueOf(94), loaded.proceeds.get(SECOND_CITY));
    }

    @Test void anNpcBidAndTheLedgerAreWrittenToTheSameCheckpoint() {
        var saved = new WorldSimSavedData();
        var run = saved.auctions().prepare(FIRST_CITY, 3, 0, null, null, catalogue());
        var bidder = new TianhengAuctionData.Bidder(17, "张石");
        assertTrue(saved.auctions().start(run, 0, true, 1000, List.of(bidder)));
        var lot = run.lots.getFirst();
        lot.npc = 17;
        lot.price = 91;
        lot.lastBidAt = 1234;
        byte[] payload = {19, 1, 2};
        saved.attach(() -> new WorldSimSavedData.Snapshot("small", false, payload));
        var checkpoint = saved.save(new CompoundTag(), RegistryAccess.EMPTY);
        assertArrayEquals(payload, checkpoint.getByteArray("payload"));
        var active = TianhengAuctionData.load(checkpoint.getCompound("auctions"), RegistryAccess.EMPTY);
        assertTrue(active.running(FIRST_CITY).continuous);
        assertEquals(17, active.running(FIRST_CITY).lots.getFirst().npc);
        assertEquals(91, active.running(FIRST_CITY).lots.getFirst().price);

        lot.npc = 0;
        lot.price = 0;
        saved.detach();
        assertEquals(checkpoint, saved.save(new CompoundTag(), RegistryAccess.EMPTY));
    }

    @Test void anAuthoredSchoolWinsOverElementAndASingleElementCanResolveAnOldManual() throws Exception {
        assertEquals("yuanxian:sword", TianhengNpcBidders.schoolOf(book("gengjin_yinqi_fa")).orElseThrow().toString());
        assertEquals("yuanxian:water_arts", TianhengNpcBidders.schoolOf(book("qingxi_jue")).orElseThrow().toString());
        assertTrue(TianhengNpcBidders.schoolOf(book("basic_breathing")).isEmpty());
    }

    @Test void aThemeUsesOneSlotAcrossCitiesUntilTheNextMonth() {
        var data = new TianhengAuctionData();
        var owner = UUID.randomUUID();
        var regular = data.prepare(FIRST_CITY, 3, 0, null, null, catalogue());
        var special = data.prepare(FIRST_CITY, 3, 0, owner, WATER, catalogue());
        var other = data.prepare(FIRST_CITY, 3, 0, UUID.randomUUID(), WATER, catalogue());
        assertThrows(IllegalArgumentException.class, () -> data.prepare(SECOND_CITY, 15, 0, owner, WATER, catalogue()));
        assertTrue(data.start(special, 6, false, 800, List.of()));
        assertFalse(data.start(regular, 0, true, 800, List.of()));
        assertFalse(data.start(other, 0, true, 800, List.of()));
        special.lots.get(6).settled = true;
        data.stop(special);
        assertEquals(0, special.firstUnsettled());
        assertFalse(data.start(special, 6, false, 900, List.of()));
        assertTrue(data.start(special, 3, false, 900, List.of()));
        data.stop(special);
        var next = data.prepare(SECOND_CITY, 32, 1, owner, WATER, catalogue());
        assertNotEquals(special.id, next.id);
        assertNull(data.run(FIRST_CITY, special.id));
        assertSame(regular, data.regular(FIRST_CITY));
    }

    @Test void entryManualsAreOpenOnlyAtTheOrdinaryCounter() throws Exception {
        var qi = TianhengMarkets.rules().bands().get("qi_refining");
        for (int grade : List.of(1, 2)) {
            assertTrue(qi.stocks(grade));
            assertEquals(0, TianhengMarkets.manualTier("qi_refining", grade, true));
            assertEquals(grade, TianhengMarkets.manualTier("qi_refining", grade, false));
        }
        assertFalse(qi.stocks(3));
        assertEquals(3, TianhengMarkets.manualTier("qi_refining", 3, true));
        assertEquals(4, TianhengMarkets.manualTier("foundation_establishment", 1, true));
        var manual = new TianhengMarkets.Manual(ResourceLocation.parse("yuanxian:huifeng_jianzhen"),
                book("huifeng_jianzhen"), ResourceLocation.parse("yuanxian:qi_refining"));
        assertEquals(2 * qi.fallback(), TianhengMarkets.price(manual, qi));
        assertEquals(List.of(manual), TianhengMarkets.auctionManuals(List.of(manual), "qi_refining", qi, null));
    }

    @Test void ordinaryArtsRotateAcrossSchoolsAndThemesFilterAllManuals() throws Exception {
        var manuals = new java.util.ArrayList<TianhengMarkets.Manual>();
        try (var paths = Files.list(Path.of("src/main/resources/data/yuanxian/yuanxian/technique"))) {
            for (Path path : paths.filter(p -> p.toString().endsWith(".json")).sorted().toList()) {
                String id = path.getFileName().toString().replace(".json", "");
                var definition = book(id);
                definition.requirements().minimumRealm().ifPresent(realm -> manuals.add(new TianhengMarkets.Manual(
                        ResourceLocation.fromNamespaceAndPath("yuanxian", id), definition, realm)));
            }
        }
        var bands = TianhengMarkets.rules().bands();
        var gold = bands.get("golden_core");
        var ordinary = TianhengMarkets.auctionManuals(manuals, "golden_core", gold, null);
        var first = TianhengMarkets.selectManuals(ordinary, 42, 0, false);
        var second = TianhengMarkets.selectManuals(ordinary, 42, 1, false);
        assertEquals(6, first.size());
        assertTrue(first.subList(0, 4).stream().allMatch(TianhengMarkets.Manual::art));
        assertEquals(8, java.util.stream.Stream.concat(first.stream().limit(4), second.stream().limit(4))
                .map(TianhengMarkets.Manual::school).distinct().count());
        assertTrue(first.subList(4, 6).stream().noneMatch(TianhengMarkets.Manual::art));
        var themed = TianhengMarkets.auctionManuals(manuals, "golden_core", gold, WATER);
        assertFalse(themed.isEmpty());
        assertTrue(themed.stream().allMatch(m -> WATER.equals(m.school())));
        assertTrue(themed.stream().anyMatch(m -> m.definition().grade() <= gold.shopGrade()));
        var zhongzhou = TianhengMarkets.auctionManuals(manuals, "spirit_transformation", bands.get("spirit_transformation"), WATER);
        assertTrue(zhongzhou.stream().noneMatch(m -> m.id().getPath().equals("cangyu_chencheng")));
        for (var band : bands.values()) {
            assertEquals(8, java.util.stream.Stream.concat(band.herbs().stream(), band.metals().stream()).distinct().count());
        }
    }

    @Test void intentOperationsAndRosterRoundTripThroughTheNetworkCodec() {
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY, ConnectionType.NEOFORGE);
        try {
            for (int operation : List.of(EconomyIntentPayload.DEFAULT, EconomyIntentPayload.ONLY_LOT)) {
                var intent = new EconomyIntentPayload(9, -1234L, 4, 7, 0, operation);
                EconomyIntentPayload.STREAM_CODEC.encode(buf, intent);
                assertEquals(intent, EconomyIntentPayload.STREAM_CODEC.decode(buf));
            }
            var roster = new AuctionRosterPayload(9, -1234L, List.of("张石", "刘笙"));
            AuctionRosterPayload.STREAM_CODEC.encode(buf, roster);
            assertEquals(roster, AuctionRosterPayload.STREAM_CODEC.decode(buf));
            var lastBook = new EconomyIntentPayload(9, 0, 4, EconomyMenu.MAX_ROWS - 1, 0, 0);
            EconomyIntentPayload.STREAM_CODEC.encode(buf, lastBook);
            assertEquals(lastBook, EconomyIntentPayload.STREAM_CODEC.decode(buf));
            assertThrows(IllegalArgumentException.class, () -> new EconomyIntentPayload(9, 0, 4, EconomyMenu.MAX_ROWS, 0, 0));
            assertThrows(IllegalArgumentException.class, () -> new EconomyIntentPayload(9, 0, 4, 7, 0, 3));
        } finally {
            buf.release();
        }
    }

    private static TechniqueDefinition book(String id) throws Exception {
        try (var reader = Files.newBufferedReader(Path.of("src/main/resources/data/yuanxian/yuanxian/technique", id + ".json"))) {
            return TechniqueDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(reader)).getOrThrow();
        }
    }
}
