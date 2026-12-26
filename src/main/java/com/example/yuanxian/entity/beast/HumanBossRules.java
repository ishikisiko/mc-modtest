package com.example.yuanxian.entity.beast;

import com.google.gson.FieldNamingPolicy;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/** Extra beats and volumes for the three human bosses. Base damage and cooldowns stay in BeastDefinition. */
public record HumanBossRules(int schema, Mobility mobility, Body body, Sweep sweep, Stars stars, Combo combo,
                             Uppercut uppercut, Lotus lotus, Wisps wisps, Mist mist, Pill pill,
                             Map<String, Sound> sounds, Map<String, Fighter> fighters) {
    private static final String FILE = "data/yuanxian/beast/human_bosses.json";

    public record Mobility(int groundGap, int airGap) {
        public Mobility {
            if (groundGap <= 0 || airGap <= 0) throw new IllegalArgumentException("首领换位间隔必须为正");
        }
    }

    public record Body(float width, float height, float eyeHeight, float shadow, int tracking,
                       double observers, int checkTicks, int maxTargets) {}
    public record Sweep(double degrees, float returnYaw) {}
    public record Stars(int flightTicks, double spread, double wingHeight, double centerHeight, double behind) {}
    public record Combo(double jabReach, double elbowReach, double elbowArc, double meleeRadius, double tapPush) {}
    public record Uppercut(double degrees, double liftStart, double liftReach, double highTarget) {}
    public record Lotus(int petals, double bloomRange, double seedRadius) {}
    public record Wisps(double startRadius, double bob) {}
    public record Mist(double width, double startWidth, int strips, double curvature) {}
    public record Sound(String event, float volume, float pitch) {}
    public record Pill(List<Double> thresholds, float restore) {
        public Pill {
            thresholds = List.copyOf(thresholds);
            if (thresholds.size() != 2 || thresholds.getFirst() > 1 || thresholds.getLast() <= 0
                    || thresholds.getFirst() <= thresholds.getLast() || !(restore > 0 && restore <= 1))
                throw new IllegalArgumentException("归元丹的气血门槛或恢复比例无效");
        }

        public boolean available(int used, float health, float maximum) {
            return health > 0 && used >= 0 && used < thresholds.size() && health <= maximum * thresholds.get(used);
        }
    }

    public enum Kind {
        LINGERING_CUT(5, 2), RETURNING_WIND(4, 2), SWALLOW_RETURN(4, 1), STAR_SWORDS(4, 3),
        TRIPLE_BREAK(6, 3), SHOULDER_RUSH(4, 1), BRONZE_WAVE(3, 1), SKY_PUNCH(3, 1),
        FIRE_LOTUS(5, 1), TWIN_FLAMES(4, 2), JADE_MIST(4, 1), RESTORE_PILL(4, 1);

        final int beatCount;
        final int stages;

        Kind(int beatCount, int stages) {
            this.beatCount = beatCount;
            this.stages = stages;
        }
    }

    /** A signed distance, distributed over an explicit part of the pose (negative is a backward step). */
    public record Step(int start, int end, double distance) {
        public Step {
            if (start < 0 || end <= start || !(Math.abs(distance) > 0 && Math.abs(distance) <= 12))
                throw new IllegalArgumentException("人形首领的步法数据无效");
        }
        public double displacement(int tick) {
            return distance * (HumanBossMotion.smooth(start, end, tick) - HumanBossMotion.smooth(start, end, tick - 1));
        }
    }

    public record Art(Kind kind, List<Integer> beats, List<Step> steps, double offset, List<Double> followups,
                      Map<Integer, String> cues) {
        public Art {
            beats = List.copyOf(beats);
            steps = List.copyOf(steps);
            followups = List.copyOf(followups);
            cues = Map.copyOf(cues);
            if (beats.size() != kind.beatCount || followups.size() != kind.stages - 1 || offset < 0
                    || followups.stream().anyMatch(power -> !(power > 0 && power <= 100)))
                throw new IllegalArgumentException("招式阶段与伤害段不一致：" + kind);
            int previous = -1;
            for (int tick : beats) {
                if (tick <= previous) throw new IllegalArgumentException("招式时点必须递增：" + kind);
                previous = tick;
            }
        }

        public int beat(int index) { return beats.get(index); }
        public double multiplier(BeastMoveDefinition move, int stage) {
            return stage == 0 ? move.damageMultiplier() : followups.get(stage - 1);
        }
    }

    public record Fighter(String realm, int stage, List<Integer> egg, double spacing, double sidestep,
                          Map<String, Art> arts) {
        public Fighter {
            egg = List.copyOf(egg);
            arts = Map.copyOf(arts);
            if (stage < 0 || egg.size() != 2 || arts.isEmpty()) throw new IllegalArgumentException("人形首领配置不完整");
        }

        public Art art(BeastMoveDefinition move) {
            var art = arts.get(move.animation());
            if (art == null) throw new IllegalArgumentException("缺少招式轨迹 " + move.id());
            return art;
        }
    }

    public HumanBossRules {
        fighters = Collections.unmodifiableMap(new LinkedHashMap<>(fighters));
        sounds = Map.copyOf(sounds);
        if (schema != 1 || fighters.isEmpty() || body.width() <= 0 || body.eyeHeight() >= body.height()
                || body.checkTicks() < 1 || body.observers() <= 0 || body.tracking() < 1
                || lotus.petals() < 2 || lotus.petals() > 30 || lotus.bloomRange() <= 0
                || mist.strips() < 2 || mist.strips() > 30 || mist.width() < mist.startWidth()
                || stars.flightTicks() < 1 || !(sweep.degrees() > 0 && sweep.degrees() <= 360))
            throw new IllegalArgumentException("人形首领体型或轨迹数据无效");
    }

    public Fighter fighter(ResourceLocation id) {
        var result = fighters.get(id.getPath());
        if (result == null) throw new IllegalArgumentException("未知人形首领：" + id);
        return result;
    }

    public void check(BeastDefinition definition) {
        Fighter fighter = fighter(definition.entity());
        if (definition.moves().size() != fighter.arts().size())
            throw new IllegalArgumentException("招式目录与服务器不一致：" + definition.entity());
        for (var move : definition.moves()) {
            Art art = fighter.art(move);
            var variant = move.maneuver();
            if (variant != null && switch (variant.kind()) {
                case STAR_RISE, MIST_RISE -> variant.finishTicks() + art.beats().getLast() >= move.totalTicks();
                case UPPERCUT -> art.steps().isEmpty() || art.beat(0) + variant.ticks() >= move.totalTicks();
                case ELBOW -> art.steps().size() < 2;
                case LOTUS_BACK -> art.beat(2) + variant.ticks() >= move.activeTicks().first();
                default -> false;
            }) throw new IllegalArgumentException("变招与原招时点不符：" + move.id());
            if (!move.animation().equals(art.kind().name().toLowerCase(Locale.ROOT))
                    || art.beat(0) != move.turnLockTick() || art.beats().getLast() >= move.totalTicks()
                    || !sounds.keySet().containsAll(art.cues().values())
                    || art.steps().stream().anyMatch(s -> s.start() < move.turnLockTick() || s.end() >= move.totalTicks())
                    || art.kind() == Kind.STAR_SWORDS && art.beat(3) + stars.flightTicks() > move.activeTicks().last())
                throw new IllegalArgumentException("招式时钟不一致：" + move.id());
        }
    }

    public static HumanBossRules get() { return Holder.VALUE; }

    private static final class Holder {
        static final HumanBossRules VALUE = load();
    }

    private static HumanBossRules load() {
        var input = HumanBossRules.class.getResourceAsStream("/" + FILE);
        if (input == null) throw new IllegalStateException("缺少 " + FILE);
        try (var reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
            var gson = new GsonBuilder().setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES).create();
            return gson.fromJson(BeastJson.parseStrict(FILE, reader), HumanBossRules.class);
        } catch (IOException error) {
            throw new IllegalStateException("读取人形首领招式失败", error);
        }
    }
}
