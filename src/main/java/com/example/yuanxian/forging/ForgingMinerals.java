package com.example.yuanxian.forging;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.forging.mineral.MineralFeature;
import com.example.yuanxian.forging.mineral.MineralReactions;
import com.example.yuanxian.forging.mineral.TideBedBlock;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.AmethystClusterBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ForgingMinerals {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(YuanxianMod.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(YuanxianMod.MOD_ID);
    private static final DeferredRegister<Feature<?>> FEATURES = DeferredRegister.create(Registries.FEATURE, YuanxianMod.MOD_ID);

    public static final DeferredBlock<Block> FROST_TRACE = BLOCKS.registerBlock("frost_trace", Block::new,
            stone().sound(SoundType.STONE));
    public static final DeferredBlock<TideBedBlock> TIDE_BED = BLOCKS.registerBlock("tide_crystal_bed", TideBedBlock::new,
            stone().randomTicks().pushReaction(PushReaction.BLOCK).sound(SoundType.AMETHYST));
    public static final DeferredBlock<AmethystClusterBlock> TIDE_CLUSTER = BLOCKS.registerBlock("tide_crystal_ore",
            properties -> new AmethystClusterBlock(13, 2, properties),
            stone().noOcclusion().lightLevel(state -> 6).sound(SoundType.AMETHYST_CLUSTER).pushReaction(PushReaction.DESTROY));
    public static final DeferredBlock<Block> THUNDER_SAND = BLOCKS.registerBlock("thunder_sand_ore", Block::new,
            stone().mapColor(MapColor.SAND).sound(SoundType.TUFF));
    public static final DeferredBlock<Block> THUNDER_CRYSTAL = BLOCKS.registerBlock("thunder_crystal_ore", Block::new,
            stone().mapColor(MapColor.SAND).sound(SoundType.AMETHYST).lightLevel(state -> 8));
    public static final DeferredBlock<RotatedPillarBlock> PETRIFIED_LOG = BLOCKS.registerBlock("petrified_log",
            RotatedPillarBlock::new, stone().mapColor(MapColor.WOOD));
    public static final DeferredBlock<Block> AMBER_HEART = BLOCKS.registerBlock("amber_heart", Block::new,
            stone().mapColor(MapColor.WOOD).lightLevel(state -> 3));
    public static final DeferredBlock<Block> GENGJIN_MOTHER = BLOCKS.registerBlock("gengjin_mother", Block::new,
            stone().strength(8, 1200).pushReaction(PushReaction.BLOCK).sound(SoundType.METAL).lightLevel(state -> 5));
    public static final DeferredItem<Item> GENGJIN_SAND = ITEMS.registerSimpleItem("gengjin_sand");

    static {
        ore("tin_ore", MapColor.STONE, SoundType.STONE, 3.0F);
        ore("green_vein_jade_ore", MapColor.STONE, SoundType.STONE, 3.0F);
        ore("meteoric_iron_ore", MapColor.DEEPSLATE, SoundType.DEEPSLATE, 4.5F);
        ore("silver_ore", MapColor.STONE, SoundType.STONE, 3.0F);
        ore("cinnabar_ore", MapColor.DEEPSLATE, SoundType.DEEPSLATE, 4.5F);
        ore("magnetite_ore", MapColor.STONE, SoundType.STONE, 3.0F);
        ore("cold_iron_ore", MapColor.STONE, SoundType.STONE, 3.5F);
        ore("amber_ore", MapColor.WOOD, SoundType.TUFF, 3.0F);
        ore("gengjin_ore", MapColor.DEEPSLATE, SoundType.DEEPSLATE, 5.0F);
        for (String item : new String[]{"raw_tin", "tin_ingot", "green_vein_jade", "raw_meteoric_iron", "meteoric_iron_ingot",
                "raw_silver", "silver_ingot", "silver_wire", "cinnabar", "magnetite", "raw_cold_iron", "cold_iron_ingot",
                "tide_crystal", "thunder_sand", "thunder_crystal", "wood_amber", "insect_amber", "gengjin_core", "gengjin_ingot"}) {
            ITEMS.registerSimpleItem(item);
        }
        for (var block : BLOCKS.getEntries()) ITEMS.registerSimpleBlockItem(block.getId().getPath(), block);
        for (var type : MineralFeature.Type.values()) FEATURES.register(type.id(), () -> new MineralFeature(type));
    }

    private ForgingMinerals() { }

    private static BlockBehaviour.Properties stone() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(3, 3).requiresCorrectToolForDrops();
    }

    private static void ore(String id, MapColor color, SoundType sound, float hardness) {
        BLOCKS.registerBlock(id, Block::new, stone().mapColor(color).sound(sound).strength(hardness, 3.0F));
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        FEATURES.register(bus);
        NeoForge.EVENT_BUS.addListener(MineralReactions::lightning);
    }

    public static void creative(CreativeModeTab.Output output) {
        ITEMS.getEntries().forEach(entry -> output.accept(entry.get()));
    }
}
