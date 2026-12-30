package com.example.yuanxian.combat;
import com.example.yuanxian.cultivation.data.*;
import com.example.yuanxian.cultivation.fate.FateState;
import com.example.yuanxian.cultivation.fate.FateDefinition;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class SkillBindingRulesTest {
    @Test void observationDoesNotOccupyOrAcceptSkillBindings() {
        var observation = com.example.yuanxian.cultivation.observation.ObservationRules.ID;
        assertEquals(SkillBindingRules.Kind.NONE, SkillBindingRules.kind(observation, null));
        assertFalse(SkillBindingRules.assignable(observation, Set.of(observation), null, FateState.empty(), Map.of()));
        var slots = SkillBindings.defaults().with(3, id("jianqi_jue")).with(0, observation);
        var preference = new CombatPreference(CombatMode.CULTIVATION, slots, observation);
        assertEquals(slots.with(0, SkillBindings.EMPTY), preference.skillBindings());
        assertEquals(SkillBindings.EMPTY, preference.handArt());
    }
    private static ResourceLocation id(String s){return ResourceLocation.parse("yuanxian:"+s);}
    private static TechniqueDefinition wave(String skill,String school){
        return new TechniqueDefinition("test",TechniqueCategory.ACTIVE,1,List.of(),TechniqueRequirements.none(),
                Optional.of(id(school)),Optional.empty(),Optional.of(new TechniqueEffects(Optional.empty(),
                Optional.of(new TechniqueEffects.Active(id(skill),8,1)),Optional.empty(),Optional.empty())));
    }
    @Test void requiresLearnedImplementedSkillAndMatchingDefinition() {
        var id=id("jianqi_jue");var definition=wave("jianqi_jue","sword");
        assertFalse(SkillBindingRules.assignable(id,Set.of(),definition));
        assertFalse(SkillBindingRules.assignable(id,Set.of(id),null));
        assertFalse(SkillBindingRules.assignable(id,Set.of(id),wave("missing","sword")));
        assertFalse(SkillBindingRules.assignable(id,Set.of(id),wave("jianqi_jue","spear")));
        assertTrue(SkillBindingRules.assignable(id,Set.of(id),definition));
    }
    @Test void confirmedFateGrantsActiveBindingWithoutInventingLearnedTechnique() {
        var ability=id("wood_root");
        var selected=List.of("yuanxian:wood_spirit_body","yuanxian:robust","yuanxian:bright");
        var fates=FateState.empty().confirm(selected);
        var enabled=new FateDefinition("天命名称","天命描述",0,1,"体质",true,Map.of(),Optional.empty(),0,5);
        var disabled=new FateDefinition("天命名称","天命描述",0,1,"体质",false,Map.of(),Optional.empty(),0,5);
        var definitions=Map.of("yuanxian:wood_spirit_body",enabled);
        assertEquals(SkillBindingRules.Kind.FATE,SkillBindingRules.kind(ability,null));
        assertTrue(SkillBindingRules.assignable(ability,Set.of(),null,fates,definitions));
        assertFalse(SkillBindingRules.assignable(ability,Set.of(ability),null));
        assertFalse(SkillBindingRules.assignable(ability,Set.of(ability),null,FateState.empty(),definitions));
        assertFalse(SkillBindingRules.assignable(ability,Set.of(),null,fates.resetChoices(),definitions));
        assertFalse(SkillBindingRules.assignable(id("metal_spirit_body"),Set.of(),null,fates,definitions));
        assertFalse(SkillBindingRules.assignable(ability,Set.of(ability),null,fates,Map.of()));
        assertFalse(SkillBindingRules.assignable(ability,Set.of(ability),null,fates,
                Map.of("yuanxian:wood_spirit_body",disabled)));
    }
}
