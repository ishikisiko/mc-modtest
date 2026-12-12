package com.example.yuanxian.tide;

import com.google.gson.Gson;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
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
                        List<String> building, Approach approach) {
    /** Measured from the moving door. Positive side is left when looking into the city. */
    public record Cell(int distance, int side) {}

    public record Band(int from, int to, int minSide, int maxSide) {
        public Band {
            if (from < 1 || to < from || to > 64 || minSide < -16 || maxSide > 16 || minSide > maxSide)
                throw new IllegalArgumentException("兽潮出生区越界");
        }
    }

    public record Front(String gate, List<Band> normal, List<Band> leader) {
        public Front {
            normal = List.copyOf(normal);
            leader = List.copyOf(leader);
            if (gate.isBlank() || !cells(normal).containsAll(cells(leader)))
                throw new IllegalArgumentException("首领出生点必须在本门的出生区内");
        }

        static List<Cell> cells(List<Band> bands) {
            if (bands.isEmpty() || bands.size() > 32) throw new IllegalArgumentException("兽潮出生区段数无效");
            var cells = new LinkedHashSet<Cell>();
            for (var band : bands) {
                for (int d = band.from(); d <= band.to(); d++) {
                    for (int s = band.minSide(); s <= band.maxSide(); s++) {
                        if (!cells.add(new Cell(d, s))) throw new IllegalArgumentException("兽潮出生区重叠");
                    }
                }
            }
            return List.copyOf(cells);
        }
    }

    public record Approach(int musterDistance, int segmentLength, int laneRadius, double speed,
                           double flightHeight, double waypointTolerance,
                           double standOff, double margin, double progress, int repathTicks,
                           int changeLaneTicks, int blockedTicks, Map<String, Front> fronts) {
        public Approach {
            fronts = Map.copyOf(fronts);
            if (fronts.isEmpty() || segmentLength < 2 || segmentLength > 12 || laneRadius < 0 || laneRadius > 4
                    || !(speed > 0 && speed <= 3) || !(margin > 0 && margin < .5)
                    || !(flightHeight > 0 && flightHeight <= 1) || !(waypointTolerance > 0 && waypointTolerance < 1)
                    || !(standOff > .5 && standOff < musterDistance) || !(progress > 0 && progress <= 1)
                    || repathTicks < 1 || changeLaneTicks <= repathTicks || blockedTicks <= changeLaneTicks)
                throw new IllegalArgumentException("兽潮攻门配置无效");
        }
    }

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
        for (var front : approach.fronts().values()) {
            for (var band : front.normal()) {
                if (band.to() > spawnDistance || band.from() <= approach.musterDistance())
                    throw new IllegalArgumentException("兽潮出生区与防线距离不符：" + front.gate());
            }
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
