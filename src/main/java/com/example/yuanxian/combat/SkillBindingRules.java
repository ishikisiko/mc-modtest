package com.example.yuanxian.combat;

import com.example.yuanxian.combat.art.ArtDefinition;
import com.example.yuanxian.combat.definition.CombatStyles;
import com.example.yuanxian.cultivation.data.TechniqueCategory;
import com.example.yuanxian.cultivation.data.TechniqueDefinition;
import com.example.yuanxian.cultivation.fate.FateState;
import com.example.yuanxian.cultivation.fate.FateDefinition;
import com.example.yuanxian.cultivation.fate.ability.FateAbilityDefinition;
import com.example.yuanxian.cultivation.observation.ObservationRules;
import com.example.yuanxian.stats.RealmKey;
import com.example.yuanxian.equipment.immortal.ArmorSetRules;
import net.minecraft.resources.ResourceLocation;
import java.util.Optional;

/** Shared classification. Only implemented active executors are assignable. */
public final class SkillBindingRules {
    public enum Kind { ART, WAVE, MOVEMENT, GUARD, FATE, UTILITY, ARMOR_SET, NONE }
    private SkillBindingRules(){}
    public static boolean assignable(ResourceLocation id,java.util.Set<ResourceLocation> learned,TechniqueDefinition definition) {
        var kind=kind(id,definition);
        return learned.contains(id) && kind!=Kind.NONE && kind!=Kind.FATE && kind!=Kind.UTILITY && kind!=Kind.ARMOR_SET;
    }
    /** 天命资格与功法学习独立，未知或未确认的天命不能借已学 ID 冒充。 */
    public static boolean assignable(ResourceLocation id,java.util.Set<ResourceLocation> learned,
            TechniqueDefinition definition,FateState fates,java.util.Map<String,FateDefinition> fateDefinitions) {
        return FateAbilityDefinition.find(id).map(ability->ability.granted(fates,fateDefinitions.get(ability.requiredFate().toString())))
                .orElseGet(()->assignable(id,learned,definition));
    }
    public static boolean assignable(ResourceLocation id,java.util.Set<ResourceLocation> learned,
            TechniqueDefinition definition,FateState fates,java.util.Map<String,FateDefinition> fateDefinitions,RealmKey realm) {
        return kind(id,definition)==Kind.UTILITY ? realm!=null && ObservationRules.bundled().unlocked(realm)
                : assignable(id,learned,definition,fates,fateDefinitions);
    }
    public static Kind kind(ResourceLocation id,TechniqueDefinition definition) {
        if(ObservationRules.ID.equals(id))return Kind.UTILITY;
        if(ArmorSetRules.skill(id).isPresent())return Kind.ARMOR_SET;
        if(FateAbilityDefinition.find(id).isPresent())return Kind.FATE;
        if(definition==null)return Kind.NONE;
        if (definition.category() == TechniqueCategory.MOVEMENT) {
            if (definition.effects().flatMap(e -> e.guard()).isPresent()) return Kind.GUARD;
            if (definition.effects().flatMap(e -> e.movement()).isPresent()) return Kind.MOVEMENT;
        }
        if(definition.category()!=TechniqueCategory.ACTIVE)return Kind.NONE;
        var active=definition.effects().flatMap(e->e.active());
        if(active.isEmpty())return Kind.NONE;
        var art=ArtDefinition.find(id);
        if(art.filter(a->active.get().skill().equals(a.id()) && active.get().qiCost()==a.qiCost()
                && definition.school().equals(Optional.of(a.school()))).isPresent())return Kind.ART;
        return CombatStyles.bundled().skill(active.get().skill())
                .filter(s->definition.school().equals(Optional.of(s.school()))).isPresent()?Kind.WAVE:Kind.NONE;
    }
}
