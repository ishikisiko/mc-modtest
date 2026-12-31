package com.example.yuanxian.orchard;

import java.util.HashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Rotation;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class OrchardSanctuaryTest {
    @Test void rotatedTreesFitTheirCourtsEvenAcrossChunkBoundaries() {
        var origin = new BlockPos(-32, 71, 15);
        for (int tier = 1; tier <= 3; tier++) {
            var variants = new HashSet<OrchardCourt>();
            for (int draw = 0; draw < 2; draw++) {
                var court = OrchardCourt.choose(tier, draw);
                assertTrue(variants.add(court));
                assertSame(court, OrchardCourt.ALL.get(court.id));
                for (var rotation : Rotation.values()) {
                    var site = new OrchardSanctuary.Choice(court, rotation, origin);
                    var root = site.at(court.root);
                    var bounds = site.bounds();
                    var chunks = new HashSet<ChunkPos>();
                    var rotated = NingyuanTreePlan.get(tier, site.treeForm());
                    for (var cell : NingyuanTreePlan.get(tier, court.form).cells().keySet()) {
                        var world = site.at(court.root.offset(cell.x(), cell.y(), cell.z()));
                        var relative = world.subtract(root);
                        var transformed = new NingyuanTreePlan.Cell(relative.getX(), relative.getY(), relative.getZ());
                        assertTrue(rotated.cells().containsKey(transformed));
                        assertTrue(bounds.isInside(world));
                        chunks.add(new ChunkPos(world));

                        var column = site.column(world);
                        assertTrue(column.core());
                        int y = world.getY() - origin.getY();
                        assertTrue(column.ground() < y);
                        if (cell.y() == 0) assertEquals(y - 1, column.ground());
                        int[] runs = column.runs();
                        for (int i = 0; i < runs.length; i += 3) {
                            assertTrue(y < runs[i] || y > runs[i + 1], "树与秘境构件重叠：" + world);
                        }
                    }
                    assertTrue(chunks.size() > 1);
                }
            }
        }
    }

    @Test void entranceMeetsTheSurfaceAndSlopesStayBetweenNaturalAndAuthoredHeights() {
        for (var court : OrchardCourt.ALL) {
            var entry = court.column(court.entry);
            assertEquals(court.entry.getY() - 1, entry.ground());
            for (int x = court.lower.getX(); x <= court.upper.getX(); x++) {
                for (int z = court.lower.getZ(); z <= court.upper.getZ(); z++) {
                    var column = court.column(new BlockPos(x, 0, z));
                    if (column == null) continue;
                    for (int natural : new int[]{60, 104}) {
                        int ground = 70 + column.ground();
                        int actual = column.surface(70, natural);
                        if (column.core()) assertEquals(ground, actual);
                        assertTrue(actual >= Math.min(ground, natural) && actual <= Math.max(ground, natural));
                    }
                }
            }
        }
    }
}
