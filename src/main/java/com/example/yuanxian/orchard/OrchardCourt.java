package com.example.yuanxian.orchard;

import com.google.gson.Gson;
import com.google.gson.annotations.SerializedName;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;

/** 一处秘境的地坪、接坡和构件。树形与结果位置仍由 NingyuanTreePlan 决定。 */
final class OrchardCourt {
    private record Data(int tier, int[] root, int form, int[] entry, String[] palette, int[][] columns,
                        int apron, @SerializedName("max_relief") int relief) {}

    // 核心列保存若干组 [下界, 上界, 材质]，两端都包含在内。接坡列没有构件。
    record Column(int ground, double naturalWeight, int[] runs) {
        boolean core() { return runs.length > 0; }

        int surface(int origin, int natural) {
            int target = origin + ground;
            return (int) Math.round(target + (natural - target) * naturalWeight);
        }
    }

    static final List<OrchardCourt> ALL = load();
    private static final Map<Integer, List<OrchardCourt>> BY_TIER =
            ALL.stream().collect(Collectors.groupingBy(c -> c.tier));
    static final int MAX_REACH = ALL.stream().mapToInt(OrchardCourt::reach).max().orElseThrow();

    final int id, tier, form, apron, relief;
    final BlockPos root, entry, lower, upper;
    private final Column[][] columns;
    private final String[] materials;
    private final Map<Rotation, BlockState[]> palettes = new ConcurrentHashMap<>();

    private static List<OrchardCourt> load() {
        var data = new Gson().fromJson(OrchardRules.read("sanctuaries").get("layouts"), Data[].class);
        var courts = new ArrayList<OrchardCourt>();
        for (var row : data) courts.add(new OrchardCourt(courts.size(), row));
        return List.copyOf(courts);
    }

    static OrchardCourt choose(int tier, long draw) {
        var choices = BY_TIER.get(tier);
        return choices.get(Math.floorMod(draw, choices.size()));
    }

    private OrchardCourt(int id, Data data) {
        this.id = id;
        tier = data.tier;
        form = data.form;
        root = new BlockPos(data.root[0], data.root[1], data.root[2]);
        entry = new BlockPos(data.entry[0], data.entry[1], data.entry[2]);
        apron = data.apron;
        relief = data.relief;
        materials = data.palette;

        int x0 = root.getX(), x1 = x0, z0 = root.getZ(), z1 = z0;
        int y0 = entry.getY() - relief, y1 = entry.getY() + relief;
        for (var cell : NingyuanTreePlan.get(tier, form).cells().keySet()) {
            y1 = Math.max(y1, root.getY() + cell.y());
        }
        for (var row : data.columns) {
            x0 = Math.min(x0, row[0]);
            x1 = Math.max(x1, row[0]);
            z0 = Math.min(z0, row[1]);
            z1 = Math.max(z1, row[1]);
            y0 = Math.min(y0, row.length == 4 ? row[2] : row[4]);
            y1 = Math.max(y1, row[row.length - 2]);
        }
        lower = new BlockPos(x0, y0 - 3, z0);
        upper = new BlockPos(x1, y1, z1);
        columns = new Column[x1 - x0 + 1][z1 - z0 + 1];
        for (var row : data.columns) {
            double t = Math.sqrt(row[3]) / apron;
            columns[row[0] - x0][row[1] - z0] = new Column(row[2], t * t * (3 - 2 * t),
                    java.util.Arrays.copyOfRange(row, 4, row.length));
        }
    }

    private int reach() {
        return Math.max(Math.max(root.getX() - lower.getX(), upper.getX() - root.getX()),
                Math.max(root.getZ() - lower.getZ(), upper.getZ() - root.getZ()));
    }

    Column column(BlockPos local) {
        int x = local.getX() - lower.getX(), z = local.getZ() - lower.getZ();
        if (x < 0 || x >= columns.length || z < 0 || z >= columns[x].length) return null;
        return columns[x][z];
    }

    BlockState[] palette(RegistryAccess registries, Rotation turn) {
        return palettes.computeIfAbsent(turn, rotation -> {
            var blocks = registries.lookupOrThrow(Registries.BLOCK);
            var states = new BlockState[materials.length];
            for (int i = 0; i < states.length; i++) {
                try {
                    states[i] = BlockStateParser.parseForBlock(blocks, new StringReader(materials[i]), false)
                            .blockState().rotate(rotation);
                } catch (CommandSyntaxException e) {
                    throw new IllegalArgumentException("凝元果树秘境方块无效：" + materials[i], e);
                }
            }
            return states;
        });
    }
}
