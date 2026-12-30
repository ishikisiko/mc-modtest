package com.example.yuanxian.aptitude;

import static org.junit.jupiter.api.Assertions.*;
import com.example.yuanxian.cultivation.SpiritualRoot;
import com.example.yuanxian.cultivation.crafting.CraftingAptitudes;
import com.example.yuanxian.cultivation.crafting.CraftingRules;
import com.mojang.serialization.JsonOps;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

class AptitudePointsTest {
    @Test void teachingPriceStepsAndDurationMatchTheLesson() {
        var rules = AptitudeRules.get();
        assertEquals(5, rules.teachingCost(0));
        assertEquals(5, rules.teachingCost(49));
        assertEquals(15, rules.teachingCost(50));
        assertEquals(15, rules.teachingCost(99));
        assertEquals(25, rules.teachingCost(100));
        assertEquals(200, rules.growth("teaching_duration_ticks"));
        assertTrue(rules.teachingCost(Integer.MAX_VALUE) > rules.teachingCost(100));
    }

    @Test void teachingChecksLiveHeadroomInEveryDiscipline() {
        for (String id : AptitudeRules.get().ids()) {
            var full = AptitudeCultivation.Lesson.quote(id, 50, 100, false, 15, 0, false);
            assertEquals(5, full.gain());
            assertEquals("", full.blocked());
            assertEquals(2, AptitudeCultivation.Lesson.quote(id, 50, 52, false, 15, 0, false).gain());
            for (int teacher : new int[]{49, 50}) {
                var capped = AptitudeCultivation.Lesson.quote(id, 50, teacher, true, 0, 0, false);
                assertEquals(0, capped.gain());
                assertFalse(capped.blocked().isEmpty());
            }
        }
    }

    @Test void freeTeachingOnlyWaivesTheFee() {
        var shortfall = AptitudeCultivation.Lesson.quote("sword", 50, 55, false, 9, 0, false);
        assertEquals(15, shortfall.cost());
        assertEquals("还差 6 枚下品灵石。", shortfall.blocked());
        var free = AptitudeCultivation.Lesson.quote("sword", 50, 55, true, 0, 0, false);
        assertEquals(0, free.cost());
        assertEquals("", free.blocked());
        assertFalse(free.refusal(15).isEmpty());
        var paid = AptitudeCultivation.Lesson.quote("sword", 50, 55, false, 15, 0, false);
        assertFalse(paid.refusal(0).isEmpty());
        assertFalse(paid.refusal(5).isEmpty());
        assertEquals("", paid.refusal(15));
        assertFalse(AptitudeCultivation.Lesson.quote("sword", 50, 55, true, 0, 1, false).blocked().isEmpty());
        assertFalse(AptitudeCultivation.Lesson.quote("sword", 50, 55, true, 0, 0, true).blocked().isEmpty());
    }

    @Test void teachingCooldownSurvivesCourseCleanupAndSaving() {
        var course = new AptitudeTraining("teaching", "sword", "master", 199, 200, 5,
                600, "minecraft:overworld", 0, 64, 0, 8, 30);
        var state = AptitudeState.EMPTY.withScores(new AptitudeValues(Map.of("sword", 25)))
                .counter(true, "land/fire", 900).withTraining(Optional.of(course));
        var cancelled = state.withTraining(Optional.empty());
        assertEquals(0, cancelled.teachingDaysLeft(12));
        assertEquals(25, cancelled.scores().get("sword"));
        var finished = state.afterTeaching(12, "sword", 25, 2);
        var encoded = AptitudeState.CODEC.encodeStart(JsonOps.INSTANCE, finished).getOrThrow();
        var saved = AptitudeState.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow();
        assertTrue(saved.training().isEmpty());
        assertEquals(27, saved.scores().get("sword"));
        assertEquals(2, saved.trained("sword", 27));
        assertEquals(7, saved.teachingDaysLeft(12));
        assertEquals(1, saved.teachingDaysLeft(18));
        assertThrows(IllegalArgumentException.class, () -> saved.afterTeaching(18, "wood", 10, 5));
        assertEquals(0, saved.teachingDaysLeft(19));
        var next = saved.afterTeaching(19, "wood", 10, 5);
        assertEquals(5, next.trained("wood", 15));
        assertEquals(saved.scores(), next.scores());
        assertEquals(900L, saved.receipts().get("land/fire").longValue());
    }

    @Test void successfulCraftsUseRecipeRealmAndFinishedQuality() {
        var rules = AptitudeRules.get();
        assertEquals(10, rules.craftPractice("yuanxian:qi_refining", 1));
        assertEquals(10, rules.craftPractice(0, 1));
        assertEquals(18, rules.craftPractice("yuanxian:foundation_establishment", 2));
        assertEquals(26, rules.craftPractice("yuanxian:golden_core", 3));
        assertEquals(39, rules.craftPractice("yuanxian:spirit_transformation", 4));
        for (int realm = 1; realm <= 5; realm++) {
            for (int quality = 2; quality <= 4; quality++) {
                assertTrue(rules.craftPractice(realm, quality) > rules.craftPractice(realm, quality - 1));
            }
        }
        assertThrows(IllegalArgumentException.class, () -> rules.craftPractice(1, 0));
        assertThrows(IllegalArgumentException.class, () -> rules.craftPractice("unknown", 1));
    }

    @Test void spiritGroundOnlyFillsTheRemainingPointsBelowItsLimit() {
        var rules = AptitudeRules.get();
        assertEquals(3, rules.landGain(0));
        assertEquals(3, rules.landGain(97));
        assertEquals(2, rules.landGain(98));
        assertEquals(1, rules.landGain(99));
        assertEquals(0, rules.landGain(100));
        assertEquals(0, rules.landGain(300));
    }

    @Test void elementPointsAreIndependentAndCanExceedOneHundred() {
        var fire=ResourceLocation.parse("yuanxian:fire"); var water=ResourceLocation.parse("yuanxian:water");
        var root=new SpiritualRoot(Map.of(fire,300,water,200));
        assertEquals(200,root.with(fire,315).points().get(water));
        assertEquals(315,root.with(fire,315).points().get(fire));
        assertEquals(root,SpiritualRoot.CODEC.parse(JsonOps.INSTANCE,SpiritualRoot.CODEC.encodeStart(JsonOps.INSTANCE,root).getOrThrow()).getOrThrow());
    }
    @Test void craftingStateAndQualityAcceptAdvancedPoints() {
        var values=new CraftingAptitudes(CraftingAptitudes.CURRENT_VERSION,true,300,250,200);
        assertEquals(4,values.qualityCap(CraftingAptitudes.Profession.ALCHEMY,CraftingRules.get()));
        var next=values.withScore(CraftingAptitudes.Profession.FORGING,400);
        assertEquals(300,next.alchemy()); assertEquals(200,next.talisman()); assertEquals(400,next.forging());
        assertEquals(next,CraftingAptitudes.CODEC.parse(JsonOps.INSTANCE,CraftingAptitudes.CODEC.encodeStart(JsonOps.INSTANCE,next).getOrThrow()).getOrThrow());
    }
    @Test void weaponGenerationUsesStableIndependentDomains() {
        var id=new UUID(10,20); var first=AptitudeValues.generate(42,id,0,false);
        assertEquals(first,AptitudeValues.generate(42,id,0,false));
        assertEquals(java.util.Set.copyOf(AptitudeRules.get().weapons()),first.values().keySet());
        assertNotEquals(first,AptitudeValues.generate(43,id,0,false));
        assertEquals(first.get("spear"),first.with("sword",350).get("spear"));
    }
    @Test void savedGrowthAndTrainingRoundTripTogether() {
        var course=new AptitudeTraining("research","forging","craft",0,1,15,1000,"minecraft:overworld",-7,64,11,-1);
        var state=new AptitudeState(true,new AptitudeValues(Map.of("sword",300,"spear",200,"fist",100)),
                Map.of("sword",19L),Map.of("land/fire",900L),Optional.of(course));
        assertEquals(state,AptitudeState.CODEC.parse(JsonOps.INSTANCE,AptitudeState.CODEC.encodeStart(JsonOps.INSTANCE,state).getOrThrow()).getOrThrow());
        assertEquals(1,course.advance(Integer.MAX_VALUE).progress());
    }
    @Test void invalidValuesAndInvalidTrainingAreRejected() {
        assertThrows(IllegalArgumentException.class,()->new AptitudeValues(Map.of("sword",-1)));
        assertThrows(IllegalArgumentException.class,()->new AptitudeValues(Map.of("unknown",1)));
        assertThrows(IllegalArgumentException.class,()->new AptitudeTraining("research","forging","craft",0,0,15,1000,"minecraft:overworld",0,0,0,-1));
        assertThrows(IllegalArgumentException.class,()->new AptitudeState(false,new AptitudeValues(Map.of("sword",1)),Map.of(),Map.of(),Optional.empty()));
    }
    @Test void damageCurveKeepsGrowingWithoutAnAttributeCap() {
        var r=AptitudeRules.get(); assertEquals(1,r.multiplier(0));
        assertTrue(r.multiplier(300)>r.multiplier(100));
        assertTrue(r.multiplier(1000)>r.multiplier(300));
        assertTrue(r.multiplier(Integer.MAX_VALUE)<1+r.maximumBonus());
        assertThrows(IllegalArgumentException.class,()->r.multiplier(-1));
    }
    @Test void pointAdditionIsSafeAtIntegerStorageBoundary() {
        assertEquals(350,AptitudeRules.add(300,50));
        assertEquals(Integer.MAX_VALUE,AptitudeRules.add(Integer.MAX_VALUE-1,10));
        assertThrows(IllegalArgumentException.class,()->AptitudeRules.add(0,-1));
    }
    @Test void confirmedFateRemainsActiveAfterDevelopingAnotherRoot() {
        var fire = ResourceLocation.parse("yuanxian:fire");
        var water = ResourceLocation.parse("yuanxian:water");
        var fate = new com.example.yuanxian.cultivation.fate.FateDefinition("test.name", "test.description",
                0, 1, "test", true, Map.of(), Optional.of(fire), 90, 1);
        var initial = Optional.of(new SpiritualRoot(Map.of(fire,100)));
        var developed = Optional.of(new SpiritualRoot(Map.of(fire,300,water,200)));
        assertTrue(fate.active(initial));
        assertTrue(fate.active(developed));
        assertFalse(fate.active(Optional.empty()));
    }
}
