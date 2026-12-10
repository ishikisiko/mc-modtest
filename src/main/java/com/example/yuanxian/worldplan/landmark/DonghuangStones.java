package com.example.yuanxian.worldplan.landmark;

import com.example.yuanxian.resources.BuiltinResources;
import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** Uses the stones already generated in the sword terrace. Coordinates are anchor-relative. */
public final class DonghuangStones {
    private static final String PATH = "data/yuanxian/capital_landmark/donghuang_stations.json";
    private record Layout(List<Vec3> centers, Map<Integer, List<BlockPos>> offsetsByFinish) {}
    private static class Holder { static final Layout LAYOUT = load(); }

    private DonghuangStones() {}

    public static Vec3 center(int side) {
        return Holder.LAYOUT.centers().get(side);
    }

    public static @Nullable BlockPos findAnchor(Level level, BlockPos stone, BlockState state) {
        if (!state.is(CapitalLandmarkContent.FINISH.get())) return null;
        int finish = state.getValue(CapitalLandmarkContent.Finish.FINISH);
        for (BlockPos offset : Holder.LAYOUT.offsetsByFinish().getOrDefault(finish, List.of())) {
            BlockPos anchor = stone.subtract(offset);
            if (isDonghuangAnchor(level, anchor)) return anchor;
        }
        return null;
    }

    static boolean isDonghuangAnchor(Level level, BlockPos anchor) {
        if (!level.hasChunkAt(anchor)) return false;
        return level.getBlockEntity(anchor) instanceof CapitalLandmarkContent.LightAnchor light
                && !light.isRemoved() && light.landmark() == 0;
    }

    private static Layout load() {
        try (var stream = BuiltinResources.open(PATH);
             var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            JsonArray layout = JsonParser.parseReader(reader).getAsJsonArray();
            if (layout.size() != 2) throw new IllegalStateException("Expected two Donghuang stones");
            List<Vec3> centers = new ArrayList<>(2);
            Map<Integer, List<BlockPos>> offsets = new HashMap<>();
            for (var json : layout) {
                var station = json.getAsJsonObject();
                var center = station.getAsJsonArray("center");
                centers.add(new Vec3(center.get(0).getAsDouble(), center.get(1).getAsDouble(), center.get(2).getAsDouble()));
                for (var entry : station.getAsJsonArray("blocks")) {
                    var cell = entry.getAsJsonArray();
                    offsets.computeIfAbsent(cell.get(3).getAsInt(), ignored -> new ArrayList<>())
                            .add(new BlockPos(cell.get(0).getAsInt(), cell.get(1).getAsInt(), cell.get(2).getAsInt()));
                }
            }
            offsets.replaceAll((finish, cells) -> List.copyOf(cells));
            return new Layout(List.copyOf(centers), Map.copyOf(offsets));
        } catch (IOException failure) {
            throw new IllegalStateException("Cannot read Donghuang rubbing stones", failure);
        }
    }
}
