package com.example.yuanxian.worldplan.roads;

import com.example.yuanxian.sect.LiftGateBlock;
import com.example.yuanxian.sect.SectCourtContent;
import com.example.yuanxian.worldplan.WorldPlan;
import com.example.yuanxian.worldplan.roads.RoadPlan.Cell;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;

/** 地形避让、区块施工和原生读回共用同一个截面。桥下和洞顶未占用的高度不清空。 */
record RoadConstruction(Kind kind, int low, int high, RoadTower tower) {
    enum Kind { ROAD, DECK, PIER, GALLERY, TOWER }

    /** 按沿路里程布置两侧墩脚，换层后重新起算，避免正交路恰好沿着网格线长出连续石墙。 */
    static LongSet supports(List<RoadLayout.Route> routes, RoadRules rules) {
        var positions = new LongOpenHashSet();
        for (var route : routes) {
            var line = route.points();
            double length = rules.bridgePierSpacing;
            for (int i = 0; i + 1 < line.size(); i++) {
                var a = line.get(i);
                var b = line.get(i + 1);
                int dx = b.x() - a.x(), dz = b.z() - a.z();
                double step = StrictMath.hypot(dx, dz);
                if (step > 2) {
                    length = rules.bridgePierSpacing;
                    continue;
                }
                if (length + step > rules.bridgePierSpacing) {
                    int r = route.width / 2;
                    positions.add(Cell.key(a.x() - dz * r, a.z() + dx * r));
                    positions.add(Cell.key(a.x() + dz * r, a.z() - dx * r));
                    length = 0;
                }
                length += step;
            }
        }
        return positions;
    }

    static RoadConstruction section(WorldPlan world, RoadRules rules, Cell c, RoadTower tower, boolean pier) {
        int ground = world.surfaceY(c.x(), c.z());
        if (tower != null) return new RoadConstruction(Kind.TOWER,
                Math.min(ground, tower.lowY() - 1) - rules.foundationDepth, tower.highY() + 6, tower);
        int base = c.baseY() - rules.foundationDepth;
        int low = Math.min(ground - rules.foundationDepth, base);
        int cover = ground - c.floorY();
        if (c.band() < 3 && cover >= rules.engineering.galleryCover())
            return new RoadConstruction(Kind.GALLERY, base, c.floorY() + rules.clearance + 2, null);
        int top = RoadPaver.high(world, rules, c, ground);
        if (c.band() < 3 && (c.feet2() - 2 * ground >= 2 * rules.engineering.trestleDrop()
                || world.rules().seaLevel - ground > rules.maxWaterDepth))
            return new RoadConstruction(pier ? Kind.PIER : Kind.DECK, pier ? low : base, top, null);
        return new RoadConstruction(Kind.ROAD, low, top, null);
    }

    BlockState[] blocks(WorldPlan world, RoadRules rules, Cell c, RoadDirections.Guide sign) {
        if (tower != null) return RoadTowerBlocks.column(world, rules, tower, c, low, high);
        var pavement = RoadPaver.expected(world, rules, c, sign);
        var blocks = new BlockState[high - low + 1];
        for (int y = low; y <= high; y++) blocks[y - low] = pavement.at(y);
        if (kind == Kind.ROAD) return blocks;
        if (kind == Kind.GALLERY) {
            // 双层拱顶在半格坡和整格交界处至少重合一层。石缘外墙封住洞侧，开放的一侧保留护栏。
            int crown = high - 1;
            if (c.band() == 2 && !c.obstructed()) {
                for (int y = c.floorY() + 1; y < crown; y++) blocks[y - low] = Blocks.STONE_BRICKS.defaultBlockState();
            }
            boolean lamp = c.band() == 0 && Math.floorMod(c.x() + 2 * c.z(), rules.bridgePierSpacing) == 0;
            blocks[crown - low] = (lamp ? Blocks.OCHRE_FROGLIGHT : Blocks.DEEPSLATE_BRICKS).defaultBlockState();
            blocks[high - low] = Blocks.STONE_BRICKS.defaultBlockState();
            return blocks;
        }
        for (int y = low; y < c.baseY(); y++) {
            boolean head = y >= c.baseY() - rules.foundationDepth;
            blocks[y - low] = (head ? Blocks.STRIPPED_DARK_OAK_LOG : Blocks.STONE_BRICKS).defaultBlockState();
        }
        blocks[c.floorY() - low] = surface(world, rules, c);
        return blocks;
    }

    /** 区块铺设和通行检查共用桥面换材规则；阶楼逐个踏面调用。 */
    BlockState surface(WorldPlan world, RoadRules rules, Cell c) {
        if ((kind == Kind.DECK || kind == Kind.PIER) && c.band() < 2 && c.stairFacing() == null && !c.cut().split()) {
            boolean edge = c.band() == 1;
            return c.feet2() % 2 == 0
                    ? (edge ? Blocks.DARK_OAK_PLANKS : Blocks.SPRUCE_PLANKS).defaultBlockState()
                    : (edge ? Blocks.DARK_OAK_SLAB : Blocks.SPRUCE_SLAB).defaultBlockState()
                        .setValue(SlabBlock.TYPE, SlabType.BOTTOM);
        }
        return RoadPaver.surface(world, rules, c);
    }

    void verify(ServerLevel level, WorldPlan world, RoadRules rules, Cell c, RoadDirections.Guide sign) {
        if (kind == Kind.ROAD) {
            RoadPaver.verifyPavement(level, world, rules, c);
            return;
        }
        var expected = blocks(world, rules, c, sign);
        for (int y = low; y <= high; y++) {
            var pos = new BlockPos(c.x(), y, c.z());
            var actual = level.getBlockState(pos);
            if (actual.is(SectCourtContent.LIFT_GATE.get())) actual = actual.setValue(LiftGateBlock.OPEN, false);
            if (!actual.equals(expected[y - low]))
                throw new IllegalStateException("桥廊或阶楼断面不符：" + pos.toShortString()
                        + "，预期 " + expected[y - low] + "，实际 " + actual);
        }
        if (tower != null) {
            for (var tread : tower.treads(tower.u(c.x(), c.z()), tower.v(c.x(), c.z())))
                RoadPaver.verify(level, tread, rules.clearance);
        } else if (c.band() < 2) RoadPaver.verify(level, c, rules.clearance);
    }
}
