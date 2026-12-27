package com.example.yuanxian.orchard;

import com.example.yuanxian.wilderness.runtime.WildernessRuntime;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.phys.shapes.CollisionContext;

/** 城内、野生和树苗共用树形。水只影响坐果方向。 */
final class WangquanTree extends Feature<NoneFeatureConfiguration> {
    private static final JsonObject DATA = OrchardRules.read("wangquan");
    private static final JsonObject FRUIT = DATA.getAsJsonObject("fruit");
    private static final int RANGE = DATA.get("radius").getAsInt();
    private static final int HEIGHT = DATA.get("water_height").getAsInt();
    static final int HARVEST = FRUIT.get("harvest").getAsInt();
    static final int RIPEN = FRUIT.get("ripen_roll").getAsInt();
    private static final int SET = FRUIT.get("set_roll").getAsInt();

    private record Form(Map<BlockPos, BlockState> cells, Map<Direction, List<BlockPos>> tips) {}

    // 方块注册后再解析状态，食物属性在物品注册时已可读。
    private static final class Shapes {
        static final List<Form> ALL = forms();
        static final List<BlockPos> SEARCH = searchOrder();
    }

    WangquanTree() { super(NoneFeatureConfiguration.CODEC); }

    static FoodProperties food() {
        return new FoodProperties.Builder().nutrition(FRUIT.get("nutrition").getAsInt())
                .saturationModifier(FRUIT.get("saturation").getAsFloat()).build();
    }

    static boolean sand(BlockState state) {
        return state.is(Blocks.SAND) || state.is(Blocks.RED_SAND);
    }

    private static BlockPos point(JsonArray row) {
        return new BlockPos(row.get(0).getAsInt(), row.get(1).getAsInt(), row.get(2).getAsInt());
    }

    private static List<Form> forms() {
        var forms = new ArrayList<Form>();
        for (var entry : DATA.getAsJsonArray("forms")) {
            var row = entry.getAsJsonObject();
            var palette = new ArrayList<BlockState>();
            for (var value : row.getAsJsonArray("palette")) {
                try {
                    palette.add(BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK.asLookup(), value.getAsString(), false).blockState());
                } catch (Exception e) {
                    throw new IllegalStateException("望泉枣树形包含未知方块：" + value, e);
                }
            }
            var cells = new LinkedHashMap<BlockPos, BlockState>();
            for (var value : row.getAsJsonArray("cells")) {
                var cell = value.getAsJsonArray();
                cells.put(point(cell), palette.get(cell.get(3).getAsInt()));
            }
            var tips = new EnumMap<Direction, List<BlockPos>>(Direction.class);
            for (var direction : Direction.Plane.HORIZONTAL) {
                var points = new ArrayList<BlockPos>();
                for (var value : row.getAsJsonObject("fruit").getAsJsonArray(direction.getName())) {
                    points.add(point(value.getAsJsonArray()));
                }
                tips.put(direction, List.copyOf(points));
            }
            forms.add(new Form(cells, tips));
        }
        if (forms.size() != 4) throw new IllegalArgumentException("望泉枣缺少朝向");
        return List.copyOf(forms);
    }

    @Override public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        var level = context.level();
        BlockPos root = context.origin();
        if (!sand(level.getBlockState(root.below()))) return false;
        if (!(level instanceof ServerLevel) && WildernessRuntime.regionAt(level.getLevel(), root).filter("ximo"::equals).isEmpty())
            return false;
        var forms = Shapes.ALL;
        var tree = forms.get(context.random().nextInt(forms.size()));
        var changes = new LinkedHashMap<BlockPos, BlockState>();
        var original = new LinkedHashMap<BlockPos, BlockState>();
        for (var cell : tree.cells.entrySet()) {
            BlockPos pos = root.offset(cell.getKey());
            if (!OrchardPlacement.accessible(level, pos)) return false;
            var state = level.getBlockState(pos);
            if (!state.isAir()) return false;
            if (level instanceof ServerLevel server && !server.isUnobstructed(cell.getValue(), pos, CollisionContext.empty()))
                return false;
            original.put(pos, state);
            changes.put(pos, cell.getValue());
        }
        return OrchardPlacement.commit(level, original, changes);
    }

    private static List<BlockPos> searchOrder() {
        var offsets = new ArrayList<BlockPos>();
        for (int x = -RANGE; x <= RANGE; x++) for (int z = -RANGE; z <= RANGE; z++) {
            if (x*x + z*z <= RANGE*RANGE) offsets.add(new BlockPos(x, 0, z));
        }
        offsets.sort(Comparator.comparingDouble(p -> p.distSqr(BlockPos.ZERO)));
        return List.copyOf(offsets);
    }

    private static boolean openWater(ServerLevel level, BlockPos pos) {
        var water = level.getBlockState(pos);
        return water.is(Blocks.WATER) && water.getFluidState().isSource()
                && level.getHeight(Heightmap.Types.WORLD_SURFACE, pos.getX(), pos.getZ()) == pos.getY()+1;
    }

    static Direction waterside(ServerLevel level, BlockPos root) {
        for (var offset : Shapes.SEARCH) {
            int x = root.getX()+offset.getX(), z = root.getZ()+offset.getZ();
            int y = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z)-1;
            if (Math.abs(y-(root.getY()-1)) > HEIGHT) continue;
            var pos = new BlockPos(x, y, z);
            if (!openWater(level, pos)) continue;
            for (Direction side : Direction.Plane.HORIZONTAL) {
                Direction next = side.getClockWise();
                if (openWater(level, pos.relative(side)) && openWater(level, pos.relative(next))
                        && openWater(level, pos.relative(side).relative(next))) {
                    if (Math.abs(offset.getX()) >= Math.abs(offset.getZ())) return offset.getX() > 0 ? Direction.EAST : Direction.WEST;
                    return offset.getZ() > 0 ? Direction.SOUTH : Direction.NORTH;
                }
            }
        }
        return null;
    }

    static void bear(ServerLevel level, BlockPos root, int form, RandomSource random) {
        if (form < 1 || random.nextInt(SET) != 0 || !sand(level.getBlockState(root.below())) || !level.isAreaLoaded(root, RANGE+1)) return;
        var tree = Shapes.ALL.get(form-1);
        for (var branch : tree.tips.values()) for (var tip : branch) {
            if (level.getBlockState(root.offset(tip)).is(OrchardContent.DATE_CLUSTER.get())) return;
        }
        Direction direction = waterside(level, root);
        if (direction == null) return;
        for (var tip : tree.tips.get(direction)) {
            var pos = root.offset(tip);
            if (!level.isEmptyBlock(pos) || !WangquanBlocks.Cluster.supports(level.getBlockState(pos.above()))) continue;
            level.setBlock(pos, OrchardContent.DATE_CLUSTER.get().defaultBlockState(), 3);
        }
    }
}
