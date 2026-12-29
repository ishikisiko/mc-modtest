package com.example.yuanxian.item;

import com.mojang.serialization.Codec;
import com.example.yuanxian.alchemy.PillQuality;
import com.example.yuanxian.kitchen.FoodTier;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Persistent synchronized metadata for items. */
public final class ModDataComponents {
    public static final DeferredRegister.DataComponents DATA_COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, "yuanxian");

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<com.example.yuanxian.forging.ForgeCraft>> FORGE_CRAFT =
            DATA_COMPONENTS.registerComponentType("forge_craft", builder -> builder
                    .persistent(com.example.yuanxian.forging.ForgeCraft.CODEC).networkSynchronized(com.example.yuanxian.forging.ForgeCraft.STREAM_CODEC));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<com.example.yuanxian.forging.ForgeHeat>> FORGE_HEAT =
            DATA_COMPONENTS.registerComponentType("forge_heat", builder -> builder
                    .persistent(com.example.yuanxian.forging.ForgeHeat.CODEC).networkSynchronized(com.example.yuanxian.forging.ForgeHeat.STREAM_CODEC));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<com.example.yuanxian.forging.FireSeed>> FIRE_SEED =
            DATA_COMPONENTS.registerComponentType("fire_seed", builder -> builder
                    .persistent(com.example.yuanxian.forging.FireSeed.CODEC).networkSynchronized(com.example.yuanxian.forging.FireSeed.STREAM_CODEC));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<com.example.yuanxian.forging.CopperInfusion>> COPPER_INFUSION =
            DATA_COMPONENTS.registerComponentType("copper_infusion", builder -> builder
                    .persistent(com.example.yuanxian.forging.CopperInfusion.CODEC)
                    .networkSynchronized(com.example.yuanxian.forging.CopperInfusion.STREAM_CODEC));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<com.example.yuanxian.forging.Workpiece>> WORKPIECE =
            DATA_COMPONENTS.registerComponentType("workpiece", builder -> builder
                    .persistent(com.example.yuanxian.forging.Workpiece.CODEC)
                    .networkSynchronized(com.example.yuanxian.forging.Workpiece.STREAM_CODEC));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<com.example.yuanxian.forging.TemperRecord>> TEMPER =
            DATA_COMPONENTS.registerComponentType("temper", builder -> builder
                    .persistent(com.example.yuanxian.forging.TemperRecord.CODEC)
                    .networkSynchronized(com.example.yuanxian.forging.TemperRecord.STREAM_CODEC));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> WEAPON_UPGRADES =
            DATA_COMPONENTS.registerComponentType("weapon_upgrades", builder -> builder
                    .persistent(Codec.intRange(0, 3)).networkSynchronized(ByteBufCodecs.VAR_INT));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> MATERIAL_GRADE =
            DATA_COMPONENTS.registerComponentType("material_grade", builder -> builder
                    .persistent(Codec.intRange(1, 3)).networkSynchronized(ByteBufCodecs.VAR_INT));

    /** 飞剑三条祭炼线的层数。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<com.example.yuanxian.entity.flight.SwordRefinement>> SWORD_REFINEMENT =
            DATA_COMPONENTS.registerComponentType("sword_refinement", builder -> builder
                    .persistent(com.example.yuanxian.entity.flight.SwordRefinement.CODEC)
                    .networkSynchronized(com.example.yuanxian.entity.flight.SwordRefinement.STREAM_CODEC));

    /** The technique a manual teaches. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ResourceLocation>> TECHNIQUE =
            DATA_COMPONENTS.registerComponentType("technique", builder -> builder
                    .persistent(ResourceLocation.CODEC)
                    .networkSynchronized(ResourceLocation.STREAM_CODEC));

    /** Study points already comprehended from a manual; absent means 0. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> COMPREHENSION =
            DATA_COMPONENTS.registerComponentType("comprehension", builder -> builder
                    .persistent(Codec.intRange(0, Integer.MAX_VALUE))
                    .networkSynchronized(ByteBufCodecs.VAR_INT));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> FOOD_TIER =
            DATA_COMPONENTS.registerComponentType("food_tier", builder -> builder
                    .persistent(FoodTier.CODEC).networkSynchronized(FoodTier.STREAM_CODEC));

    /** Same-recipe pill quality; absence means the legacy lower-quality baseline. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> PILL_QUALITY =
            DATA_COMPONENTS.registerComponentType("pill_quality", builder -> builder
                    .persistent(PillQuality.CODEC)
                    .networkSynchronized(PillQuality.STREAM_CODEC));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<com.example.yuanxian.forging.ForgeMark>> FORGE_MARK =
            DATA_COMPONENTS.registerComponentType("forge_mark", builder -> builder
                    .persistent(com.example.yuanxian.forging.ForgeMark.CODEC)
                    .networkSynchronized(com.example.yuanxian.forging.ForgeMark.STREAM_CODEC));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<com.example.yuanxian.spiritstone.SpiritStoneLedger>> SPIRIT_STONE_BALANCE =
            DATA_COMPONENTS.register("spirit_stone_balance", () -> com.example.yuanxian.spiritstone.SpiritStoneLedger.TYPE);

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ResourceLocation>> LAST_MINED_ORE_FAMILY =
            DATA_COMPONENTS.registerComponentType("last_mined_ore_family", builder -> builder
                    .persistent(ResourceLocation.CODEC).networkSynchronized(ResourceLocation.STREAM_CODEC));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<CompanionSwordItem.Mark>> COMPANION_SWORD =
            DATA_COMPONENTS.registerComponentType("companion_sword", builder -> builder.persistent(CompanionSwordItem.Mark.CODEC));

    private ModDataComponents() {
    }

    public static void register(IEventBus modEventBus) {
        DATA_COMPONENTS.register(modEventBus);
    }
}
