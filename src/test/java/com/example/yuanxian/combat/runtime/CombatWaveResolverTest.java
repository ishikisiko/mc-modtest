package com.example.yuanxian.combat.runtime;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CombatWaveResolverTest {
    @Test void bundledWaveHitsNewLateralAndVerticalMarginsButMissesOutsideItsBounds() {
        var skill = com.example.yuanxian.combat.definition.CombatTestData.styles().skill(
                net.minecraft.resources.ResourceLocation.parse("yuanxian:jianqi_jue")).orElseThrow();
        Vec3 start = new Vec3(0, skill.launchHeight(), 0), end = start.add(0, 0, skill.range());
        Vec3 tap = CombatWaveResolver.extents(new Vec3(0, 0, 1), 0, skill.halfWidth(), skill.halfHeight());
        Vec3 full = tap.scale(skill.scale(255));
        AABB side = new AABB(tap.x-.1, 0, 5, tap.x+1.3, 2.7, 6.4);
        AABB chargedSide = new AABB(tap.x+.2, 0, 5, full.x+.2, 2.7, 6.4);
        AABB high = new AABB(-.7, skill.launchHeight()+tap.y-.1, 5, .7, 4.25, 6.4);
        assertTrue(CombatWaveResolver.contact(start, end, tap, side).isPresent());
        assertTrue(CombatWaveResolver.contact(start, end, tap, high).isPresent());
        assertTrue(CombatWaveResolver.contact(start, end, tap, chargedSide).isEmpty());
        assertTrue(CombatWaveResolver.contact(start, end, full, chargedSide).isPresent());
        assertTrue(CombatWaveResolver.contact(start, end, full, new AABB(full.x+.3, 0, 5, full.x+1.7, 2.7, 6.4)).isEmpty());
        assertTrue(CombatWaveResolver.contact(start, end, full, new AABB(-10, -1, 0, 10, 0, 8)).isEmpty(),
                "A horizontal full-charge blade must clear flat ground");
    }

    @Test void sameSideBoxCanBeHitAsAnEnemyButCannotStopTheWaveAsTerrain() {
        Vec3 start = new Vec3(0, 1.2, 0), end = new Vec3(0, 1.2, 8);
        AABB edgeWall = new AABB(.8, 0, 3, 1.8, 3, 4);
        assertTrue(CombatWaveResolver.blockContact(start, end, edgeWall).isEmpty());
        double fraction = CombatWaveResolver.contact(start, end, new Vec3(1.1, .25, 0), edgeWall).orElseThrow();
        assertEquals(3.0 / 8, fraction, 1.0E-8);
    }
    @Test void continuousSweepCannotTunnelThroughThinWall() {
        AABB wall = new AABB(-3, 0, 1.01, 3, 3, 1.02);
        double hit = CombatWaveResolver.blockContact(new Vec3(0, 1, 0), new Vec3(0, 1, 2), wall).orElseThrow();
        assertEquals(.505, hit, 1.0E-8);
    }
    @Test void nearTargetPrecedesWallAndFarTargetDoesNot() {
        Vec3 start = new Vec3(0, 1, 0), end = new Vec3(0, 1, 8), size = new Vec3(1, .2, 0);
        double wall = CombatWaveResolver.blockContact(start, end, new AABB(-2, 0, 3, 2, 3, 4)).orElseThrow();
        double near = CombatWaveResolver.contact(start, end, size, new AABB(-.3, 0, 2, .3, 2, 2.6)).orElseThrow();
        double far = CombatWaveResolver.contact(start, end, size, new AABB(-.3, 0, 5, .3, 2, 5.6)).orElseThrow();
        assertTrue(near < wall); assertFalse(far < wall);
    }
    @Test void pitchRotatesHeightAndExactVerticalAimStaysFinite() {
        Vec3 pitched = CombatWaveResolver.extents(new Vec3(0, .6, .8), 0, 1.1, .25);
        assertEquals(1.1, pitched.x, 1.0E-8); assertEquals(.2, pitched.y, 1.0E-8);
        assertEquals(.15, pitched.z, 1.0E-8);
        assertEquals(new Vec3(1.1, 0, .25), CombatWaveResolver.extents(new Vec3(0, 1, 0), 0, 1.1, .25));
    }
    @Test void originInsideWallStopsImmediatelyButLowWideShotsClearTheGround() {
        assertEquals(0, CombatWaveResolver.blockContact(Vec3.ZERO, new Vec3(0, 0, 8),
                new AABB(-.5, -.2, -.1, 1.5, .2, .1)).orElseThrow());
        var floor = new AABB(-8, -1, -2, 8, 0, 50);
        var low = new Vec3(0, 1.05, 0);
        var end = low.add(0, 0, 2);
        assertTrue(CombatWaveResolver.blockContact(low, end, floor).isEmpty());
        assertTrue(CombatWaveResolver.contact(low, end, new Vec3(1.8, 1.8, 1.8), floor).isPresent());
        var origin = new Vec3(0, 1.2, 0);
        var down = origin.add(Vec3.directionFromRotation(5, 0).scale(45));
        var fraction = CombatWaveResolver.blockContact(origin, down, floor).orElseThrow();
        // directionFromRotation 使用游戏的三角函数查表，按百分之一格核对落点。
        assertEquals(13.72, origin.lerp(down, fraction).z, .005);
    }
}
