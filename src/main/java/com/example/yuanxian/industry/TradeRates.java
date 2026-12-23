package com.example.yuanxian.industry;

import com.example.yuanxian.resources.BuiltinResources;
import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Objects;

record TradeRates(Map<String,Integer> rawPrices, List<Integer> laborPerBatch, List<Integer> gradeLabor,
                  List<Integer> equipmentLabor, int stationFeePercent, int depositPercent, int historyCreditPercent,
                  int purchasePercent, int carePercent, int shortOrderDays, int freightDays, int ordersPerShop,
                  int allowanceUnits, int shopRestockDays, int stockPerItem, int rareStock, int rarePrice, int shopDelay,
                  List<Integer> hardwareScale, int budgetCap, Map<String,String> specialties, List<String> freightDestinations,
                  Map<String,Integer> coProductWeights) {
    static final TradeRates RATES = load();

    private static TradeRates load() {
        try (var stream = BuiltinResources.open("data/yuanxian/forging/industry_trade.json");
             var reader = new InputStreamReader(Objects.requireNonNull(stream), StandardCharsets.UTF_8)) {
            var rates = new Gson().fromJson(reader,TradeRates.class);
            if (rates.rawPrices.values().stream().anyMatch(p -> p <= 0) || rates.shopRestockDays < 1
                    || rates.gradeLabor.size() != 3 || rates.equipmentLabor.size() != 5 || rates.laborPerBatch.size() != 5
                    || rates.depositPercent <= 0 || rates.depositPercent > 100) throw new IllegalArgumentException("工坊计价表无效");
            return rates;
        } catch (IOException e) {
            throw new IllegalStateException("Cannot load workshop prices", e);
        }
    }

    static int percent(int amount, int rate) { return Math.toIntExact(Math.ceilDiv((long)amount * rate, 100)); }

    int cost(Map<String,Integer> missing) {
        int price = 0;
        for (var entry : missing.entrySet()) {
            Integer unit = rawPrices.get(entry.getKey());
            if (unit == null) throw new IllegalArgumentException("Missing price for " + entry.getKey());
            price = Math.addExact(price,Math.multiplyExact(unit,entry.getValue()));
        }
        return price;
    }

    /** Use the same co-product allocation as the provincial price generator. */
    private double unit(String id, Map<String,Double> memo) {
        if (rawPrices.containsKey(id)) return rawPrices.get(id);
        if (memo.containsKey(id)) return memo.get(id);
        var choices = IndustryRules.planner().producers(id);
        var step = choices.stream().filter(r -> r.route().equals("direct")).findFirst().orElseGet(choices::getFirst);
        double cost = (double)step.watts() * step.seconds() / IndustryRules.config().energyPerStone();
        for (var part : step.inputs().entrySet()) cost += unit(part.getKey(), memo) * part.getValue();
        double shares = 0;
        for (var result : step.outputs().entrySet()) shares += result.getValue() * coProductWeights.getOrDefault(result.getKey(), 1);
        double allocated = cost * coProductWeights.getOrDefault(id, 1) / shares;
        memo.put(id, allocated);
        return allocated;
    }

    int offer(String id, int markup) {
        return (int)Math.ceil(unit(id, new java.util.HashMap<>()) * (100 + markup) / 100);
    }

    int stock(String item) { return rawPrices.getOrDefault(item,0) >= rarePrice ? rareStock : stockPerItem; }
}
