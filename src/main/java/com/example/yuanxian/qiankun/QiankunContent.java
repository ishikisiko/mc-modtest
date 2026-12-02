package com.example.yuanxian.qiankun;

import com.example.yuanxian.YuanxianMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;
import java.util.function.Supplier;

public final class QiankunContent {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(YuanxianMod.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(YuanxianMod.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, YuanxianMod.MOD_ID);
    private static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, YuanxianMod.MOD_ID);

    public static final Supplier<QiankunCoreBlock> CORE = BLOCKS.register("qiankun_core",
            () -> new QiankunCoreBlock(properties().noOcclusion()));
    public static final Supplier<QiankunPartBlock> FLOOR = part("qiankun_floor", QiankunPartBlock.Role.FLOOR);
    public static final Supplier<QiankunPartBlock> COLUMN = part("qiankun_column", QiankunPartBlock.Role.COLUMN);
    public static final Supplier<QiankunPartBlock> BEAM = part("qiankun_beam", QiankunPartBlock.Role.BEAM);
    public static final Supplier<QiankunPartBlock> SOCKET = part("qiankun_socket", QiankunPartBlock.Role.SOCKET);
    public static final Supplier<BlockEntityType<QiankunCoreEntity>> ENTITY = ENTITIES.register("qiankun_core",
            () -> BlockEntityType.Builder.of(QiankunCoreEntity::new, CORE.get()).build(null));

    static {
        ITEMS.registerSimpleBlockItem("qiankun_core", CORE);
        TABS.register("qiankun", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.yuanxian.qiankun"))
                .icon(() -> new ItemStack(CORE.get()))
                .displayItems((parameters, output) -> {
                    for (Supplier<? extends Block> block : List.of(CORE, FLOOR, COLUMN, BEAM, SOCKET))
                        output.accept(block.get());
                }).build());
    }

    private QiankunContent() { }

    private static BlockBehaviour.Properties properties() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.DEEPSLATE)
                .strength(3.0F, 8.0F).sound(SoundType.DEEPSLATE).pushReaction(PushReaction.BLOCK);
    }

    private static Supplier<QiankunPartBlock> part(String id, QiankunPartBlock.Role role) {
        var block = BLOCKS.register(id, () -> new QiankunPartBlock(role, properties().noOcclusion()));
        ITEMS.registerSimpleBlockItem(id, block);
        return block;
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        TABS.register(bus);
    }
}
