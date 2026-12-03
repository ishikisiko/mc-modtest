package com.example.yuanxian.talisman.array;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TalismanArrayLayoutTest {
    @Test void expansionRetainsFrameworkAndExposesOnlyExteriorSockets() {
        int[] widths = {15, 21, 25};
        int[] depths = {11, 12, 17};
        int[] sockets = {22, 30, 38};
        for (int tier = 1; tier <= 3; tier++) {
            var form = TalismanArrayLayout.form(tier);
            assertEquals(widths[tier - 1], form.width());
            assertEquals(depths[tier - 1], form.depth());
            assertEquals(7, form.height());
            assertEquals(sockets[tier - 1], form.sockets().size());
            for (var socket : form.sockets()) {
                assertEquals(TalismanArrayLayout.Part.BASE, socket.part());
                for (int step = 1; step <= form.width(); step++) {
                    var ahead = socket.local().relative(socket.outlet(), step);
                    assertFalse(form.indexed().containsKey(ahead), "物料口被基石挡住：" + socket.local());
                }
            }
            if (tier == 1) continue;
            var before = TalismanArrayLayout.form(tier - 1);
            int excluded = 0;
            for (var cell : before.cells()) {
                var after = form.indexed().get(cell.local());
                assertNotNull(after);
                assertEquals(cell.part(), after.part());
                if (cell.outlet() != null && after.outlet() == null) excluded++;
            }
            assertEquals(8, excluded);
        }
    }

    @Test void placementsAndOutwardConnectionsRotateTogether() {
        var root = new BlockPos(-12, 86, 35);
        var form = TalismanArrayLayout.form(3);
        for (Direction front : Direction.Plane.HORIZONTAL) {
            for (var cell : form.cells()) {
                var placed = TalismanArrayLayout.world(root, front, cell.local());
                assertEquals(cell.local(), TalismanArrayLayout.local(root, front, placed));
                if (cell.outlet() != null) {
                    var adjacent = TalismanArrayLayout.world(root, front, cell.local().relative(cell.outlet()));
                    assertEquals(adjacent, placed.relative(cell.outward(front)));
                }
            }
        }
    }
}
