package com.example.yuanxian.combat;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class SkillBindingsTest {
    private static ResourceLocation id(String s){return ResourceLocation.parse("yuanxian:"+s);}
    @Test void oldSaveUsesAutomaticArtsAndEmptyExtraSlots() {
        var old=CombatPreference.CODEC.parse(JsonOps.INSTANCE,JsonParser.parseString("{\"combat_mode\":\"cultivation\"}")).getOrThrow();
        assertEquals(SkillBindings.defaults(),old.skillBindings());
    }
    @Test void loadoutSurvivesCodec() {
        var configured=new CombatPreference(CombatMode.CULTIVATION,SkillBindings.defaults().with(0,id("jianqi_jue")).with(6,id("qinglian_jiange")),id("linghuo_shu"),
                id("liuyun_bu"), id("jingang_zhang"));
        var encoded=CombatPreference.CODEC.encodeStart(JsonOps.INSTANCE,configured).getOrThrow();
        assertEquals(configured,CombatPreference.CODEC.parse(JsonOps.INSTANCE,encoded).getOrThrow());
    }
    @Test void existingSixKeysKeepTheirOrderAndRStartsEmpty() {
        var saved = SkillBindings.defaults().with(5, id("qinglian_jiange"));
        var list = SkillBindings.CODEC.encodeStart(JsonOps.INSTANCE, saved).getOrThrow().getAsJsonArray();
        list.remove(6);
        assertEquals(saved, SkillBindings.CODEC.parse(JsonOps.INSTANCE, list).getOrThrow());
    }
    @Test void movingASkillClearsItsPreviousSlotWithoutMutatingOriginal() {
        var before=SkillBindings.defaults().with(2,id("jianqi_jue"));var after=before.with(4,id("jianqi_jue"));
        assertEquals(id("jianqi_jue"),before.slots().get(2));assertEquals(SkillBindings.EMPTY,after.slots().get(2));
        assertEquals(id("jianqi_jue"),after.slots().get(4));
    }
    @Test void malformedPersistedBindingsCannotGrowOrUseReservedAutoSlots() {
        assertThrows(IllegalArgumentException.class,()->new SkillBindings(List.of()));
        assertThrows(IllegalArgumentException.class,()->SkillBindings.defaults().with(2,SkillBindings.AUTO));
        assertThrows(IllegalArgumentException.class,()->new SkillBindings(Collections.nCopies(SkillBindings.SIZE,id("jianqi_jue"))));
        assertThrows(IllegalArgumentException.class,()->SkillBindings.defaults().with(SkillBindings.SIZE,id("jianqi_jue")));
    }
    @Test void sevenBindingsHaveDistinctHudSlotsBesideNativeActions() {
        assertEquals(List.of(0,1,4,5,6,7,8),java.util.stream.IntStream.range(0,SkillBindings.SIZE).map(SkillBindings::hudIndex).boxed().toList());
    }
    @Test void fateAbilityUsesExistingSlotsAndCodecWithoutChangingAutomaticDefaults() {
        var original=SkillBindings.defaults();
        var bound=original.with(2,id("wood_root"));
        var roundTrip=SkillBindings.CODEC.parse(JsonOps.INSTANCE,
                SkillBindings.CODEC.encodeStart(JsonOps.INSTANCE,bound).getOrThrow()).getOrThrow();
        assertEquals(bound,roundTrip);
        assertEquals(SkillBindings.AUTO,roundTrip.slots().get(0));
        assertEquals(SkillBindings.AUTO,roundTrip.slots().get(1));
        assertEquals(SkillBindings.EMPTY,original.slots().get(2));
        assertEquals(SkillBindings.EMPTY,bound.with(5,id("wood_root")).slots().get(2));
        assertEquals(id("wood_root"),bound.with(5,id("wood_root")).slots().get(5));
    }
}
