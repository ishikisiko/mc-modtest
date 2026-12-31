package com.example.yuanxian.golem;

import com.example.yuanxian.YuanxianMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class GolemContent {
    private static final String MOD = YuanxianMod.MOD_ID;
    private static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, MOD);
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MOD);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MOD);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, MOD);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MOD);

    public static final net.neoforged.neoforge.registries.DeferredHolder<EntityType<?>, EntityType<WorkshopGolem>> GOLEM =
            TYPES.register("workshop_golem", id -> EntityType.Builder.of(WorkshopGolem::new, MobCategory.MISC)
                    .sized(.88F, 1.0F).eyeHeight(.74F).clientTrackingRange(8).build(id.toString()));
    public static final java.util.function.Supplier<GolemSocket> SOCKET = BLOCKS.register("golem_socket",
            () -> new GolemSocket(BlockBehaviour.Properties.of().strength(3, 6).noOcclusion().pushReaction(PushReaction.BLOCK)));
    public static final java.util.function.Supplier<Item> WAND = ITEMS.register("golem_wand", GolemWand::new);
    public static final java.util.function.Supplier<Item> DORMANT = ITEMS.register("dormant_golem", GolemWand::dormant);
    public static final java.util.function.Supplier<MenuType<GolemMenu>> MENU = MENUS.register("workshop_golem",
            () -> new MenuType<>(GolemMenu::new, FeatureFlags.DEFAULT_FLAGS));

    static {
        ITEMS.registerSimpleBlockItem("golem_socket", SOCKET);
        TABS.register("workshop_golem", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.yuanxian.workshop_golem"))
                .icon(() -> new ItemStack(DORMANT.get()))
                .displayItems((parameters, output) -> {
                    output.accept(DORMANT.get());
                    output.accept(WAND.get());
                    output.accept(SOCKET.get());
                }).build());
    }

    private GolemContent() {}

    public static void register(IEventBus bus) {
        TYPES.register(bus);
        BLOCKS.register(bus);
        ITEMS.register(bus);
        MENUS.register(bus);
        TABS.register(bus);
        bus.addListener((EntityAttributeCreationEvent event) -> event.put(GOLEM.get(), WorkshopGolem.attributes().build()));
    }
}
