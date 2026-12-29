package com.example.yuanxian.furniture;

import com.example.yuanxian.YuanxianMod;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 可以打开的屋内家具。三种木料的矮柜各是一个方块，共用一种方块实体。 */
public final class FurnitureContent {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(YuanxianMod.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(YuanxianMod.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, YuanxianMod.MOD_ID);

    public static final DeferredBlock<CabinetBlock> PINE_CABINET = cabinet("pine_cabinet", MapColor.WOOD);
    public static final DeferredBlock<CabinetBlock> GREENWOOD_CABINET = cabinet("greenwood_cabinet", MapColor.COLOR_GREEN);
    public static final DeferredBlock<CabinetBlock> LACQUER_CABINET = cabinet("lacquer_cabinet", MapColor.COLOR_RED);
    private static final List<DeferredBlock<CabinetBlock>> CABINETS = List.of(PINE_CABINET, GREENWOOD_CABINET, LACQUER_CABINET);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CabinetBlockEntity>> CABINET_ENTITY =
            ENTITIES.register("cabinet", () -> BlockEntityType.Builder.of(CabinetBlockEntity::new,
                    PINE_CABINET.get(), GREENWOOD_CABINET.get(), LACQUER_CABINET.get()).build(null));

    private static DeferredBlock<CabinetBlock> cabinet(String id, MapColor color) {
        var block = BLOCKS.register(id, () -> new CabinetBlock(BlockBehaviour.Properties.of().mapColor(color)
                .strength(2.5F).sound(SoundType.WOOD).noOcclusion().ignitedByLava()));
        ITEMS.registerSimpleBlockItem(block);
        return block;
    }

    public static void display(Consumer<ItemStack> output) {
        for (var cabinet : CABINETS) output.accept(new ItemStack(cabinet.get()));
    }

    /** 三种矮柜当前语言下的名字。 */
    public static java.util.Set<String> names() {
        return CABINETS.stream().map(cabinet -> cabinet.get().getName().getString()).collect(java.util.stream.Collectors.toSet());
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
    }

    private FurnitureContent() {}
}
