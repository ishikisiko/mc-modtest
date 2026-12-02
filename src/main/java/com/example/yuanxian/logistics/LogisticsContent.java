package com.example.yuanxian.logistics;

import com.example.yuanxian.YuanxianMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class LogisticsContent {
    private static final ResourceLocation REDSTONE_TAB = ResourceLocation.withDefaultNamespace("redstone_blocks");
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(YuanxianMod.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(YuanxianMod.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, YuanxianMod.MOD_ID);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, YuanxianMod.MOD_ID);
    public static final java.util.function.Supplier<MenuType<LogisticsMenu>> MENU =
            MENUS.register("logistics_interface", () -> new MenuType<>(LogisticsMenu::new, FeatureFlags.DEFAULT_FLAGS));
    static final DeferredItem<Item> FILTER =
            ITEMS.registerSimpleItem("logistics_filter", new Item.Properties().stacksTo(1));
    private static final DeferredItem<LogisticsSpeedItem> SPEED_I =
            ITEMS.register("logistics_speed", () -> new LogisticsSpeedItem(LogisticsConfig.SPEED_BATCH_I::get));
    private static final DeferredItem<LogisticsSpeedItem> SPEED_II =
            ITEMS.register("logistics_speed_2", () -> new LogisticsSpeedItem(LogisticsConfig.SPEED_BATCH_II::get));
    private static final DeferredItem<LogisticsSpeedItem> SPEED_III =
            ITEMS.register("logistics_speed_3", () -> new LogisticsSpeedItem(LogisticsConfig.SPEED_BATCH_III::get));
    static final DeferredItem<Item> CAPACITY =
            ITEMS.registerSimpleItem("logistics_capacity", new Item.Properties().stacksTo(1));

    static final DeferredBlock<TransportPipeBlock> PIPE =
            BLOCKS.register("transport_pipe", () -> new TransportPipeBlock(properties()));
    static final DeferredBlock<LogisticsInterfaceBlock> INTERFACE =
            BLOCKS.register("logistics_interface", () -> new LogisticsInterfaceBlock(properties()));
    static final java.util.function.Supplier<BlockEntityType<LogisticsInterfaceEntity>> INTERFACE_ENTITY =
            ENTITIES.register("logistics_interface",
                    () -> BlockEntityType.Builder.of(LogisticsInterfaceEntity::new, INTERFACE.get()).build(null));

    static {
        ITEMS.registerSimpleBlockItem("transport_pipe", PIPE);
        ITEMS.registerSimpleBlockItem("logistics_interface", INTERFACE);
    }

    private LogisticsContent() {}

    public static boolean isFilterPlugin(ItemStack stack) { return stack.is(FILTER.get()); }

    public static void register(IEventBus bus, ModContainer container) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        MENUS.register(bus);
        bus.addListener(LogisticsTagPayload::register);
        bus.addListener(LogisticsContent::addItems);
        container.registerConfig(ModConfig.Type.SERVER, LogisticsConfig.SPEC, "yuanxian-logistics-server.toml");
    }

    private static BlockBehaviour.Properties properties() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_ORANGE).sound(SoundType.COPPER)
                .strength(1.5F, 6.0F).noOcclusion().pushReaction(PushReaction.BLOCK);
    }

    private static void addItems(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey().location().equals(REDSTONE_TAB)) {
            event.accept(PIPE.get());
            event.accept(INTERFACE.get());
            event.accept(FILTER.get());
            event.accept(SPEED_I.get());
            event.accept(SPEED_II.get());
            event.accept(SPEED_III.get());
            event.accept(CAPACITY.get());
        }
    }
}
