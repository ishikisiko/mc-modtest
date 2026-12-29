package com.example.yuanxian.cultivation.fate;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/** 共用动作参数；天命倍率、持续时间和技能消耗分别从天命与技能定义读取。 */
public record MartialRules(int lineBossPoise, double launchSpeed, double launchLift,
        double musterSpacing, double musterDepth, double musterHalfWidth, double musterHalfHeight,
        Form wolf, double sideStep, int clawInterval, Form tiger, double leapHeight,
        Form ape, int apePoise, Form dragon, double stopDistance) {
    public record Form(int ticks, double reach, double damage, int targets) {}

    private static class Holder { private static final MartialRules RULES = load(); }
    public static MartialRules get() { return Holder.RULES; }

    private static MartialRules load() {
        try (var in = MartialRules.class.getResourceAsStream("/data/yuanxian/fates/martial.json")) {
            if (in == null) throw new IllegalStateException("缺少枪拳天命动作配置");
            return parse(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject());
        } catch (java.io.IOException ex) { throw new IllegalStateException(ex); }
    }

    static MartialRules parse(JsonObject root) {
        var wolf = root.getAsJsonObject("wolf");
        var tiger = root.getAsJsonObject("tiger");
        var ape = root.getAsJsonObject("ape");
        var dragon = root.getAsJsonObject("dragon");
        return new MartialRules(count(root, "line_boss_poise", 256), number(root, "launch_speed", 3),
                number(root, "launch_lift", 3), number(root, "muster_spacing", 4), number(root, "muster_depth", 4),
                number(root, "muster_half_width", 2), number(root, "muster_half_height", 2),
                form(wolf), number(wolf, "side_step", 4), count(wolf, "claw_interval", 40),
                form(tiger), number(tiger, "leap_height", 5), form(ape), count(ape, "poise", 256),
                form(dragon), number(dragon, "stop_distance", 4));
    }

    private static Form form(JsonObject row) {
        return new Form(count(row, "ticks", 60), number(row, "reach", 12),
                number(row, "damage", 10), count(row, "targets", 32));
    }

    private static int count(JsonObject row, String key, int max) {
        double v = number(row, key, max);
        if (v != Math.rint(v)) throw new IllegalArgumentException(key);
        return (int) v;
    }

    private static double number(JsonObject row, String key, double max) {
        if (row == null || !row.has(key) || !row.get(key).isJsonPrimitive() || !row.getAsJsonPrimitive(key).isNumber())
            throw new IllegalArgumentException(key);
        double value = row.get(key).getAsDouble();
        if (!(value > 0 && value <= max)) throw new IllegalArgumentException(key);
        return value;
    }
}
