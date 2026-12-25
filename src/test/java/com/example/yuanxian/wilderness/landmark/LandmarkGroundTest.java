package com.example.yuanxian.wilderness.landmark;

import com.example.yuanxian.wilderness.landmark.LandmarkRules.Terrain;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Rotation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LandmarkGroundTest {
    @Test void steleLettersFaceTheApproachingTravellerOnEitherRoadside() {
        var east = net.minecraft.core.Direction.EAST;
        var south = net.minecraft.core.Direction.SOUTH;
        for (var turn : Rotation.values()) {
            var toward = turn.rotate(east);
            var side = turn.rotate(south);
            int dx = toward.getStepX() * 12 + side.getStepX() * 3;
            int dz = toward.getStepZ() * 12 + side.getStepZ() * 3;
            assertEquals(turn, BorderStele.heading(dx, dz));
            assertEquals(turn.getRotated(Rotation.CLOCKWISE_180), BorderStele.heading(-dx, -dz));
        }
    }

    @Test void landMeetsTheAuthoredGroundAndEasesBackIntoTheHill() {
        assertEquals(71, LandmarkGround.goal(Terrain.LAND, 1, 70, 0, 66, false));
        assertEquals(68, LandmarkGround.goal(Terrain.LAND, 0, 70, 2, 64, false));
        assertEquals(73, LandmarkGround.goal(Terrain.LAND, 0, 70, 3, 80, false));
        assertEquals(69, LandmarkGround.goal(Terrain.LAND, 0, 70, 2, 69, false));
        // 坡面不填占地外的湖。
        assertEquals(60, LandmarkGround.goal(Terrain.LAND, 0, 70, 1, 60, true));
    }

    @Test void aCreekAtTheEdgeKeepsItsBank() {
        assertEquals(69, LandmarkGround.goal(Terrain.LAND, -1, 70, 0, 74, false));
        assertEquals(70, LandmarkGround.goal(Terrain.LAND, -1, 70, 1, 64, false));
        assertEquals(69, LandmarkGround.goal(Terrain.LAND, -2, 70, 2, 64, false));
    }

    @Test void piersLeaveTheLakeAloneAndOnlyOpenItWhereLandStands() {
        for (var mode : List.of(Terrain.SHORE, Terrain.BRIDGE)) {
            assertEquals(55, LandmarkGround.goal(mode, -2, 63, 0, 55, true));
            assertEquals(62, LandmarkGround.goal(mode, -2, 63, 0, 65, false));
            assertEquals(65, LandmarkGround.goal(mode, -2, 63, 1, 65, false));
            assertEquals(63, LandmarkGround.goal(mode, 0, 63, 0, 61, true));
        }
    }

    @Test void theReefBedRisesUnderTheRoomAndSlopesOnlyUnderWater() {
        assertEquals(58, LandmarkGround.goal(Terrain.SUBMERGED, -4, 62, 0, 52, true));
        assertEquals(56, LandmarkGround.goal(Terrain.SUBMERGED, -4, 62, 2, 50, true));
        assertEquals(66, LandmarkGround.goal(Terrain.SUBMERGED, -4, 62, 2, 66, false));
    }

    @Test void surfaceFollowsTheSameRotationAsTheBlocks() {
        int width = 5, depth = 3;
        var surface = new ArrayList<Integer>();
        for (int i = 0; i < width * depth; i++) surface.add(i);
        var form = new LandmarkRules.Form("probe", "试样", "r", "b", false, Terrain.LAND, width, depth, BlockPos.ZERO,
                surface, List.of(), List.of(), List.of(), List.of(), Map.of(), 0, 0);
        for (var rotation : Rotation.values()) {
            var site = new LandmarkLayout.Site("probe", form, LandmarkRules.Layer.BASE, new BlockPos(-20, 64, 33), rotation, null, null, null);
            for (int x = 0; x < width; x++) for (int z = 0; z < depth; z++) {
                var at = site.block(new BlockPos(x, 0, z));
                assertEquals(form.surfaceAt(x, z), site.surfaceAt(at.getX(), at.getZ()));
            }
        }
    }
}
