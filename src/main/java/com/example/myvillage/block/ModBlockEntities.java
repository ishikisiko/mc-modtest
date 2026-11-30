package com.example.myvillage.block;

import com.example.myvillage.MyVillageMod;
import com.example.myvillage.block.entity.ScriptureShelfBlockEntity;
import com.example.myvillage.block.entity.AlchemyFurnaceBlockEntity;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/** MyVillage block entity types; registered right after {@link ModBlocks}. */
public final class ModBlockEntities {
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MyVillageMod.MOD_ID);

    public static final Supplier<BlockEntityType<com.example.myvillage.exploration.treasure.PersonalTreasureChest>> PERSONAL_TREASURE =
            BLOCK_ENTITIES.register("personal_treasure", () -> BlockEntityType.Builder.of(
                    com.example.myvillage.exploration.treasure.PersonalTreasureChest::new,
                    ModBlocks.COMMON_TREASURE_CHEST.get(), ModBlocks.RARE_TREASURE_CHEST.get(),
                    ModBlocks.LEGENDARY_TREASURE_CHEST.get()).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final Supplier<BlockEntityType<com.example.myvillage.forging.PreparationBlockEntity>> FORGING_DING =
            BLOCK_ENTITIES.register("forging_ding", () -> BlockEntityType.Builder.of(
                    com.example.myvillage.forging.PreparationBlockEntity::new,ModBlocks.FORGING_TABLE.get()).build(null));

    public static final Supplier<BlockEntityType<com.example.myvillage.forging.HeatingKilnBlockEntity>> HEATING_KILN =
            BLOCK_ENTITIES.register("heating_kiln", () -> BlockEntityType.Builder.of(com.example.myvillage.forging.HeatingKilnBlockEntity::new,ModBlocks.HEATING_KILN.get()).build(null));
    public static final Supplier<BlockEntityType<com.example.myvillage.forging.AssemblyBlockEntity>> ASSEMBLY_TABLE =
            BLOCK_ENTITIES.register("assembly_table", () -> BlockEntityType.Builder.of(com.example.myvillage.forging.AssemblyBlockEntity::new,ModBlocks.ASSEMBLY_TABLE.get()).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final Supplier<BlockEntityType<com.example.myvillage.block.entity.QuenchingTroughBlockEntity>> QUENCHING_TROUGH =
            BLOCK_ENTITIES.register("quenching_trough", () -> BlockEntityType.Builder.of(
                    com.example.myvillage.block.entity.QuenchingTroughBlockEntity::new,
                    ModBlocks.QUENCHING_TROUGH.get()).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final Supplier<BlockEntityType<com.example.myvillage.block.entity.ForgingAnvilBlockEntity>> FORGING_ANVIL =
            BLOCK_ENTITIES.register("forging_anvil", () -> BlockEntityType.Builder.of(
                    com.example.myvillage.block.entity.ForgingAnvilBlockEntity::new,
                    ModBlocks.FORGING_ANVIL.get()).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final Supplier<BlockEntityType<com.example.myvillage.boss.lair.ThunderTigerLairBlockEntity>> THUNDER_TIGER_LAIR =
            BLOCK_ENTITIES.register("thunder_tiger_lair_anchor", () -> BlockEntityType.Builder.of(
                    com.example.myvillage.boss.lair.ThunderTigerLairBlockEntity::new,
                    ModBlocks.THUNDER_TIGER_LAIR_ANCHOR.get()).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final Supplier<BlockEntityType<com.example.myvillage.ruins.BattleCacheBlockEntity>> BATTLE_CACHE =
            BLOCK_ENTITIES.register("battle_cache", () -> BlockEntityType.Builder.of(
                    com.example.myvillage.ruins.BattleCacheBlockEntity::new, ModBlocks.BATTLE_CACHE.get(), ModBlocks.DEMON_TRIAL_CORE.get()).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final Supplier<BlockEntityType<com.example.myvillage.ruins.RuinCoreBlockEntity>> RUIN_CORE =
            BLOCK_ENTITIES.register("ruin_core", () -> BlockEntityType.Builder.of(
                    com.example.myvillage.ruins.RuinCoreBlockEntity::new, ModBlocks.RUIN_CORE.get()).build(null));

    @SuppressWarnings("DataFlowIssue") // a null data fixer type is the vanilla idiom for mod block entities
    public static final Supplier<BlockEntityType<ScriptureShelfBlockEntity>> SCRIPTURE_SHELF =
            BLOCK_ENTITIES.register("scripture_shelf",
                    () -> BlockEntityType.Builder.of(ScriptureShelfBlockEntity::new,
                            ModBlocks.SCRIPTURE_SHELF.get()).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final Supplier<BlockEntityType<AlchemyFurnaceBlockEntity>> ALCHEMY_FURNACE =
            BLOCK_ENTITIES.register("alchemy_furnace", () -> BlockEntityType.Builder.of(
                    AlchemyFurnaceBlockEntity::new, ModBlocks.ALCHEMY_FURNACE.get()).build(null));

    private ModBlockEntities() {
    }

    public static void register(IEventBus modEventBus) {
        BLOCK_ENTITIES.register(modEventBus);
    }
}
