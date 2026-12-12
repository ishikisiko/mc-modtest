package com.example.yuanxian.worldplan.landmark;

import com.example.yuanxian.resources.BuiltinResources;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

public final class LandmarkRules {
    public static final LandmarkRules INSTANCE = load();

    public final int dewInterval, dewLimit, tidePeriod, highTide, tideLimit, tideStones, recoveryPercent;
    public final int drinkTicks, stewTicks, pillTicks, traitStones, fireStones, pointsPerStone;

    private LandmarkRules(JsonObject data) {
        dewInterval = positive(data,"dew_interval_ticks",240000);
        dewLimit = positive(data,"dew_limit",64);
        tidePeriod = positive(data,"tide_period_ticks",24000);
        highTide = positive(data,"high_tide_ticks",tidePeriod);
        tideLimit = positive(data,"tide_limit",64);
        tideStones = positive(data,"tide_stones",1000000);
        recoveryPercent = positive(data,"tide_recovery_percent",100);
        drinkTicks = positive(data,"drink_ticks",1200);
        stewTicks = positive(data,"stew_ticks",Short.MAX_VALUE);
        pillTicks = positive(data,"pill_ticks",Short.MAX_VALUE);
        traitStones = positive(data,"wash_trait_stones",1000000);
        fireStones = positive(data,"wash_fire_stones",1000000);
        pointsPerStone = positive(data,"aptitude_points_per_stone",1000000);
    }

    private static int positive(JsonObject data, String field, int max) {
        int value = data.get(field).getAsBigDecimal().intValueExact();
        if (value <= 0 || value > max) throw new IllegalArgumentException("地标参数超出范围：" + field);
        return value;
    }

    private static LandmarkRules load() {
        try (var stream = BuiltinResources.open("data/yuanxian/capital_landmark/rules.json");
             var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return new LandmarkRules(JsonParser.parseReader(reader).getAsJsonObject());
        } catch (IOException error) {
            throw new UncheckedIOException("无法读取地标规则", error);
        }
    }

    public int untilHighTide(long dayTime) {
        int phase = Math.floorMod(dayTime,tidePeriod);
        return phase < highTide ? 0 : tidePeriod-phase;
    }

    public long recovery(long capacity) {
        return capacity / 100 * recoveryPercent + (capacity % 100 * recoveryPercent + 99) / 100;
    }

    public int transferCost(int amount) {
        return amount > 0 ? 1 + (amount - 1) / pointsPerStone : 0;
    }
}
