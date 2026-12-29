package com.example.yuanxian.entity.tactics;

import com.example.yuanxian.entity.npc.NpcCombatRules;
import com.example.yuanxian.stats.StatsRules;
import com.example.yuanxian.stats.runtime.StatsRuntime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.world.entity.LivingEntity;

/** Timing is in server ticks. Bands are distances from the attacker's feet. */
public record TacticalRules(int sampleTicks, int historyTicks, int motionTicks,
        double withdraw, double flank, double radialTolerance, double close, double maxSample,
        int retryTicks, int reservationTicks, int rushGap, int maxApproach, double maxSiegeStep,
        double footingDepth, List<Integer> cultivatorTicks, List<Integer> beastTicks,
        Map<String, List<List<Double>>> bands, int walkTicks, int turnTicks,
        double swordCut, double spearNear, List<Double> spearRetreat, double fistClose, double castNear,
        List<Double> castSide, double earlyShift, int travelGap, int activeGap,
        double waitDistance, double waitTurn, double waitSpread, double waitSpeed,
        double followStep, double followAngle,
        List<Double> reaverRange, double reaverStep, int airWarning, int airMemory, int hoverAimTicks,
        Map<String, Flight> air) {
    public record Flight(double minHeight, double maxHeight, double reach, double climb, int prepare,
                         int travel, int descend, int land, int cost, int gap) {
        public Flight {
            if (!(minHeight > 0 && (maxHeight == 0 || maxHeight >= minHeight)
                    && reach > 0 && reach <= 32 && climb > 0 && climb <= 24)
                    || prepare < 1 || travel < 1 || descend < 0 || land < 1 || cost < 0 || gap < 1)
                throw new IllegalArgumentException("修士追空路线或费用无效");
        }

        public boolean leap() { return descend == 0; }
        public boolean accepts(double elevation) {
            return elevation >= minHeight && (maxHeight == 0 || elevation <= maxHeight);
        }
    }

    public TacticalRules {
        if (sampleTicks <= 0 || motionTicks < sampleTicks || motionTicks % sampleTicks != 0
                || historyTicks < motionTicks || historyTicks > 100 || reservationTicks < 1
                || retryTicks < 1 || maxApproach < 1 || rushGap < 1 || walkTicks < 1 || turnTicks < 1
                || airWarning < 10 || airMemory < 1 || hoverAimTicks < 1 || travelGap < 1 || activeGap < 1
                || !(withdraw > 0 && flank > 0 && radialTolerance >= 0 && close > 0 && maxSample > 0
                && maxSiegeStep > 0 && footingDepth > 0 && footingDepth <= 1 && swordCut > 0
                && spearNear > 0 && fistClose > 0 && castNear > 0 && earlyShift > 0 && reaverStep > 0
                && waitDistance > 0 && waitTurn > 0 && waitTurn < 90 && waitSpread >= 0 && waitSpread < 180
                && waitSpeed > 0 && followStep > 0 && followStep < 1 && followAngle > 0 && followAngle < 90))
            throw new IllegalArgumentException("走位频率或距离无效");
        cultivatorTicks = intervals(cultivatorTicks);
        beastTicks = intervals(beastTicks);
        if (!bands.keySet().equals(Set.of("sword", "spear", "fist", "caster"))
                || !air.keySet().equals(Set.of("golden_core", "nascent_soul", "spirit_transformation"))
                || !air.get("golden_core").leap() || air.get("nascent_soul").leap()
                || air.get("spirit_transformation").leap())
            throw new IllegalArgumentException("战术配置与兵器、境界不符");
        for (var ranges : bands.values()) {
            if (ranges.size() != 3) throw new IllegalArgumentException("兵器距离需要三档");
            ranges.forEach(TacticalRules::checkRange);
        }
        checkRange(spearRetreat);
        checkRange(castSide);
        checkRange(reaverRange);
    }

    private static List<Integer> intervals(List<Integer> ticks) {
        if (ticks.size() != 5 || ticks.stream().anyMatch(t -> t <= 0))
            throw new IllegalArgumentException("须配置五境换位间隔");
        return List.copyOf(ticks);
    }

    private static void checkRange(List<Double> pair) {
        if (pair.size() != 2 || !(pair.getFirst() >= 0 && pair.getLast() >= pair.getFirst()
                && Double.isFinite(pair.getLast()))) throw new IllegalArgumentException("走位距离区间无效");
    }

    public static TacticalRules get() { return NpcCombatRules.get().tactics(); }

    public static int rank(LivingEntity actor) {
        return StatsRuntime.assignedRealm(actor)
                .map(key -> Math.clamp(StatsRules.bundled().definition(key).order(), 0, 4)).orElse(0);
    }

    public List<Double> band(String family, int rank) {
        return bands.get(family).get(Math.clamp(rank - 1, 0, 2));
    }
}
