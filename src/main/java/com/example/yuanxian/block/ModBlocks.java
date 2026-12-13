package com.example.yuanxian.block;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.wilderness.dungeon.DungeonSealBlock;
import com.example.yuanxian.streetfurniture.DryingRackBlock;
import com.example.yuanxian.streetfurniture.RuneLampBlock;
import com.example.yuanxian.streetfurniture.TallStreetLampBlock;
import com.example.yuanxian.streetfurniture.LowStreetLampBlock;
import com.example.yuanxian.streetfurniture.StreetFurnitureBlock;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

public final class ModBlocks {
    private static final Logger LOGGER = LoggerFactory.getLogger(ModBlocks.class);

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(YuanxianMod.MOD_ID);

    public static final DeferredBlock<com.example.yuanxian.forging.FoundryStationBlock> HEATING_KILN = BLOCKS.registerBlock("heating_kiln",
            p -> new com.example.yuanxian.forging.FoundryStationBlock(p,com.example.yuanxian.forging.FoundryMenu.Kind.KILN),
            BlockBehaviour.Properties.of().strength(3.5F).requiresCorrectToolForDrops().noOcclusion().sound(SoundType.STONE)
                    .lightLevel(state -> state.getValue(com.example.yuanxian.forging.FoundryStationBlock.LIT)?10:0).pushReaction(PushReaction.BLOCK));
    public static final DeferredBlock<com.example.yuanxian.forging.FoundryStationBlock> ASSEMBLY_TABLE = BLOCKS.registerBlock("assembly_table",
            p -> new com.example.yuanxian.forging.FoundryStationBlock(p,com.example.yuanxian.forging.FoundryMenu.Kind.ASSEMBLY),
            BlockBehaviour.Properties.of().strength(3.0F).noOcclusion().sound(SoundType.WOOD).pushReaction(PushReaction.BLOCK));
    public static final DeferredBlock<com.example.yuanxian.forging.AuxiliaryFireSourceBlock> EARTH_FIRE_VENT = BLOCKS.registerBlock("earth_fire_vent",
            p -> new com.example.yuanxian.forging.AuxiliaryFireSourceBlock(p,"earth"),BlockBehaviour.Properties.of().strength(5F).requiresCorrectToolForDrops().noLootTable()
                    .lightLevel(state -> state.getValue(com.example.yuanxian.forging.AuxiliaryFireSourceBlock.LIT)?10:2).sound(SoundType.STONE));
    public static final DeferredBlock<com.example.yuanxian.forging.AuxiliaryFireSourceBlock> COLD_FIRE_VENT = BLOCKS.registerBlock("cold_fire_vent",
            p -> new com.example.yuanxian.forging.AuxiliaryFireSourceBlock(p,"cold"),BlockBehaviour.Properties.of().strength(5F).requiresCorrectToolForDrops().noLootTable()
                    .lightLevel(state -> state.getValue(com.example.yuanxian.forging.AuxiliaryFireSourceBlock.LIT)?8:0).sound(SoundType.AMETHYST));

    public static final DeferredBlock<QuenchingTroughBlock> QUENCHING_TROUGH = BLOCKS.registerBlock("quenching_trough", QuenchingTroughBlock::new,
            BlockBehaviour.Properties.of().strength(3.5F).requiresCorrectToolForDrops().noOcclusion().sound(SoundType.WOOD).pushReaction(PushReaction.BLOCK));

    public static final DeferredBlock<ForgingAnvilBlock> FORGING_ANVIL = BLOCKS.registerBlock("forging_anvil", ForgingAnvilBlock::new,
            BlockBehaviour.Properties.of().strength(3.5F).requiresCorrectToolForDrops().noOcclusion().sound(SoundType.METAL));

    public static final DeferredBlock<com.example.yuanxian.boss.lair.ThunderTigerLairAnchorBlock> THUNDER_TIGER_LAIR_ANCHOR =
            BLOCKS.registerBlock("thunder_tiger_lair_anchor",
                    com.example.yuanxian.boss.lair.ThunderTigerLairAnchorBlock::new,
                    BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(-1.0F, 3600000F)
                            .noLootTable().sound(SoundType.STONE).pushReaction(PushReaction.BLOCK));

    public static final DeferredBlock<Block> ENCOUNTER_TIDE_SHEET = BLOCKS.registerBlock("encounter_tide_sheet",
            p -> new com.example.yuanxian.worldplan.wonder.EncounterTemporaryBlock(p, false),
            BlockBehaviour.Properties.of().mapColor(MapColor.WATER).strength(-1,3600000).noLootTable()
                    .noOcclusion().noCollission().pushReaction(PushReaction.BLOCK));
    public static final DeferredBlock<Block> ENCOUNTER_STELE = BLOCKS.registerBlock("encounter_stele",
            p -> new com.example.yuanxian.worldplan.wonder.EncounterTemporaryBlock(p, true),
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_BROWN).strength(-1,3600000).noLootTable()
                    .sound(SoundType.STONE).pushReaction(PushReaction.BLOCK));

    public static final DeferredBlock<DungeonSealBlock> DUNGEON_SEAL = BLOCKS.registerBlock(
            "dungeon_seal", DungeonSealBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_CYAN).strength(-1.0F, 3600000F)
                    .noLootTable().sound(SoundType.STONE).pushReaction(PushReaction.BLOCK)
                    .lightLevel(state -> state.getValue(DungeonSealBlock.LIT) ? 11 : 0));

    public static final DeferredBlock<BattleCacheBlock> BATTLE_CACHE = BLOCKS.registerBlock("battle_cache", BattleCacheBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_CYAN).strength(-1.0F, 3600000F).noOcclusion().noLootTable()
                    .sound(SoundType.METAL).pushReaction(PushReaction.BLOCK)
                    .lightLevel(state -> state.getValue(BattleCacheBlock.LIT) ? 10 : 3));

    public static final DeferredBlock<TreasureChestBlock> COMMON_TREASURE_CHEST = BLOCKS.registerBlock(
            "common_treasure_chest", props -> new TreasureChestBlock(props, TreasureChestBlock.Tier.COMMON),
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_BROWN).strength(-1.0F, 3600000F).pushReaction(PushReaction.BLOCK)
                    .sound(SoundType.WOOD).noOcclusion());
    public static final DeferredBlock<TreasureChestBlock> RARE_TREASURE_CHEST = BLOCKS.registerBlock(
            "rare_treasure_chest", props -> new TreasureChestBlock(props, TreasureChestBlock.Tier.RARE),
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_CYAN).strength(-1.0F, 3600000F).pushReaction(PushReaction.BLOCK)
                    .sound(SoundType.COPPER).noOcclusion());
    public static final DeferredBlock<TreasureChestBlock> LEGENDARY_TREASURE_CHEST = BLOCKS.registerBlock(
            "legendary_treasure_chest", props -> new TreasureChestBlock(props, TreasureChestBlock.Tier.LEGENDARY),
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_RED).strength(-1.0F, 3600000F).pushReaction(PushReaction.BLOCK)
                    .sound(SoundType.WOOD).noOcclusion());

    /** Summoned encounter anchor; only the consumable item creates initialized trials. */
    public static final DeferredBlock<BattleCacheBlock> DEMON_TRIAL_CORE = BLOCKS.registerBlock("demon_trial_core", BattleCacheBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_PURPLE).strength(-1.0F, 3600000F).noOcclusion().noLootTable()
                    .sound(SoundType.AMETHYST).pushReaction(PushReaction.BLOCK)
                    .lightLevel(state -> state.getValue(BattleCacheBlock.LIT) ? 12 : 5));

    public static final DeferredBlock<RuinCoreBlock> RUIN_CORE = BLOCKS.registerBlock("ruin_core", RuinCoreBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_CYAN).strength(3.0F).noOcclusion().noLootTable()
                    .sound(SoundType.STONE).pushReaction(PushReaction.BLOCK)
                    .lightLevel(state -> state.getValue(RuinCoreBlock.LIT) ? 8 : 0));

    public static final DeferredBlock<PlaqueBlock> WALL_PLAQUE =
            BLOCKS.registerBlock("wall_plaque", PlaqueBlock::new, plaqueProperties());
    public static final DeferredBlock<PlaqueBlock> WALL_PLAQUE_VERTICAL =
            BLOCKS.registerBlock("wall_plaque_vertical", PlaqueBlock::new, plaqueProperties());
    public static final DeferredBlock<PlaqueBlock> HANGING_PLAQUE =
            BLOCKS.registerBlock("hanging_plaque", PlaqueBlock::new, plaqueProperties());
    public static final DeferredBlock<PlaqueBlock> HANGING_PLAQUE_VERTICAL =
            BLOCKS.registerBlock("hanging_plaque_vertical", PlaqueBlock::new, plaqueProperties());

    // 假山 (rockery) — first instance of the mod-decor-block-family protocol
    // (mod-owned sub-block-precision decorative block, no Chisels & Bits dep).
    public static final DeferredBlock<RockeryBlock> ROCKERY_BLOCK =
            BLOCKS.registerBlock("rockery_block", RockeryBlock::new, rockeryProperties());

    // 细瀑 (rockery cascade) — translucent water-textured trickle for the hero
    // 假山's visible 泉水细瀑 (add-hero-rockery task 2.6). Passable, visual-only.
    public static final DeferredBlock<RockeryCascadeBlock> ROCKERY_CASCADE =
            BLOCKS.registerBlock("rockery_cascade", RockeryCascadeBlock::new, cascadeProperties());

    // Framework smoke block for the mod-item CRAFT route. It is intentionally a
    // plain full cube so item/block registration and resource checks stay small.
    public static final DeferredBlock<Block> TEST_ITEM_BLOCK =
            BLOCKS.registerBlock("test_item_block", Block::new, testItemBlockProperties());

    public static final DeferredBlock<EconomyCounterBlock> LINLANG_COUNTER = BLOCKS.registerBlock("linlang_counter", EconomyCounterBlock::new,
            BlockBehaviour.Properties.of().strength(2.5F).sound(SoundType.WOOD).noOcclusion());
    public static final DeferredBlock<EconomyCounterBlock> JIANGHU_BOARD = BLOCKS.registerBlock("jianghu_board", EconomyCounterBlock::new,
            BlockBehaviour.Properties.of().strength(2.5F).sound(SoundType.WOOD).noOcclusion());
    public static final DeferredBlock<SpiritTestingSteleBlock> SPIRIT_TESTING_STELE =
            BLOCKS.registerBlock("spirit_testing_stele",
                    SpiritTestingSteleBlock::new,
                    steleProperties(SoundType.DEEPSLATE_TILES));
    public static final DeferredBlock<TechniqueInheritanceSteleBlock> TECHNIQUE_INHERITANCE_STELE =
            BLOCKS.registerBlock("technique_inheritance_stele",
                    TechniqueInheritanceSteleBlock::new,
                    steleProperties(SoundType.STONE));
    // 经架 (scripture shelf): the scripture hall's shelf; its block entity holds the owning sect.
    public static final DeferredBlock<ScriptureShelfBlock> SCRIPTURE_SHELF =
            BLOCKS.registerBlock("scripture_shelf", ScriptureShelfBlock::new, scriptureShelfProperties());
    public static final DeferredBlock<RuneLampBlock> RUNE_LAMP =
            BLOCKS.registerBlock("rune_lamp", RuneLampBlock::new, StreetFurnitureBlock.properties("rune_lamp"));
    public static final DeferredBlock<TallStreetLampBlock> TALL_STREET_LAMP =
            BLOCKS.registerBlock("tall_street_lamp", TallStreetLampBlock::new, StreetFurnitureBlock.properties("tall_street_lamp"));
    public static final DeferredBlock<LowStreetLampBlock> LOW_STREET_LAMP =
            BLOCKS.registerBlock("low_street_lamp", LowStreetLampBlock::new, StreetFurnitureBlock.properties("low_street_lamp"));
    public static final DeferredBlock<DryingRackBlock> DRYING_RACK =
            BLOCKS.registerBlock("drying_rack", DryingRackBlock::new, StreetFurnitureBlock.properties("drying_rack"));
    public static final DeferredBlock<Block> SPIRIT_STONE_ORE =
            BLOCKS.registerBlock("spirit_stone_ore", Block::new, spiritStoneOreProperties());
    public static final DeferredBlock<Block> DEEPSLATE_SPIRIT_STONE_ORE =
            BLOCKS.registerBlock("deepslate_spirit_stone_ore",
                    Block::new,
                    deepslateSpiritStoneOreProperties());

    public static final DeferredBlock<ForgingTableBlock> FORGING_TABLE =
            BLOCKS.registerBlock("forging_table", ForgingTableBlock::new,
                    BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.5F).sound(SoundType.METAL)
                            .noOcclusion().pushReaction(PushReaction.BLOCK)
                            .lightLevel(state -> state.getValue(ForgingTableBlock.LIT)
                                    ? com.example.yuanxian.forging.ForgingDingVisuals.get().feedback().lightLevel() : 0));

    public static final DeferredBlock<Block> XUANTIE_ORE = BLOCKS.registerBlock("xuantie_ore",Block::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.DEEPSLATE).strength(4.5F,3.0F)
                    .requiresCorrectToolForDrops().sound(SoundType.DEEPSLATE));
    public static final DeferredBlock<Block> EDGE_TEMPERING_SAND_DEPOSIT = BLOCKS.registerBlock("edge_tempering_sand_deposit",Block::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.SAND).strength(.8F).requiresCorrectToolForDrops().sound(SoundType.SAND));

    public static final DeferredBlock<AlchemyFurnaceBlock> ALCHEMY_FURNACE =
            BLOCKS.registerBlock("alchemy_furnace", AlchemyFurnaceBlock::new,
                    BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.5F).sound(SoundType.COPPER)
                            .noOcclusion().pushReaction(PushReaction.BLOCK)
                            .lightLevel(state -> state.getValue(AlchemyFurnaceBlock.LIT) ? 9 : 0));

    public static final DeferredBlock<FoldedRidgeStoneBlock> FOLDED_RIDGE_STONE = BLOCKS.registerBlock(
            "folded_ridge_stone", FoldedRidgeStoneBlock::new, BlockBehaviour.Properties.of()
                    .mapColor(MapColor.DEEPSLATE).strength(2.0F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE));
    public static final DeferredBlock<FoldedRidgePlantBlock> RIDGE_LAMP_MOSS = BLOCKS.registerBlock(
            "ridge_lamp_moss", props -> new FoldedRidgePlantBlock(props, 5),
            BlockBehaviour.Properties.of().noCollission().instabreak().sound(SoundType.MOSS).lightLevel(state -> 15));
    public static final DeferredBlock<FoldedRidgePlantBlock> RIDGE_SCALE_FERN = BLOCKS.registerBlock(
            "ridge_scale_fern", props -> new FoldedRidgePlantBlock(props, 11),
            BlockBehaviour.Properties.of().noCollission().instabreak().sound(SoundType.GRASS));

    public static final DeferredBlock<SpiritSoilBlock> SPIRIT_SOIL =
            BLOCKS.registerBlock("spirit_soil", SpiritSoilBlock::new,
                    BlockBehaviour.Properties.of().mapColor(MapColor.DIRT).strength(0.6F).sound(SoundType.GRAVEL));
    public static final DeferredBlock<OtherworldSoilBlock> CINDER_SOIL =
            BLOCKS.registerBlock("cinder_soil", OtherworldSoilBlock::new,
                    BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BROWN).strength(0.6F).sound(SoundType.GRAVEL));
    public static final DeferredBlock<OtherworldSoilBlock> END_SAND_SOIL =
            BLOCKS.registerBlock("end_sand_soil", OtherworldSoilBlock::new,
                    BlockBehaviour.Properties.of().mapColor(MapColor.SAND).strength(0.6F).sound(SoundType.SAND));
    public static final DeferredBlock<SpiritCropBlock> RED_FURNACE_VINE_CROP =
            BLOCKS.registerBlock("red_furnace_vine_crop", properties -> new SpiritCropBlock(properties, CINDER_SOIL.get()),
                    BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_RED).noCollission().noOcclusion()
                            .randomTicks().instabreak().sound(SoundType.CROP).pushReaction(PushReaction.DESTROY));
    public static final DeferredBlock<SpiritCropBlock> STAR_DEW_GRASS_CROP =
            BLOCKS.registerBlock("star_dew_grass_crop", properties -> new SpiritCropBlock(properties, END_SAND_SOIL.get()),
                    BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_BLUE).noCollission().noOcclusion()
                            .randomTicks().instabreak().sound(SoundType.CROP).pushReaction(PushReaction.DESTROY));
    public static final DeferredBlock<SpiritCropBlock> SPIRIT_LEAF_CROP =
            BLOCKS.registerBlock("spirit_leaf_crop", SpiritCropBlock::new,
                    BlockBehaviour.Properties.of().mapColor(MapColor.PLANT).noCollission().noOcclusion()
                            .randomTicks().instabreak().sound(SoundType.CROP).pushReaction(PushReaction.DESTROY));
    public static final DeferredBlock<SpiritCropBlock> DEW_BLOSSOM_CROP =
            BLOCKS.registerBlock("dew_blossom_crop", SpiritCropBlock::new,
                    BlockBehaviour.Properties.of().mapColor(MapColor.PLANT).noCollission().noOcclusion()
                            .randomTicks().instabreak().sound(SoundType.CROP).pushReaction(PushReaction.DESTROY));
    public static final DeferredBlock<SpiritCropBlock> SUNROOT_CROP =
            BLOCKS.registerBlock("sunroot_crop", SpiritCropBlock::new,
                    BlockBehaviour.Properties.of().mapColor(MapColor.PLANT).noCollission().noOcclusion()
                            .randomTicks().instabreak().sound(SoundType.CROP).pushReaction(PushReaction.DESTROY));
    public static final DeferredBlock<SpiritCropBlock> BLOOD_BERRY_CROP =
            BLOCKS.registerBlock("blood_berry_crop", SpiritCropBlock::new,
                    BlockBehaviour.Properties.of().mapColor(MapColor.PLANT).noCollission().noOcclusion()
                            .randomTicks().instabreak().sound(SoundType.CROP).pushReaction(PushReaction.DESTROY));
    public static final DeferredBlock<SpiritCropBlock> CLOUD_FUNGUS_CROP =
            BLOCKS.registerBlock("cloud_fungus_crop", SpiritCropBlock::new,
                    BlockBehaviour.Properties.of().mapColor(MapColor.PLANT).noCollission().noOcclusion()
                            .randomTicks().instabreak().sound(SoundType.CROP).pushReaction(PushReaction.DESTROY));
    public static final DeferredBlock<SpiritCropBlock> CALM_LOTUS_CROP =
            BLOCKS.registerBlock("calm_lotus_crop", SpiritCropBlock::new,
                    BlockBehaviour.Properties.of().mapColor(MapColor.PLANT).noCollission().noOcclusion()
                            .randomTicks().instabreak().sound(SoundType.CROP).pushReaction(PushReaction.DESTROY));

    private static final List<String> BLOCK_IDS = List.of(
            "xuantie_ore", "edge_tempering_sand_deposit",
            "battle_cache", "ruin_core",
            "spirit_soil", "spirit_leaf_crop", "dew_blossom_crop", "sunroot_crop", "blood_berry_crop", "cloud_fungus_crop", "calm_lotus_crop",
            "cinder_soil", "end_sand_soil", "red_furnace_vine_crop", "star_dew_grass_crop",
            "alchemy_furnace",
            "wall_plaque",
            "wall_plaque_vertical",
            "hanging_plaque",
            "hanging_plaque_vertical",
            "rockery_block",
            "rockery_cascade",
            "test_item_block",
            "spirit_testing_stele",
            "technique_inheritance_stele",
            "scripture_shelf",
            "rune_lamp",
            "tall_street_lamp",
            "low_street_lamp",
            "drying_rack",
            "spirit_stone_ore",
            "deepslate_spirit_stone_ore");

    private ModBlocks() {
    }

    public static void register(IEventBus modEventBus) {
        BLOCKS.register(modEventBus);
    }

    public static void verifyRegistered() {
        for (String id : BLOCK_IDS) {
            ResourceLocation key = ResourceLocation.fromNamespaceAndPath(YuanxianMod.MOD_ID, id);
            if (!BuiltInRegistries.BLOCK.containsKey(key)) {
                throw new IllegalStateException("Missing registered Yuanxian block: " + key);
            }
        }
        LOGGER.info("Verified {} Yuanxian blocks in BuiltInRegistries.BLOCK", BLOCK_IDS.size());
    }

    private static BlockBehaviour.Properties plaqueProperties() {
        return BlockBehaviour.Properties.of()
                .strength(0.8F)
                .noOcclusion();
    }

    private static BlockBehaviour.Properties rockeryProperties() {
        // Stone-class: slow to mine, occludes (the sub-block model is non-cube so
        // noOcclusion is not needed — the VoxelShape table governs light/cull).
        return BlockBehaviour.Properties.of()
                .strength(1.5F)
                .noOcclusion();
    }

    private static BlockBehaviour.Properties cascadeProperties() {
        // Visual-only trickle: passable (no collision), non-occluding, trivially
        // breakable, no loot (it is a structure-placed decoration, not an item).
        return BlockBehaviour.Properties.of()
                .noCollission()
                .noOcclusion()
                .strength(0.1F)
                .noLootTable();
    }

    private static BlockBehaviour.Properties testItemBlockProperties() {
        return BlockBehaviour.Properties.of()
                .strength(0.6F);
    }

    private static BlockBehaviour.Properties steleProperties(SoundType soundType) {
        return BlockBehaviour.Properties.of()
                .strength(1.5F, 6.0F)
                .requiresCorrectToolForDrops()
                .sound(soundType)
                .noOcclusion();
    }

    private static BlockBehaviour.Properties scriptureShelfProperties() {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.WOOD)
                .strength(1.5F)
                .sound(SoundType.WOOD)
                .noOcclusion()
                .pushReaction(PushReaction.BLOCK);
    }

    private static BlockBehaviour.Properties spiritStoneOreProperties() {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.STONE)
                .instrument(NoteBlockInstrument.BASEDRUM)
                .requiresCorrectToolForDrops()
                .strength(3.0F, 3.0F);
    }

    private static BlockBehaviour.Properties deepslateSpiritStoneOreProperties() {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.DEEPSLATE)
                .instrument(NoteBlockInstrument.BASEDRUM)
                .requiresCorrectToolForDrops()
                .strength(4.5F, 3.0F)
                .sound(SoundType.DEEPSLATE);
    }
}
