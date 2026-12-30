package com.example.yuanxian.entity.flight;

import com.example.yuanxian.resources.BuiltinResources;
import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** 四档飞剑和祭炼的数值。起飞时连同祭炼和附魔算成一份 {@link Flight}，飞行途中不再变。 */
public record FlyingSwordRules(double landingSpeed, double emptyHorizontalSpeed, double drag, double speedCap,
        int billingTicks, int takeoffTicks, int inputTimeoutTicks, int emptySteeringTicks,
        List<Sword> swords, Refining refining) {
    /** 速度按每刻的格数写，耗灵按每个账期写，可以是小数。 */
    public record Sword(String realm, double cruise, double boost, double vertical, double response,
            int takeoffCost, double cruiseCost, double boostCost, int lowQi, int slots, int stones,
            String ingot, int ingots) {
        public Sword {
            if (realm == null || !positive(cruise, 1.2) || !positive(boost, 1.8) || boost < cruise
                    || !positive(vertical, .6) || !positive(response, 1) || takeoffCost < 1 || !(cruiseCost > 0)
                    || boostCost < cruiseCost || lowQi < boostCost || slots < 1 || stones < 1
                    || ingot != null && ingots < 1)
                throw new IllegalArgumentException("飞剑数值非法：" + realm);
        }
    }

    public record Refining(int maxLevel, int materials, double speed, double vertical, double turning, double saving) {
        public Refining {
            if (maxLevel < 1 || maxLevel > 16 || materials < 1 || !positive(speed, .2) || !positive(vertical, .2)
                    || !positive(turning, .2) || !(saving > 0 && saving * maxLevel < 1))
                throw new IllegalArgumentException("飞剑祭炼数值非法");
        }
    }

    public record Flight(double cruise, double boost, double vertical, double response,
            double cruiseCost, double boostCost, int lowQi) { }

    public FlyingSwordRules {
        swords = List.copyOf(swords);
        if (swords.size() != SwordTier.values().length || !positive(landingSpeed, .4) || !positive(drag, .99)
                || !positive(emptyHorizontalSpeed, .15) || !positive(speedCap, 2)
                || billingTicks < 1 || billingTicks > 100 || takeoffTicks < 1
                || inputTimeoutTicks < 1 || inputTimeoutTicks > 20
                || emptySteeringTicks < 0 || emptySteeringTicks > 200)
            throw new IllegalArgumentException("御剑规则非法");
        for (int i = 1; i < swords.size(); i++)
            if (swords.get(i).cruise() <= swords.get(i - 1).cruise() || swords.get(i).ingot() == null)
                throw new IllegalArgumentException("飞剑后一档必须更快，并写明升档主材");
    }

    private static boolean positive(double value, double max) { return Double.isFinite(value) && value > 0 && value <= max; }

    private static final class Holder {
        static final FlyingSwordRules DATA = load();
    }

    public static FlyingSwordRules get() { return Holder.DATA; }

    private static FlyingSwordRules load() {
        try (var stream = BuiltinResources.open("data/yuanxian/flying_sword/rules.json")) {
            if (stream == null) throw new IllegalStateException("缺少御剑规则");
            return new Gson().fromJson(new InputStreamReader(stream, StandardCharsets.UTF_8), FlyingSwordRules.class);
        } catch (IOException failure) {
            throw new IllegalStateException("无法读取御剑规则", failure);
        }
    }

    public Flight flight(SwordTier tier, SwordRefinement levels, int sealDiscount) {
        var sword = swords.get(tier.ordinal());
        double speed = 1 + refining.speed * levels.feather();
        double cost = (1 - refining.saving * levels.scale()) * (1 - sealDiscount / 100.0);
        return new Flight(Math.min(speedCap, sword.cruise * speed), Math.min(speedCap, sword.boost * speed),
                sword.vertical * (1 + refining.vertical * levels.wing()),
                Math.min(1, sword.response * (1 + refining.turning * levels.wing())),
                sword.cruiseCost * cost, sword.boostCost * cost, sword.lowQi);
    }
}
