package com.example.yuanxian.market;

import com.example.yuanxian.resources.BuiltinResources;
import com.example.yuanxian.worldplan.landmark.LandmarkSurfaceBlock;
import com.google.gson.Gson;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.BitSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.zip.GZIPInputStream;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 街坊细部随区块存放。城址对齐区块，页号加区块内列号能唯一定位构件，不依赖世界种子和高度。 */
public final class StreetBlock extends Block {
    private static final int COLUMNS = 16 * 16;
    private static final Map<String, Index> CITIES = loadCities();
    private static final IntegerProperty PAGE = IntegerProperty.create("page", 0,
            CITIES.values().stream().mapToInt(index -> index.lights.length).max().orElseThrow() - 1);

    private record Index(byte[] lights, VoxelShape[] shapes, BitSet solidTreads, byte[] counters,
                         MarketCatalog.Shop[] shops) {
        int light(BlockState state) {
            int page = state.getValue(PAGE);
            return page < lights.length ? lights[page] : 0;
        }
    }

    private final Index index;

    private StreetBlock(Index index) {
        super(Properties.of().noOcclusion().dynamicShape().noLootTable().strength(-1, 3600000)
                .sound(SoundType.WOOD).pushReaction(PushReaction.BLOCK).lightLevel(index::light));
        this.index = index;
    }

    static void register(DeferredRegister.Blocks blocks) {
        CITIES.forEach((region, data) -> blocks.register("capital_street_" + region, () -> new StreetBlock(data)));
    }

    public static Set<String> regions() {
        return CITIES.keySet();
    }

    public static int cellCount(String region) {
        return CITIES.get(region).shapes.length;
    }

    public static int address(BlockState state, BlockPos pos) {
        return state.getValue(PAGE) * COLUMNS + (pos.getZ() & 15) * 16 + (pos.getX() & 15);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(PAGE);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        int cell = address(state, pos);
        return index != null && cell < index.shapes.length ? index.shapes[cell] : Shapes.empty();
    }

    @Override
    public PathType getBlockPathType(BlockState state, BlockGetter level, BlockPos pos, Mob mob) {
        // 与半砖一样把踏面所在格识别为支撑；上方节点仍使用实测碰撞高度。
        // 使用真实区块列号，不能由 EmptyBlockGetter 的零号列推断本格地面。
        if (index != null && index.solidTreads.get(address(state, pos))) return PathType.BLOCKED;
        return super.getBlockPathType(state, level, pos, mob);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        int cell = address(state, pos);
        if (cell >= index.counters.length) return InteractionResult.PASS;
        int shop = Byte.toUnsignedInt(index.counters[cell]);
        if (shop == 0) return InteractionResult.PASS;
        if (player instanceof ServerPlayer server) MarketMerchant.open(server, pos, this, index.shops[shop]);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    private static Map<String, Index> loadCities() {
        Map<String, Index> cities = new LinkedHashMap<>();
        Map<Long, VoxelShape> shared = new HashMap<>();
        shared.put(0L, Shapes.empty());
        try (var in = new InputStreamReader(BuiltinResources.open("data/yuanxian/capital_street/index.json"),
                StandardCharsets.UTF_8)) {
            for (String region : new Gson().fromJson(in, String[].class)) {
                String path = "data/yuanxian/capital_street/" + region + ".bin.gz";
                try (var data = new DataInputStream(new GZIPInputStream(BuiltinResources.open(path)))) {
                    cities.put(region, read(region, data, shared));
                }
            }
        } catch (IOException error) {
            throw new UncheckedIOException("无法读取州城街坊", error);
        }
        return java.util.Collections.unmodifiableMap(cities);
    }

    private static Index read(String region, DataInputStream data, Map<Long, VoxelShape> shared) throws IOException {
        if (data.readInt() != 0x59585331) throw new IOException("街坊页头无效");
        int pages = data.readUnsignedShort();
        int count = data.readUnsignedByte();
        if (pages < 2 || pages > 4096 || count == 0) throw new IOException("街坊页数或店数无效");
        byte[] lights = new byte[pages];
        data.readFully(lights);
        for (byte light : lights) if (light < 0 || light > 15) throw new IOException("街灯亮度无效");
        MarketCatalog.Shop[] shops = new MarketCatalog.Shop[count + 1];
        for (int i = 1; i <= count; i++) {
            String name = new String(data.readNBytes(data.readUnsignedByte()), StandardCharsets.UTF_8);
            String category = new String(data.readNBytes(data.readUnsignedByte()), StandardCharsets.UTF_8);
            shops[i] = MarketContent.CATALOG.shop(region, name, category);
        }
        VoxelShape[] shapes = new VoxelShape[pages * COLUMNS];
        BitSet solidTreads = new BitSet(shapes.length);
        for (int i = 0; i < shapes.length; i++) {
            long occupied = data.readLong();
            shapes[i] = shared.computeIfAbsent(occupied, LandmarkSurfaceBlock::quarterShape);
            if (TreadMask.isSolid(occupied)) solidTreads.set(i);
        }
        byte[] counters = new byte[shapes.length];
        data.readFully(counters);
        for (byte shop : counters) if (Byte.toUnsignedInt(shop) > count) throw new IOException("街铺索引越界");
        if (data.read() != -1) throw new IOException("街坊页尾有多余数据");
        return new Index(lights, shapes, solidTreads, counters, shops);
    }

    static final class TreadMask {
        private static final long LOWEST_HORIZONTAL_QUARTERS = 0x000F000F000F000FL;

        private TreadMask() { }

        static boolean isSolid(long occupied) {
            for (int layer = 0; layer < 4; layer++) {
                long tread = LOWEST_HORIZONTAL_QUARTERS << (layer * 4);
                if ((occupied & tread) == tread) return true;
            }
            return false;
        }
    }
}
