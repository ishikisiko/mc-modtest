package com.example.yuanxian.cultivation.fate;

import com.example.yuanxian.cultivation.SpiritualRoot;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Map;
import java.util.Set;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/** Synced data, never client authority. No gameplay number lives in a trait-id branch. */
public record FateDefinition(String translationKey, String descriptionKey, int tier, int cost,
        String group, boolean enabled, Map<String, Double> effects,
        Optional<ResourceLocation> element, int minimumAptitude, int maximumRoots, Optional<ResourceLocation> derivedSkill,
        boolean npcEligible) {
    public static final Set<String> EFFECTS = Set.of("hearing_range","opening_gift","treasure_range","treasure_chance","treasure_ticks","sect_kinship","wall_fraction","wall_ticks","wall_stun_ticks","wall_cooldown","reflect_chance","reflect_fraction","reflect_cooldown","earth_resistance","dissolve_chance","dissolve_cooldown","water_resistance","harm_immunity","companion_sword","sacred_heart",
            "alchemy_initial_aptitude","forging_initial_aptitude","crafting_mean_shift","crafting_variance_multiplier","school_study", "school_mastery", "herbal_find_chance", "metal_bonus", "wood_bonus", "water_bonus", "earth_bonus",
            "metal_armor_break_fraction", "metal_armor_break_ticks", "water_slow_fraction", "water_slow_ticks", "water_slow_cooldown", "ground_knockback",
            "everlasting", "body_health_bonus", "body_defense_bonus", "healing_bonus", "jingang_adaptation", "phoenix", "health", "speed", "knockback", "fall_reduction",
            "gain", "study", "lifesteal_fraction", "lifesteal_cap_fraction", "fire_bonus", "environment_fire_reduction", "recovery_threshold",
            "recovery_fraction", "recovery_ticks", "recovery_cooldown", "hunter_bonus",
            "hunter_recovery", "hunter_cooldown", "low_threshold", "low_reduction", "low_knockback",
            "damage_bonus", "low_speed", "low_speed_threshold", "power_cap_bonus", "skill_refund_fraction",
            "pill_healing_bonus", "pill_shield_fraction", "pill_shield_ticks", "pill_shield_cooldown",
            "air_dodge", "dodge_speed_bonus", "dodge_speed_ticks",
            "sword_aptitude_points", "spear_aptitude_points", "fist_aptitude_points",
            "metal_aptitude_points", "wood_aptitude_points", "water_aptitude_points", "fire_aptitude_points", "earth_aptitude_points",
            "spear_wound_ticks", "spear_wound_range", "spear_wound_fraction", "spear_wound_cooldown",
            "spear_line_ticks", "spear_line_multiplier", "spear_line_push_range", "spear_line_targets", "spear_line_cooldown",
            "muster_ticks", "muster_volleys", "muster_fraction", "muster_target_hits",
            "fist_launch_range", "fist_crash_targets", "fist_crash_fraction", "fist_boss_fraction", "fist_launch_cooldown",
            "fist_parry_ticks", "fist_parry_limit", "fist_parry_cooldown", "beast_forms",
            "heart_window_ticks", "heart_opening_ticks", "heart_cooldown", "heart_critical_bonus",
            "fire_burn_fraction", "fire_burn_ticks", "fire_burn_interval_ticks", "fire_burst_hits", "fire_burst_multiplier", "fire_burst_cooldown_ticks",
            "sword_stack_bonus", "sword_max_stacks", "sword_timeout_ticks", "bones_threshold", "bones_damage_bonus", "bones_knockback_radius", "bones_knockback_strength");
    public static final Codec<FateDefinition> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("translation_key").forGetter(FateDefinition::translationKey),
            Codec.STRING.fieldOf("description_key").forGetter(FateDefinition::descriptionKey),
            Codec.intRange(0, 5).fieldOf("tier").forGetter(FateDefinition::tier),
            Codec.intRange(1, 6).fieldOf("cost").forGetter(FateDefinition::cost),
            Codec.STRING.fieldOf("group").forGetter(FateDefinition::group),
            Codec.BOOL.optionalFieldOf("enabled", true).forGetter(FateDefinition::enabled),
            Codec.unboundedMap(Codec.STRING, Codec.DOUBLE).fieldOf("effects").forGetter(FateDefinition::effects),
            ResourceLocation.CODEC.optionalFieldOf("element").forGetter(FateDefinition::element),
            Codec.intRange(0, Integer.MAX_VALUE).optionalFieldOf("minimum_aptitude", 0).forGetter(FateDefinition::minimumAptitude),
            Codec.intRange(1, 5).optionalFieldOf("maximum_roots", 5).forGetter(FateDefinition::maximumRoots),
            ResourceLocation.CODEC.optionalFieldOf("derived_skill").forGetter(FateDefinition::derivedSkill),
            Codec.BOOL.optionalFieldOf("npc_eligible",true).forGetter(FateDefinition::npcEligible)
    ).apply(i, FateDefinition::new));
    public FateDefinition(String translationKey, String descriptionKey, int tier, int cost,
            String group, boolean enabled, Map<String, Double> effects,
            Optional<ResourceLocation> element, int minimumAptitude, int maximumRoots) {
        this(translationKey, descriptionKey, tier, cost, group, enabled, effects, element,
                minimumAptitude, maximumRoots, Optional.empty(),true);
    }
    public FateDefinition(String translationKey,String descriptionKey,int tier,int cost,String group,boolean enabled,
            Map<String,Double> effects,Optional<ResourceLocation> element,int minimumAptitude,int maximumRoots,
            Optional<ResourceLocation> derivedSkill){
        this(translationKey,descriptionKey,tier,cost,group,enabled,effects,element,minimumAptitude,maximumRoots,derivedSkill,true);
    }
    public FateDefinition {
        if (translationKey.isBlank() || descriptionKey.isBlank() || group.isBlank()
                || tier < 0 || tier > 5 || cost != tier + 1) throw new IllegalArgumentException("Invalid fate metadata");
        effects = Map.copyOf(effects);
        effects.forEach((k, v) -> {
            if (EFFECTS.contains(k) && k.endsWith(com.example.yuanxian.aptitude.FateAptitudes.SUFFIX)) {
                if (!(v > 0 && v <= Integer.MAX_VALUE && v == Math.rint(v)))
                    throw new IllegalArgumentException("天命资质加点必须为正整数");
                return;
            }
            if(k.equals("alchemy_initial_aptitude")||k.equals("forging_initial_aptitude")){
                if(!Double.isFinite(v)||v<0||v>Integer.MAX_VALUE||v!=Math.rint(v))throw new IllegalArgumentException("Invalid opening aptitude");
                return;
            }
            if(k.equals("crafting_mean_shift")){
                if(!Double.isFinite(v)||Math.abs(v)>10000)throw new IllegalArgumentException("Invalid crafting mean shift");
                return;
            }
            if(k.equals("crafting_variance_multiplier")){
                if(!Double.isFinite(v)||v<=0||v>10000)throw new IllegalArgumentException("Invalid crafting variance multiplier");
                return;
            }
            if (!EFFECTS.contains(k) || !Double.isFinite(v) || v < -0.9 || v > 24000)
                throw new IllegalArgumentException("Invalid fate effect " + k);
            if (k.endsWith("ticks") || k.endsWith("cooldown")) {
                if (v < 1 || v != Math.rint(v)) throw new IllegalArgumentException("Invalid tick count " + k);
            } else if (k.equals("spear_line_multiplier") || k.equals("fist_parry_limit")) {
                if (v <= 0 || v > 10) throw new IllegalArgumentException("Invalid martial multiplier " + k);
            } else if (k.endsWith("_targets") || k.endsWith("_hits") || k.equals("muster_volleys") || k.equals("sword_max_stacks")) {
                if (v < 1 || v > 64 || v != Math.rint(v)) throw new IllegalArgumentException("Invalid stack cap");
            } else if (k.endsWith("_range")) {
                if (v <= 0 || v > 32) throw new IllegalArgumentException("Invalid fate detection range " + k);
            } else if (k.equals("bones_knockback_radius")) {
                if (v <= 0 || v > 16) throw new IllegalArgumentException("Invalid bounded radius " + k);
            } else if (v > 1 || (v < 0 && !k.equals("health"))) {
                throw new IllegalArgumentException("Invalid fraction " + k);
            }
        });
        MartialFate.validate(effects);
        if(effects.containsKey("crafting_mean_shift")!=effects.containsKey("crafting_variance_multiplier"))
            throw new IllegalArgumentException("Crafting quality talent requires both mean and variance parameters");
        if ((effects.containsKey("school_study") || effects.containsKey("school_mastery"))
                && (value(effects,"school_study")<=0 || value(effects,"school_mastery")<=0))
            throw new IllegalArgumentException("流派悟性需要研读和熟练两项加成");
        for (String mechanism : java.util.List.of("jingang_adaptation", "phoenix", "everlasting"))
            if (effects.containsKey(mechanism) && value(effects,mechanism) != 1) throw new IllegalArgumentException("灵体机制必须完整启用");
        if (value(effects,"metal_armor_break_fraction") > 0 && value(effects,"metal_armor_break_ticks") <= 0)
            throw new IllegalArgumentException("亲金缺少削甲时间");
        if (value(effects,"water_slow_fraction") > 0 && (value(effects,"water_slow_ticks") <= 0 || value(effects,"water_slow_cooldown") <= 0))
            throw new IllegalArgumentException("亲水缺少减速时间或冷却");
        if (value(effects,"jingang_adaptation") > 0 && (value(effects,"body_health_bonus") <= 0 || value(effects,"body_defense_bonus") <= 0))
            throw new IllegalArgumentException("金刚灵体缺少独立身体属性");
        if (value(effects,"phoenix") > 0 && (value(effects,"body_health_bonus") <= 0 || value(effects,"healing_bonus") <= 0
                || value(effects,"fire_bonus") <= 0 || value(effects,"environment_fire_reduction") != 1))
            throw new IllegalArgumentException("凤凰灵体缺少完整基础效果");
        if (value(effects, "lifesteal_fraction") > 0 && value(effects, "lifesteal_cap_fraction") <= 0)
            throw new IllegalArgumentException("Missing lifesteal recovery cap");
        if (value(effects, "air_dodge") > 0 && (value(effects, "air_dodge") != 1
                || value(effects, "dodge_speed_bonus") <= 0 || value(effects, "dodge_speed_ticks") <= 0))
            throw new IllegalArgumentException("Incomplete air dodge effect");
        if (value(effects, "heart_critical_bonus") > 0 && (value(effects, "heart_window_ticks") <= 0
                || value(effects, "heart_opening_ticks") <= 0 || value(effects, "heart_cooldown") <= 0
                || derivedSkill.isEmpty())) throw new IllegalArgumentException("Incomplete sword heart effect");
        if (value(effects, "fire_burn_fraction") > 0 && (value(effects, "fire_burn_ticks") <= 0 || value(effects, "fire_burn_interval_ticks") <= 0
                || value(effects, "fire_burst_hits") <= 0 || value(effects, "fire_burst_multiplier") <= 0
                || value(effects, "fire_burst_cooldown_ticks") <= 0))
            throw new IllegalArgumentException("Incomplete fire spirit effect");
        if (value(effects, "sword_stack_bonus") > 0 && (value(effects, "sword_max_stacks") <= 0
                || value(effects, "sword_timeout_ticks") <= 0 || derivedSkill.isEmpty()))
            throw new IllegalArgumentException("Incomplete sword streak effect");
        if (value(effects, "recovery_fraction") > 0 && (value(effects, "recovery_ticks") <= 0
                || value(effects, "recovery_cooldown") <= 0 || value(effects, "recovery_threshold") <= 0))
            throw new IllegalArgumentException("Incomplete recovery effect");
        if (value(effects, "hunter_recovery") > 0 && value(effects, "hunter_cooldown") <= 0)
            throw new IllegalArgumentException("Missing hunter cooldown");
        if (value(effects, "pill_shield_fraction") > 0 && (value(effects, "pill_shield_ticks") <= 0
                || value(effects, "pill_shield_cooldown") <= 0))
            throw new IllegalArgumentException("Incomplete pill shield effect");
        if (value(effects, "bones_threshold") > 0 && (value(effects, "bones_damage_bonus") <= 0
                || value(effects, "bones_knockback_radius") <= 0 || value(effects, "bones_knockback_strength") <= 0))
            throw new IllegalArgumentException("Incomplete tempered bones effect");
    }
    private static double value(Map<String, Double> values, String key) { return values.getOrDefault(key, 0.0); }
    public double effect(String key) { return value(effects, key); }
    /** 玩家觉醒后可任选启用项。出生灵根过滤仅用于 NPC 词条池。 */
    public boolean active(Optional<SpiritualRoot> root) {
        return enabled && root.isPresent();
    }
}
