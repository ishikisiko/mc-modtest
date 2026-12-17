package com.example.yuanxian.market;

import com.example.yuanxian.kitchen.FoodTier;
import com.example.yuanxian.kitchen.KitchenRules;
import com.example.yuanxian.resources.BuiltinResources;
import com.example.yuanxian.spiritstone.SpiritStoneDenominations;
import com.google.gson.Gson;
import java.io.DataInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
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
    private static final Set<String> SUPPLIES = Set.of("paper", "ink_sac", "honey_bottle", "amethyst_shard",
            "prismarine_shard", "prismarine_crystals");

    @BeforeAll static void bootstrap() {
        if (LoadingModList.get() == null)
            LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test void generatedCountersHaveMerchandiseAndOnlyActiveNumbers() throws Exception {
        var catalog = MarketCatalog.load();
        try (var reader = new InputStreamReader(BuiltinResources.open(STREET + "index.json"), StandardCharsets.UTF_8)) {
            assertEquals(COUNTERS.keySet(), Set.of(new Gson().fromJson(reader, String[].class)));
        }
        assertEquals(14, catalog.foods().size());
        var foods = new HashSet<>(catalog.foods().keySet());
        KitchenRules.get().meals.forEach(meal -> foods.add(meal.id()));
        var realms = List.of("qi_refining", "foundation_establishment", "golden_core", "nascent_soul");
        for (var region : COUNTERS.keySet()) {
            try (var data = new DataInputStream(new GZIPInputStream(BuiltinResources.open(STREET + region + ".bin.gz")))) {
                assertEquals(0x59585331, data.readInt());
                int pages = data.readUnsignedShort();
                int count = data.readUnsignedByte();
                assertEquals(COUNTERS.get(region), count, region);
                data.skipNBytes(pages);
                var sold = new HashSet<String>();
                var tier = switch (region) {
                    case "donghuang" -> 1;
                    case "lingyue", "beiyuan" -> 2;
                    case "donghai", "ximo" -> 3;
                    default -> 4;
                };
                for (int i = 0; i < count; i++) {
                    String name = readLabel(data);
                    String menu = readLabel(data);
                    var shop = catalog.shop(region, name, menu);
                    assertEquals(tier, shop.tier());
                    for (var offer : shop.offers()) {
                        var id = offer.item();
                        if ("minecraft".equals(id.getNamespace())) assertTrue(SUPPLIES.contains(id.getPath()), name);
                        else assertEquals("yuanxian", id.getNamespace());
                        sold.add(id.getPath());
                    }
                }
                assertTrue(sold.contains("storage_bag_general_" + realms.get(tier - 1)), region);
                assertTrue(sold.containsAll(foods), () -> region + " 缺少 " + foods.stream().filter(id -> !sold.contains(id)).toList());
                data.skipNBytes(pages * 256L * Long.BYTES);
                var used = new HashSet<Integer>();
                for (int i = 0; i < pages * 256; i++) {
                    int number = data.readUnsignedByte();
                    assertTrue(number <= count);
                    if (number > 0) used.add(number);
                }
                assertEquals(count, used.size(), region);
                assertEquals(-1, data.read());
            }
        }
    }

    private static String readLabel(DataInputStream data) throws Exception {
        return new String(data.readNBytes(data.readUnsignedByte()), StandardCharsets.UTF_8);
    }

    @Test void pricesFitTwoSlotsAndNeverRoundDown() {
        var rules = MarketCatalog.load();
        var tiers = SpiritStoneDenominations.get().tiers();
        for (var product : rules.products().values()) {
            for (int tier = 1; tier <= FoodTier.MAX; tier++) {
                var offer = product.offer(tier);
                assertTrue(offer.payments().size() <= 2);
                int price = 0;
                for (var payment : offer.payments()) {
                    assertTrue(payment.count() > 0 && payment.count() <= 64);
                    var stone = tiers.stream().filter(t -> t.item().equals(payment.item())).findFirst().orElseThrow();
                    price += payment.count() * stone.units().intValueExact();
                }
                assertEquals(product.prices().get(product.prices().size() == 1 ? 0 : tier - 1), price);
            }
        }
        assertEquals(List.of(1, 50), MarketCatalog.payment(150).stream().map(MarketCatalog.Payment::count).toList());
        assertEquals(tiers.getLast().item(), MarketCatalog.payment(10000).getFirst().item());
        assertThrows(IllegalArgumentException.class, () -> MarketCatalog.payment(165));
        assertThrows(IllegalArgumentException.class, () -> MarketCatalog.payment(10101));
    }
}
