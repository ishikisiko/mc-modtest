package com.example.myvillage.exploration.treasure;

import com.example.myvillage.cultivation.data.TechniqueDefinition;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TreasureRewardsTest {
    private static final TreasureRules RULES = TreasureRules.INSTANCE;
    private static TreasureRewards.Candidate book(String path, int grade, boolean focus, int held) {
        return new TreasureRewards.Candidate(ResourceLocation.parse("yuanxian:" + path), grade, focus, held);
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
        var zeroChance = new TreasureRules.Reward(0, 100, 1, 1);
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
        var reward = new TreasureRules.Reward(100, 100, 1, 1);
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
