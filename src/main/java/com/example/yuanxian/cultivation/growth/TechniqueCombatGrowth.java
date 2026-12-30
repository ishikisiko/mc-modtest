package com.example.yuanxian.cultivation.growth;

import com.example.yuanxian.combat.definition.StepDefinition;
import com.example.yuanxian.combat.runtime.CombatCaster;
import com.example.yuanxian.cultivation.CultivationProfile;
import com.example.yuanxian.cultivation.TechniqueProgress;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.data.TechniqueDefinition;
import com.example.yuanxian.cultivation.data.TechniqueEffects;
import com.example.yuanxian.cultivation.growth.TechniqueGrowthRules.Effect;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

public record TechniqueCombatGrowth(int stage, int steps, int damageBp, int costBp) {
    private static final int UNIT = TechniqueGrowthRules.UNIT;
    private static final TechniqueCombatGrowth NONE = new TechniqueCombatGrowth(0, 0, UNIT, UNIT);

    public static TechniqueCombatGrowth of(LivingEntity caster, ResourceLocation id) {
        var actual = ModCultivationRegistries.technique(caster.registryAccess(), id).orElse(null);
        return of(CombatCaster.profile(caster), id, actual);
    }

    public static TechniqueCombatGrowth of(CultivationProfile profile, ResourceLocation id, TechniqueDefinition actual) {
        return fromProgress(profile.learnedTechniques().get(id), id, actual);
    }

    public static TechniqueCombatGrowth fromProgress(TechniqueProgress progress, ResourceLocation id, TechniqueDefinition actual) {
        var spec = TechniqueGrowth.definition(TechniqueGrowthRules.bundled(), id, ignored -> actual).orElse(null);
        if (spec == null || progress == null) return NONE;
        return new TechniqueCombatGrowth(spec.stage(progress.masteryPoints()), progress.refinedRealmSteps(),
                UNIT + TechniqueGrowth.bonus(spec, progress, Effect.DAMAGE), UNIT + TechniqueGrowth.bonus(spec, progress, Effect.QI_COST));
    }

    private static TechniqueTrainingData data() { return TechniqueTrainingData.get(); }
    private double stages(String effect) { return 1 + data().stage(effect, stage) / (double) UNIT; }
    private double refinement(String effect) { return 1 + data().refinement(effect) * steps / (double) UNIT; }
    private double bounded(String effect) {
        return 1 + Math.min(data().refinement(effect + "_cap"), data().refinement(effect) * steps) / (double) UNIT;
    }
    public boolean mastered() { return stage == 4; }
    public double guardCost() { return stages("dodge_qi_cost"); }
    public double guardCap(double original) { return original * stages("guard_cap") * refinement("guard_cap"); }
    public double damage() { return damageBp / (double) UNIT * refinement("damage"); }
    public int costMultiplier() { return (int) ((long) costBp * (UNIT + data().refinement("qi_cost") * steps) / UNIT); }
    public int cooldown(int original) { return (int) TechniqueGrowth.cost(original, UNIT + data().stage("cooldown", stage)); }
    public double reach(double original) { return original * stages("reach") * bounded("reach"); }
    public double length(double original) { return original * stages("reach") * bounded("reach"); }
    public double width(double original) { return original * stages("width") * bounded("width"); }
    public double radius(double original) { return original * stages("radius") * bounded("width"); }
    public double angle(double original) { return original >= 150 ? original : Math.min(150, original + data().stage("arc", stage)); }
    public int targets(int original) {
        return original <= 1 ? original : original + data().stage("targets", stage) + steps / data().refinement("target_interval");
    }
    public double step(double original) {
        return original <= 0 ? original : original + stepExtra("step_quarters");
    }
    public int recovery(int original) { return Math.max(0, original + data().stage("recovery_ticks", stage)); }
    private double stepExtra(String effect) {
        return Math.min(data().refinement("step_cap_quarters"),
                data().stage(effect, stage) + data().refinement("step_quarters") * steps) / 4.0;
    }

    public com.example.yuanxian.combat.art.RealmArtTimeline.Footprint footprint(
            com.example.yuanxian.combat.art.RealmArtTimeline.Footprint part) {
        double first = switch (part.form()) {
            case LINE, FAN -> reach(part.a());
            case DISC, RING -> radius(part.a());
        };
        double second = switch (part.form()) {
            case LINE -> width(part.b());
            case FAN -> angle(part.b());
            case RING -> part.b() * (part.a() == 0 ? 1 : first / part.a());
            case DISC -> part.b();
        };
        return new com.example.yuanxian.combat.art.RealmArtTimeline.Footprint(part.form(), part.x(), part.z(), first, second, part.turn());
    }

    public com.example.yuanxian.combat.art.ArtDefinition.Phase phase(
            com.example.yuanxian.combat.art.ArtDefinition.Phase phase) {
        boolean ring = phase.shape().equals("ring");
        // 单段突进受步法上限约束。绝技时间轴的多帧总路程仍按 step() 成长。
        double distance = Math.min(StepDefinition.MAXIMUM_STEP_DISTANCE, step(phase.stepDistance()));
        return new com.example.yuanxian.combat.art.ArtDefinition.Phase(phase.moveId(), phase.shape(),
                ring ? radius(phase.reach()) : reach(phase.reach()), phase.shape().equals("fan") ? angle(phase.arc()) : phase.arc(),
                phase.shape().equals("line") ? width(phase.width()) : phase.width(), phase.height(), phase.halfHeight(),
                phase.damage(), targets(phase.targets()), distance, phase.reaction(), phase.fx());
    }

    public com.example.yuanxian.combat.definition.CombatSkillDefinition wave(
            com.example.yuanxian.combat.definition.CombatSkillDefinition skill, ResourceLocation id) {
        if (stage == 0 && steps == 0) return skill;
        var route = TechniqueVariantData.route(id).filter(r -> mastered() && r.form().equals("projectile")).orElse(null);
        var variant = route == null ? null : TechniqueVariantData.rule(route);
        double halfWidth = width(skill.halfWidth());
        double speed = skill.speed();
        int count = targets(skill.maximumTargets());
        if (variant != null) {
            halfWidth += Math.min(halfWidth * variant.get("width_bonus"), variant.get("width_cap") * .5);
            speed *= 1 + variant.get("speed_bonus");
            if (!route.family().equals("fist") && count > 1) count++;
        }
        return new com.example.yuanxian.combat.definition.CombatSkillDefinition(skill.id(), skill.school(), skill.chargeTicks(),
                skill.releaseTicks(), skill.recoveryTicks(), Math.min(16, speed),
                Math.min(96 / skill.chargeScale(), Math.min(64, reach(skill.range()))), Math.min(8, halfWidth), skill.halfHeight(),
                Math.min(64, count), skill.damageMultiplier(), skill.chargeScale(), skill.movementMultiplier(), skill.launchHeight(),
                skill.feedbackMove(), skill.reactionMove(), skill.chargePoseTicks());
    }

    public TechniqueEffects.Movement dodge(TechniqueEffects.Movement base) {
        return new TechniqueEffects.Movement(base.dashDistance() + stepExtra("dodge_step_quarters"),
                base.invulnerableTicks(),
                (int) TechniqueGrowth.cost(base.qiCost(), UNIT + data().stage("dodge_qi_cost", stage)),
                (int) TechniqueGrowth.cost(base.cooldownTicks(), UNIT + data().stage("dodge_cooldown", stage)));
    }
}
