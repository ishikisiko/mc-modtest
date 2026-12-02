package com.example.yuanxian.logistics.array;

import com.example.yuanxian.YuanxianMod;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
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
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class SpaceArrayContent {
    enum Part {
        FOOT("space_array_pillar_base"), RING("space_array_stone"), CORE("space_array_core"),
        PORT("space_array_cargo_interface"), POST("space_array_pillar"), FOCUS("space_array_focus"),
        FUEL("spirit_stone_interface");

        final String id;
        Part(String id) { this.id = id; }
    }

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(YuanxianMod.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(YuanxianMod.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, YuanxianMod.MOD_ID);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, YuanxianMod.MOD_ID);
    public static final Supplier<MenuType<SpaceArrayMenu>> MENU = MENUS.register("space_array",
            () -> new MenuType<>(SpaceArrayMenu::new, FeatureFlags.DEFAULT_FLAGS));
    private static final Map<Part, DeferredBlock<SpaceArrayBlock>> PARTS = new EnumMap<>(Part.class);

    static {
        for (Part part : Part.values()) {
            if (part == Part.FUEL) continue;
            var block = BLOCKS.register(part.id, () -> makeBlock(part));
            PARTS.put(part, block);
            ITEMS.registerSimpleBlockItem(part.id, block);
        }
    }

    static final Supplier<BlockEntityType<SpaceArrayCoreEntity>> CORE =
            ENTITIES.register(Part.CORE.id, () -> BlockEntityType.Builder
                    .of(SpaceArrayCoreEntity::new, PARTS.get(Part.CORE).get()).build(null));
    static final Supplier<BlockEntityType<SpaceArrayCargoEntity>> CARGO =
            ENTITIES.register(Part.PORT.id, () -> BlockEntityType.Builder
                    .of(SpaceArrayCargoEntity::new, PARTS.get(Part.PORT).get()).build(null));

    private SpaceArrayContent() {}

    private static SpaceArrayBlock makeBlock(Part part) {
        var props = Block.Properties.of().strength(2F, 6F).sound(SoundType.STONE).requiresCorrectToolForDrops()
                .noOcclusion().pushReaction(PushReaction.BLOCK);
        return switch (part) {
            case CORE -> new SpaceArrayBlock.Core(props);
            case PORT -> new SpaceArrayBlock.Cargo(props);
            default -> new SpaceArrayBlock(part, props);
        };
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        MENUS.register(bus);
        bus.addListener(SpaceArrayContent::capabilities);
        bus.addListener(SpaceArrayContent::creative);
    }

    public static boolean sharesCargo(ServerLevel level, BlockPos first, BlockPos second) {
        var cargoPort = PARTS.get(Part.PORT).get();
        if (!level.getBlockState(first).is(cargoPort) || !level.getBlockState(second).is(cargoPort)) return false;
        var owner = SpaceArrayPattern.owner(level, first);
        return owner != null && owner == SpaceArrayPattern.owner(level, second);
    }

    private static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerBlock(Capabilities.ItemHandler.BLOCK, (level, pos, state, entity, side) ->
                SpaceArrayCargoAccess.get(level, pos, state, side), PARTS.get(Part.PORT).get());
    }

    private static void creative(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey().location().equals(ResourceLocation.withDefaultNamespace("redstone_blocks"))) {
            PARTS.values().forEach(block -> event.accept(block.get()));
        }
    }
}
