package com.example.yuanxian.market;

import com.example.yuanxian.kitchen.FoodTier;
import com.example.yuanxian.kitchen.KitchenRules;
import com.example.yuanxian.resources.BuiltinResources;
import com.example.yuanxian.spiritstone.SpiritStoneDenominations;
import com.google.gson.Gson;
import java.io.DataInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.GZIPInputStream;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MarketCatalogTest {
    private static final String STREET = "data/yuanxian/capital_street/";
    private static final Map<String, Integer> COUNTERS = Map.of("donghuang", 7, "lingyue", 11, "beiyuan", 6,
            "donghai", 12, "ximo", 12, "nanjiang", 12, "moyu", 12);
    private static final Set<String> OTHER_SUPPLIES = Set.of("paper", "ink_sac", "honey_bottle", "amethyst_shard",
            "prismarine_shard", "prismarine_crystals");

    @BeforeAll static void bootstrap() {
        if (LoadingModList.get() == null)
            LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test void generatedCountersHaveMerchandiseAndOriginalPositions() throws Exception {
        var catalog = MarketCatalog.load();
        try (var reader = new InputStreamReader(BuiltinResources.open(STREET + "index.json"), StandardCharsets.UTF_8)) {
            assertEquals(COUNTERS.keySet(), Set.of(new Gson().fromJson(reader, String[].class)));
        }
        assertEquals(14, catalog.foods().size());
        var foods = new HashSet<>(catalog.foods().keySet());
        KitchenRules.get().meals.forEach(meal -> foods.add(meal.id()));
        var realms = List.of("qi_refining", "foundation_establishment", "golden_core", "nascent_soul");
        var parts = QuarterBlock.catalog();
        var shops = parts.getAsJsonObject("markets");
        assertEquals(COUNTERS.keySet(), shops.keySet());
        var banks = new HashMap<String, Integer>();
        for (var bank : parts.getAsJsonArray("banks")) {
            var record = bank.getAsJsonObject();
            int size = record.getAsJsonArray("profiles").size();
            assertNull(banks.put(record.get("id").getAsString(), size));
            assertTrue(size > 0 && size <= 32);
        }
        for (var region : COUNTERS.keySet()) {
            try (var data = new DataInputStream(new GZIPInputStream(BuiltinResources.open(STREET + region + ".bin.gz")))) {
                assertEquals(0x59585332, data.readInt());
                int pages = data.readUnsignedShort();
                assertTrue(pages >= 2 && pages <= 4096);
                data.skipNBytes(pages + pages * 256L * Long.BYTES);
                assertEquals(-1, data.read());
            }
            var local = shops.getAsJsonArray(region);
            assertEquals(COUNTERS.get(region), local.size(), region);
            var used = new HashSet<List<Integer>>();
            var sold = new HashSet<String>();
            var tier = switch (region) {
                case "donghuang" -> 1;
                case "lingyue", "beiyuan" -> 2;
                case "donghai", "ximo" -> 3;
                default -> 4;
            };
            for (var entry : local) {
                var row = entry.getAsJsonObject();
                String name = row.get("name").getAsString();
                String menu = row.get("menu").getAsString();
                var original = row.getAsJsonArray("counter").asList().stream().map(v -> v.getAsInt()).toList();
                boolean atCounter = false;
                for (var cell : row.getAsJsonArray("cells")) {
                    var v = cell.getAsJsonArray();
                    var point = List.of(v.get(0).getAsInt(), v.get(1).getAsInt(), v.get(2).getAsInt());
                    assertTrue(used.add(point), name);
                    String bank = v.get(3).getAsString();
                    assertTrue(banks.containsKey(bank), name);
                    assertTrue(v.get(4).getAsInt() >= 0 && v.get(4).getAsInt() < banks.get(bank), name);
                    atCounter |= original.equals(point);
                }
                assertTrue(atCounter, name);
                var shop = catalog.shop(region, name, menu);
                assertEquals(tier, shop.tier());
                var supplies = new HashSet<String>();
                for (var offer : shop.offers()) {
                    var id = offer.item();
                    if ("minecraft".equals(id.getNamespace())) supplies.add(id.getPath());
                    else assertEquals("yuanxian", id.getNamespace());
                    sold.add(id.getPath());
                }
                switch (menu) {
                    case "general" -> assertEquals(Set.of("string", "leather"), supplies, name);
                    case "lamps" -> assertEquals(Set.of("feather"), supplies, name);
                    default -> assertTrue(OTHER_SUPPLIES.containsAll(supplies), name);
                }
            }
            assertTrue(sold.contains("storage_bag_general_" + realms.get(tier - 1)), region);
            assertTrue(sold.containsAll(foods), () -> region + " 缺少 " + foods.stream().filter(id -> !sold.contains(id)).toList());
        }
    }

    @Test void pricesKeepTheirValueAcrossStacksAndDenominations() {
        var rules = MarketCatalog.load();
        var tiers = SpiritStoneDenominations.get().tiers();
        for (var product : rules.products().values()) {
            for (int tier = 1; tier <= FoodTier.MAX; tier++) {
                var offer = product.offer(tier);
                assertFalse(offer.payments().isEmpty());
                int price = 0;
                for (var payment : offer.payments()) {
                    assertTrue(payment.count() > 0);
                    var stone = tiers.stream().filter(t -> t.item().equals(payment.item())).findFirst().orElseThrow();
                    price += payment.count() * stone.units().intValueExact();
                }
                assertEquals(product.prices().get(product.prices().size() == 1 ? 0 : tier - 1), price);
            }
        }
        assertEquals(List.of(1, 50), MarketCatalog.payment(150).stream().map(MarketCatalog.Payment::count).toList());
        assertEquals(tiers.getLast().item(), MarketCatalog.payment(10000).getFirst().item());
        assertEquals(List.of(1, 65), MarketCatalog.payment(165).stream().map(MarketCatalog.Payment::count).toList());
        assertEquals(List.of(1, 1, 1), MarketCatalog.payment(10101).stream().map(MarketCatalog.Payment::count).toList());
    }
}
