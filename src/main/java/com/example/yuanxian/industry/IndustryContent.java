package com.example.yuanxian.industry;

import com.example.yuanxian.YuanxianMod;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.VanillaGameEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class IndustryContent {
    private static final String MOD = YuanxianMod.MOD_ID;
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MOD);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MOD);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MOD);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, MOD);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MOD);
    static final Map<String,DeferredBlock<MachineBlock>> MACHINES = new LinkedHashMap<>();

    static {
        for (var spec : IndustryRules.config().machines()) {
            var block = BLOCKS.registerBlock(spec.id(), props -> new MachineBlock(props, spec),
                    BlockBehaviour.Properties.of().strength(3.5F, 8F).requiresCorrectToolForDrops()
                            .sound(SoundType.COPPER).pushReaction(PushReaction.BLOCK).noOcclusion());
            MACHINES.put(spec.id(), block);
            ITEMS.registerSimpleBlockItem(spec.id(), block, new Item.Properties().stacksTo(1));
        }
        for (var key : IndustryRules.config().items().keySet()) {
            if (key.equals("workshop_blueprint"))
                ITEMS.registerItem(key, props -> new WorkshopBlueprint(props.stacksTo(1)));
            else ITEMS.registerItem(key, props -> new IndustryItem(props, key));
        }
        TABS.register("industry", () -> CreativeModeTab.builder().title(Component.literal("源仙 · 工坊"))
                .icon(() -> new ItemStack(MACHINES.get("rolling_mill").get()))
                .displayItems((params, output) -> ITEMS.getEntries().forEach(entry -> output.accept(entry.get())))
                .build());
    }

    static final Supplier<BlockEntityType<MachineEntity>> ENTITY = ENTITIES.register("workshop_machine",
            () -> BlockEntityType.Builder.of(MachineEntity::new, blocks()).build(null));
    public static final Supplier<MenuType<MachineMenu>> MENU = MENUS.register("workshop_machine",
            () -> new MenuType<>(MachineMenu::new, FeatureFlags.DEFAULT_FLAGS));

    public static final Supplier<MenuType<CommissionMenu>> COMMISSION = MENUS.register("workshop_commission",
            () -> new MenuType<>(CommissionMenu::new, FeatureFlags.DEFAULT_FLAGS));

    private IndustryContent() {}
    private static Block[] blocks() { return MACHINES.values().stream().map(Supplier::get).toArray(Block[]::new); }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        MENUS.register(bus);
        TABS.register(bus);
        bus.addListener(IndustryContent::capabilities);
        NeoForge.EVENT_BUS.addListener(IndustryContent::lightning);
        NeoForge.EVENT_BUS.addListener(IndustryContent::protectContents);
        NeoForge.EVENT_BUS.addListener(WorkshopLedger::tick);
    }

    private static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerBlock(Capabilities.ItemHandler.BLOCK, (level, pos, state, unused, side) -> {
            var root = MachineBlock.root(level, pos);
            return root == null ? null : root.port(side);
        }, blocks());
    }

    private static void protectContents(BlockEvent.BreakEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player) || !(event.getState().getBlock() instanceof MachineBlock block)
                || !(event.getLevel() instanceof ServerLevel level)) return;
        var state = event.getState();
        var anchor = block.offset(event.getPos(), state.getValue(MachineBlock.FACING), -state.getValue(MachineBlock.PART));
        if (!level.hasChunkAt(anchor)) {
            event.setCanceled(true);
            return;
        }
        var machine = MachineBlock.root(level, anchor);
        if (machine == null) return;
        if (!machine.canUse(player)) {
            player.displayClientMessage(Component.literal("只能拆除自己的设备"), true);
            event.setCanceled(true);
        } else if (machine.packed() && !player.isCreative() && !player.hasCorrectToolForDrops(state, level, event.getPos())) {
            player.displayClientMessage(Component.literal("请用石镐或更好的镐回收设备和存货"), true);
            event.setCanceled(true);
        }
    }

    private static void lightning(VanillaGameEvent event) {
        if (!GameEvent.LIGHTNING_STRIKE.equals(event.getVanillaEvent())
                || !(event.getLevel() instanceof ServerLevel level)
                || !(event.getCause() instanceof LightningBolt bolt) || bolt.getCause() != null) return;
        var pos = BlockPos.containing(event.getEventPosition());
        if (!level.hasChunkAt(pos)) return;
        var rod = level.getBlockState(pos).is(Blocks.LIGHTNING_ROD) ? pos : pos.below();
        if (level.getBlockState(rod).is(Blocks.LIGHTNING_ROD)
                && MachineBlock.root(level, rod.below()) instanceof MachineEntity table)
            table.charge(bolt.getUUID());
    }
}
