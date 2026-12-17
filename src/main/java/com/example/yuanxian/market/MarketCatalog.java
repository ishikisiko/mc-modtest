package com.example.yuanxian.market;

import com.example.yuanxian.kitchen.FoodTier;
import com.example.yuanxian.resources.BuiltinResources;
import com.example.yuanxian.sim.commerce.ProductionOrderRules;
import com.example.yuanxian.spiritstone.SpiritStoneDenominations;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import java.io.IOException;
import java.io.InputStreamReader;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/** 商品按州城的商业境界选档；目录价格均以一枚下品灵石为单位。 */
record MarketCatalog(Map<String, JsonArray> blocks, Map<String, MarketFoodItem.Food> foods,
                     Map<String, Counter> shops, Map<String, Product> products, Map<String, Menu> menus) {
    record Counter(String name, String menu) {}
    record Shop(String name, int tier, List<Offer> offers) {}
    record Payment(ResourceLocation item, int count) {}
    record Offer(ResourceLocation item, int count, List<Payment> payments) {}

    record Product(List<String> items, int count, List<Integer> prices) {
        Product {
            if (items.size() != 1 && items.size() != FoodTier.MAX
                    || prices.size() != 1 && prices.size() != FoodTier.MAX
                    || count < 1 || count > 64 || prices.stream().anyMatch(p -> p < 1))
                throw new IllegalArgumentException("商品数量或分档无效：" + items);
        }

        Offer offer(int tier) {
            String id = items.get(items.size() == 1 ? 0 : tier - 1);
            int price = prices.get(prices.size() == 1 ? 0 : tier - 1);
            return new Offer(ResourceLocation.parse(id), count, payment(price));
        }
    }

    record Menu(List<String> common, Map<Integer, List<String>> by_tier, Map<String, List<String>> by_region) {
        List<String> select(String region, int tier) {
            var keys = new ArrayList<>(common);
            if (by_tier != null) keys.addAll(by_tier.getOrDefault(tier, List.of()));
            if (by_region != null) keys.addAll(by_region.getOrDefault(region, List.of()));
            return keys;
        }
    }

    static MarketCatalog load() {
        try (var stream = BuiltinResources.open("data/yuanxian/market/catalog.json");
             var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return new Gson().fromJson(reader, MarketCatalog.class);
        } catch (IOException error) {
            throw new IllegalStateException("无法读取街市货单", error);
        }
    }

    Shop shop(String region, String name, String menu) {
        int tier = FoodTier.require(ProductionOrderRules.realm(region) + 1);
        var stock = menus.get(menu);
        if (stock == null) throw new IllegalArgumentException("街铺缺少货单：" + name + " / " + menu);
        var offers = new ArrayList<Offer>();
        var seen = new HashSet<ResourceLocation>();
        int vanilla = 0;
        for (String key : stock.select(region, tier)) {
            Product product = products.get(key);
            if (product == null) throw new IllegalArgumentException("未定义街市商品：" + key);
            var offer = product.offer(tier);
            if (!seen.add(offer.item())) throw new IllegalArgumentException(name + " 重复出售 " + offer.item());
            if (offer.item().getNamespace().equals("minecraft")) vanilla++;
            offers.add(offer);
        }
        if (vanilla > 2 || vanilla * 2 >= offers.size()) throw new IllegalArgumentException("街铺主货不足：" + name);
        return new Shop(name, tier, List.copyOf(offers));
    }

    static List<Payment> payment(int price) {
        var stones = SpiritStoneDenominations.get();
        var amounts = stones.decompose(BigInteger.valueOf(price));
        if (amounts.isEmpty() || amounts.size() > 2)
            throw new IllegalArgumentException("两格货币槽无法支付：" + price);
        var result = new ArrayList<Payment>();
        amounts.forEach((grade, count) -> {
            int quantity = count.intValueExact();
            if (quantity > 64) throw new IllegalArgumentException("单格灵石超过堆叠上限：" + price);
            result.add(new Payment(stones.tier(grade).item(), quantity));
        });
        return List.copyOf(result);
    }
}
