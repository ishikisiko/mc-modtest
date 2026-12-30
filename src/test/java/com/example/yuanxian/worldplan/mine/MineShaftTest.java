package com.example.yuanxian.worldplan.mine;

import com.example.yuanxian.worldplan.WorldPlanRules;
import com.example.yuanxian.worldplan.mine.MineShaftPlacement.Frame;
import com.mojang.serialization.Lifecycle;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.BiomeSpecialEffects;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** 直接施工到受控岩体，核对楼梯、矿道、封水和区块归属。不代表原生地形里的观感。 */
class MineShaftTest {
    private static Registry<Biome> biomes;
    private static MineShaftTemplate template;
    private static StarterMineDefinition definition;

    @BeforeAll static void setup() throws Exception {
        if (LoadingModList.get() == null) LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var blocks = (MappedRegistry<Block>) BuiltInRegistries.BLOCK;
        var tin = ResourceLocation.fromNamespaceAndPath("yuanxian", "tin_ore");
        synchronized (blocks) {
            if (!blocks.containsKey(tin)) {
                blocks.unfreeze();
                try {
                    Registry.register(blocks, tin, new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.COPPER_ORE)));
                } finally {
                    blocks.freeze();
                }
            }
        }
        var registry = new MappedRegistry<Biome>(Registries.BIOME, Lifecycle.stable());
        registry.register(Biomes.PLAINS, new Biome.BiomeBuilder().hasPrecipitation(false).temperature(.5f).downfall(0)
                .specialEffects(new BiomeSpecialEffects.Builder().fogColor(0).waterColor(0).waterFogColor(0).skyColor(0).build())
                .mobSpawnSettings(MobSpawnSettings.EMPTY).generationSettings(BiomeGenerationSettings.EMPTY).build(), RegistrationInfo.BUILT_IN);
        biomes = registry.freeze();
        try (var in = MineShaftTest.class.getResourceAsStream(WorldPlanRules.RESOURCE)) {
            assertNotNull(in);
            definition = new WorldPlanRules(new String(in.readAllBytes(), StandardCharsets.UTF_8)).starterMine;
        }
        template = definition.shaft.template;
    }

    /** 地面以下统一填一种介质，记录实际写入。 */
    private static final class Ground extends ProtoChunk {
        final Map<BlockPos, BlockState> writes = new HashMap<>();
        final Function<BlockPos, BlockState> base;
        Ground(ChunkPos pos, Function<BlockPos, BlockState> base) {
            super(pos, UpgradeData.EMPTY, LevelHeightAccessor.create(-64, 384), biomes, null);
            this.base = base;
        }
        @Override public BlockState getBlockState(BlockPos p) { var b = writes.get(p); return b == null ? base.apply(p) : b; }
        @Override public FluidState getFluidState(BlockPos p) { return getBlockState(p).getFluidState(); }
        @Override public BlockState setBlockState(BlockPos p, BlockState state, boolean moving) {
            assertEquals(getPos(), new ChunkPos(p), "施工越过区块");
            return writes.put(p.immutable(), state);
        }
    }

    private static Map<BlockPos, BlockState> build(MineShaft shaft, Frame frame, BlockState underground, boolean reverse) {
        var order = new ArrayList<>(shaft.cells().keySet().longStream()
                .mapToObj(p -> new ChunkPos(frame.at(BlockPos.of(p)))).collect(Collectors.toSet()));
        order.sort((a, b) -> Long.compare(a.toLong(), b.toLong()));
        if (reverse) Collections.reverse(order);
        var all = new HashMap<BlockPos, BlockState>();
        for (var pos : order) {
            var chunk = new Ground(pos, p -> p.getY() >= frame.origin().getY() ? Blocks.AIR.defaultBlockState() : underground);
            MineShaftPlacement.place(shaft, frame, chunk);
            all.putAll(chunk.writes);
        }
        return all;
    }

    /** 半格为单位的落脚高度：0 可通过，1 半格，2 整格；其余不能站也不能穿。 */
    private static int height(BlockState state) {
        if (state.getFluidState().isEmpty() && state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty()) return 0;
        if (state.getBlock() instanceof StairBlock && state.getValue(StairBlock.HALF) == Half.BOTTOM) return 1;
        if (state.getBlock() instanceof SlabBlock && state.getValue(SlabBlock.TYPE) == SlabType.BOTTOM) return 1;
        return state.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) ? 2 : -1;
    }

    /** 从井楼门口出发，只走平地、半砖和踏步，不跳跃。返回能站的格子（y 为脚所在格）。 */
    private static Set<BlockPos> walk(Map<BlockPos, BlockState> blocks, BlockPos start) {
        Function<BlockPos, Integer> at = p -> {
            var state = blocks.get(p);
            return state != null ? height(state) : p.getY() >= 0 ? 0 : 2;
        };
        var queue = new ArrayDeque<int[]>();
        var seen = new HashSet<List<Integer>>();
        var stands = new HashSet<BlockPos>();
        queue.add(new int[]{start.getX(), start.getY() * 2, start.getZ()});
        while (!queue.isEmpty()) {
            int[] p = queue.removeFirst();
            for (int[] d : new int[][]{{0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}}) for (int dh = -2; dh <= 2; dh++) {
                int h = p[1] + dh;
                // 整格高差只允许出现在相邻两级踏步之间。
                if (Math.abs(dh) == 2 && (h & 1) == 0) continue;
                var foot = new BlockPos(p[0] + d[0], Math.floorDiv(h, 2), p[2] + d[1]);
                if (Math.abs(foot.getX()) > 200 || Math.abs(foot.getZ()) > 90 || seen.contains(List.of(foot.getX(), h, foot.getZ()))) continue;
                boolean half = (h & 1) == 1;
                if (half ? at.apply(foot) != 1 || at.apply(foot.above()) != 0 || at.apply(foot.above(2)) != 0
                        : at.apply(foot.below()) != 2 || at.apply(foot) != 0 || at.apply(foot.above()) != 0) continue;
                seen.add(List.of(foot.getX(), h, foot.getZ()));
                stands.add(foot);
                queue.add(new int[]{foot.getX(), h, foot.getZ()});
            }
        }
        return stands;
    }

    private static MineShaft great(int depth, int window, boolean open, int link, int offset) {
        int third = Math.round(depth * .75f);
        return MineShaft.great(template, List.of(Math.round(third / 3f), Math.round(third * 2 / 3f), third, depth),
                new MineShaft.Reach(window, open, link, offset));
    }

    private static void reaches(Set<BlockPos> stands, int x, int y, int z, String name) {
        assertTrue(stands.stream().anyMatch(p -> Math.abs(p.getX() - x) <= 1 && p.getY() == y && Math.abs(p.getZ() - z) <= 2), name);
    }

    private static void levels(MineShaft shaft, Set<BlockPos> stands, MineShaftTemplate.Design design, String name) {
        for (int i = 0; i < design.levels().size(); i++) {
            int y = shaft.levels.get(i);
            for (int sign : new int[]{-1, 1}) reaches(stands, sign * (design.reach() + 3), y, 0, name + " 第" + (i + 1) + "层");
            var bench = design.levels().get(i).bench();
            if (bench != null) reaches(stands, bench.getX(), y + bench.getY(), bench.getZ(), name + " 采场木台");
        }
    }

    @Test void everyDepthCanBeWalkedFromTheHeadworksToAllLevelsAndTheOldDrift() {
        var frame = new Frame(new BlockPos(0, 0, 0), Rotation.NONE);
        int[] depths = {72, 84, 100, 113, 130, 135, 147, 156, 168, 175, 184};
        for (int i = 0; i < depths.length; i++) {
            int depth = depths[i], link = 13 + i % 5 * 12, offset = (int) ((link - 5) * .7) * (i % 3 - 1);
            int window = i % 2 == 0 ? template.window.closedAt() : template.window.shortest() + i * 2;
            var shaft = great(depth, window, i % 2 == 1, link, offset);
            // 只查走法，坐标直接用井口为零的局部坐标，不受世界高度限制。
            var blocks = local(shaft);
            var stands = walk(blocks, shaft.entrance());
            String name = "井深 " + depth;
            levels(shaft, stands, template.great, name);
            int third = shaft.levels.get(2), reach = template.great.reach();
            reaches(stands, -reach - window - (i % 2 == 1 ? 1 : -1), third, template.window.lane().shift().get(window - 1), name + " 第三层西巷尽头");
            assertTrue(stands.contains(new BlockPos(-reach - link + 1, -depth, offset)), name + " 旧巷端头");
        }
        var stands = walk(local(definition.shaft), definition.shaft.entrance());
        levels(definition.shaft, stands, template.surface, "地表矿场");
    }

    /** 大矿洞设施和竖井按同一份落点拼装，再从井楼走到装卸场。 */
    @Test void headworksConnectToTheUnloadingYardThroughEitherOldDrift() {
        var def = definition.cavern;
        for (int i = 0; i < 6; i++) {
            boolean lower = i % 2 == 1;
            var rotation = Rotation.values()[i % 4];
            int side = (i / 2 - 1) * 24;
            int port = lower ? def.sideFace.getX() + 1 : def.mainFace.getX() - 1;
            int portY = (lower ? def.sideFace : def.mainFace).getY() - 1, portZ = (lower ? def.sideFace : def.mainFace).getZ();
            int link = side == 0 ? 13 : 43, top = portY + 140;
            var shaft = new CavernShaft(lower, port + (lower ? -1 : 1) * (link + template.great.reach()), portZ + side,
                    top, 105, template.window.closedAt(), false);
            shaft.validate(def, template);
            var plot = new CavernSite.Plot(new BlockPos(13, -20, -5), rotation, def.requiredArea, 60, 60, 0, false, java.util.Optional.of(shaft));
            var site = new CavernSite(def, template, plot);
            var palette = def.palette.stream().map(id -> MineShaftPlacement.parse(id).rotate(rotation)).toList();
            var blocks = new HashMap<BlockPos, BlockState>();
            for (int cx = -16; cx <= 16; cx++) for (int cz = -16; cz <= 16; cz++) {
                var slice = site.slice(new ChunkPos(cx, cz));
                if (slice != null) for (var cell : slice.cells) blocks.put(cell.pos(), palette.get(cell.palette()));
            }
            // 与生成顺序一致：先设施，后竖井。
            blocks.putAll(build(site.shaft, site.frame, Blocks.STONE.defaultBlockState(), false));
            var local = new HashMap<BlockPos, BlockState>();
            blocks.forEach((pos, state) -> local.put(site.frame.local(pos.getX(), pos.getY(), pos.getZ()), state));
            var at = site.arrival();
            assertTrue(walk(local, site.shaft.entrance()).contains(site.frame.local(at.getX(), at.getY(), at.getZ())),
                    (lower ? "下层支巷 " : "主巷 ") + rotation + " 侧移 " + side);
        }
    }

    /** 把登记结果按整块岩石展开，不经过区块。 */
    private static Map<BlockPos, BlockState> local(MineShaft shaft) {
        var result = new HashMap<BlockPos, BlockState>();
        // 分段平移到世界高度以内施工，再移回局部坐标。
        for (int base : new int[]{300, 60}) {
            var frame = new Frame(new BlockPos(0, base, 0), Rotation.NONE);
            build(shaft, frame, Blocks.STONE.defaultBlockState(), false).forEach((p, s) -> result.put(p.below(base), s));
        }
        return result;
    }

    @Test void waterAndLavaStayOutsideEveryGalleryInAnyRotationAndChunkOrder() {
        for (var fluid : List.of(Blocks.WATER, Blocks.LAVA)) for (var rotation : Rotation.values()) {
            for (var shaft : List.of(definition.shaft, great(135, 24, false, 25, -8), great(100, 30, true, 13, 0))) {
                var frame = new Frame(new BlockPos(-7, 118, 21), rotation);
                var blocks = build(shaft, frame, fluid.defaultBlockState(), false);
                if (fluid == Blocks.WATER) assertEquals(blocks, build(shaft, frame, fluid.defaultBlockState(), true), "区块顺序不影响结果");
                var planned = shaft.cells().long2IntEntrySet().stream()
                        .filter(e -> MineShaft.mode(e.getIntValue()) == MineShaftTemplate.Mode.SET && MineShaft.state(e.getIntValue()) == template.part("water"))
                        .map(e -> frame.at(BlockPos.of(e.getLongKey()))).collect(Collectors.toSet());
                blocks.forEach((pos, state) -> {
                    if (pos.getY() >= frame.origin().getY()) return;
                    boolean water = planned.contains(pos);
                    if (!water && state.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)) return;
                    assertTrue(water || state.getFluidState().isEmpty(), "矿道里不能有积水 " + pos);
                    for (var side : Direction.values()) {
                        var next = pos.relative(side);
                        if (next.getY() >= frame.origin().getY() || planned.contains(next)) continue;
                        var beside = blocks.get(next);
                        assertNotNull(beside, "空腔外侧没有登记 " + frame.local(pos.getX(), pos.getY(), pos.getZ()) + " " + side);
                        assertTrue(beside.getFluidState().isEmpty(), "渗水 " + next);
                        if (water && side != Direction.UP) assertTrue(beside.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO), "水沟漏水 " + next);
                    }
                });
            }
        }
    }

    @Test void emptyCavesKeepTheirOpeningsWhileFloorsAndWellWallsAreBuilt() {
        var shaft = definition.shaft;
        var frame = new Frame(new BlockPos(0, 100, 0), Rotation.CLOCKWISE_90);
        var blocks = build(shaft, frame, Blocks.CAVE_AIR.defaultBlockState(), false);
        for (var entry : shaft.cells().long2IntEntrySet()) {
            var pos = frame.at(BlockPos.of(entry.getLongKey()));
            assertEquals(BlockPos.of(entry.getLongKey()), frame.local(pos.getX(), pos.getY(), pos.getZ()));
            switch (MineShaft.mode(entry.getIntValue())) {
                case SKIN -> assertNull(blocks.get(pos), "天然洞口不用砌死");
                case FLOOR -> assertTrue(blocks.get(pos).is(Blocks.SPRUCE_PLANKS));
                case WALL -> assertTrue(blocks.get(pos).is(Blocks.COBBLESTONE));
                default -> assertNotNull(blocks.get(pos));
            }
        }
    }

    @Test void deepSectionsUseDeepMaterialsAndNaturalOreIsKept() {
        var shaft = great(135, 24, false, 13, 0);
        var frame = new Frame(new BlockPos(0, 102, 0), Rotation.NONE);
        var blocks = build(shaft, frame, Blocks.STONE.defaultBlockState(), false);
        blocks.forEach((pos, state) -> {
            if (pos.getY() < template.deepBelow)
                assertFalse(state.is(Blocks.COBBLESTONE) || state.is(Blocks.STONE_BRICKS) || state.is(Blocks.IRON_ORE), pos.toString());
            else assertFalse(state.is(Blocks.COBBLED_DEEPSLATE) || state.is(Blocks.DEEPSLATE_IRON_ORE), pos.toString());
            assertFalse(state.is(Blocks.RAIL) || state.getBlock() instanceof LadderBlock);
        });
        var diamonds = build(shaft, frame, Blocks.DIAMOND_ORE.defaultBlockState(), false);
        assertTrue(diamonds.values().stream().noneMatch(s -> s.is(Blocks.COAL_ORE)), "岩面不覆盖天然矿石");
        assertTrue(blocks.values().stream().anyMatch(s -> s.is(Blocks.COAL_ORE)));
        var tin = MineShaftPlacement.parse("yuanxian:tin_ore");
        assertTrue(blocks.containsValue(tin));
        assertFalse(diamonds.containsValue(tin));
    }

    @Test void finishedChunksAreNeverRefilledAndFencesConnectAfterLoading() {
        var shaft = definition.shaft;
        var frame = new Frame(new BlockPos(8, 100, 8), Rotation.NONE);
        var chunk = new Ground(new ChunkPos(0, 0), p -> Blocks.STONE.defaultBlockState());
        MineShaftPlacement.place(shaft, frame, chunk);
        long fences = chunk.writes.values().stream().filter(s -> s.getBlock() instanceof FenceBlock).count();
        long marked = java.util.Arrays.stream(chunk.getPostProcessing()).filter(java.util.Objects::nonNull).mapToLong(List::size).sum();
        assertTrue(fences > 50);
        assertEquals(fences, marked);
        chunk.setPersistedStatus(ChunkStatus.FULL);
        var before = Map.copyOf(chunk.writes);
        assertThrows(IllegalStateException.class, () -> MineShaftPlacement.place(shaft, frame, chunk));
        assertEquals(before, chunk.writes);
    }

    @Test void surfaceMineReservesTheShaftAndKeepsItInsideTheFootprint() {
        for (int rotation = 0; rotation < 4; rotation++) {
            var layout = new StarterMineLayout("a".repeat(64), "b".repeat(64), definition.hash, "lingyue", 200, 80, 300, rotation, 200, 300, List.of(), 7);
            var frame = definition.shaftFrame(layout);
            for (long key : definition.shaft.cells().keySet()) {
                var pos = frame.at(BlockPos.of(key));
                assertTrue(layout.inside(definition, pos.getX(), pos.getZ()), pos.toString());
                assertTrue(pos.getY() >= layout.y + definition.lowest() - 1);
                if (pos.getY() < layout.y + definition.groundY - 1) assertTrue(layout.reserved(null, definition, pos.getX(), pos.getY(), pos.getZ()));
            }
        }
    }
}
