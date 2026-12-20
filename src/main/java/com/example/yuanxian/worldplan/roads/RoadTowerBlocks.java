package com.example.yuanxian.worldplan.roads;

import com.example.yuanxian.sect.LiftGateBlock;
import com.example.yuanxian.sect.LiftTerminalBlock;
import com.example.yuanxian.sect.SectCourtContent;
import com.example.yuanxian.worldplan.WorldPlan;
import com.example.yuanxian.worldplan.roads.RoadPlan.Cell;
import java.util.Arrays;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;

/** 石台基、双跑石阶、穿枋木架和筒瓦屋盖。井道在前平台外侧，所有楼层都有独立的固定步行面。 */
final class RoadTowerBlocks {
    private RoadTowerBlocks() {}

    static BlockState[] column(WorldPlan world, RoadRules rules, RoadTower tower, Cell c, int low, int high) {
        int u = tower.u(c.x(), c.z()), v = tower.v(c.x(), c.z());
        var blocks = new BlockState[high - low + 1];
        Arrays.fill(blocks, Blocks.AIR.defaultBlockState());
        int base = tower.lowY() - 1;
        Arrays.fill(blocks, 0, base - low + 1, Blocks.STONE_BRICKS.defaultBlockState());
        boolean outside = tower.perimeter(u, v) || v < tower.front();
        boolean divider = u == tower.width() && v > tower.radius() && v <= tower.radius() + tower.run();
        if (outside || divider) {
            for (int y = base; y <= tower.highY() + 3; y++)
                blocks[y - low] = frame(tower, u, v, y, divider);
            if (outside) gallery(blocks, low, tower, u, v, world.surfaceY(c.x(), c.z()));
        }
        roof(blocks, low, tower, u, v);
        if (tower.lift() && v <= tower.front() && Math.abs(u - tower.width()) <= 2)
            dock(blocks, low, tower, u, v);
        if (tower.door(u, v)) {
            int y = u == -1 ? tower.entryY() : tower.exitY();
            Arrays.fill(blocks, y - low, y - low + rules.clearance + 1, Blocks.AIR.defaultBlockState());
        }
        for (var tread : tower.treads(u, v)) {
            int floor = tread.floorY() - low;
            blocks[floor - 1] = beam(tower.along().getAxis());
            blocks[floor] = RoadPaver.surface(world, rules, tread);
        }
        if (!outside && !divider && v == tower.radius() + 1) {
            // 最下层的回程口和最上层的去程口没有下一跑，封住这两个临空边。
            int stop = u < tower.width() ? tower.exitY() : tower.entryY();
            Arrays.fill(blocks, stop - low - 1, stop - low + 2, Blocks.STONE_BRICKS.defaultBlockState());
        }
        return blocks;
    }

    /** 临谷一侧做成逐跑抬高的敞廊。转台的上下两层各有自己的外梁和栏板，贴山处保留衬墙。 */
    private static void gallery(BlockState[] blocks, int low, RoadTower t, int u, int v, int ground) {
        int valley = t.entryY() < t.exitY() ? -1 : t.right();
        boolean turn = v == t.back() && u > 0 && u < t.right() - 1 && u != t.width();
        boolean flight = u == valley && v > t.radius() + 1 && v < t.radius() + t.run()
                && v != t.radius() + t.run() / 2;
        if (!turn && !flight) return;
        int inner = turn ? u : u == -1 ? 0 : t.right() - 1;
        for (var tread : t.treads(inner, turn ? v - 1 : v)) {
            int floor = tread.floorY();
            if (ground > floor) continue;
            int at = floor - low;
            blocks[at] = beam(turn ? t.along().getAxis() : t.along().getClockWise().getAxis());
            blocks[at + 1] = Blocks.DARK_OAK_PLANKS.defaultBlockState();
            blocks[at + 2] = Blocks.DARK_OAK_SLAB.defaultBlockState();
            Arrays.fill(blocks, at + 3, Math.min(at + t.run() - 1, t.highY() + 4 - low), Blocks.AIR.defaultBlockState());
        }
    }

    private static BlockState frame(RoadTower t, int u, int v, int y, boolean divider) {
        int phase = Math.floorMod(y - t.lowY() + 1, t.run());
        boolean end = v == t.front() || v == t.back();
        boolean post = divider || v < t.front() || (end
                ? u == -1 || u == t.right() || u == t.width() || u == t.radius() || u == t.right() - t.radius() - 1
                : v == t.radius() + 1 || v == t.radius() + t.run() || v == t.radius() + t.run() / 2);
        if (post) {
            if (divider && (v == t.radius() + 1 || v == t.radius() + t.run())
                    && phase == (v == t.radius() + 1 ? 3 : (3 + t.run() / 2) % t.run()))
                return Blocks.OCHRE_FROGLIGHT.defaultBlockState();
            return y <= t.lowY() ? Blocks.STONE_BRICKS.defaultBlockState() : Blocks.DARK_OAK_LOG.defaultBlockState();
        }
        if (phase == 0 || phase == t.run() / 2)
            return beam(end ? t.along().getAxis() : t.along().getClockWise().getAxis());
        if (phase == 1 || phase == t.run() / 2 + 1) return Blocks.SPRUCE_PLANKS.defaultBlockState();
        return Blocks.LIGHT_GRAY_STAINED_GLASS.defaultBlockState();
    }

    private static BlockState beam(Direction.Axis axis) {
        return Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, axis);
    }

    private static void roof(BlockState[] blocks, int low, RoadTower t, int u, int v) {
        int ridge = t.width() + 1 - Math.abs(u - t.width());
        int y = t.highY() + 4 - low;
        blocks[y] = beam(t.along().getAxis());
        if (ridge >= t.radius() && v >= t.front()) blocks[y + 1] = Blocks.DEEPSLATE_TILES.defaultBlockState();
        else blocks[y] = Blocks.DEEPSLATE_TILES.defaultBlockState();
        if (u == t.width() && v >= t.front()) blocks[y + 2] = Blocks.POLISHED_DEEPSLATE.defaultBlockState();
    }

    private static void dock(BlockState[] blocks, int low, RoadTower t, int u, int v) {
        var facing = t.along().getCounterClockWise();
        if (t.shaft(u, v)) {
            Arrays.fill(blocks, t.lowY() - 1 - low, t.highY() + 3 - low, Blocks.AIR.defaultBlockState());
            return;
        }
        if (v < t.front() - 1) return;
        boolean terminal = u == t.width() - 2;
        if (!terminal && Math.abs(u - t.width()) > 1) return;
        for (int y : new int[]{t.lowY(), t.highY()}) {
            int at = y - low;
            blocks[at - 1] = Blocks.STONE_BRICKS.defaultBlockState();
            Arrays.fill(blocks, at, at + 3, Blocks.AIR.defaultBlockState());
            if (terminal && v == t.front()) {
                blocks[at] = SectCourtContent.LIFT_TERMINAL.get().defaultBlockState()
                        .setValue(LiftTerminalBlock.FACING, facing).setValue(LiftTerminalBlock.WIDE, true)
                        .setValue(LiftTerminalBlock.UPPER, y == t.highY());
            } else if (!terminal && v == t.front() - 1) {
                blocks[at] = SectCourtContent.LIFT_GATE.get().defaultBlockState()
                        .setValue(LiftGateBlock.FACING, facing).setValue(LiftGateBlock.OPEN, false);
            }
        }
    }
}
