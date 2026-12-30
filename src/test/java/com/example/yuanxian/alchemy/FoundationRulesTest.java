package com.example.yuanxian.alchemy;

import com.example.yuanxian.alchemy.array.AlchemyArrayRules.Tier;
import com.example.yuanxian.cultivation.crafting.CraftingQualityRules;
import com.example.yuanxian.cultivation.CultivationProfile;
import com.example.yuanxian.cultivation.qi.OpenMeridians;
import com.google.gson.*;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FoundationRulesTest {
    private static CultivationProfile established(){return CultivationProfile.DEFAULT.withRealmAndStage(ResourceLocation.parse("yuanxian:foundation_establishment"),ResourceLocation.parse("yuanxian:foundation_early"));}
    @Test void exhaustivelyChecksAllOneHundredOutcomesAndBoundaries(){
        var r=FoundationRules.get();int[] expected={40,75,92};
        for(int q=1;q<=3;q++){int n=0;for(int draw=0;draw<100;draw++)if(r.succeeds(q,draw))n++;assertEquals(expected[q-1],n);assertTrue(r.succeeds(q,expected[q-1]-1));assertFalse(r.succeeds(q,expected[q-1]));}
        assertThrows(IllegalArgumentException.class,()->r.succeeds(4,0));assertThrows(IllegalArgumentException.class,()->r.succeeds(1,100));
        assertEquals(475,r.failedStability(950));assertEquals(475,r.failedStability(951));
    }
    @Test void repairIsMonotonicAndWorksAfterGoldenCore(){
        var r=FoundationRules.get();var low=established().withFoundationQuality(1);
        assertFalse(r.canRepair(low,1));assertTrue(r.canRepair(low,2));assertTrue(r.canRepair(low,3));assertTrue(r.canRepair(low,4));assertEquals(3,r.pillFoundationQuality(4));
        var high=low.withFoundationQuality(3);assertFalse(r.canRepair(high,2));assertFalse(r.canRepair(high,3));assertFalse(r.canRepair(high,4));
        var golden=low.withRealmAndStage(ResourceLocation.parse("yuanxian:golden_core"),ResourceLocation.parse("yuanxian:golden_early"));assertTrue(r.canRepair(golden,3));
        assertFalse(r.canRepair(CultivationProfile.DEFAULT,3));
        var table=com.example.yuanxian.stats.CultivationStatsRules.bundled();
        assertEquals(8,table.foundationBonus(3).health()-table.foundationBonus(1).health());
        assertEquals(40,table.foundationBonus(3).power()-table.foundationBonus(1).power());
        assertFalse(r.canRepair(low.withFoundationQuality(4),3));
    }
    @Test void savedRootAndGoldenQualitySurviveEveryCopy(){
        var p=established().withFoundationQuality(3).withCultivationProgress(500).withStability(200).withCurrentSpiritualPower(50).withGoldenCoreQuality(2);
        var json=CultivationProfile.CODEC.encodeStart(JsonOps.INSTANCE,p).getOrThrow();
        assertEquals(p,CultivationProfile.CODEC.parse(JsonOps.INSTANCE,json).getOrThrow());
        assertEquals(2,p.withFoundationQuality(2).withStability(1).withLearnedTechniques(p.learnedTechniques()).goldenCoreQuality());
        assertEquals(3,p.withLifespanConsumedTicks(40).withMeditationQiReserve(12).withSpiritualAffinity(30).withLearnedTechniques(p.learnedTechniques()).withActiveCoreTechnique(p.activeCoreTechnique()).foundationQuality());
        JsonObject legacy=json.deepCopy().getAsJsonObject();legacy.remove("foundation_quality");
        assertEquals(0,CultivationProfile.CODEC.parse(JsonOps.INSTANCE,legacy).getOrThrow().foundationQuality());
        legacy.addProperty("foundation_quality",5);assertTrue(CultivationProfile.CODEC.parse(JsonOps.INSTANCE,legacy).error().isPresent());
        assertThrows(IllegalArgumentException.class,()->p.withFoundationQuality(-1));
    }
    @Test void randomBatchesPreserveRecipeIdentityDifficultyAndAptitudeRequirement() {
        var r=AlchemyRules.get().recipe("zhuji_high").orElseThrow();var id=java.util.UUID.randomUUID();
        var modifier = CraftingQualityRules.Modifier.NORMAL;
        var perfect=AlchemyBatch.create(id,r,170,modifier,Tier.BRONZE,()->10);assertEquals(4,perfect.bestQuality());assertTrue(r.acceptsBatch(perfect));
        var lower=AlchemyBatch.create(id,r,170,modifier,Tier.BRONZE,()->0);assertEquals(1,lower.bestQuality());assertTrue(r.acceptsBatch(lower));
        assertFalse(r.acceptsBatch(AlchemyBatch.create(id,r,169,modifier,Tier.BRONZE,()->10)));
        assertFalse(AlchemyRules.get().recipe("zhuji_middle").orElseThrow().acceptsBatch(perfect));
        assertEquals(perfect,AlchemyBatch.read(perfect.save()).orElseThrow());
    }
    @Test void singleFurnaceVariantsCapTheResultEvenAtHighAptitude() {
        var rules = AlchemyRules.get();
        for (String kind : new String[]{"zhuji_low", "zhuji_middle"}) {
            var recipe = rules.recipe(kind).orElseThrow();
            var batch = AlchemyBatch.create(java.util.UUID.randomUUID(), recipe, 500, () -> 1);
            assertEquals(kind.equals("zhuji_low") ? 1 : 2, batch.bestQuality());
            assertEquals(batch, AlchemyBatch.read(batch.save()).orElseThrow());
            assertTrue(recipe.acceptsBatch(batch));
            var tag = batch.save();
            tag.putInt("QualityCap", 4);
            assertTrue(AlchemyBatch.read(tag).isEmpty());
        }
    }
    @Test void moreExpensiveFoundationVariantsUseLowerDifficultyWithoutFixedQuality() {
        var r=AlchemyRules.get();
        String[] ids={"zhuji_low","zhuji_middle","zhuji_high","buji_middle","buji_high"};
        int[] scores={90,150,170,160,185},difficulties={3,2,1,2,1};
        for(int i=0;i<ids.length;i++){var recipe=r.recipe(ids[i]).orElseThrow();assertEquals(scores[i],recipe.requiredAptitude());assertEquals(difficulties[i],recipe.difficulty());assertFalse(recipe.eligible(scores[i]-1));assertTrue(recipe.eligible(scores[i]));assertEquals(3,recipe.ingredients().size());assertEquals(1,recipe.outputCount());}
        assertEquals(r.recipe("zhuji_low").orElseThrow().ingredients(),r.recipe("zhuji_middle").orElseThrow().ingredients());
        assertNotEquals(r.recipe("zhuji_middle").orElseThrow().ingredients().getFirst(),r.recipe("zhuji_high").orElseThrow().ingredients().getFirst());
        assertTrue(r.recipe("buji_high").orElseThrow().count(0)>r.recipe("zhuji_high").orElseThrow().count(0));
        var quality=com.example.yuanxian.cultivation.crafting.CraftingQualityRules.get();
        assertTrue(quality.probabilities(200,"yuanxian:foundation_establishment",1).get(4)>quality.probabilities(200,"yuanxian:foundation_establishment",3).get(4));
    }

}
