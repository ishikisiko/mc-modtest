package com.example.yuanxian.tuning;

import com.example.yuanxian.alchemy.AlchemyRules;
import com.example.yuanxian.forging.ForgingRules;
import com.example.yuanxian.forging.WorkshopRules;
import com.example.yuanxian.forging.array.DingCrafting;
import com.example.yuanxian.kitchen.FoodTier;
import com.example.yuanxian.kitchen.KitchenRules;
import com.example.yuanxian.sim.commerce.CommerceRules;
import com.example.yuanxian.sim.commerce.ProductionOrderRules;
import com.example.yuanxian.sim.commerce.SupplyRules;
import com.example.yuanxian.sim.data.SimResources;
import com.example.yuanxian.sim.profession.ProfessionRules;
import com.example.yuanxian.sim.runtime.economy.TianhengMarkets;
import com.google.gson.Gson;
import com.google.gson.JsonParser;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/** 先在同一批候选输入中解析跨表引用。解析期间不会切换正在使用的任何一张表。 */
public record TuningSnapshot(TuningPayload source, AlchemyRules alchemy, ForgingRules forging, WorkshopRules workshop,
                             DingCrafting.Catalogue ding,
                             KitchenRules kitchen, SimResources.Trade trade, TianhengMarkets.Rules market) {
    static TuningSnapshot parse(TuningPayload source) {
        var alchemy = AlchemyRules.parse(source.reader(AlchemyRules.RESOURCE));
        var forging = ForgingRules.parse(source.reader(ForgingRules.RESOURCE));
        var workshop = WorkshopRules.parse(source.reader(WorkshopRules.RESOURCE));
        var kitchen = KitchenRules.parse(source.reader(KitchenRules.RESOURCE));
        var orders = new Gson().fromJson(source.reader(TuningPayload.ORDERS), ProductionOrderRules.class);
        var supply = SupplyRules.parse(source.reader(TuningPayload.SUPPLY), orders);
        var market = TianhengMarkets.parse(JsonParser.parseReader(source.reader(TuningPayload.MARKET)).getAsJsonObject());
        var commerce = CommerceRules.parse(TuningPayload.COMMERCE,
                JsonParser.parseReader(source.reader(TuningPayload.COMMERCE)).getAsJsonObject(), orders);
        var professions = ProfessionRules.parse(TuningPayload.PROFESSIONS,
                JsonParser.parseReader(source.reader(TuningPayload.PROFESSIONS)).getAsJsonObject(),
                JsonParser.parseReader(source.reader(AlchemyRules.RESOURCE)).getAsJsonObject(), commerce);
        var snapshot = new TuningSnapshot(source, alchemy, forging, workshop, DingCrafting.catalogue(forging, workshop), kitchen,
                new SimResources.Trade(orders, supply, commerce, professions), market);
        snapshot.checkRegistration();
        return snapshot;
    }

    private void checkRegistration() {
        // 工位的按钮和存档按配方顺序寻址。注册用的器坯、灵膳效果和食物组件不能在重载中更换。
        sameKeys("丹方", AlchemyRules.bundled().recipes(), alchemy.recipes(),
                r -> List.of(r.id(), r.formula(), r.output(), r.stageBreakthrough()));
        sameKeys("器谱", ForgingRules.bundled().recipes(), forging.recipes(),
                r -> List.of(r.id(), r.pattern(), r.output(), r.qualityTier(), r.infusionMaterial(), r.traits()));
        var base = WorkshopRules.bundled();
        sameKeys("器坯", base.crafts(), workshop.crafts(),
                c -> List.of(c.recipe(), c.kind(), c.requires_pattern(), c.forming_points()));
        if (base.shape_percent() != workshop.shape_percent()) {
            throw new IllegalArgumentException("不可通过数据包改变现有器坯的成形阶段");
        }
        var food = KitchenRules.bundled();
        sameKeys("备料", food.preparations, kitchen.preparations, r -> List.of(r.id(), r.station()));
        sameKeys("灵膳", food.meals, kitchen.meals,
                m -> List.of(m.id(), m.nutrition(), m.saturation(), m.recipe().servedInBowl()));
        if (food.knifeDurability != kitchen.knifeDurability || food.useSeconds != kitchen.useSeconds
                || !food.ginger.equals(kitchen.ginger)) {
            throw new IllegalArgumentException("不可通过数据包更换厨房注册物品、刀具耐久或进食时间");
        }
        if (!market.regions().equals(TianhengMarkets.bundled().regions())) {
            throw new IllegalArgumentException("不可通过报价表改变州城的境界档位");
        }
        var orders = trade.orders();
        orders.equipment().keySet().forEach(orders::prices);
        orders.materials().keySet().forEach(orders::prices);
        for (String id : orders.pills().keySet()) {
            for (int quality = 1; quality <= 4; quality++) {
                int price = orders.retail(id, quality);
                if (price <= 0 || price > CommerceRules.MAX_PRICE) throw new IllegalArgumentException("订单价格越界：" + id);
            }
        }
    }

    private static <T> void sameKeys(String category, List<T> base, List<T> incoming, Function<T, ?> key) {
        if (!base.stream().map(key).toList().equals(incoming.stream().map(key).toList())) {
            throw new IllegalArgumentException(category + "注册定义或顺序发生变化");
        }
    }

    void checkItems(Consumer<String> item) {
        forging.checkItems(item);
        market.checkItems(item);
        item.accept(workshop.spirit_ingredient());
        workshop.fuel_cost().keySet().forEach(item);
        workshop.grind_cost().keySet().forEach(item);
        workshop.training_cost().keySet().forEach(item);
        for (var prep : kitchen.preparations) prep.ingredients().forEach(i -> item.accept(i.item().toString()));
        for (var meal : kitchen.meals) meal.recipe().ingredients().forEach(i -> item.accept(i.item().toString()));
        for (int tier = 2; tier <= FoodTier.MAX; tier++) item.accept(kitchen.heat(tier).catalyst().item().toString());
        for (var offer : trade.commerce().offers()) if (!offer.kind().equals("rest")) item.accept(offer.item());
        var orders = trade.orders();
        orders.equipment().keySet().forEach(item);
        orders.pills().keySet().forEach(item);
        orders.materials().keySet().forEach(item);
        var supply = trade.supply();
        supply.allGoods().forEach(goods -> item.accept(goods.item()));
        supply.sectMaterialPrices().forEach(prices -> prices.keySet().forEach(item));
        supply.tribute().values().forEach(template -> item.accept(template.getFirst()));
        item.accept(supply.sectBarter().item());
    }
}
