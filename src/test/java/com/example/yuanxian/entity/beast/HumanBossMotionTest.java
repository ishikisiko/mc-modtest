package com.example.yuanxian.entity.beast;

import static org.junit.jupiter.api.Assertions.*;

import java.util.EnumSet;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class HumanBossMotionTest {
    private static final HumanBossRules RULES = HumanBossRules.get();
    private static final Vec3 FEET = new Vec3(29167230.4375, 76.5, -7676029.75);
    private static final HumanBossMotion LOCK = HumanBossMotion.lock(FEET, 0);

    private static BeastMoveDefinition move(String boss, String art) {
        return BeastDefinitions.bundled().require(ResourceLocation.parse("yuanxian:" + boss))
                .move(ResourceLocation.parse("yuanxian:" + art)).orElseThrow();
    }

    @Test void allTwelveArtsOwnTheirTimelinesAndStepExactlyTheAuthoredDistance() {
        var seen = EnumSet.noneOf(HumanBossRules.Kind.class);
        for (var name : RULES.fighters().keySet()) {
            var def = BeastDefinitions.bundled().require(ResourceLocation.parse("yuanxian:" + name));
            RULES.check(def);
            assertEquals(4, def.moves().size());
            for (var move : def.moves()) {
                var art = RULES.fighter(def.entity()).art(move);
                assertTrue(seen.add(art.kind()));
                for (var step : art.steps()) {
                    assertEquals(step.distance(), IntStream.range(0, move.totalTicks())
                            .mapToDouble(step::displacement).sum(), 1e-8);
                    assertEquals(0, step.displacement(step.start()), 1e-8);
                    assertEquals(0, step.displacement(step.end() + 1), 1e-8);
                }
                if (art.kind() == HumanBossRules.Kind.SWALLOW_RETURN)
                    assertEquals(-2, art.steps().getFirst().distance());
            }
        }
        assertEquals(EnumSet.allOf(HumanBossRules.Kind.class), seen);
    }

    @Test void laterShotsCannotRedirectAnExistingSwordAndMarksKeepWorldPrecision() {
        var move = move("lu_tingzhou", "star_swords");
        var art = RULES.fighters().get("lu_tingzhou").art(move);
        var first = LOCK.fire(LOCK.star(0), new Vec3(0, 0, 1));
        var second = first.fire(LOCK.star(1), new Vec3(-1, 0, 0));
        var third = second.fire(LOCK.star(2), new Vec3(1, 0, 0));
        assertEquals(1, first.flights().size());
        assertEquals(first.projectile(move, art, 0, art.beat(2)), third.projectile(move, art, 0, art.beat(2)));
        for (int lane = 0; lane < 3; lane++) {
            var start = third.projectile(move, art, lane, HumanBossMotion.launch(art, lane));
            assertEquals(LOCK.star(lane), start);
            assertEquals(6, start.distanceTo(third.projectile(move, art, lane, HumanBossMotion.end(art, lane))), 1e-7);
        }
        var marks = third.withPath(List.of(FEET, FEET.add(.31, 1, 2.17), FEET.add(.62, 1, 2.36)));
        assertEquals(marks, HumanBossMotion.decode(marks.encode()));
    }

    @Test void ringDoesNotFillTheCenterOrShootThroughAWholeVerticalColumn() {
        var origin = new Vec3(0, 1, 0);
        assertFalse(HumanBossMotion.waveIntersects(origin, 1.9, 2.2, .19, new AABB(-.3, 0, -.3, .3, 2, .3)));
        assertTrue(HumanBossMotion.waveIntersects(origin, 1.9, 2.2, .19, new AABB(2, 0, -.2, 2.6, 2, .2)));
        assertFalse(HumanBossMotion.waveIntersects(origin, 1.9, 2.2, .19, new AABB(2, 2, -.2, 2.6, 4, .2)));
    }

    @Test void firePetalsAndMistStripsHaveIndependentDirectionsAndWispsStayOpposite() {
        var fighter = RULES.fighters().get("wen_jiansu");
        var lotus = move("wen_jiansu", "fire_lotus");
        var a = fighter.art(lotus);
        var center = LOCK.lotusCenter(lotus);
        assertEquals(3, center.z - FEET.z, 1e-7);
        assertEquals(center, LOCK.lotusSeed(lotus, a, a.beat(2)));
        assertEquals(6, LOCK.lanes(a.kind()));
        for (int i = 0; i < 6; i++) {
            assertEquals(center, LOCK.petal(lotus, a, i, a.beat(3)));
            var petal = LOCK.petal(lotus, a, i, a.beat(4));
            assertEquals(2, center.distanceTo(petal), 1e-7);
            assertEquals(2, petal.distanceTo(LOCK.petal(lotus, a, (i + 1) % 6, a.beat(4))), 1e-7);
        }
        var smoke = move("wen_jiansu", "jade_mist");
        var b = fighter.art(smoke);
        int last = LOCK.lanes(b.kind()) - 1;
        assertEquals(3.5, LOCK.mist(smoke, b, 0, b.beat(2)).distanceTo(LOCK.mist(smoke, b, last, b.beat(2))), 1e-7);
        var flame = move("wen_jiansu", "twin_flames");
        var c = fighter.art(flame);
        for (int t = c.beat(1); t <= c.beat(3); t++) {
            var middle = LOCK.wisp(flame, c, 0, t).lerp(LOCK.wisp(flame, c, 1, t), .5);
            assertEquals(0, middle.distanceTo(HumanBossMotion.center(FEET, flame)), 1e-6);
        }
    }

    @Test void onlyCrossingTheNextHealthThresholdCanUseAnotherPill() {
        var pill = RULES.pill();
        assertFalse(pill.available(0, 66, 100));
        assertTrue(pill.available(0, 65, 100));
        assertFalse(pill.available(1, 65, 100));
        assertTrue(pill.available(1, 30, 100));
        assertFalse(pill.available(2, 1, 100));
        assertFalse(pill.available(1, 0, 100));
        assertEquals(.08f, pill.restore());
    }
}
