package com.example.yuanxian.combat.session;

import com.example.yuanxian.combat.definition.CombatTestData;
import com.example.yuanxian.combat.definition.StepDefinition;
import com.example.yuanxian.combat.art.ArtDefinition;
import com.example.yuanxian.cultivation.growth.TechniqueCombatGrowth;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TechniqueGrowthSkillTest {
    @Test void grownWeaponArtStepsRemainExecutableForPlayersAndNpcs() {
        var growth = new TechniqueCombatGrowth(4, 2, 10000, 10000);
        for (var art : ArtDefinition.all()) {
            if (art.slot() < 0) continue;
            for (int i = 0; i < art.phases().size(); i++) {
                double distance = art.phases().get(i).stepDistance();
                var move = art.move(i, growth);
                if (distance > 0) {
                    assertEquals(Math.min(StepDefinition.MAXIMUM_STEP_DISTANCE, growth.step(distance)),
                            move.step().orElseThrow().maximumDistance());
                }
            }
        }
        var spear = ArtDefinition.find(ResourceLocation.parse("yuanxian:canglong_chushui")).orElseThrow();
        var trained = new TechniqueCombatGrowth(2, 0, 10000, 10000);
        assertEquals(StepDefinition.MAXIMUM_STEP_DISTANCE,
                spear.move(2, trained).step().orElseThrow().maximumDistance());
        assertTrue(trained.step(4) > 4);
    }

    @Test void huifengFinalCutKeepsAnimationInSyncAtEveryMasteryStage() {
        var art = ArtDefinition.find(ResourceLocation.parse("yuanxian:huifeng_jianzhen")).orElseThrow();
        assertEquals(2, art.phases().size());
        var base = art.move(1, 1);
        for (int stage = 0; stage <= 4; stage++) {
            var growth = new TechniqueCombatGrowth(stage, 0, 10000, 10000);
            assertEquals(art.move(0, 1).totalTicks(), art.move(0, growth).totalTicks());
            var cut = art.move(1, growth);
            assertEquals(base.totalTicks() - (stage == 4 ? 2 : 0), cut.totalTicks());
            assertEquals(base.activeStartTick(), cut.activeStartTick());
            assertEquals(base.activeEndTick(), cut.activeEndTick());
            assertEquals(base.id(), cut.animation().animationId());
            assertEquals(cut.totalTicks(), cut.animation().lengthTicks());
            assertTrue(cut.chainTick() <= cut.totalTicks());
        }
    }

    @Test void masteryReceiptIsOnePerPaidCastAndCannotBeRearmedByReleaseOrWaveTicks() {
        var skill = CombatTestData.styles().skill(ResourceLocation.parse("yuanxian:jianqi_jue")).orElseThrow();
        var cast = new CombatSkillSession(skill, skill.id(), 8, 100, 1);
        assertFalse(cast.claimMastery(), "charging cannot earn skill experience");
        cast.release(100, Vec3.ZERO, new Vec3(0, 0, 1), 8, 0);
        assertTrue(cast.claimMastery());
        for (int i = 0; i < 20; i++) { cast.advance(cast.nextPosition(), false); assertFalse(cast.claimMastery()); }
        assertFalse(cast.release(100, Vec3.ZERO, new Vec3(0, 0, 1), 8, 0));
        assertFalse(cast.claimMastery());
    }
    @Test void chargeCostAndDamageUseFrozenGrowthWhileLegacyCastsKeepTheirNumbers() {
        var skill = CombatTestData.styles().skill(ResourceLocation.parse("yuanxian:jianqi_jue")).orElseThrow();
        var normal = new CombatSkillSession(skill, skill.id(), 8, 100, 1);
        var edge = new CombatSkillSession(skill, skill.id(), 8, 100, 1, 11500, 13500);
        var reserve = new CombatSkillSession(skill, skill.id(), 8, 100, 1, 8000, 12000);
        assertEquals(8, normal.costAt(100)); assertEquals(12, normal.costAt(120));
        assertEquals(10, edge.costAt(100)); assertEquals(14, edge.costAt(120));
        assertEquals(7, reserve.costAt(100)); assertEquals(10, reserve.costAt(120));
        assertEquals(1.35, edge.growthDamageMultiplier(), 1e-9);
        assertEquals(1.2, reserve.growthDamageMultiplier(), 1e-9);
    }
}
