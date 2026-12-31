package com.example.yuanxian.entity.beast;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class NineTailedFoxTest {
    @Test void primaryMovesAndIndependentAvatarShareTheAuthoredClocks() {
        var definition = BeastDefinitions.bundled().require(ResourceLocation.parse("yuanxian:nine_tailed_fox"));
        var names = definition.moves().stream().map(BeastMoveDefinition::animation).collect(Collectors.toSet());
        assertEquals(Set.of("claw", "chase", "snare", "sparks", "breath", "lotus", "gaze", "copies", "descent"), names);
        for (var move : definition.moves()) {
            assertEquals(move.totalTicks(), Math.round(FoxPose.duration(move.animation()) * 20), move.animation());
            assertTrue(move.turnLockTick() <= move.activeTicks().first());
        }
        var avatar = FoxRules.get().avatar();
        int ticks = avatar.open() + avatar.fade();
        for (var key : List.of("palm", "skyTails", "ray")) {
            var art = avatar.art(key);
            assertTrue(art.start() <= art.end() && art.end() < 20 * FoxPose.duration(key));
            assertTrue(art.push().strength() > 0 && art.push().lift() > 0, key);
            ticks += art.length();
        }
        assertEquals(400, ticks);
        assertEquals(avatar.lifetime(), ticks);
        assertEquals(200, FoxPose.joints());
    }

    @Test void socketsMatchTheApprovedRigAtAnotherYawAndNearTheWorldEdge() {
        Vec3 origin = new Vec3(23_511_089.125, 225.25, -9_131_788.75);
        var pose = FoxPose.body("descent", 4.65, origin, 0);
        var local = pose.mouth().subtract(origin);
        // 原稿沿 -X 朝前。朝南时本地 +Z 转向世界 +X；不能先把大坐标转成 float。
        assertEquals(3.8067, local.x, .003);
        assertEquals(18.6348, local.y, .003);
        assertEquals(16.697, local.z, .003);
        double left = Double.POSITIVE_INFINITY, right = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < 9; i++) {
            var tip = pose.tip(i);
            assertEquals(0, tip.distanceTo(pose.tail(i, 1)), 1.e-6);
            left = Math.min(left, tip.x);
            right = Math.max(right, tip.x);
        }
        assertEquals(79.8498, right - left, .01);
        var paw = FoxPose.body("palm", 2.8, origin, 90).near().subtract(origin);
        assertEquals(-16.337, paw.x, .006);
        assertEquals(.079, paw.y, .006);
        assertEquals(7.735, paw.z, .006);
    }

    @Test void thePhysicalLoopMovesOnlyOneTailAndSurvivesLateTracking() {
        Vec3 shift = new Vec3(3.2, -1.1, 2.9);
        var rest = FoxPose.body("snare", 3.84, Vec3.ZERO, 90);
        var moved = new FoxPose("snare", 3.84, Vec3.ZERO, 90, 0, 1, shift);
        assertEquals(0, moved.tail(5, 0).distanceTo(rest.tail(5, 0)), .0001);
        assertEquals(0, moved.tip(5).distanceTo(rest.tip(5).add(shift)), .0001);
        for (int i = 0; i < 9; i++) if (i != 5) assertEquals(moved.tip(i), rest.tip(i));
        var giant = FoxPose.body("ray", 3.83, new Vec3(8, 14, 12), 31);
        var beam = new FoxFrame.Beam(giant.mouth(), giant.mouth().add(giant.headAxis().scale(64)), 1);
        var grip = new FoxFrame.Grip(23, new Vec3(1, 65, 8));
        var frame = new FoxFrame(71, moved, null, null, giant, Vec3.ZERO, Vec3.ZERO, grip,
                List.of(), List.of(), null, beam, List.of(),
                List.of(new FoxFrame.Impact("relay", giant.near(), Vec3.ZERO, .1)));
        var copy = FoxFrame.decode(frame.encode());
        assertEquals(71, copy.sequence());
        assertTrue(copy.bound());
        assertEquals(grip, copy.grip());
        assertEquals(0, copy.body().tip(5).distanceTo(moved.tip(5)), .0001);
        assertEquals(0, copy.avatar().mouth().distanceTo(copy.ray().from()), .0001);
        assertEquals(64, copy.ray().from().distanceTo(copy.ray().to()), .001);
        assertEquals("relay", copy.impacts().getFirst().type());
        assertSame(FoxFrame.EMPTY, FoxFrame.decode(new CompoundTag()));
    }

    @Test void fallingCaptiveKeepsTheLoopWithoutMovingTheFoxOrOtherTails() {
        var pose = FoxPose.body("snare", 4.4, new Vec3(.5, 64, .5), -72);
        var before = new FoxFrame.Grip(11, new Vec3(1, 67, 11));
        var now = new FoxFrame.Grip(11, new Vec3(1, 65, 10));
        var rendered = new Vec3(1, 68, 11.5);
        var display = now.align(pose, before, rendered, .5F);
        assertEquals(0, display.tip(5).distanceTo(pose.tip(5).add(0, 2, 1)), 1.e-5);
        assertEquals(pose.tail(5, 0), display.tail(5, 0));
        assertEquals(pose.tip(0), display.tip(0));
        assertEquals(pose.mouth(), display.mouth());
        assertSame(pose, now.align(pose, before, rendered.add(30, 0, 0), 1));
        assertSame(pose, now.align(pose, new FoxFrame.Grip(41, before.anchor()), now.anchor(), .5F));
    }

    @Test void allNineOrbsRetainIdentityAndTheSweepDoesNotSkipAThinTarget() {
        var orbs = java.util.stream.IntStream.range(0, 9).mapToObj(i ->
                new FoxFrame.Orb(i, new Vec3(i - 4, 3, i), 1)).toList();
        var pose = FoxPose.body("copies", 5.98, Vec3.ZERO, 0);
        var air = FoxPose.body("mindAir", 5.98, new Vec3(-6, 5, 0), 53);
        var flank = FoxPose.body("mindSide", 5.98, new Vec3(9, 0, 0), -44);
        var beam = new FoxFrame.Beam(air.mouth(), Vec3.ZERO, .5);
        var packet = new FoxFrame(9, pose, air, flank, null, Vec3.ZERO, Vec3.ZERO,
                null, List.of(), orbs, beam, null, List.of(), List.of());
        var received = FoxFrame.decode(packet.encode());
        for (var orb : orbs) assertEquals(orb, received.orb(orb.index()));
        assertEquals(0, received.air().mouth().distanceTo(received.breath().from()), .001);
        assertNull(received.avatar());
        var target = AABB.ofSize(Vec3.ZERO, .55, 1.8, .55);
        assertTrue(FoxArena.sweep(target, new Vec3(-3, 0, 0), new Vec3(3, 0, 0), .4));
        assertFalse(FoxArena.sweep(target, new Vec3(-3, 3, 0), new Vec3(3, 3, 0), .4));
    }
}
