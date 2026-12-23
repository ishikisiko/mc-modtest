package com.example.yuanxian.drops;

import static org.junit.jupiter.api.Assertions.*;
import com.google.gson.*;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class BeastMaterialRulesTest {
    private static final String CORE="yuanxian:beast_core_earth_foundation_establishment_common";
    static String production()throws Exception{return Files.readString(Path.of("src/main/resources/data/yuanxian/drops/monster_drops.json"));}
    static DropRules.Catalog catalog()throws Exception {
        var c=DropRulesTest.catalog();
        return new DropRules.Catalog(id->c.item().test(id)||BeastMaterialRules.bundled().find(id).isPresent(),
                id->c.entity().test(id)||BeastCoreRules.bundled().species().contains(id),c.region(),c.realmRank(),c.quality(),c.rarity());
    }
    static DropRules.Context context(String entity,DropRules.Scene scene,int realm,boolean player) {
        return new DropRules.Context("yuanxian:"+entity,scene,"donghuang",realm,player,false);
    }
    @Test void catalogueHasEveryEffectiveCombinationAndApprovedPrices() {
        var r=BeastMaterialRules.bundled();assertEquals(120,r.variants().size());
        assertEquals(20,r.variants().stream().filter(v->v.family().equals("beast_hide")).count());
        assertEquals(20,r.variants().stream().filter(v->v.family().equals("beast_bone")).count());
        assertEquals(80,r.variants().stream().filter(v->v.family().equals("beast_core")).count());
        for(String element:r.elements())assertEquals(16,r.variants().stream().filter(v->v.element().equals(element)).count());
        assertTrue(r.find("yuanxian:beast_core_qi_refining_common").isEmpty());
        assertEquals(40,r.find("yuanxian:beast_core_fire_foundation_establishment_common").orElseThrow().price());
        assertEquals(25_600,r.find("yuanxian:beast_core_wood_spirit_transformation_legendary").orElseThrow().price());
        assertEquals("yuanxian:beast_bone_nascent_soul_rare",r.resolve("yuanxian:beast_bone_qi_refining_common","yuanxian:nascent_soul","rare").orElseThrow().id());
        assertTrue(r.resolve(CORE,"yuanxian:qi_refining","common").isEmpty());
        assertEquals("yuanxian:beast_core_fire_golden_core_rare",r.resolve(CORE,"fire","yuanxian:golden_core","rare").orElseThrow().id());
    }
    @Test void sixteenOldCoreIdsBecomeEarthCores() {
        var r=BeastMaterialRules.bundled();assertEquals(16,r.renamed().size());
        assertEquals("yuanxian:beast_core_earth_golden_core_rare",r.renamed().get("yuanxian:beast_core_golden_core_rare"));
        assertEquals("yuanxian:beast_core_earth_golden_core_rare",r.find("yuanxian:beast_core_golden_core_rare").orElseThrow().id());
    }
    @Test void productionKeepsNativeMaterialsSuppressesBeastHabitatStonesAndRespectsTrialShields()throws Exception {
        var r=DropRules.parse(production(),catalog());
        for(var scene:List.of(DropRules.Scene.NORMAL,DropRules.Scene.HABITAT,DropRules.Scene.BATTLE_RUIN)) {
            var result=r.resolve(context("redplate_lizard",scene,16,true));
            assertEquals(DropRules.Mode.INHERIT,result.policy().mode());
            assertEquals(4,result.additions().stream().mapToInt(a->a.drops().size()).sum());
            assertTrue(result.additions().stream().flatMap(a->a.drops().stream()).noneMatch(e->e.item().contains("spirit_stone")));
            assertEquals(result,r.resolve(context("redplate_lizard",scene,16,false)));
        }
        assertTrue(r.resolve(context("demon_wolf",DropRules.Scene.NORMAL,0,true)).additions().stream().flatMap(a->a.drops().stream()).noneMatch(e->e.item().contains("beast_core")));
        assertEquals(1,r.resolve(context("lantern_sporeling",DropRules.Scene.NORMAL,16,true)).additions().size());
        for(var scene:List.of(DropRules.Scene.QUEST_REALM,DropRules.Scene.SECT_TRIAL,DropRules.Scene.APTITUDE_TRIAL))
            assertTrue(DropRules.roll(r.resolve(context("demon_wolf",scene,32,true)),3,new Random(0)).isEmpty());
        assertTrue(r.resolve(context("stele_guardian",DropRules.Scene.NORMAL,32,true)).additions().isEmpty());
    }
    @Test void materialQuantitiesScaleWithLootingAndChanceKeepsItsCaps()throws Exception {
        var rules=DropRules.parse(production(),catalog());
        var wolf=rules.resolve(context("demon_wolf",DropRules.Scene.NORMAL,16,true));
        var entries=wolf.additions().stream().flatMap(a->a.drops().stream()).toList();
        assertEquals(.2,entries.get(1).effectiveChance(0),1e-12);
        assertEquals(.5,entries.get(1).effectiveChance(3),1e-12);
        assertEquals(.5,entries.get(1).effectiveChance(255),1e-12);
        assertEquals(.8,entries.get(2).effectiveChance(3),1e-12);
        assertEquals(.8,entries.get(2).effectiveChance(255),1e-12);

        String hide=entries.getFirst().item(), bone=entries.get(2).item();
        double maximum=Math.nextDown(1d);
        var successfulMaxRolls=new Random(42) {
            private final double[] rolls={maximum,0,maximum,0,maximum};
            private int position;
            @Override public double nextDouble(){return rolls[position++];}
        };
        assertEquals(Map.of(hide,22,bone,11),quantities(DropRules.roll(wolf,10,successfulMaxRolls)));

        var boss=rules.resolve(context("thunder_tiger",DropRules.Scene.NORMAL,16,true));
        assertEquals(Map.of(hide,3,bone,3,CORE,1),quantities(DropRules.roll(boss,0,2,new Random(42))));
        var maxBossRolls=new Random(42) {
            @Override public double nextDouble(){return maximum;}
        };
        assertEquals(Map.of(hide,13,bone,13,CORE,1),quantities(DropRules.roll(boss,10,2,maxBossRolls)));
        assertEquals(Map.of(hide,258,bone,258,CORE,1),quantities(DropRules.roll(boss,255,3,maxBossRolls)));
    }
    @Test void coreChanceFollowsRarityAndLootingButNeverRealm()throws Exception {
        var rules=DropRules.parse(production(),catalog());
        for(int realm:new int[]{16,32,48,64}) {
            var resolved=rules.resolve(context("cliff_ray",DropRules.Scene.NORMAL,realm,true));
            var core=resolved.additions().getFirst().drops().getFirst();
            assertEquals("beast_core",core.factory());
            for(int rarity=0;rarity<4;rarity++) {
                double chance=.2*(rarity+1);
                assertEquals(chance,core.effectiveChance(0,rarity),1e-12);
                assertEquals(Math.min(1,chance+.3),core.effectiveChance(10,rarity),1e-12);
                for(double[] roll:new double[][]{{chance-1e-6,1},{chance+1e-6,0}}) {
                    var fixed=new Random(){@Override public double nextDouble(){return roll[0];}};
                    var rewards=DropRules.roll(resolved,0,rarity,fixed);
                    assertEquals((int)roll[1],rewards.size());
                    for(var reward:rewards) {
                        assertEquals(1,reward.count());
                        assertEquals(BeastMaterialRules.bundled().rarities().get(rarity),reward.materialRarity());
                    }
                }
            }
            assertTrue(DropRules.roll(resolved,3,new Random(){@Override public double nextDouble(){return 0;}}).isEmpty(),
                    "体内没有妖丹或已由兽潮发放时不掉落");
        }
        assertTrue(rules.resolve(context("cliff_ray",DropRules.Scene.NORMAL,0,true)).additions().isEmpty());
    }
    @Test void birthRarityUsesItsOwnWeightsAndBossesStartAtRare() {
        var cores=BeastCoreRules.bundled();
        int[] draws={0,7999,8000,9599,9600,9949,9950,9999},expected={0,0,1,1,2,2,3,3};
        for(int i=0;i<draws.length;i++) {
            int draw=draws[i];
            assertEquals(expected[i],cores.birthRarity("yuanxian:demon_wolf",new Random(){@Override public int nextInt(int bound){assertEquals(10_000,bound);return draw;}}));
        }
        for(int seed=0;seed<200;seed++)assertTrue(cores.birthRarity("yuanxian:stele_ape",new Random(seed))>=2);
        assertEquals("wood",cores.element("yuanxian:thunder_tiger").orElseThrow());
        assertEquals("metal",cores.element("yuanxian:demon_wolf").orElseThrow());
        assertTrue(cores.element("minecraft:zombie").isEmpty());
    }
    private static Map<String,Integer> quantities(List<DropRules.Reward> rewards) {
        Map<String,Integer> totals=new HashMap<>();
        for(var reward:rewards)totals.merge(reward.item(),reward.count(),Integer::sum);
        return totals;
    }
    @Test void everyBossUnitDrawsItsOwnRarityAtExactWeightBoundaries()throws Exception {
        var rules=DropRules.parse(production(),catalog());
        var entry=rules.resolve(context("thunder_tiger",DropRules.Scene.NORMAL,16,true)).additions().getFirst().drops().getFirst();
        var resolution=new DropRules.Resolution("test",new DropRules.Policy(DropRules.Mode.APPEND,List.of(entry)),List.of());
        var random=new Random(){int n;final int[] draws={0,5000,9900};@Override public int nextInt(int bound){return bound==1?0:draws[n++];}};
        var result=DropRules.roll(resolution,0,random);
        assertEquals(List.of("common","uncommon","legendary"),result.stream().map(DropRules.Reward::materialRarity).toList());
        assertEquals(List.of(1,1,1),result.stream().map(DropRules.Reward::count).toList());
    }
    @Test void invalidMaterialFactoriesWeightsAndChanceLootingCannotActivate()throws Exception {
        var original=JsonParser.parseString(production()).getAsJsonObject();
        for(String weights:List.of("[0,0,0,0]","[1,2,3]","[1,2,3,-1]","[1,2,3,0.5]","[1,2,3,true]")) {
            var j=original.deepCopy();j.getAsJsonArray("additions").get(1).getAsJsonObject().getAsJsonArray("drops").get(0).getAsJsonObject().add("rarity_weights",JsonParser.parseString(weights));
            assertThrows(IllegalArgumentException.class,()->DropRules.parse(j.toString(),catalog()));
        }
        var j=original.deepCopy();var entry=j.getAsJsonArray("additions").get(1).getAsJsonObject().getAsJsonArray("drops").get(0).getAsJsonObject();
        for(var change:List.of(Map.entry("max",(Number)2),Map.entry("chance_per_rarity",(Number)1.5))) {
            var bad=original.deepCopy();
            for(var rule:bad.getAsJsonArray("additions"))if(rule.getAsJsonObject().get("id").getAsString().equals("beast_cores"))
                rule.getAsJsonObject().getAsJsonArray("drops").get(0).getAsJsonObject().addProperty(change.getKey(),change.getValue());
            assertThrows(IllegalArgumentException.class,()->DropRules.parse(bad.toString(),catalog()));
        }
        entry.addProperty("item","minecraft:diamond");assertThrows(IllegalArgumentException.class,()->DropRules.parse(j.toString(),catalog()));
    }
}
