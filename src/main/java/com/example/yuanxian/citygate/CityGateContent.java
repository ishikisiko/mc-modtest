package com.example.yuanxian.citygate;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.*;

public final class CityGateContent {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks("yuanxian");
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE,"yuanxian");
    public static final DeferredBlock<WinchBlock> WINCH = BLOCKS.register("city_gate_winch",
            () -> new WinchBlock(BlockBehaviour.Properties.of().strength(-1,3600000).sound(SoundType.COPPER).noOcclusion()));
    public static final DeferredBlock<GatePassage> PASSAGE = BLOCKS.register("city_gate_passage",
            () -> new GatePassage(BlockBehaviour.Properties.of().strength(-1,3600000).noOcclusion().noLootTable()));
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<WinchEntity>> ENTITY = ENTITIES.register(
            "city_gate_winch", () -> BlockEntityType.Builder.of(WinchEntity::new,WINCH.get()).build(null));
    public static void register(IEventBus bus){BLOCKS.register(bus);ENTITIES.register(bus);}
    private CityGateContent(){}
}
