package com.example.yuanxian.entity.beast;

import java.util.Locale;
import java.util.Set;

/** A movement variant belongs to exactly one move, not to every animal with a similar name. */
public record BeastManeuver(Kind kind, int ticks, double distance, double height, double width,
                            double near, double far, int finishTicks, int prepareTicks, int gap, double angle) {
    public enum Timing { APPROACH, BEFORE, DURING, RECOVERY }

    public enum Kind {
        PACK, BADGER_CHARGE, LANTERN_BLOCK, EMBER_SIDE, BANK_CHARGE, FALLS_SLIDE, FROST_BOUND,
        ICE_DIVE, REEF_SWIM, SAND_SLIDE, ROOT_DROP, REED_STEP, LAVA_BANK, CRYSTAL_EDGE, FORD_BLOCK, FOX_FEINT,
        ANKLE_STEP, PALM_SIDE, TIDE_SIDE, SAND_FOLLOW, GRASP_FOLLOW, CORPSE_FLANK,
        ARC_SIDE, PIERCE_SIDE, FAN_SIDE, TIGER_BOUND, APE_STEP, CUT_SIDE, STAR_RISE, SHOULDER, UPPERCUT, MIST_RISE,
        ARMOR_TURN(Timing.APPROACH), BIRD_BACK(Timing.APPROACH), TALISMAN_BACK(Timing.APPROACH),
        SPORE_EDGE(Timing.APPROACH), CRAB_BANK(Timing.APPROACH), ECHO_STEP(Timing.APPROACH),
        CLIFF_CLIMB(Timing.APPROACH), GU_SIDE(Timing.APPROACH), BURST_SIDE(Timing.APPROACH),
        SCORPION_BACK(Timing.RECOVERY), CANOPY(Timing.RECOVERY), HAMMER_BACK(Timing.RECOVERY),
        VULTURE_ARC(Timing.RECOVERY), ICE_SLIDE(Timing.RECOVERY), MIASMA_BACK(Timing.RECOVERY),
        TIDE_BACK(Timing.RECOVERY), SWALLOW_BACK(Timing.DURING), ELBOW(Timing.DURING), LOTUS_BACK(Timing.DURING);
        private final Timing timing;
        Kind() { this(Timing.BEFORE); }
        Kind(Timing timing) { this.timing = timing; }
        public Timing timing() { return timing; }
    }

    private static final Set<String> FIELDS = Set.of("kind", "ticks", "distance", "height", "width",
            "near", "far", "finish_ticks", "prepare_ticks", "gap", "angle");

    public BeastManeuver {
        if (kind == null || ticks < 1 || ticks > 100 || distance < 0 || distance > 32 || height < 0 || height > 16
                || width < 0 || width > 16 || near < 0 || far < near || finishTicks < 0 || finishTicks > 100
                || prepareTicks < 0 || prepareTicks > 100 || gap < 0 || gap > 1200 || angle < 0 || angle > 180
                || !Double.isFinite(distance + height + width + near + angle) || !(far > 0))
            throw new IllegalArgumentException("无效的妖兽变招参数");
        if (switch (kind) {
            case CLIFF_CLIMB -> ticks < 4;
            case ICE_DIVE -> ticks < 2;
            case FOX_FEINT -> ticks < 2 || width <= 0;
            case STAR_RISE, MIST_RISE, APE_STEP, UPPERCUT -> prepareTicks == 0;
            case VULTURE_ARC -> prepareTicks == 0 || width <= 0 || near <= height || !Double.isFinite(far);
            default -> false;
        }) throw new IllegalArgumentException("变招分段时长或路线不完整");
        switch (kind) {
            case ICE_DIVE, ROOT_DROP, VULTURE_ARC, STAR_RISE, MIST_RISE -> {
                if (finishTicks == 0 || height <= 0) throw new IllegalArgumentException("缺少升降段");
            }
            case ARMOR_TURN, SWALLOW_BACK -> {
                if (angle == 0) throw new IllegalArgumentException("缺少转向角度");
            }
            case APE_STEP -> {
                if (finishTicks == 0 || gap == 0) throw new IllegalArgumentException("缺少石猿落脚或间隔");
            }
            case UPPERCUT, FROST_BOUND, TIGER_BOUND, EMBER_SIDE, BIRD_BACK, REEF_SWIM -> {
                if (height <= 0) throw new IllegalArgumentException("缺少起落高度");
            }
            default -> {}
        }
    }

    static BeastManeuver read(BeastJson.Fields move) {
        if (!move.keys().contains("maneuver")) return null;
        var data = move.object("maneuver", FIELDS);
        var keys = data.keys();
        return BeastJson.build(data, () -> new BeastManeuver(
                Kind.valueOf(data.clipName("kind").toUpperCase(Locale.ROOT)), data.positiveInteger("ticks"),
                data.nonNegativeNumber("distance"), keys.contains("height") ? data.nonNegativeNumber("height") : 0,
                keys.contains("width") ? data.nonNegativeNumber("width") : 0,
                keys.contains("near") ? data.nonNegativeNumber("near") : 0,
                keys.contains("far") ? data.positiveNumber("far") : Double.POSITIVE_INFINITY,
                keys.contains("finish_ticks") ? data.positiveInteger("finish_ticks") : 0,
                keys.contains("prepare_ticks") ? data.positiveInteger("prepare_ticks") : 0,
                keys.contains("gap") ? data.positiveInteger("gap") : 0,
                keys.contains("angle") ? data.positiveNumber("angle") : 0));
    }

    public boolean accepts(double value) { return value >= near && value <= far; }
}
