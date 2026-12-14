package com.example.yuanxian.resources;

import com.google.gson.JsonArray;

import java.util.ArrayList;
import java.util.List;

/** 按 Z、X、Y 排序的竖直段。覆盖层里的状态 0 会挖空原有方块。 */
public record BlockRun(int x, int y, int z, int height, int material) {
    public static List<BlockRun> read(JsonArray values, int width, int height, int depth, int paletteSize, boolean overlay) {
        var runs = new ArrayList<BlockRun>(values.size());
        int previousColumn = -1;
        int previousEnd = 0;
        for (var value : values) {
            var row = value.getAsJsonArray();
            if (row.size() != 5) throw new IllegalArgumentException("结构竖直段格式无效");
            var run = new BlockRun(row.get(0).getAsInt(), row.get(1).getAsInt(), row.get(2).getAsInt(),
                    row.get(3).getAsInt(), row.get(4).getAsInt());
            if (run.x < 0 || run.x >= width || run.z < 0 || run.z >= depth || run.y < 0
                    || run.height < 1 || run.height > height - run.y
                    || run.material < (overlay ? 0 : 1) || run.material >= paletteSize)
                throw new IllegalArgumentException("结构竖直段越界：" + run);
            int column = run.column(width);
            if (column < previousColumn || column == previousColumn && run.y < previousEnd)
                throw new IllegalArgumentException("结构竖直段错序或重叠：" + run);
            previousColumn = column;
            previousEnd = run.y + run.height;
            runs.add(run);
        }
        if (runs.isEmpty()) throw new IllegalArgumentException("结构竖直段为空");
        return List.copyOf(runs);
    }

    public int column(int width) {
        return z * width + x;
    }
}
