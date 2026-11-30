package com.example.yuanxian.forging;

import com.example.yuanxian.YuanxianMod;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ForgingMinerals {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(YuanxianMod.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(YuanxianMod.MOD_ID);

    static {
        ore("tin_ore", MapColor.STONE, SoundType.STONE, 3.0F);
        ore("green_vein_jade_ore", MapColor.STONE, SoundType.STONE, 3.0F);
        ore("meteoric_iron_ore", MapColor.DEEPSLATE, SoundType.DEEPSLATE, 4.5F);
        for (String item : new String[]{"raw_tin", "tin_ingot", "green_vein_jade", "raw_meteoric_iron", "meteoric_iron_ingot"}) {
            ITEMS.registerSimpleItem(item);
        }
    }

    private ForgingMinerals() { }

    private static void ore(String id, MapColor color, SoundType sound, float hardness) {
        var block = BLOCKS.registerBlock(id, Block::new, BlockBehaviour.Properties.of()
                .mapColor(color).sound(sound).strength(hardness, 3.0F).requiresCorrectToolForDrops());
        ITEMS.registerSimpleBlockItem(block);
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
    }

    public static void creative(CreativeModeTab.Output output) {
        ITEMS.getEntries().forEach(entry -> output.accept(entry.get()));
    }
}
