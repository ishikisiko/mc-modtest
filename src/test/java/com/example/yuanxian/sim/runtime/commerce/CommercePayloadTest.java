package com.example.yuanxian.sim.runtime.commerce;

import io.netty.buffer.Unpooled;
import java.util.Arrays;
import java.nio.file.*;
import com.google.gson.JsonParser;
import com.example.yuanxian.sim.commerce.CommerceRules;
import com.example.yuanxian.sim.commerce.SupplyRules;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.neoforged.neoforge.network.connection.ConnectionType;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CommercePayloadTest {
    @Test void economyIntentPreservesEveryNonceBitAndContainsOnlyBoundedSelection() {
        for (long nonce : new long[]{0, Long.MIN_VALUE, Long.MAX_VALUE}) {
            var intent = new com.example.yuanxian.sim.runtime.economy.EconomyIntentPayload(255, nonce, 30_000, 47, 800_000);
            var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY, ConnectionType.NEOFORGE);
            try {
                com.example.yuanxian.sim.runtime.economy.EconomyIntentPayload.STREAM_CODEC.encode(buf, intent);
                assertEquals(intent, com.example.yuanxian.sim.runtime.economy.EconomyIntentPayload.STREAM_CODEC.decode(buf));
                assertEquals(0, buf.readableBytes());
            } finally { buf.release(); }
        }
    }
    @Test void economyIntentRejectsMalformedMenuSequenceSelectionQuoteAndOperationDuringDecode() {
        for (int[] values : new int[][]{{-1,0,0,0,0},{256,0,0,0,0},{1,-1,0,0,0},{1,30_001,0,0,0},
                {1,0,-1,0,0},{1,0,512,0,0},{1,0,0,-1,0},{1,0,0,20_000_001,0},{1,0,0,0,-1},{1,0,0,0,2},{1,0,0,0,3}}) {
            var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY, ConnectionType.NEOFORGE);
            try {
                buf.writeVarInt(values[0]);
                buf.writeVarLong(0);
                for (int i = 1; i < values.length; i++) buf.writeVarInt(values[i]);
                assertThrows(IllegalArgumentException.class, () -> com.example.yuanxian.sim.runtime.economy.EconomyIntentPayload.STREAM_CODEC.decode(buf));
            } finally { buf.release(); }
        }
    }
    @Test void onlyBoundedIntentCrossesWireAndEveryNonceBitRoundTrips() {
        assertEquals(java.util.List.of("menuId","token","sequence","offer","quantity"),
                Arrays.stream(CommerceIntentPayload.class.getRecordComponents()).map(c->c.getName()).toList());
        for(long nonce:new long[]{0,Long.MIN_VALUE,Long.MAX_VALUE}) {
            var message=new CommerceIntentPayload(100,nonce,30_000,63,20_000);
            var buf=new RegistryFriendlyByteBuf(Unpooled.buffer(),RegistryAccess.EMPTY,ConnectionType.NEOFORGE);
            try {CommerceIntentPayload.STREAM_CODEC.encode(buf,message);
                assertEquals(message,CommerceIntentPayload.STREAM_CODEC.decode(buf));assertEquals(0,buf.readableBytes());
            } finally {buf.release();}
        }
    }
    @Test void invalidQuantityIsRejectedDuringDecodeToo() {
        for(int quantity:new int[]{-1,0,20_001,Integer.MAX_VALUE}) {
            assertThrows(IllegalArgumentException.class,()->new CommerceIntentPayload(1,0,0,0,quantity));
            var buf=new RegistryFriendlyByteBuf(Unpooled.buffer(),RegistryAccess.EMPTY,ConnectionType.NEOFORGE);
            try {
                buf.writeVarInt(1);buf.writeVarLong(0);buf.writeVarInt(0);buf.writeVarInt(0);buf.writeVarInt(quantity);
                assertThrows(IllegalArgumentException.class,()->CommerceIntentPayload.STREAM_CODEC.decode(buf));
            } finally {buf.release();}
        }
    }
    @Test void invalidMenuSequenceAndOfferAreRejected() {
        assertThrows(IllegalArgumentException.class,()->new CommerceIntentPayload(-1,0,0,0,1));
        assertThrows(IllegalArgumentException.class,()->new CommerceIntentPayload(256,0,0,0,1));
        assertThrows(IllegalArgumentException.class,()->new CommerceIntentPayload(1,0,-1,0,1));
        assertThrows(IllegalArgumentException.class,()->new CommerceIntentPayload(1,0,30_001,0,1));
        assertThrows(IllegalArgumentException.class,()->new CommerceIntentPayload(1,0,1,-1,1));
        assertThrows(IllegalArgumentException.class,()->new CommerceIntentPayload(1,0,1,CommerceIntentPayload.MAX_SELECTIONS,1));
    }
    @Test void openingSnapshotCarriesEveryDisplayedQualityAndItsServerPrice() throws Exception {
        var rules=CommerceRules.parse("test",JsonParser.parseString(Files.readString(Path.of("src/main/resources/data/yuanxian/world_sim/commerce_rules.json"))).getAsJsonObject());
        var offers=rules.offers("herbalist");assertTrue(offers.size()>32);assertTrue(offers.size()<=CommerceRules.MAX_OFFERS);
        assertEquals("yuanxian:basic_breathing_manual", offers.getFirst().item());
        assertTrue(offers.getFirst().unlimited());
        assertTrue(offers.subList(1,7).stream().allMatch(o->o.kind().equals("buy")&&o.restockStock()>0));
        var buf=new RegistryFriendlyByteBuf(Unpooled.buffer(),RegistryAccess.EMPTY,ConnectionType.NEOFORGE);
        try {
            CommerceMenu.writeOpening(buf,123,rules.currency(),rules.stockLimit(),offers);
            assertEquals(123,buf.readLong());assertEquals(rules.currency(),buf.readUtf(160));assertEquals(rules.stockLimit(),buf.readVarInt());
            var decoded=CommerceMenu.readOffers(buf);assertEquals(offers.size(),decoded.size());
            for(int i=0;i<offers.size();i++) {
                var expected=offers.get(i);var actual=decoded.get(i);
                assertEquals(expected.id(),actual.id());assertEquals(expected.item(),actual.item());assertEquals(expected.kind(),actual.kind());
                assertEquals(expected.quantity(),actual.quantity());assertEquals(expected.price(),actual.price());assertEquals(expected.pillQuality(),actual.pillQuality());
            }
            for(int i=0;i<offers.size();i++)assertEquals(0,buf.readVarInt(), "无运行中命簿的纯报文fixture使用零声望门槛");
            assertEquals(0,buf.readableBytes());
        }finally{buf.release();}
    }
    @Test void specialShelfSnapshotRetainsActualPricesReputationCoresAndTrainingData() {
        var rules = SupplyRules.get();
        for (var region : rules.townSpecialGoods().keySet()) {
            for (var role : java.util.List.of("herbalist", "smith")) {
                var offers = rules.townOffers(region, role, 20);
                var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY, ConnectionType.NEOFORGE);
                try {
                    CommerceMenu.writeSupply(buf, offers);
                    assertEquals(offers, CommerceMenu.readSupply(buf));
                    assertEquals(0, buf.readableBytes());
                } finally {
                    buf.release();
                }
            }
        }
    }
    @Test void invalidDisplayQualityAndOversizedCatalogueAreRejected() {
        var buf=new RegistryFriendlyByteBuf(Unpooled.buffer(),RegistryAccess.EMPTY,ConnectionType.NEOFORGE);
        try {
            buf.writeVarInt(1);buf.writeUtf("pill");buf.writeUtf("herbalist");buf.writeUtf("sell");buf.writeUtf("yuanxian:pill_huiling");
            buf.writeVarInt(1);buf.writeVarInt(18);buf.writeVarInt(5);
            assertThrows(IllegalArgumentException.class,()->CommerceMenu.readOffers(buf));
            buf.clear();buf.writeVarInt(CommerceRules.MAX_OFFERS+1);
            assertThrows(IllegalArgumentException.class,()->CommerceMenu.readOffers(buf));
        }finally{buf.release();}
    }
    @Test void beastRecycleSnapshotPreservesHighTierPricesAndNewCatalogueBounds()throws Exception {
        var rules=CommerceRules.parse("test",JsonParser.parseString(Files.readString(Path.of("src/main/resources/data/yuanxian/world_sim/commerce_rules.json"))).getAsJsonObject());
        var offers=rules.offers("smith");assertEquals(120,offers.stream().filter(CommerceRules.Offer::recycling).count());
        var buf=new RegistryFriendlyByteBuf(Unpooled.buffer(),RegistryAccess.EMPTY,ConnectionType.NEOFORGE);
        try {
            CommerceMenu.writeOpening(buf,123,rules.currency(),rules.stockLimit(),offers);
            buf.readLong();buf.readUtf(160);buf.readVarInt();var decoded=CommerceMenu.readOffers(buf);
            assertEquals(offers.size(),decoded.size());
            assertEquals(25_600,decoded.stream().filter(o->o.id().equals("recycle_beast_core_fire_spirit_transformation_legendary")).findFirst().orElseThrow().price());
        }finally{buf.release();}
        assertDoesNotThrow(()->new CommerceIntentPayload(1,0,1,CommerceRules.MAX_OFFERS-1,1));
    }
}
