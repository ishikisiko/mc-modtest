package com.example.yuanxian.worldplan.roads;

import com.example.yuanxian.block.ModBlocks;
import com.example.yuanxian.streetfurniture.StreetFurnitureBlock;
import com.example.yuanxian.streetfurniture.StreetFurnitureCatalog;
import com.google.gson.JsonParser;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

/** 石构件与路牌的碰撞盒由各自模型生成；街灯沿用街景目录的分格和光照。 */
final class RoadFittings {
    static final String SIGN;
    static final String STONE;
    private static final Map<String, VoxelShape> SHAPES;

    static {
        var shapes = new HashMap<String, VoxelShape>();
        try (var input = RoadFittings.class.getResourceAsStream("/data/yuanxian/roads/fittings.json")) {
            if (input == null) throw new IllegalStateException("缺少路口设施目录");
            var data = JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject();
            SIGN = data.get("sign").getAsString();
            STONE = data.get("stone").getAsString();
            for (var entry : data.getAsJsonObject("shapes").entrySet()) {
                VoxelShape shape = Shapes.empty();
                for (var value : entry.getValue().getAsJsonArray()) {
                    var b = value.getAsJsonArray();
                    var box = new StreetFurnitureCatalog.Box(b.get(0).getAsDouble(), b.get(1).getAsDouble(),
                            b.get(2).getAsDouble(), b.get(3).getAsDouble(), b.get(4).getAsDouble(), b.get(5).getAsDouble());
                    shape = Shapes.or(shape, box.shape());
                }
                shapes.put(entry.getKey(), shape.optimize());
            }
        } catch (IOException e) {
            throw new IllegalStateException("路口设施目录读取失败", e);
        }
        SHAPES = Map.copyOf(shapes);
    }

    private RoadFittings() {}

    static VoxelShape shape(String key) {
        var shape = SHAPES.get(key);
        if (shape == null || shape.isEmpty()) throw new IllegalArgumentException("路口设施缺少碰撞盒：" + key);
        return shape;
    }

    static List<BlockState> above(RoadPlan.Cell cell, RoadDirections.Guide guide) {
        return switch (cell.fixture()) {
            case NONE -> cell.rail() < 0 ? List.of() : List.of(RoadPaver.guardState(cell));
            case SIGNPOST -> {
                if (guide == null || guide.mask() == 0) throw new IllegalStateException("指路牌缺少有效去向");
                var sign = RoadContent.SIGNPOST.get();
                yield sign.parts(guide, cell.rail() >= 0 ? RoadPaver.guardState(cell) : sign.defaultBlockState());
            }
            case TALL_LAMP -> lamp(ModBlocks.TALL_STREET_LAMP.get());
            case LOW_LAMP -> lamp(ModBlocks.LOW_STREET_LAMP.get());
            case BOLLARD, BENCH_X, BENCH_Z, WALL_X, WALL_Z -> List.of(
                    RoadContent.HUB_STONE.get().defaultBlockState().setValue(RoadHubStoneBlock.CARVING, cell.fixture()));
        };
    }

    private static List<BlockState> lamp(StreetFurnitureBlock lamp) {
        return IntStream.range(0, lamp.family().height()).mapToObj(i -> lamp.state(i, Direction.NORTH, false)).toList();
    }
}
