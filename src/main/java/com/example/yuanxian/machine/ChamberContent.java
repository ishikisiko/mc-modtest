package com.example.yuanxian.machine;

import com.example.yuanxian.YuanxianMod;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ChamberContent {
    public static final String ID = "machine_chamber";
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(YuanxianMod.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(YuanxianMod.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, YuanxianMod.MOD_ID);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, YuanxianMod.MOD_ID);
    public static final Supplier<ChamberBlock> BLOCK = BLOCKS.register(ID, () -> new ChamberBlock(
            Block.Properties.of().strength(2.5F, 6F).sound(SoundType.STONE).noOcclusion().pushReaction(PushReaction.BLOCK)));
    public static final Supplier<BlockEntityType<ChamberEntity>> ENTITY = ENTITIES.register(ID,
            () -> BlockEntityType.Builder.of(ChamberEntity::new, BLOCK.get()).build(null));
    public static final Supplier<MenuType<ChamberMenu>> MENU = MENUS.register(ID,
            () -> new MenuType<>(ChamberMenu::new, FeatureFlags.DEFAULT_FLAGS));

    static { ITEMS.registerSimpleBlockItem(ID, BLOCK); }

    private ChamberContent() {}

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        MENUS.register(bus);
        bus.addListener(ChamberContent::capabilities);
        bus.addListener(ChamberContent::creative);
    }

    private static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ENTITY.get(), ChamberEntity::capability);
    }

    private static void creative(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey().location().equals(ResourceLocation.withDefaultNamespace("redstone_blocks")))
            event.accept(BLOCK.get());
    }
}
