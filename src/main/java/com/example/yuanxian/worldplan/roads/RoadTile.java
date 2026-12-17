package com.example.yuanxian.worldplan.roads;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Direction;
import static com.example.yuanxian.worldplan.roads.RoadPlan.Cell;

/**
 * 一层斜拼石的四个三角柱。一个三角形占四位：0 为空，其余按材质依次为半格和整格。
 * 目录只收录实际会用到的组合。客户端、碰撞和按层写入共用同一个编号。
 */
public record RoadTile(int sections) {
    public static final int FLAGSTONE = 0, SETTS = 1, ASHLAR = 2, GRASS = 3, SAND = 4, SNOW = 5, DEEPSLATE = 6;
    private static final List<Direction> SIDES = List.of(Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST);
    private static final Map<RoadTile, Integer> IDS = new LinkedHashMap<>();
    public static final List<RoadTile> TILES;

    static {
        for (var cut : RoadCut.values()) {
            if (!cut.split()) continue;
            for (int band = FLAGSTONE; band <= ASHLAR; band++) {
                for (int feet2 = 2; feet2 <= 3; feet2++) {
                    if (!cut.supports(band, feet2)) continue;
                    var cell = new Cell(0, 0, feet2, false, band, -1, null, cut);
                    for (int y = cell.baseY(); y <= cell.floorY(); y++) {
                        for (int ground = GRASS; ground <= DEEPSLATE; ground++) {
                            IDS.putIfAbsent(layer(cell, y, ground), IDS.size());
                        }
                    }
                }
            }
        }
        TILES = List.copyOf(IDS.keySet());
    }

    static int ground(String id) {
        return switch (id) {
            case "minecraft:grass_block" -> GRASS;
            case "minecraft:sand" -> SAND;
            case "minecraft:snow_block" -> SNOW;
            case "minecraft:deepslate" -> DEEPSLATE;
            default -> throw new IllegalArgumentException("斜拼石不支持这种缓坡地表：" + id);
        };
    }

    public static RoadTile layer(Cell cell, int y, int ground) {
        int bits = 0;
        for (int i = 0; i < SIDES.size(); i++) {
            Direction side = SIDES.get(i);
            int height = Math.min(2, cell.edge2(side) - y * 2);
            if (height <= 0) continue;
            int band = cell.cut().band(cell.band(), side);
            int material = band == 3 ? ground : band;
            bits |= (material * 2 + height) << (4 * i);
        }
        if (bits == 0) throw new IllegalArgumentException("空的斜拼石层");
        return new RoadTile(bits);
    }

    private int section(int side) { return (sections >>> (4 * side)) & 15; }
    public int height(int side) {
        int value = section(side);
        if (value == 0) return 0;
        return (value & 1) == 1 ? 1 : 2;
    }
    public int material(int side) { return (section(side) - 1) >> 1; }
    public int maxHeight() { return Math.max(Math.max(height(0), height(1)), Math.max(height(2), height(3))); }

    // 只供碰撞采样。落在斜切边上的像素取相邻较高一侧，跨格时不留下细缝。
    int collisionHeight(int x, int z) {
        int distance = Math.min(Math.min(x, 15 - x), Math.min(z, 15 - z));
        int result = 0;
        if (z == distance) result = height(0);
        if (15 - x == distance) result = Math.max(result, height(1));
        if (15 - z == distance) result = Math.max(result, height(2));
        if (x == distance) result = Math.max(result, height(3));
        return result;
    }

    RoadTile transform(java.util.function.UnaryOperator<Direction> transform) {
        int bits = 0;
        for (int i = 0; i < SIDES.size(); i++) {
            int target = SIDES.indexOf(transform.apply(SIDES.get(i)));
            bits |= section(i) << (4 * target);
        }
        return new RoadTile(bits);
    }

    int id() { return IDS.get(this); }
}
