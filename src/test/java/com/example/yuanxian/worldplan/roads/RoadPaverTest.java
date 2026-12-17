package com.example.yuanxian.worldplan.roads;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RoadPaverTest {
    @Test void quarteredCurbFillsBothLayersWithoutCoveringTheLowTread() {
        var c = new RoadPlan.Cell(15, -1, 160, false, 1, -1, null, RoadCut.NE_SE);
        assertEquals(79, c.baseY());
        assertEquals(80, c.floorY());
        var bottom = RoadTile.layer(c, 79, RoadTile.GRASS);
        var top = RoadTile.layer(c, 80, RoadTile.GRASS);
        assertEquals(1, bottom.height(3));
        assertEquals(RoadTile.SETTS, bottom.material(3));
        assertEquals(2, bottom.height(1));
        assertEquals(1, top.height(1));
        assertEquals(RoadTile.ASHLAR, top.material(1));
        assertEquals(0, top.height(0) + top.height(2) + top.height(3));
        assertTrue(RoadPaver.matches(c, 79, bottom));
        assertTrue(RoadPaver.matches(c, 80, top));
        assertFalse(RoadPaver.matches(c, 79, top));
        assertFalse(RoadPaver.matches(c, 80, top.transform(Rotation.CLOCKWISE_90::rotate)));
    }

    @Test void everyTileSurvivesLayerReadbackAndCollisionFollowsTheFourTreads() {
        Direction[] sides = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
        for (var cut : RoadCut.values()) for (int band = 0; band <= 2; band++) {
            for (int feet : new int[]{-1, 0, 160, 161}) {
                if (!cut.split() || !cut.supports(band, feet)) continue;
                var c = new RoadPlan.Cell(-16, 31, feet, false, band, -1, null, cut);
                for (int ground = RoadTile.GRASS; ground <= RoadTile.DEEPSLATE; ground++) {
                    assertTrue(c.floorY() - c.baseY() <= 1);
                    RoadTile bottom = RoadTile.layer(c, c.baseY(), ground);
                    RoadTile top = RoadTile.layer(c, c.floorY(), ground);
                    for (var tile : java.util.List.of(bottom, top)) {
                        assertEquals(tile, RoadTile.TILES.get(tile.id()));
                        assertEquals(tile, tile.transform(Rotation.CLOCKWISE_90::rotate)
                                .transform(Rotation.COUNTERCLOCKWISE_90::rotate));
                        assertNotNull(RoadTile.TILES.get(tile.transform(Direction::getOpposite).id()));
                    }
                    for (int i = 0; i < sides.length; i++) {
                        int full = c.baseY() * 2 + bottom.height(i);
                        if (c.floorY() != c.baseY()) {
                            if (top.height(i) > 0) assertEquals(2, bottom.height(i));
                            full += top.height(i);
                        }
                        assertEquals(c.edge2(sides[i]), full);
                    }
                    for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                        int support = bottom.collisionHeight(x,z);
                        assertTrue(support > 0);
                        if (c.baseY() < c.floorY() && top.collisionHeight(x,z) > 0) assertEquals(2, support);
                    }
                }
            }
        }
    }

    @Test void structureFoundationsBelowDeclaredHeightStillProtectTheirColumns() {
        var box=new BoundingBox(6224,86,-1536,6238,95,-1525);
        var foundation=new BlockPos(6232,84,-1525);
        assertFalse(box.isInside(foundation));assertTrue(RoadPaver.coversColumn(box,foundation));
        assertFalse(RoadPaver.coversColumn(box,new BlockPos(6239,84,-1525)));
    }
}
