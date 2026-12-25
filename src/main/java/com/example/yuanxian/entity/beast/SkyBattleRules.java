package com.example.yuanxian.entity.beast;

import com.example.yuanxian.stats.MonsterGrowthRules;
import com.example.yuanxian.stats.RealmStats;
import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.world.phys.Vec3;

/** 同一份时序驱动飞行、预警、分段伤害与收招破绽。路径坐标以锁定目标脚下为原点。 */
public record SkyBattleRules(String realm, int stage, double healthScale, double attackScale, double defenseScale,
                             double phaseThreshold, double phaseBonus, double openingDefense, float partHealth,
                             double stoneDefense, double lampAttack, int viewerRange, double maxFlightStep, int experience, Air air,
                             Stones stones, Dragon dragon, List<List<Double>> lamps, List<List<Double>> spine,
                             Map<String, Action> actions) {
    public record Air(double dash, double pursuit, double standoff, int cooldown, int landingTicks) {}
    public record Stones(double ringRadius, double ringScale, double stairScale, double dropScale,
                         double dropHeight, int stairCount, double bladeArc, double tilt, int returnTicks, double coverRadius) {}
    public record Dragon(int eyeLag, double flameTurn, double breathSpeed, int iceLifetime, double spawnRise, double peakBase,
                         double coilRadius, double coilTurns, double coilHeight, List<Integer> coilRise,
                         double ghostRadius) {}
    public record Beat(int warn, int start, int end) {
        public boolean active(double tick) { return tick >= start && tick <= end; }
        public double progress(double tick) { return HumanBossMotion.fraction(start, end, tick); }
    }
    public record Point(int tick, double x, double y, double z) {}
    public record Action(List<Beat> beats, int repeat, List<Integer> opening, List<Point> path) {
        public Action {
            beats = List.copyOf(beats);
            opening = List.copyOf(opening);
            path = List.copyOf(path);
            if (beats.isEmpty() || beats.size() > 9 || repeat < 0 || path.isEmpty()
                    || !opening.isEmpty() && (opening.size() != 2 || opening.getFirst() >= opening.getLast()))
                throw new IllegalArgumentException("首领招式时间轴无效");
            int last = 0;
            for (Point point : path) {
                if (point.tick <= last || !(Math.abs(point.x) <= 128 && Math.abs(point.y) <= 128 && Math.abs(point.z) <= 128))
                    throw new IllegalArgumentException("首领飞行路径无效");
                last = point.tick;
            }
            for (Beat beat : beats) {
                if (!(0 <= beat.warn && beat.warn < beat.start && beat.start <= beat.end && beat.end < last))
                    throw new IllegalArgumentException("首领预警和命中时段无效");
            }
        }

        public boolean open(int tick) {
            return !opening.isEmpty() && opening.getFirst() <= tick && tick <= opening.getLast();
        }

        public Beat first() { return beats.getFirst(); }
    }

    public SkyBattleRules {
        actions = Map.copyOf(actions);
        lamps = lamps.stream().map(List::copyOf).toList();
        spine = spine.stream().map(List::copyOf).toList();
        if (lamps.size() != 8 || spine.size() != 56 || lamps.stream().anyMatch(p -> p.size() != 3)
                || spine.stream().anyMatch(p -> p.size() != 4 || p.get(3) <= 0)
                || !(0 < phaseThreshold && phaseThreshold < 1 && partHealth > 0 && viewerRange > 0 && maxFlightStep > 0
                && openingDefense > 0 && openingDefense <= 1 && lampAttack >= 0 && 8 * lampAttack < 1)
                || !(air.dash > 0 && air.pursuit >= air.dash && air.pursuit <= 64 && air.cooldown > 0)
                || dragon.eyeLag < 1 || dragon.eyeLag > 40)
            throw new IllegalArgumentException("首领数值、身段或身法规格无效");
    }

    public RealmStats.Derived derived(MonsterGrowthRules.Growth growth, double health, double attack) {
        return new RealmStats.Derived(1, health + growth.health() * healthScale,
                attack + growth.attack() * attackScale, growth.defense() * defenseScale);
    }

    public Action action(BeastMoveDefinition move) {
        return Objects.requireNonNull(actions.get(move.animation()), move.animation());
    }

    public static Vec3 vector(List<Double> values) {
        return new Vec3(values.get(0), values.get(1), values.get(2));
    }

    public static SkyBattleRules get() { return Holder.VALUE; }

    private static final class Holder {
        private static final SkyBattleRules VALUE = load();

        private static SkyBattleRules load() {
            try (var input = SkyBattleRules.class.getResourceAsStream("/data/yuanxian/beast/sky_battle.json")) {
                if (input == null) throw new IllegalStateException("缺少化神首领参数");
                return new Gson().fromJson(new InputStreamReader(input, StandardCharsets.UTF_8), SkyBattleRules.class);
            } catch (IOException ex) {
                throw new IllegalStateException("化神首领参数读取失败", ex);
            }
        }
    }
}
