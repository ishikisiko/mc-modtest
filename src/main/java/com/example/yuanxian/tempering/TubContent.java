package com.example.yuanxian.tempering;

import com.example.yuanxian.YuanxianMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 浴桶的方块、物品、坐具和菜单。 */
public final class TubContent {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(YuanxianMod.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(YuanxianMod.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, YuanxianMod.MOD_ID);
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, YuanxianMod.MOD_ID);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, YuanxianMod.MOD_ID);

    public static final DeferredBlock<TubBlock> TUB = BLOCKS.register("bath_tub", () -> new TubBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.WOOD).strength(2.5F).sound(SoundType.WOOD).noOcclusion().ignitedByLava().pushReaction(PushReaction.BLOCK)
            .lightLevel(state -> state.getValue(TubBlock.BATH).brewing() ? 8 : 0)));
    public static final DeferredItem<BlockItem> TUB_ITEM = ITEMS.registerSimpleBlockItem(TUB);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TubBlockEntity>> TUB_ENTITY =
            BLOCK_ENTITIES.register("bath_tub", () -> BlockEntityType.Builder.of(TubBlockEntity::new, TUB.get()).build(null));
    public static final DeferredHolder<EntityType<?>, EntityType<TubSeat>> SEAT = ENTITIES.register("bath_seat",
            id -> EntityType.Builder.<TubSeat>of(TubSeat::new, MobCategory.MISC).noSave().noSummon().fireImmune()
                    .sized(.1F, .1F).passengerAttachments(Vec3.ZERO).clientTrackingRange(8).updateInterval(20).build(id.toString()));
    public static final DeferredHolder<MenuType<?>, MenuType<TubMenu>> MENU =
            MENUS.register("bath_tub", () -> new MenuType<>(TubMenu::new, FeatureFlags.DEFAULT_FLAGS));

    private TubContent() {}

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        BLOCK_ENTITIES.register(bus);
        ENTITIES.register(bus);
        MENUS.register(bus);
        // 坐具不存档。先起身再存玩家，免得重进时卡在桶底。
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (PlayerEvent.PlayerLoggedOutEvent event) -> {
            if (event.getEntity().getVehicle() instanceof TubSeat) event.getEntity().stopRiding();
        });
    }
}
