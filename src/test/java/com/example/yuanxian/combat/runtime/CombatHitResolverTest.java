package com.example.yuanxian.combat.runtime;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.yuanxian.combat.definition.BasicCombat;
import com.example.yuanxian.combat.definition.CombatTestData;
import com.example.yuanxian.combat.definition.FinisherStep;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

final class CombatHitResolverTest {
    @Test
    void goldenSwordAtFiveBlocksUsesOnlyTheActualProjectedSamples() {
        var shape = BasicCombatGeometry.shape(CombatTestData.basicSword(), BasicCombat.Tier.GOLDEN, 0, FinisherStep.NONE);
        AABB ahead = new AABB(-.3, 0, 4.7, .3, 1.8, 5.3);
        assertFalse(CombatHitResolver.overlaps(shape.core(), Vec3.ZERO, 0, 0, ahead));
        assertTrue(CombatHitResolver.overlaps(shape.outer(), Vec3.ZERO, 0, 0, ahead));
        assertFalse(CombatHitResolver.overlaps(shape.outer(), Vec3.ZERO, 0, 0, ahead.move(2, 0, 0)));
        assertFalse(CombatHitResolver.overlaps(shape.outer(), Vec3.ZERO, 0, 0, ahead.move(0, 3, 0)));
        assertTrue(CombatHitResolver.overlaps(shape.outer(), Vec3.ZERO, 0, -30, ahead.move(0, 3, 0)));
    }

    @Test
    void solidContactMustActuallyPrecedeTheTarget() {
        Vec3 origin = new Vec3(0.0, 1.6, 0.0);
        Vec3 target = new Vec3(0.0, 1.0, 3.0);

        assertTrue(CombatHitResolver.blockPrecedesTarget(
                origin, new Vec3(0.0, 1.3, 1.5), target));
        assertFalse(CombatHitResolver.blockPrecedesTarget(
                origin, new Vec3(0.0, 1.0, 3.0), target));
    }
}
