package com.example.yuanxian.combat;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;

import java.util.Objects;

public record CombatPreference(CombatMode combatMode, SkillBindings skillBindings, ResourceLocation handArt,
                               ResourceLocation dodge, ResourceLocation guard, ResourceLocation basicForm) {
    /** Registry path of the player attachment that persists this preference (yuanxian namespace). */
    public static final String ATTACHMENT_PATH = "combat_preference";
    public static final Codec<CombatPreference> CODEC = RecordCodecBuilder.create(instance ->
            instance.group(
                    CombatMode.CODEC.fieldOf("combat_mode").forGetter(CombatPreference::combatMode),
                    SkillBindings.CODEC.optionalFieldOf("skill_bindings",SkillBindings.defaults()).forGetter(CombatPreference::skillBindings),
                    ResourceLocation.CODEC.optionalFieldOf("hand_art", SkillBindings.AUTO).forGetter(CombatPreference::handArt),
                    ResourceLocation.CODEC.optionalFieldOf("dodge", SkillBindings.AUTO).forGetter(CombatPreference::dodge),
                    ResourceLocation.CODEC.optionalFieldOf("guard", SkillBindings.AUTO).forGetter(CombatPreference::guard),
                    ResourceLocation.CODEC.optionalFieldOf("basic_form", SkillBindings.AUTO).forGetter(CombatPreference::basicForm))
                    .apply(instance, CombatPreference::new));

    public CombatPreference {
        Objects.requireNonNull(combatMode, "combatMode");
        Objects.requireNonNull(skillBindings, "skillBindings");
        Objects.requireNonNull(basicForm, "basicForm");
        // 观察改为潜行触发，释放原先分配给它的槽位。
        var observation = com.example.yuanxian.cultivation.observation.ObservationRules.ID;
        int slot = skillBindings.slots().indexOf(observation);
        if (slot >= 0) skillBindings = skillBindings.with(slot, SkillBindings.EMPTY);
        if (observation.equals(handArt)) handArt = SkillBindings.EMPTY;
        if (handArt == null || handArt.toString().length() > 128) throw new IllegalArgumentException("Invalid hand art");
        if (dodge == null || guard == null || dodge.toString().length() > 128 || guard.toString().length() > 128)
            throw new IllegalArgumentException("Invalid defense selection");
    }

    public CombatPreference(CombatMode mode, SkillBindings bindings, ResourceLocation handArt,
                            ResourceLocation dodge, ResourceLocation guard) {
        this(mode, bindings, handArt, dodge, guard, SkillBindings.AUTO);
    }

    public CombatPreference(CombatMode mode, SkillBindings bindings, ResourceLocation handArt) {
        this(mode, bindings, handArt, SkillBindings.AUTO, SkillBindings.AUTO);
    }
    public CombatPreference(CombatMode mode, SkillBindings bindings) { this(mode, bindings, SkillBindings.AUTO); }
    public CombatPreference(CombatMode mode){this(mode,SkillBindings.defaults());}

    public static CombatPreference defaultPreference() {
        return new CombatPreference(CombatMode.CULTIVATION);
    }

    public CombatPreference toggled() {
        return new CombatPreference(combatMode.toggled(),skillBindings,handArt,dodge,guard,basicForm);
    }
}
