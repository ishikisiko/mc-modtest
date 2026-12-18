package com.example.yuanxian.worldplan.roads;

import com.example.yuanxian.worldplan.roads.RoadAStar.Point;
import com.example.yuanxian.worldplan.roads.RoadPlan.Cell;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.SharedConstants;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.StairsShape;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class RoadStairPlannerTest {
    @Test void lockedFlightIsNotPartiallyRebuiltAsAnOrdinaryRoad() {
        var lower = new RoadJunctionPlanner.Terrace(-3, 0, -3, 3, 0, 160);
        var upper = new RoadJunctionPlanner.Terrace(6, 10, -3, 3, 0, 166);
        var link = new RoadJunctionPlanner.Connector(1, 5, -2, 2, Direction.EAST);
        var hub = new RoadJunctionPlanner.Hub(0, 0, 160, 3, 3, List.of(lower, upper), List.of(link));
        var line = RoadGeometry.densify(List.of(new Point(-3, 0), new Point(10, 0)));
        var route = new RoadPlan("a", "b", "", "", 5, Map.of(), List.of(), line, hub.profile());
        var locks = List.of(new Cell(1, 0, 161, false));
        var cells = RoadStairPlanner.plan(hub.profile(), List.of(route), List.of(hub), locks, 3, 8, (x,z) -> 80);
        assertEquals(hub.profile(), cells);
    }

    @Test void lateralApproachKeepsAFullRowBetweenTheTwoStairs() {
        var lower = new RoadJunctionPlanner.Terrace(-3, 0, -2, 2, 0, 160);
        var upper = new RoadJunctionPlanner.Terrace(4, 7, -2, 2, 0, 164);
        var link = new RoadJunctionPlanner.Connector(1, 3, -2, 2, Direction.EAST);
        var hub = new RoadJunctionPlanner.Hub(0, 0, 160, 3, 3, List.of(lower, upper), List.of(link));
        var original = new ArrayList<>(hub.profile());
        for (int x = 0; x <= 4; x++) original.add(new Cell(x, 3, 160 + x, false));
        var cells = RoadNetworkGeometry.index(original);
        RoadStairPlanner.plan(cells, List.of(), List.of(hub), hub.pad(), 3, 8, (x, z) -> 80);
        for (int z = -2; z <= 2; z++) {
            assertEquals(Direction.EAST, cells.get(Cell.key(1, z)).stairFacing());
            assertNull(cells.get(Cell.key(2, z)).stairFacing());
            assertEquals(162, cells.get(Cell.key(2, z)).feet2());
            assertEquals(Direction.EAST, cells.get(Cell.key(3, z)).stairFacing());
        }
        for (int x = 0; x <= 4; x++)
            assertTrue(RoadStairPlanner.walkable(cells.get(Cell.key(x, 2)), cells.get(Cell.key(x, 3)), Direction.SOUTH));
    }

    @Test
    void createsConsecutiveFullRiseStairsAcrossTheWholeCarriageway() {
        var route = ramp();
        var result = RoadStairPlanner.plan(route.cells(), List.of(route), List.of(), 3, 8, (x, z) -> 20);
        assertEquals(route.cells().size(), result.size());
        var cells = RoadNetworkGeometry.index(result);
        assertEquals(10, result.stream().filter(c -> c.stairFacing() != null).count());
        for (int z = -2; z <= 2; z++) {
            var lower = cells.get(Cell.key(1, z));
            var first = cells.get(Cell.key(2, z));
            var second = cells.get(Cell.key(3, z));
            var upper = cells.get(Cell.key(4, z));
            assertEquals(Direction.EAST, first.stairFacing());
            assertEquals(Direction.EAST, second.stairFacing());
            assertEquals(2, first.feet2() - lower.feet2());
            assertEquals(2, second.feet2() - first.feet2());
            assertEquals(second.feet2(), upper.feet2());
            assertTrue(RoadStairPlanner.walkable(lower, first, Direction.EAST));
            assertTrue(RoadStairPlanner.walkable(first, second, Direction.EAST));
            assertTrue(RoadStairPlanner.walkable(second, upper, Direction.EAST));
            var cache = new RoadLayout.Slice(first.chunk(), new int[]{RoadLayout.pack(first)});
            assertEquals(first, cache.at(first.x(), first.z()));
        }
    }

    @Test
    void doesNotRegradeAProtectedTreadOrAConnectingLane() {
        var route = ramp();
        List<Cell> original = route.cells();
        var fixed = original.stream().filter(c -> c.x() == 3 && c.z() == 0).toList();
        assertEquals(original, RoadStairPlanner.plan(original, List.of(route), fixed, 3, 8, (x, z) -> 20));
        var crossing = new ArrayList<>(original);
        crossing.add(new Cell(3, 3, 42, false));
        assertEquals(crossing, RoadStairPlanner.plan(crossing, List.of(route), List.of(), 3, 8, (x, z) -> 20));
    }

    @Test
    void vanillaStraightStairCollisionAgreesWithItsUphillFacing() {
        if (LoadingModList.get() == null) {
            LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        }
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            var stair = Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, facing)
                    .setValue(StairBlock.HALF, Half.BOTTOM).setValue(StairBlock.SHAPE, StairsShape.STRAIGHT);
            var shape = stair.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
            assertEquals(.5, heightAt(shape, .5 - facing.getStepX() * .25, .5 - facing.getStepZ() * .25));
            assertEquals(1, heightAt(shape, .5 + facing.getStepX() * .25, .5 + facing.getStepZ() * .25));
        }
    }

    private static double heightAt(net.minecraft.world.phys.shapes.VoxelShape shape, double x, double z) {
        return shape.toAabbs().stream().filter(box -> x > box.minX && x < box.maxX && z > box.minZ && z < box.maxZ)
                .mapToDouble(box -> box.maxY).max().orElse(0);
    }

    private static RoadPlan ramp() {
        var line = new ArrayList<Point>();
        var cells = new ArrayList<Cell>();
        for (int x = 0; x < 8; x++) {
            line.add(new Point(x, 0));
            for (int z = -2; z <= 2; z++) cells.add(new Cell(x, z, 40 + Math.clamp(x - 1, 0, 4), false));
        }
        return new RoadPlan("a", "b", "", "", 5, Map.of(), List.of(), line, cells);
    }
}
