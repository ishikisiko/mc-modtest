package com.example.yuanxian.tide;

import com.google.gson.Gson;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public record TideRules(List<Integer> waves, int warningDays, int foreignPercent, int maxBeasts,
                        int guardCandidates, int maxGuards, int fieldRadius, int spawnDistance,
                        int intermissionTicks, int leaderWave, double leaderScale, double leaderHealth,
                        int leaderBattleTicks, int leaderExitTicks, int leaderFragmentCount, int earlyYears, int wallHealth,
                        double damageScale, int repairDays, double guardRetreatFraction,
                        int reserveCap, List<Integer> developmentThresholds, List<Integer> retailPercent,
                        List<Integer> extraOrders, List<Integer> rareManualChance, int orderGrowth,
                        int victoryGrowth, int reputationReward, List<String> common,
                        Map<String,List<String>> local, List<String> medicine, List<String> military,
                        List<String> building) {
    public TideRules {
        if (waves.isEmpty() || waves.size() > 12 || waves.stream().anyMatch(n -> n < 1 || n > 64)
                || leaderWave < 1 || leaderWave > waves.size() || maxGuards < 1 || maxGuards > guardCandidates
                || guardCandidates > 64 || maxBeasts < 1 || foreignPercent < 0 || foreignPercent >= 100
                || developmentThresholds.size() != 4 || retailPercent.size() != 4 || extraOrders.size() != 4
                || rareManualChance.size() != 4 || reserveCap < 1 || reserveCap > 64 || common.isEmpty()
                || warningDays < 1 || leaderScale <= 0 || leaderHealth < 1 || wallHealth < 1
                || leaderFragmentCount < 0 || leaderFragmentCount > 64
                || repairDays < 1 || leaderBattleTicks < 1 || leaderExitTicks < 1
                || fieldRadius < spawnDistance || spawnDistance < 8 || damageScale <= 0
                || orderGrowth < 0 || victoryGrowth < 0 || reputationReward < 0) {
            throw new IllegalArgumentException("兽潮配置超出范围");
        }
        waves = List.copyOf(waves);
        developmentThresholds = List.copyOf(developmentThresholds);
        retailPercent = List.copyOf(retailPercent);
        extraOrders = List.copyOf(extraOrders);
        rareManualChance = List.copyOf(rareManualChance);
        common = List.copyOf(common);
        local = Map.copyOf(local);
        medicine = List.copyOf(medicine);
        military = List.copyOf(military);
        building = List.copyOf(building);
    }

    private static final class Bundled {
        private static final TideRules RULES = read();
    }
    public static TideRules get() { return Bundled.RULES; }

    private static TideRules read() {
        var stream = Objects.requireNonNull(TideRules.class.getResourceAsStream("/data/yuanxian/beast_tide/rules.json"));
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return Objects.requireNonNull(new Gson().fromJson(reader, TideRules.class));
        } catch (java.io.IOException exception) {
            throw new IllegalStateException("无法读取兽潮规则", exception);
        }
    }

    public int rank(int growth) {
        int level = 0;
        for (int i = 1; i < developmentThresholds.size(); i++) {
            if (growth >= developmentThresholds.get(i)) level = i;
        }
        return level;
    }
}
