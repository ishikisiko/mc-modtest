package com.example.yuanxian.exploration.treasure;

import com.example.yuanxian.cultivation.data.TechniqueDefinition;
import com.example.yuanxian.spiritstone.SpiritStoneDenominations;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.InputStreamReader;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.RandomSource;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TreasureRewardsTest {
    private static final TreasureRules RULES = TreasureRules.INSTANCE;
    @Test void alchemyRoomProvidesTheFirstMissingRegionalFormulaAndAlchemyBooks() {
        var random = RandomSource.create(74L);
        var province = RULES.province("donghuang");
        var room = RULES.progression().get("tomb/alchemy");
        assertEquals(100, room.formulaPercent());
        assertEquals("zhuji_low", TreasureRewards.formula(province, true, id -> false, random));
        assertEquals("zhuji_middle", TreasureRewards.formula(province, true, "zhuji_low"::equals, random));
        assertEquals(new TreasureRewards.Training("book", "alchemy", 1, 3),
                TreasureRewards.training(province, room, random));
        for (var region : RULES.provinces().values()) {
            var notes = TreasureRewards.training(region, RULES.progression().get("tomb/library"), random);
            assertEquals("research", notes.kind());
            assertEquals(region.aptitudeTier(), notes.tier());
            assertTrue(region.formulas().contains(TreasureRewards.formula(region, false, id -> true, random)));
        }
    }

    @Test void personalChestPoolsDistinguishLandmarksTombsAndMartialSites() {
        var random = RandomSource.create(91L);
        for (var tier : RULES.tiers().keySet()) {
            var landmark = RULES.progression().get("landmark/" + tier);
            assertEquals(0, landmark.formulaPercent());
            assertFalse(landmark.training().contains("research"));
            assertEquals(List.of("weapon", "fruit"), RULES.progression().get("martial/" + tier).training());
            assertEquals(List.of("craft", "research"), RULES.progression().get("tomb/" + tier).training());
            for (var region : RULES.provinces().values()) {
                int hits = 0;
                for (int i = 0; i < 500; i++) {
                    var item = TreasureRewards.training(region, landmark, random);
                    if (item == null) continue;
                    assertEquals(Math.min(2, region.aptitudeTier()), item.tier());
                    assertTrue(Set.of("book", "fruit").contains(item.kind()));
                    hits++;
                }
                assertTrue(hits > 0 && hits < 125);
            }
        }
    }

    private static TreasureRewards.Candidate book(String path, int grade, boolean focus, int held) {
        return new TreasureRewards.Candidate(ResourceLocation.parse("yuanxian:" + path), grade, focus, held);
    }
    @Test void dungeonRedBoxesKeepTheFirstUnlearnedChoiceEvenAfterChangingFocus() {
        var known = book("known",4,true,0);
        var newBook = book("unlearned",3,false,0);
        var available = List.of(known,newBook);
        var random = RandomSource.create(35L);
        var red = RULES.tiers().get("legendary");
        assertEquals(newBook,TreasureRewards.setFragment(available,Set.of(known.id()),null,red,RULES,random));
        assertEquals(newBook,TreasureRewards.setFragment(available,Set.of(newBook.id()),newBook.id(),red,RULES,random));
        assertNotNull(TreasureRewards.setFragment(available,Set.of(known.id(),newBook.id()),null,red,RULES,random));
        assertNull(TreasureRewards.setFragment(List.of(),Set.of(),null,red,RULES,random));
        assertNull(TreasureRewards.setFragment(List.of(known),Set.of(),newBook.id(),red,RULES,random));
    }

    @Test void roomItemReplacesOneRollAndExcludesItselfFromTheRegionalPool() {
        var random = RandomSource.create(38L);
        for (var province : RULES.provinces().values()) {
            for (var fixed : province.supplies()) {
                var result = TreasureRewards.supplies(province,RULES.tiers().get("rare"),random,fixed);
                assertEquals(2,result.size());
                assertEquals(fixed,result.getFirst());
                assertNotEquals(fixed,result.getLast());
                assertTrue(province.supplies().contains(result.getLast()));
            }
        }
    }
    private static TechniqueDefinition definition(String id) throws Exception {
        try (var reader = new InputStreamReader(Objects.requireNonNull(TreasureRewardsTest.class.getResourceAsStream(
                "/data/yuanxian/yuanxian/technique/" + id + ".json")), StandardCharsets.UTF_8)) {
            return TechniqueDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(reader)).getOrThrow();
        }
    }
    @Test void pityAdvancesTheNearestIncompleteBookInTheChosenSchool() {
        var completedSoon = book("b", 3, true, 2);
        var pool = List.of(book("a", 3, false, 2), completedSoon, book("c", 4, true, 1));
        var zeroChance = new TreasureRules.Reward(0, 100, 1, 1, 0, 0);
        var hunt = new FragmentSearch(FragmentSearch.Focus.SWORD, 0);
        var random = RandomSource.create(12L);
        assertNull(TreasureRewards.roll(pool, hunt, zeroChance, RULES, random).fragment());
        var due = TreasureRewards.roll(pool, new FragmentSearch(hunt.focus(), RULES.pityChests()-1), zeroChance, RULES, random);
        assertEquals(completedSoon, due.fragment());
        assertEquals(0, due.misses());
    }
    @Test void normalRollHonorsTierAndFocusAndCanAlsoFindAnUnrelatedBook() {
        var target = book("a", 4, true, 0);
        var other = book("b", 4, false, 0);
        var pool = List.of(target, other, book("c", 3, true, 0));
        var hunt = new FragmentSearch(FragmentSearch.Focus.WOOD, 0);
        var reward = new TreasureRules.Reward(100, 100, 1, 1, 0, 0);
        int targeted = 0;
        var random = RandomSource.create(24L);
        for (int i=0; i<2000; i++) {
            var hit = TreasureRewards.roll(pool, hunt, reward, RULES, random).fragment();
            assertEquals(4, hit.grade());
            if (hit.equals(target)) targeted++;
        }
        assertTrue(targeted > 1300 && targeted < 1700);
        var unrelated = TreasureRewards.roll(List.of(other), hunt, reward, RULES, random);
        assertEquals(other, unrelated.fragment());
    }
    @Test void regionalStoneRangesRoundAndDenominationsPreserveTheFullValue() {
        var rare = RULES.tiers().get("rare");
        var lingyue = RULES.province("lingyue");
        assertEquals(13, lingyue.stoneUnits(rare.minStones()));
        assertEquals(30, lingyue.stoneUnits(rare.maxStones()));
        var zhongzhou = RULES.province("zhongzhou");
        assertEquals(500, zhongzhou.stoneUnits(rare.minStones()));
        assertEquals(1200, zhongzhou.stoneUnits(rare.maxStones()));
        assertEquals(rare.maxStones(), RULES.province("").stoneUnits(rare.maxStones()));
        if (LoadingModList.get() == null) LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        assertEquals(Map.of(ResourceLocation.parse("yuanxian:medium_grade"), BigInteger.valueOf(8),
                        ResourceLocation.parse("yuanxian:low_grade"), BigInteger.valueOf(34)),
                SpiritStoneDenominations.get().decompose(BigInteger.valueOf(834)));
    }

    @Test void provinceAndChestTierSelectTheSupplyPools() {
        var donghai = RULES.province("donghai");
        var random = RandomSource.create(28L);
        for (int i = 0; i < 12; i++) {
            var common = TreasureRewards.supplies(donghai, RULES.tiers().get("common"), random);
            assertEquals(1, common.size());
            assertTrue(donghai.supplies().containsAll(common));
            var rare = TreasureRewards.supplies(donghai, RULES.tiers().get("rare"), random);
            assertEquals(2, Set.copyOf(rare).size());
            assertTrue(donghai.supplies().containsAll(rare));
            var legendary = TreasureRewards.supplies(donghai, RULES.tiers().get("legendary"), random);
            assertEquals(2, legendary.size());
            assertTrue(donghai.supplies().contains(legendary.getFirst()));
            assertEquals(ResourceLocation.parse("yuanxian:kitchen_salmon_soup"), legendary.getLast());
        }
        assertTrue(TreasureRewards.supplies(RULES.province(""), RULES.tiers().get("legendary"), random).isEmpty());
    }

    @Test void gradeIsIndependentOfRealmAndSchoolUsesTheExistingDefinitions() throws Exception {
        for (String id : List.of("jianqi_jue", "liuyun_bu")) {
            var d = definition(id);
            assertFalse(TechniqueFragmentItem.eligible(ResourceLocation.parse("yuanxian:"+id), d));
        }
        // Each pair comes from one major realm, from qi refining through spirit transformation.
        for (String id : List.of("chiyuan_lue", "baoshi_huishen", "bi_teng_suo_mai_jue", "dianjiang_qingji",
                "bigu_changlin", "baidi_shasheng_jing", "baihu_xifeng", "bei_chen_guan_yue_jing",
                "cang_mu_lie_yan_lu", "daoyue_zhenjiuzhou")) {
            assertTrue(TechniqueFragmentItem.eligible(ResourceLocation.parse("yuanxian:" + id), definition(id)), id);
        }
        assertFalse(TechniqueFragmentItem.eligible(ResourceLocation.parse("yuanxian:sacred_earth_heart"),
                definition("sacred_earth_heart")));
        assertTrue(FragmentSearch.Focus.SWORD.matches(definition("jianqi_jue")));
        assertTrue(FragmentSearch.Focus.WOOD.matches(definition("qingmu_changchun_gong")));
    }
}
