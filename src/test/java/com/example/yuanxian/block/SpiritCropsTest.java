package com.example.yuanxian.block;

import com.example.yuanxian.orchard.NingyuanFruitBlock;
import java.lang.reflect.Proxy;
import java.util.*;
import net.minecraft.SharedConstants;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.*;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.neoforged.fml.loading.LoadingModList;
import net.neoforged.neoforge.common.util.TriState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SpiritCropsTest {
    private static SpiritSoilBlock soil;
    private static SpiritCropBlock crop;
    private static OtherworldSoilBlock cinder, endSand;
    private static SpiritCropBlock vine, grass;
    private static NingyuanFruitBlock branch;
    private static ItemNameBlockItem herb;
    @BeforeAll @SuppressWarnings("deprecation") static void bootstrap() {
        if (LoadingModList.get() == null) LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion(); Bootstrap.bootStrap();
        var blocks = (MappedRegistry<Block>) BuiltInRegistries.BLOCK;
        synchronized (blocks) {
            blocks.unfreeze();
            try {
                soil = Registry.register(blocks, ResourceLocation.parse("yuanxian_test:spirit_soil"), new SpiritSoilBlock(BlockBehaviour.Properties.of()));
                crop = Registry.register(blocks, ResourceLocation.parse("yuanxian_test:spirit_crop"), new SpiritCropBlock(BlockBehaviour.Properties.of().noCollission().randomTicks()));
                cinder = Registry.register(blocks, ResourceLocation.parse("yuanxian_test:cinder_soil"), new OtherworldSoilBlock(BlockBehaviour.Properties.of()));
                endSand = Registry.register(blocks, ResourceLocation.parse("yuanxian_test:end_sand_soil"), new OtherworldSoilBlock(BlockBehaviour.Properties.of()));
                vine = Registry.register(blocks, ResourceLocation.parse("yuanxian_test:vine"), new SpiritCropBlock(BlockBehaviour.Properties.of(), cinder));
                grass = Registry.register(blocks, ResourceLocation.parse("yuanxian_test:grass"), new SpiritCropBlock(BlockBehaviour.Properties.of(), endSand));
                branch = Registry.register(blocks, ResourceLocation.parse("yuanxian_test:fruit_branch"),
                        new NingyuanFruitBlock(BlockBehaviour.Properties.of().noCollission().randomTicks()));
                // 这些方块在 Bootstrap 后注册，需像游戏加载注册表时一样初始化随机刻缓存。
                for (var block : List.of(soil, crop, cinder, endSand, vine, grass, branch)) {
                    for (var state : block.getStateDefinition().getPossibleStates()) state.initCache();
                }
            } finally { blocks.freeze(); }
        }
        var items = (MappedRegistry<Item>) BuiltInRegistries.ITEM;
        synchronized (items) {
            items.unfreeze();
            try {
                herb = Registry.register(items, ResourceLocation.parse("yuanxian_test:spirit_herb"), new ItemNameBlockItem(crop, new Item.Properties()));
                herb.registerBlocks(Item.BY_BLOCK, herb);
            } finally { items.freeze(); }
        }
    }
    private static LevelReader world(BlockState support) {
        return (LevelReader) Proxy.newProxyInstance(LevelReader.class.getClassLoader(), new Class<?>[]{LevelReader.class},
                (proxy, method, args) -> switch(method.getName()) {
                    case "getBlockState" -> ((BlockPos) args[0]).equals(BlockPos.ZERO.below()) ? support : Blocks.AIR.defaultBlockState();
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }
    @Test void exactlyThreeStagesAndBonemealAdvancesOneStage() {
        assertEquals(List.of(0,1,2), new ArrayList<>(SpiritCropBlock.AGE.getPossibleValues()));
        assertEquals(3, crop.getStateDefinition().getPossibleStates().size());
        assertEquals(2, crop.getMaxAge()); assertEquals(1, crop.getBonemealAgeIncrease(null));
        assertFalse(crop.isMaxAge(crop.getStateForAge(1))); assertTrue(crop.isMaxAge(crop.getStateForAge(2)));
        assertThrows(IllegalArgumentException.class, () -> crop.getStateForAge(3));
    }
    @Test void onlyBasicHerbsRollForOneStageOfBonemealGrowth() {
        var random = RandomSource.create(128);
        var expected = RandomSource.create(128);
        for (int i = 0; i < 100; i++) {
            assertEquals(expected.nextDouble() < 0.25,
                    crop.isBonemealSuccess(null, random, BlockPos.ZERO, crop.getStateForAge(i % 2)));
        }
        assertFalse(crop.isBonemealSuccess(null, random, BlockPos.ZERO, crop.getStateForAge(2)));
        for (var plant : List.of(vine, grass)) {
            assertFalse(plant.isBonemealSuccess(null, random, BlockPos.ZERO, plant.defaultBlockState()));
            assertEquals(0, plant.getBonemealAgeIncrease(null));
        }
        var guarded = assertInstanceOf(BooleanProperty.class, branch.getStateDefinition().getProperty("guarded"));
        for (var state : branch.getStateDefinition().getPossibleStates()) {
            assertFalse(branch.isValidBonemealTarget(null, BlockPos.ZERO, state));
            assertFalse(branch.isBonemealSuccess(null, random, BlockPos.ZERO, state));
            assertFalse(state.setValue(guarded, true).isRandomlyTicking());
            assertEquals(state.getValue(NingyuanFruitBlock.AGE) < 2,
                    state.setValue(guarded, false).isRandomlyTicking());
        }
    }
    @Test void spiritPlantsRequireSpiritSoilAndVanillaPlantsAreRejected() {
        var state=crop.defaultBlockState();
        assertTrue(state.canSurvive(world(soil.defaultBlockState()),BlockPos.ZERO));
        assertFalse(state.canSurvive(world(Blocks.FARMLAND.defaultBlockState()),BlockPos.ZERO));
        assertFalse(state.canSurvive(world(Blocks.DIRT.defaultBlockState()),BlockPos.ZERO));
        assertEquals(TriState.TRUE, soil.canSustainPlant(soil.defaultBlockState(),null,BlockPos.ZERO,Direction.UP,state));
        assertEquals(TriState.FALSE, soil.canSustainPlant(soil.defaultBlockState(),null,BlockPos.ZERO,Direction.UP,Blocks.WHEAT.defaultBlockState()));
        assertEquals(TriState.FALSE, soil.canSustainPlant(soil.defaultBlockState(),null,BlockPos.ZERO,Direction.NORTH,state));
    }
    @Test void soilHasNoDryingStateOrRandomTickAndHerbIsThePlantingItem() {
        assertTrue(soil.isFertile(soil.defaultBlockState(),null,BlockPos.ZERO));
        assertTrue(soil.getStateDefinition().getProperties().isEmpty());
        assertFalse(soil.defaultBlockState().isRandomlyTicking());
        assertEquals(herb,crop.getBaseSeedId()); assertEquals(crop,herb.getBlock());
        assertEquals(herb,crop.getCloneItemStack(world(soil.defaultBlockState()),BlockPos.ZERO,crop.getStateForAge(2)).getItem());
    }

    @Test void otherworldCropsAndSoilsRejectWrongPlantsInBothDirections() {
        for (var plant : List.of(crop, vine, grass)) {
            for (var ground : List.of(soil, cinder, endSand, Blocks.FARMLAND)) {
                var state = plant.defaultBlockState();
                var support = ground.defaultBlockState();
                boolean matches = ground == soil && plant == crop || ground == cinder && plant == vine
                        || ground == endSand && plant == grass;
                assertEquals(matches, state.canSurvive(world(support), BlockPos.ZERO));
                assertEquals(matches && plant == crop, plant.isValidBonemealTarget(world(support), BlockPos.ZERO, state));
                if (ground != Blocks.FARMLAND) {
                    assertEquals(matches ? TriState.TRUE : TriState.FALSE,
                            support.canSustainPlant(world(support), BlockPos.ZERO.below(), Direction.UP, state));
                }
            }
        }
    }
}
