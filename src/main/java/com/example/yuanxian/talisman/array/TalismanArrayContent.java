package com.example.yuanxian.talisman.array;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.talisman.array.TalismanArrayLayout.Part;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class TalismanArrayContent {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(YuanxianMod.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(YuanxianMod.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, YuanxianMod.MOD_ID);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, YuanxianMod.MOD_ID);
    private static final Map<Part, DeferredBlock<TalismanArrayBlock>> PARTS = new EnumMap<>(Part.class);

    static {
        for (var role : Part.values()) {
            String id = "talisman_array_" + role.name().toLowerCase(Locale.ROOT);
            var part = BLOCKS.register(id, () -> {
                var props = BlockBehaviour.Properties.of().strength(2.7f, 6).sound(SoundType.METAL)
                        .noOcclusion().dynamicShape().pushReaction(PushReaction.BLOCK);
                return switch (role) {
                    case CORE -> new TalismanArrayBlock.Oriented(role, props);
                    case PORT -> new TalismanArrayBlock.PortBlock(props);
                    default -> new TalismanArrayBlock(role, props);
                };
            });
            PARTS.put(role, part);
            ITEMS.registerSimpleBlockItem(id, part);
        }
    }

    public static final Supplier<BlockEntityType<TalismanArrayEntity>> CORE = ENTITIES.register("talisman_array_core",
            () -> BlockEntityType.Builder.of(TalismanArrayEntity::new, part(Part.CORE)).build(null));
    static final Supplier<BlockEntityType<TalismanArrayPort>> PORT = ENTITIES.register("talisman_array_port",
            () -> BlockEntityType.Builder.of(TalismanArrayPort::new, part(Part.PORT)).build(null));
    public static final Supplier<MenuType<TalismanArrayMenu>> MENU = MENUS.register("talisman_array",
            () -> new MenuType<>(TalismanArrayMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final Supplier<MenuType<TalismanArrayPortMenu>> PORT_MENU = MENUS.register("talisman_array_port",
            () -> new MenuType<>(TalismanArrayPortMenu::new, FeatureFlags.DEFAULT_FLAGS));

    private TalismanArrayContent() {}
    public static TalismanArrayBlock part(Part part) { return PARTS.get(part).get(); }
    public static Set<ResourceLocation> maskedModels() {
        return PARTS.entrySet().stream().filter(e -> e.getKey() != Part.PORT).map(e -> e.getValue().getId())
                .collect(Collectors.toUnmodifiableSet());
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        MENUS.register(bus);
        bus.addListener((net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent e) ->
                e.registerBlockEntity(Capabilities.ItemHandler.BLOCK, PORT.get(), TalismanArrayPort::access));
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(TalismanArrayCommands::register);
    }

    public static void creative(net.minecraft.world.item.CreativeModeTab.Output output) {
        for (Part part : Part.values()) output.accept(part(part));
    }
}
