package com.example.yuanxian.worldplan.landmark;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public final class DonghuangStones {
    private static final List<Vec3> CENTERS = List.of(centerOf(-1), centerOf(1));

    private DonghuangStones() {}

    public static Vec3 center(int side) {
        return CENTERS.get(side);
    }

    private static Vec3 centerOf(int sign) {
        var cells = LandmarkPattern.get(LandmarkKind.DONGHUANG.ordinal()).cells().stream()
                .filter(cell -> cell.rubbingStone() && cell.x() * sign > 0).toList();
        if (cells.isEmpty()) throw new IllegalStateException("古剑台缺少拓纹石");
        var x = cells.stream().mapToInt(LandmarkPattern.Cell::x).summaryStatistics();
        var z = cells.stream().mapToInt(LandmarkPattern.Cell::z).summaryStatistics();
        int top = cells.stream().mapToInt(LandmarkPattern.Cell::y).max().orElseThrow() + 1;
        return new Vec3((x.getMin()+x.getMax()+1)*.5, top, (z.getMin()+z.getMax()+1)*.5);
    }

    static @Nullable BlockPos findAnchor(Level level, BlockPos stone, BlockState state) {
        var cell = LandmarkPattern.cell(state,stone);
        if (cell == null || !cell.rubbingStone()) return null;
        BlockPos root = cell.anchor(stone);
        var anchor = LandmarkAnchor.find(level,root,LandmarkKind.DONGHUANG);
        return anchor != null && anchor.ready(false) ? root : null;
    }
}
