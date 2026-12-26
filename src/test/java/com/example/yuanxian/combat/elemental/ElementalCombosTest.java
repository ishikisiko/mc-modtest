package com.example.yuanxian.combat.elemental;

import com.example.yuanxian.combat.SkillBindings;
import com.example.yuanxian.combat.art.ArtDefinition;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ElementalCombosTest {
    private static ResourceLocation id(String name) { return ResourceLocation.parse("yuanxian:"+name); }
    private static final ResourceLocation BARE = ResourceLocation.parse("minecraft:air");

    @Test void onlyLearnedBasicsCanOwnTheHandAndAutomaticSelectionUsesAffinity() {
        var fire = id("linghuo_shu");
        var metal = id("jinmang_shu");
        var learned = Set.of(metal, fire, id("jingang_zhang"));
        var roots = Map.of(id("fire"),70, id("metal"),30, id("earth"),100);
        assertEquals(fire, ElementalCombos.selected(learned,roots,SkillBindings.AUTO).orElseThrow());
        assertEquals(metal, ElementalCombos.selected(learned,roots,metal).orElseThrow());
        assertTrue(ElementalCombos.selected(learned,roots,SkillBindings.EMPTY).isEmpty());
        assertTrue(ElementalCombos.selected(learned,roots,id("yandan_shu")).isEmpty());
        assertTrue(ElementalCombos.selected(learned,roots,id("jingang_zhang")).isEmpty());
        assertTrue(ElementalCombos.selected(Set.of(),roots,SkillBindings.AUTO).isEmpty());
    }

    @Test void onlyLastStepCanGainAndNormalBookKeepsItsOwnCooldown() {
        var counts = Map.of("jinmang_shu",3,"lingzhong_shu",3,"shuiren_shu",4,"linghuo_shu",3,"yandan_shu",2);
        assertEquals(counts.size(), ElementalCombos.books().size());
        for (var book : ElementalCombos.books()) {
            var art = ArtDefinition.find(book).orElseThrow();
            int count = counts.get(book.getPath());
            var poise = com.example.yuanxian.combat.runtime.PoiseRules.get().hands().get(book.getPath());
            assertEquals(count, poise.size());
            assertTrue(poise.getLast() > poise.getFirst());
            assertTrue(art.elemental().orElseThrow().gainsCharge());
            assertTrue(art.qiCost()>0 && art.cooldownTicks()>0);
            for (int n=1; n<=count; n++) {
                var step = ElementalCombos.step(book,BARE,n).orElseThrow();
                var spell = step.spell();
                assertTrue(spell.handAttack());
                assertEquals(n==count,spell.gainsCharge());
                assertFalse(spell.consumes());
                assertEquals(spell.totalTicks(),spell.move(art.move(0,1)).totalTicks());
                assertEquals(art.elementType().orElseThrow(),spell.element());
                for (var item : List.of("zhaoshui_mirror","chiyu_gourd"))
                    assertTrue(ElementalCombos.step(book,id(item),n).orElseThrow().spell().damage()>spell.damage());
            }
            assertTrue(ElementalCombos.step(book,BARE,0).isEmpty());
            assertTrue(ElementalCombos.step(book,BARE,count+1).isEmpty());
            assertTrue(ElementalCombos.step(book,id("qingfeng_sword"),1).isEmpty());
        }
    }

    @Test void everyAdvancedHandChainHasThreeStepsAndAUniqueWirePhase() {
        var tiers = com.example.yuanxian.combat.definition.BasicCombat.Tier.values();
        for (var book : ElementalCombos.books()) {
            for (int tier = 1; tier < tiers.length; tier++) {
                for (int i = 1; i <= 3; i++) {
                    int phase = 5 * tier + i;
                    var step = ElementalCombos.step(book, BARE, i, tiers[tier]).orElseThrow();
                    assertEquals(tiers[tier], step.tier());
                    assertEquals(phase, step.phase());
                    assertEquals(i == 3, step.spell().gainsCharge());
                    assertFalse(step.spell().consumes());
                }
            }
        }
    }

    @Test void finishersDoNotReapplyTheirOwnHarvest() {
        for (var book : List.of("lingzhong_shu","linghuo_shu")) {
            assertTrue(ElementalCombos.step(id(book),BARE,2).orElseThrow().spell().dot());
            var last = ElementalCombos.step(id(book),BARE,3).orElseThrow().spell();
            assertTrue(last.harvest());
            assertFalse(last.dot());
        }
        assertEquals(3,ElementalCombos.step(id("jinmang_shu"),BARE,3).orElseThrow().rays());
        assertEquals("return",ElementalCombos.step(id("shuiren_shu"),BARE,4).orElseThrow().spell().shape());
        assertTrue(ElementalCombos.step(id("yandan_shu"),BARE,2).orElseThrow().spell().push()>0);
    }
}
