package com.example.yuanxian.sect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

/** 每套宗门都有路线；路线逐格相连，执事在界内，山门外的进山路在界外。 */
class SectRoutesTest {
    @Test
    void everyLayoutHasConnectedRoutesAndAGateLine() {
        for (SectBlueprint layout : SectBlueprint.all()) {
            SectRoutes routes = SectRoutes.find(layout.id.toString()).orElseThrow();
            assertTrue(routes.stops().size() >= 2, layout.id.toString());
            for (var a : routes.stops()) {
                List<BlockPos> approach = routes.approach(a);
                assertEquals(layout.entry, approach.getFirst());
                assertEquals(a.cell(), approach.getLast());
                for (BlockPos cell : approach) {
                    assertTrue(routes.contains(cell.getX(), cell.getY(), cell.getZ()),
                            () -> layout.id + " " + a.kind() + " 路线越界：" + cell);
                }
                for (var b : routes.stops()) {
                    List<BlockPos> path = routes.between(a.cell(), b.cell());
                    assertEquals(a.cell(), path.getFirst());
                    assertEquals(b.cell(), path.getLast());
                    for (int i = 1; i < path.size(); i++) {
                        BlockPos step = path.get(i).subtract(path.get(i - 1));
                        assertEquals(1, Math.abs(step.getX()) + Math.abs(step.getZ()));
                        assertTrue(Math.abs(step.getY()) <= 1);
                    }
                }
            }
            BlockPos post = layout.steward, road = layout.roadPort.position();
            assertTrue(routes.contains(post.getX(), post.getY(), post.getZ()), layout.id.toString());
            assertFalse(routes.contains(road.getX(), road.getY(), road.getZ()), layout.id.toString());
        }
    }
}
