package com.example.yuanxian.worldplan.runtime;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.HugeBrownMushroomFeature;
import net.minecraft.world.level.levelgen.feature.HugeRedMushroomFeature;
import net.minecraft.world.level.levelgen.feature.configurations.HugeMushroomFeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class WorldPlanVegetationPlacementTest {
    @BeforeAll static void bootstrap() {
        if (LoadingModList.get() == null) {
            LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        }
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test void rootOrCanopyEnteringTheReservationSkipsTheWholeTree() {
        var trunk = new BlockPos(15, 75, 3);
        var root = trunk.below();
        var leaf = trunk.east().above(4);
        var batch = new WorldPlanVegetationPlacement.Batch();
        batch.add(root, Blocks.DIRT.defaultBlockState(), 19, 512);
        batch.add(trunk, Blocks.OAK_LOG.defaultBlockState(), 19, 512);
        batch.add(leaf, Blocks.OAK_LEAVES.defaultBlockState(), 19, 512);
        for (var blocked : List.of(root, trunk, leaf)) {
            var committed = new ArrayList<WorldPlanVegetationPlacement.Write>();
            assertFalse(batch.replay(pos -> !pos.equals(blocked), List.of(), committed::add));
            assertTrue(committed.isEmpty(), "blocked " + blocked + " left a partial tree");
        }
    }

    @Test void successfulTreeReadsItsStagedBlocksAndKeepsVanillaWriteOrder() {
        var root = new BlockPos.MutableBlockPos(15, 74, 3);
        var batch = new WorldPlanVegetationPlacement.Batch();
        batch.add(root, Blocks.DIRT.defaultBlockState(), 19, 512);
        BlockPos leaf = root.move(1, 5, 0).immutable();
        batch.add(leaf, Blocks.OAK_LEAVES.defaultBlockState(), 19, 512);
        batch.add(leaf, Blocks.FLOWERING_AZALEA_LEAVES.defaultBlockState(), 19, 512);
        assertSame(Blocks.DIRT.defaultBlockState(), batch.stateAt(new BlockPos(15, 74, 3)));
        assertSame(Blocks.FLOWERING_AZALEA_LEAVES.defaultBlockState(), batch.stateAt(leaf));
        assertNull(batch.stateAt(leaf.east()));
        var committed = new ArrayList<WorldPlanVegetationPlacement.Write>();
        assertTrue(batch.replay(pos -> true, List.of(), committed::add));
        assertEquals(List.of(new BlockPos(15, 74, 3), leaf, leaf), committed.stream().map(WorldPlanVegetationPlacement.Write::pos).toList());
        assertSame(Blocks.OAK_LEAVES.defaultBlockState(), committed.get(1).state());
        assertSame(Blocks.FLOWERING_AZALEA_LEAVES.defaultBlockState(), committed.get(2).state());
    }

    @Test void brownAndRedCapsCrossTheChunkSeamWholeOrLeaveNoBlocks() {
        // 区块 x=0 的菌柄在保留区外，x=1 则有尚未施工的原生模板或道路保留列。
        var origin = new BlockPos(15, 65, 7);
        var nextPiece = new BoundingBox(16, 63, 0, 60, 89, 48);
        for (boolean red : List.of(false, true)) {
            var batch = new WorldPlanVegetationPlacement.Batch();
            recordVanillaMushroom(red, origin, pos -> true, batch);
            var complete = new ArrayList<WorldPlanVegetationPlacement.Write>();
            assertTrue(batch.replay(pos -> true, List.of(), complete::add));
            assertTrue(complete.stream().anyMatch(write -> nextPiece.isInside(write.pos())));
            assertTrue(complete.stream().anyMatch(write -> write.pos().equals(origin)));

            // 旧的逐格写入会成功种出菌柄，菌盖贴着 x=15 被裁掉。
            var old = new WorldPlanVegetationPlacement.Batch();
            recordVanillaMushroom(red, origin, pos -> !nextPiece.isInside(pos), old);
            var clipped = new ArrayList<WorldPlanVegetationPlacement.Write>();
            assertTrue(old.replay(pos -> true, List.of(), clipped::add));
            assertFalse(clipped.isEmpty());
            assertTrue(clipped.size() < complete.size());

            var rejected = new ArrayList<WorldPlanVegetationPlacement.Write>();
            assertFalse(batch.replay(pos -> !nextPiece.isInside(pos), List.of(), rejected::add));
            assertFalse(batch.replay(pos -> true, List.of(nextPiece), rejected::add));
            assertTrue(rejected.isEmpty());
        }
    }

    @Test void solidObstructionAbandonsTheRemainingCapAndStemWrites() {
        var batch = new WorldPlanVegetationPlacement.Batch();
        recordVanillaMushroom(false, new BlockPos(15, 65, 7), pos -> true, batch);
        batch.obstruct();
        assertFalse(batch.replay(pos -> true, List.of(), write -> fail("obstructed giant mushroom wrote a block")));
    }

    @Test void rotatedCanopyIsCheckedBeforeAnyWriteAcrossChunkEdges() {
        var origin = new BlockPos(15, 70, 8);
        var tip = origin.east(4).above(5);
        var existing = new java.util.HashMap<BlockPos, BlockState>();
        var level = (WorldGenLevel) Proxy.newProxyInstance(WorldGenLevel.class.getClassLoader(),
                new Class<?>[] {WorldGenLevel.class}, (self, method, args) -> switch (method.getName()) {
                    case "getBlockState" -> existing.getOrDefault((BlockPos)args[0], Blocks.AIR.defaultBlockState());
                    case "isOutsideBuildHeight" -> false;
                    case "hasChunkAt", "ensureCanWrite" -> true;
                    default -> throw new AssertionError("预检不得写入：" + method);
                });
        var shape = List.of(
                new TreeForms.Cell(new BlockPos(0, 4, 0), Blocks.CHERRY_WOOD.defaultBlockState(), false),
                new TreeForms.Cell(new BlockPos(0, 5, -4), Blocks.CHERRY_LEAVES.defaultBlockState(), true));
        assertTrue(LandscapeTrees.fits(level, origin, Rotation.CLOCKWISE_90, shape));
        existing.put(tip, Blocks.STONE_BRICKS.defaultBlockState());
        assertFalse(LandscapeTrees.fits(level, origin, Rotation.CLOCKWISE_90, shape));
        assertTrue(LandscapeTrees.fits(level, origin, Rotation.NONE, shape));
        existing.put(tip, Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
        assertFalse(LandscapeTrees.fits(level, origin, Rotation.CLOCKWISE_90, shape));
    }

    private static void recordVanillaMushroom(boolean red, BlockPos origin, Predicate<BlockPos> allowed,
            WorldPlanVegetationPlacement.Batch batch) {
        // 夹具只替代地基和写入许可；菌盖、菌柄与方块状态均由实际原版实现生成。
        var level = (WorldGenLevel) Proxy.newProxyInstance(WorldGenLevel.class.getClassLoader(),
                new Class<?>[] {WorldGenLevel.class}, (self, method, args) -> switch (method.getName()) {
                    case "getBlockState" -> {
                        var state = batch.stateAt((BlockPos) args[0]);
                        yield state == null ? Blocks.AIR.defaultBlockState() : state;
                    }
                    case "setBlock" -> {
                        var pos = (BlockPos) args[0];
                        if (!allowed.test(pos)) yield false;
                        batch.add(pos, (net.minecraft.world.level.block.state.BlockState) args[1], (int) args[2], 512);
                        yield true;
                    }
                    default -> throw new AssertionError(method);
                });
        var codec = HugeMushroomFeatureConfiguration.CODEC;
        var feature = red ? new HugeRedMushroomFeature(codec) {
            @Override protected boolean isValidPosition(LevelAccessor level, BlockPos pos, int height,
                    BlockPos.MutableBlockPos cursor, HugeMushroomFeatureConfiguration config) { return true; }
        } : new HugeBrownMushroomFeature(codec) {
            @Override protected boolean isValidPosition(LevelAccessor level, BlockPos pos, int height,
                    BlockPos.MutableBlockPos cursor, HugeMushroomFeatureConfiguration config) { return true; }
        };
        var config = new HugeMushroomFeatureConfiguration(
                BlockStateProvider.simple(red ? Blocks.RED_MUSHROOM_BLOCK : Blocks.BROWN_MUSHROOM_BLOCK),
                BlockStateProvider.simple(Blocks.MUSHROOM_STEM), red ? 2 : 3);
        assertTrue(feature.place(new FeaturePlaceContext<>(Optional.empty(), level, null, RandomSource.create(4), origin, config)));
    }
}
