package com.example.yuanxian.worldplan.landmark;

import com.example.yuanxian.aptitude.AptitudeState;
import com.example.yuanxian.aptitude.AptitudeValues;
import com.mojang.serialization.JsonOps;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LandmarkTest {
    @Test void eachOccupiedCellHasOneChunkAndOneControllerEvenAtNegativeWorldCoordinates() {
        int index = 0;
        for (var kind : LandmarkKind.values()) {
            var pattern = LandmarkPattern.get(kind.ordinal());
            assertEquals(kind,pattern.kind());
            var root = new BlockPos(pattern.columnX()-2048,-30,pattern.columnZ()+4096);
            assertTrue(pattern.aligned(root));
            assertFalse(pattern.aligned(root.east()));
            var found = new HashSet<BlockPos>();
            for (var group : pattern.groups()) {
                for (var cell : group.cells()) {
                    var at = root.offset(cell.x(),cell.y(),cell.z());
                    assertTrue(found.add(at));
                    assertEquals(root,cell.anchor(at));
                    assertEquals(group.dx(),(at.getX()>>4)-(root.getX()>>4));
                    assertEquals(group.dz(),(at.getZ()>>4)-(root.getZ()>>4));
                    if (at.equals(root)) assertSame(pattern.controller(),cell);
                    else assertSame(cell,LandmarkPattern.lookup(cell.page(),at.getX(),at.getZ()));
                }
            }
            assertEquals(pattern.cells().size(),found.size());
            assertTrue(found.contains(root));
            for (var cell : pattern.cells()) assertEquals(index++,cell.index());
        }
        assertEquals(index,LandmarkPattern.count());
        var stones = LandmarkPattern.get(0).cells().stream().filter(LandmarkPattern.Cell::rubbingStone).toList();
        assertEquals(41,stones.stream().filter(cell -> cell.x()<0).count());
        assertEquals(41,stones.stream().filter(cell -> cell.x()>0).count());
        assertEquals(-11.5,DonghuangStones.center(0).x);
        assertEquals(12.5,DonghuangStones.center(1).x);
    }

    @Test void tideIsPeriodicAndTheRecoveryCannotOverflow() {
        var rules = LandmarkRules.INSTANCE;
        assertEquals(0,rules.untilHighTide(0));
        assertEquals(0,rules.untilHighTide(rules.highTide-1));
        assertEquals(rules.tidePeriod-rules.highTide,rules.untilHighTide(rules.highTide));
        assertEquals(1,rules.untilHighTide(2L*rules.tidePeriod-1));
        assertEquals(0,rules.untilHighTide(2L*rules.tidePeriod));
        assertEquals(0,rules.recovery(0));
        assertEquals(1,rules.recovery(1));
        assertEquals(rules.recoveryPercent,rules.recovery(100));
        assertTrue(rules.recovery(Long.MAX_VALUE)>0);
        assertEquals(1,rules.transferCost(rules.pointsPerStone));
        assertEquals(2,rules.transferCost(rules.pointsPerStone+1));
    }

    @Test void onlyTrainedPointsMoveAndTrainingProgressSurvivesRoundTrip() {
        var initial = new AptitudeState(true,new AptitudeValues(Map.of("sword",70,"spear",45)),
                Map.of("sword",119L),Map.of("practice/spear",120L),Optional.empty());
        assertThrows(IllegalArgumentException.class,() -> ArmillaryTransfer.move(initial,"sword","spear",70,45,1));
        var trained = initial.withTrained("sword",15).withTrained("fire",5);
        var moved = ArmillaryTransfer.move(trained,"sword","spear",70,45,13);
        assertEquals(57,moved.scores().get("sword"));
        assertEquals(58,moved.scores().get("spear"));
        assertEquals(2,moved.trained("sword",57));
        assertEquals(13,moved.trained("spear",58));
        assertEquals(119,moved.progress().get("sword"));
        assertEquals(initial.receipts(),moved.receipts());
        assertEquals(5,moved.trained("fire",50));
        var restored = AptitudeState.CODEC.parse(JsonOps.INSTANCE,
                AptitudeState.CODEC.encodeStart(JsonOps.INSTANCE,moved).getOrThrow()).getOrThrow();
        assertEquals(moved,restored);
        var reversed = ArmillaryTransfer.move(restored,"spear","sword",58,57,13);
        assertEquals(trained.scores(),reversed.scores());
        assertEquals(15,reversed.trained("sword",70));
        var roots = ArmillaryTransfer.move(trained,"fire","water",30,0,5);
        assertEquals(5,roots.trained("water",5));
        assertEquals(0,roots.trained("fire",25));
        assertEquals(trained.scores(),roots.scores());
        assertThrows(IllegalArgumentException.class,() -> ArmillaryTransfer.move(trained,"fire","sword",30,70,1));
        assertThrows(IllegalArgumentException.class,() -> ArmillaryTransfer.move(trained,"sword","sword",70,70,1));
        assertThrows(IllegalArgumentException.class,() -> ArmillaryTransfer.move(trained,"sword","fist",70,0,16));
        assertThrows(IllegalArgumentException.class,() -> ArmillaryTransfer.move(trained,"sword","spear",70,Integer.MAX_VALUE,1));
        assertFalse(ArmillaryTransfer.IDS.contains("alchemy"));
    }
}
