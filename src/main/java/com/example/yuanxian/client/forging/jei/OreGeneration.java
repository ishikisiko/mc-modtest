package com.example.yuanxian.client.forging.jei;

import com.example.yuanxian.resources.BuiltinResources;
import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;

/** Index of generation attempts, not a simulated count of successful ore placements. */
public record OreGeneration(String id, String tool, String mode, List<Band> bands, Band ordinary, List<Drop> drops,
                            String ingot, String hint, List<Area> areas) {
    private static final String FILE = "data/yuanxian/forging/ore_guide.json";

    public record Area(String region, List<String> biomes) {}
    public record Drop(String block, String item, String tool, int min, int max, boolean silk, boolean fortune) {
        String amount() { return min == max ? String.valueOf(min) : min + "–" + max; }
    }

    public record Band(int low, int high, int attempts, int rarity, int size, boolean triangle) {
        public Band {
            if (low > high || attempts <= 0 || rarity <= 0 || size <= 0)
                throw new IllegalArgumentException("Invalid mineral placement");
        }

        double weight(int coordinate) {
            if (coordinate < low || coordinate > high) return 0;
            double count = (double) attempts / rarity;
            int width = high - low;
            if (!triangle) return count / (width + 1);
            // Vanilla's zero-plateau trapezoid adds two independent inclusive uniform rolls.
            int half = width / 2;
            int pairs = Math.min(coordinate - low, high - coordinate) + 1;
            return count * pairs / ((half + 1) * (width - half + 1));
        }

        String frequency() {
            return rarity == 1 ? attempts + " 次/区块" : "每区块 1/" + rarity + " 机会";
        }
    }

    public OreGeneration {
        bands = List.copyOf(bands);
        drops = List.copyOf(drops);
        areas = List.copyOf(areas);
        if (bands.isEmpty() || drops.isEmpty() || drops.size() > 3
                || ordinary != null && (bands.size() != 1 || !mode.equals("depth") || areas.isEmpty())
                || !drops.getFirst().block().equals("yuanxian:" + id)) {
            throw new IllegalArgumentException("Invalid ore guide entry: " + id);
        }
    }

    static List<OreGeneration> all() {
        try (var stream = BuiltinResources.open(FILE);
             var reader = new InputStreamReader(Objects.requireNonNull(stream, FILE), StandardCharsets.UTF_8)) {
            return List.of(new Gson().fromJson(reader, OreGeneration[].class));
        } catch (IOException error) {
            throw new IllegalStateException("Cannot load " + FILE, error);
        }
    }

    List<Drop> products() {
        var byItem = new LinkedHashMap<String, Drop>();
        for (var drop : drops) {
            if (drop.item().startsWith("yuanxian:") && !drop.item().equals(drop.block()))
                byItem.putIfAbsent(drop.item(), drop);
        }
        return List.copyOf(byItem.values());
    }

    double weight(int coordinate) {
        double value = 0;
        for (var band : bands) value += band.weight(coordinate);
        return value;
    }

    boolean water() { return mode.equals("seabed") || mode.equals("shore"); }

    String unit() {
        return switch (mode) {
            case "height" -> "起点 Y";
            case "depth" -> "地表下";
            case "seabed" -> "向下搜寻水底";
            case "shore" -> "岸边水深";
            default -> throw new IllegalArgumentException(mode);
        };
    }

    String description() {
        if (ordinary != null) return "普通：主世界其他群系";
        var first = bands.getFirst();
        return bands.size() > 1 ? "低、中、高三层，悬停查看" :
                unit() + " " + first.low() + " ～ " + first.high() + (mode.equals("height") ? "" : " 格");
    }

    String toolName() { return toolName(tool); }

    static String toolName(String tool) {
        return switch (tool) {
            case "wood" -> "木镐";
            case "netherite" -> "下界合金镐";
            case "poyue" -> "破岳级镐";
            case "diamond" -> "钻石镐";
            case "iron" -> "铁镐";
            case "stone" -> "石镐";
            case "shovel" -> "推荐铲";
            default -> throw new IllegalArgumentException(tool);
        };
    }

    int axisStart() { return mode.equals("height") ? -64 : 0; }
    int axisEnd() {
        if (mode.equals("height")) return bands.stream().anyMatch(b -> b.high() > 128) ? 319 : 128;
        return mode.equals("shore") ? Math.max(2, bands.getFirst().high()+1) : 64;
    }
}
