package com.example.yuanxian.housing;

import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;

/** 同一份分列施工单决定初始岛形、落脚石坪和可建范围。所有上界均为开区间。 */
record IslandPlan(int width, int depth, int height, int spacing, int perRow, int houseZ,
                  int blocksPerTick, int timeout, int rescueY, BlockPos arrival, Pad landing,
                  BlockPos low, BlockPos high, List<Run> runs) {
    record Run(int x, int z, int from, int to, BlockState state) {}
    record Pad(int minX, int minZ, int maxX, int maxZ) {
        boolean contains(int x, int z) {
            return x >= minX && x < maxX && z >= minZ && z < maxZ;
        }
    }
    private static final class Holder { static final IslandPlan PLAN = load(); }
    static IslandPlan get() { return Holder.PLAN; }

    BlockPos origin(int index) {
        return new BlockPos(Math.multiplyExact(index % perRow, spacing), height,
                Math.multiplyExact(index / perRow, spacing));
    }

    List<ChunkPos> flatChunks(int index) {
        var base = origin(index);
        return ChunkPos.rangeClosed(new ChunkPos(base), new ChunkPos(base.offset(width - 1, 0, depth - 1))).toList();
    }

    BlockPos steward() {
        return new BlockPos(landing.maxX - 2, 0, arrival.getZ());
    }

    BlockPos waystone() {
        return new BlockPos(landing.minX + 1, 0, arrival.getZ());
    }

    boolean nearLanding(BlockPos base, BlockPos p) {
        int x = p.getX() - base.getX(), z = p.getZ() - base.getZ();
        return Math.abs(p.getY() - base.getY()) <= 5
                && x >= landing.minX - 5 && x < landing.maxX + 5
                && z >= landing.minZ - 5 && z < landing.maxZ + 5;
    }

    boolean fits(HousingTemplates.Info info, int turn, int x, int z) {
        if (turn < 0 || turn > 3 || x < 0 || z < landing.maxZ) return false;
        int w = turn % 2 == 0 ? info.width() : info.depth();
        int d = turn % 2 == 0 ? info.depth() : info.width();
        return x <= width - w && z <= depth - d;
    }

    private static IslandPlan load() {
        var bytes = HousingTemplates.read("yuanxian:housing/island.json", 4 * 1024 * 1024);
        var root = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
        var palette = HousingTemplates.palette(root);
        var a = root.getAsJsonArray("landing");
        var pad = new Pad(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt(), a.get(3).getAsInt());
        var arrival = HousingTemplates.point(root.getAsJsonArray("arrival"));
        int width = root.get("width").getAsInt(), depth = root.get("depth").getAsInt();
        int height = root.get("height").getAsInt(), spacing = root.get("spacing").getAsInt();
        int perRow = root.get("per_row").getAsInt(), houseZ = root.get("house_z").getAsInt();
        int budget = root.get("blocks_per_tick").getAsInt(), timeout = root.get("load_timeout_ticks").getAsInt();
        int rescueY = root.get("rescue_y").getAsInt();
        if (width < 1 || width > 128 || depth < 1 || depth > 128 || height < 32 || height > 224
                || spacing < 256 || spacing > 65536 || perRow < 1 || perRow > 1024
                || budget < 128 || budget > 65536 || timeout < 1 || rescueY < -64 || rescueY >= height
                || !pad.contains(arrival.getX(), arrival.getZ()) || arrival.getY() != 0
                || pad.minX < 0 || pad.minZ < 0 || pad.maxX > width || pad.maxZ > houseZ || houseZ > depth
                || pad.maxX - pad.minX < 5)
            throw new IllegalArgumentException("洞天岛距、石坪或施工参数无效");
        var runs = new ArrayList<Run>();
        BlockPos low = BlockPos.ZERO, high = BlockPos.ZERO;
        for (var row : root.getAsJsonArray("runs")) {
            var cells = row.getAsJsonArray();
            int x = cells.get(0).getAsInt(), z = cells.get(1).getAsInt();
            int from = cells.get(2).getAsInt(), to = cells.get(3).getAsInt();
            if (x < -64 || x >= width + 64 || z < -64 || z >= depth + 64
                    || from < -96 || to > 96 || from >= to || to - from > budget)
                throw new IllegalArgumentException("洞天岩层越界");
            runs.add(new Run(x, z, from, to, palette.get(cells.get(4).getAsInt())));
            low = new BlockPos(Math.min(low.getX(), x), Math.min(low.getY(), from), Math.min(low.getZ(), z));
            high = new BlockPos(Math.max(high.getX(), x), Math.max(high.getY(), to - 1), Math.max(high.getZ(), z));
        }
        if (runs.isEmpty() || height + low.getY() <= rescueY || height + high.getY() >= 320)
            throw new IllegalArgumentException("洞天施工单或救援高度无效");
        return new IslandPlan(width, depth, height, spacing, perRow, houseZ, budget, timeout, rescueY,
                arrival, pad, low, high, List.copyOf(runs));
    }
}
