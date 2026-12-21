package com.example.yuanxian.combat;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;

import java.util.Objects;

public record CombatPreference(CombatMode combatMode, SkillBindings skillBindings, ResourceLocation handArt) {
    /** Registry path of the player attachment that persists this preference (yuanxian namespace). */
    public static final String ATTACHMENT_PATH = "combat_preference";
    public static final Codec<CombatPreference> CODEC = RecordCodecBuilder.create(instance ->
            instance.group(
                    CombatMode.CODEC.fieldOf("combat_mode").forGetter(CombatPreference::combatMode),
                    SkillBindings.CODEC.optionalFieldOf("skill_bindings",SkillBindings.defaults()).forGetter(CombatPreference::skillBindings),
                    ResourceLocation.CODEC.optionalFieldOf("hand_art", SkillBindings.AUTO).forGetter(CombatPreference::handArt))
                    .apply(instance, CombatPreference::new));

    public CombatPreference {
        Objects.requireNonNull(combatMode, "combatMode");
        Objects.requireNonNull(skillBindings, "skillBindings");
        if (handArt == null || handArt.toString().length() > 128) throw new IllegalArgumentException("Invalid hand art");
    }

    public CombatPreference(CombatMode mode, SkillBindings bindings) { this(mode, bindings, SkillBindings.AUTO); }
    public CombatPreference(CombatMode mode){this(mode,SkillBindings.defaults());}

    public static CombatPreference defaultPreference() {
        return new CombatPreference(CombatMode.CULTIVATION);
    }

    public CombatPreference toggled() {
        return new CombatPreference(combatMode.toggled(),skillBindings,handArt);
    }
}
