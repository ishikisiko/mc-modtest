package com.example.yuanxian.entity.beast;

import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** 普通招式走 BeastDefinition；分身分工、法相时钟和同招内的判定参数单独保存在这里。 */
public record FoxRules(double scale, double pursuit, double clawSpread, double clawSpeed,
                       int grabLift, int grabSlam, double gripHeight, int orbitTicks, int orbFlight,
                       double orbInterval, int burnSeconds, int pulseInterval, double breathSpread,
                       double lotusHeight, double gazeHalfAngle, double pullSpeed, Mirage mirage, Avatar avatar) {
    public static final int TAILS = 9;

    public record Mirage(List<Double> air, List<Double> flank, int breath, int orbs, int launch,
                         double interval, int dash, int pounce, int jab, int fade) {
        public Mirage {
            air = List.copyOf(air);
            flank = List.copyOf(flank);
            if (air.size() != 3 || flank.size() != 3 || interval <= 0 || orbs >= launch || breath >= pounce
                    || dash >= pounce || pounce >= jab || jab >= fade) throw new IllegalArgumentException("幻身时间轴无效");
        }
    }

    public record Art(int length, int start, int end, double radius, double damage, BeastMoveDefinition.Knockback push) {
        public Art {
            if (length < 2 || start < 1 || start > end || radius <= 0 || damage <= 0 || push == null)
                throw new IllegalArgumentException("法相招式参数无效");
        }
    }

    public record Avatar(double threshold, int lifetime, int open, int fade, double relay,
                         List<Double> scale, List<Double> offset, Art palm, Art skyTails, Art ray) {
        public Avatar {
            scale = List.copyOf(scale);
            offset = List.copyOf(offset);
            if (!(threshold > 0 && threshold < 1 && relay > 0 && relay <= 1)
                    || scale.size() != 3 || offset.size() != 3 || open <= 0 || fade <= 0
                    || lifetime < open + fade + palm.length + skyTails.length + ray.length)
                throw new IllegalArgumentException("法相时长或比例无效");
        }

        public Art art(String clip) {
            return switch (clip) {
                case "palm" -> palm;
                case "skyTails" -> skyTails;
                case "ray" -> ray;
                default -> throw new IllegalArgumentException("未知法相招式：" + clip);
            };
        }
    }

    public FoxRules {
        if (!(scale > 0 && pursuit > 0 && clawSpread > 0 && clawSpeed > 0 && gripHeight > 0
                && grabLift < grabSlam && orbFlight > 0 && orbitTicks > 0 && orbInterval > 0
                && pulseInterval > 0 && burnSeconds > 0 && breathSpread > 0 && lotusHeight > 0
                && gazeHalfAngle > 0 && gazeHalfAngle < Math.PI / 2 && pullSpeed > 0))
            throw new IllegalArgumentException("九尾妖狐参数无效");
    }

    public static FoxRules get() { return Holder.VALUE; }

    private static final class Holder {
        private static final FoxRules VALUE = load();

        private static FoxRules load() {
            try (var stream = FoxRules.class.getResourceAsStream("/data/yuanxian/beast/nine_tailed_fox/arts.json")) {
                if (stream == null) throw new IllegalStateException("缺少九尾妖狐参数");
                return new Gson().fromJson(new InputStreamReader(stream, StandardCharsets.UTF_8), FoxRules.class);
            } catch (IOException e) {
                throw new IllegalStateException("无法读取九尾妖狐招式", e);
            }
        }
    }
}
