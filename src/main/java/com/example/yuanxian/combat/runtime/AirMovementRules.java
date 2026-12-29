package com.example.yuanxian.combat.runtime;

import com.example.yuanxian.cultivation.CultivationProfile;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.data.TechniqueCategory;
import com.example.yuanxian.cultivation.growth.TechniqueCombatGrowth;
import com.example.yuanxian.cultivation.growth.TechniqueGrowthRules;
import com.example.yuanxian.cultivation.growth.TechniqueTrainingData;
import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/** 身法数值与功法熟练阶段分开读取。第一册控制踏步，较高两册共用一份飞行余量。 */
public record AirMovementRules(Step step, Wing floatFlight, Wing skyFlight, Flight flight,
                               Dodge dodge, Strike strike, Aim aim) {
    public static final ResourceLocation STEP = ResourceLocation.parse("yuanxian:takong_bu");
    public static final ResourceLocation FLOAT = ResourceLocation.parse("yuanxian:lingxu_bu");
    public static final ResourceLocation SKY = ResourceLocation.parse("yuanxian:yukong_jue");
    private static final List<ResourceLocation> MANUALS = List.of(STEP, FLOAT, SKY);

    public record Step(List<Integer> count, int softLandingStage, int suspendStage,
                       int suspendTicks, double forward, double up, int qi) {
        public Step {
            count = List.copyOf(count);
            if (count.size() != 5 || count.stream().anyMatch(n -> n < 1 || n > 8)
                    || softLandingStage < 0 || softLandingStage > 4 || suspendStage < 0 || suspendStage > 4
                    || suspendTicks < 0 || qi <= 0 || !(forward > 0 && forward <= 3 && up > 0 && up <= 2))
                throw new IllegalArgumentException("踏空步参数无效");
        }
    }

    public record Wing(List<Integer> seconds, List<Double> speed, List<Double> sprint, List<Double> dash,
                       List<Double> pursuit, List<Integer> rebounds, int lastDashStage, double response) {
        public Wing {
            seconds = List.copyOf(seconds);
            speed = List.copyOf(speed);
            sprint = List.copyOf(sprint);
            dash = List.copyOf(dash);
            pursuit = List.copyOf(pursuit);
            rebounds = List.copyOf(rebounds);
            if (List.of(seconds, speed, sprint, dash, pursuit, rebounds).stream().anyMatch(row -> row.size() != 5)
                    || lastDashStage < 0 || lastDashStage > 4 || !(response > 0 && response <= 1))
                throw new IllegalArgumentException("御空成长必须有五阶");
            for (int i = 0; i < 5; i++) {
                if (!(seconds.get(i) > 0 && seconds.get(i) <= 60 && speed.get(i) > 0
                        && sprint.get(i) > speed.get(i) && sprint.get(i) <= 60
                        && dash.get(i) > 0 && dash.get(i) <= 48 && pursuit.get(i) >= 0 && pursuit.get(i) <= 48
                        && rebounds.get(i) >= 0 && rebounds.get(i) <= 8))
                    throw new IllegalArgumentException("御空成长值无效");
            }
        }
    }

    public record Flight(int holdTicks, int doubleTapTicks, int minStartTicks, int qiPerSecond, int sprintQiPerSecond,
                         double vertical, double sprintVertical, double castVertical, double basicSpeed,
                         double castSpeed, double sprintDrain, int landTicks, int recover, int reboundTicks,
                         double reboundLift, int reboundWindow, double descent, double driftSpeed, double driftResponse) {}

    public record Dodge(int costTicks, int farCostTicks, double farThreshold, double longThreshold,
                        double lastDistance, double standoff, double minChase, List<Double> shortGlide,
                        List<Double> longGlide) {
        public Dodge {
            shortGlide = glide(shortGlide);
            longGlide = glide(longGlide);
        }
    }

    public record Strike(int hurtTicks, int knockTicks, double passReach, double passOffset,
                         double passBeyond, double passHeight, List<Double> passGlide, int passRecovery,
                         double passPower, double plungeHeight, double plungeSpeed, int plungeWindup,
                         int plungeRecovery, List<Double> plungeRadius, double plungePower,
                         double plungeSeek, double contact) {
        public Strike {
            passGlide = glide(passGlide);
            plungeRadius = List.copyOf(plungeRadius);
            if (plungeRadius.size() != 3 || plungeRadius.stream().anyMatch(r -> !(r > 0 && r <= 12))
                    || !(passPower > 0 && plungePower > 0 && passReach > 0 && plungeSpeed > 0 && plungeSpeed <= 3))
                throw new IllegalArgumentException("空中普攻参数无效");
        }
    }

    public record Aim(double halfAngle, double landingDepth, double landingSpeed, double spearStop, double palmOffset) {}

    public AirMovementRules {
        if (floatFlight.sprint().getLast() >= skyFlight.sprint().getFirst()
                || floatFlight.speed().getLast() >= skyFlight.speed().getFirst()
                || flight.landTicks() < 1 || flight.recover() < 1 || flight.holdTicks() < 1
                || flight.qiPerSecond() <= 0 || flight.sprintQiPerSecond() < flight.qiPerSecond()
                || !(flight.sprintDrain() >= 1 && flight.castSpeed() > 0 && flight.castSpeed() <= 1)
                || dodge.costTicks() < 1 || dodge.farCostTicks() < dodge.costTicks()
                || !(aim.halfAngle() > 0 && aim.halfAngle() <= 90 && aim.landingDepth() > 0 && aim.landingSpeed() > 0))
            throw new IllegalArgumentException("空中身法参数无效");
    }

    private static List<Double> glide(List<Double> steps) {
        if (steps.isEmpty() || steps.size() > 20 || steps.stream().anyMatch(w -> !(w > 0))
                || Math.abs(steps.stream().mapToDouble(Double::doubleValue).sum() - 1) > 1e-6)
            throw new IllegalArgumentException("滑步各刻的位移比例之和必须为一");
        return List.copyOf(steps);
    }

    private static final class Holder {
        static final AirMovementRules DATA = load();
    }

    public static AirMovementRules get() { return Holder.DATA; }

    private static AirMovementRules load() {
        try (var stream = AirMovementRules.class.getResourceAsStream("/data/yuanxian/combat/air_movement.json")) {
            if (stream == null) throw new IllegalStateException("缺少空中身法配置");
            return new Gson().fromJson(new InputStreamReader(stream, StandardCharsets.UTF_8), AirMovementRules.class);
        } catch (IOException failure) {
            throw new IllegalStateException("无法加载空中身法", failure);
        }
    }

    public static boolean isManual(ResourceLocation id) { return id != null && MANUALS.contains(id); }

    /** body 是淬筋给的刻数：会飞时加在飞行余量上，只会踏空步时加在滞空上。 */
    public record Skill(ResourceLocation book, int stage, int stepStage, int body) {
        public Skill(ResourceLocation book, int stage, int stepStage) { this(book, stage, stepStage, 0); }
        public boolean sky() { return SKY.equals(book); }
        public boolean flies() { return !STEP.equals(book); }
        public Wing wing() { return sky() ? get().skyFlight : get().floatFlight; }
        public int steps() { return get().step.count().get(stepStage); }
        public boolean softLanding() { return stepStage >= get().step.softLandingStage(); }
        public int suspend() { return (stepStage >= get().step.suspendStage() ? get().step.suspendTicks() : 0) + (flies() ? 0 : body); }
        public int capacity() { return flies() ? wing().seconds().get(stage) * 20 + body : 0; }
        public double speed(boolean rush) { return (rush ? wing().sprint() : wing().speed()).get(stage); }
        public double dash() { return wing().dash().get(stage); }
        public double pursuit() { return wing().pursuit().get(stage); }
        public int rebounds() { return flies() ? wing().rebounds().get(stage) : 0; }
        public boolean lastDash() { return flies() && stage >= wing().lastDashStage(); }
        public double radius() { return get().strike.plungeRadius().get(MANUALS.indexOf(book)); }
        public int costBp(boolean step) {
            return TechniqueGrowthRules.UNIT + TechniqueTrainingData.get().stage("dodge_qi_cost", step ? stepStage : stage);
        }
    }

    /** 研读和战斗都核对前一册。高阶秘籍不会把未练满的踏空步直接升到圆满。 */
    public static Skill resolve(ServerPlayer player, CultivationProfile profile) {
        Skill best = null;
        for (var book : MANUALS) {
            if (!profile.learnedTechniques().containsKey(book)) break;
            var def = ModCultivationRegistries.technique(player.registryAccess(), book).orElse(null);
            if (def == null || def.category() != TechniqueCategory.MOVEMENT || !CombatCaster.eligible(player, profile, def)) break;
            int stage = TechniqueCombatGrowth.of(profile, book, def).stage();
            best = new Skill(book, stage, best == null ? stage : best.stepStage(), com.example.yuanxian.tempering.BodyTempering.of(player).airTicks());
        }
        return best;
    }
}
