package com.example.yuanxian.cultivation;

import com.example.yuanxian.YuanxianMod;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class CultivationAttachments {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, YuanxianMod.MOD_ID);

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<com.example.yuanxian.exploration.treasure.FragmentSearch>> FRAGMENT_SEARCH =
            ATTACHMENT_TYPES.register("fragment_search", () -> AttachmentType.builder(
                    () -> com.example.yuanxian.exploration.treasure.FragmentSearch.EMPTY)
                    .serialize(com.example.yuanxian.exploration.treasure.FragmentSearch.CODEC).copyOnDeath().build());

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<Integer>> FORGING_SKILL =
            ATTACHMENT_TYPES.register("forging_skill", () -> AttachmentType.<Integer>builder(() -> 0)
                    .serialize(com.mojang.serialization.Codec.intRange(0,10000000)).copyOnDeath().build());

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<CultivationProfile>> PROFILE =
            ATTACHMENT_TYPES.register("cultivation_profile", () -> AttachmentType
                    .builder(CultivationProfile::defaultProfile)
                    .serialize(CultivationProfile.CODEC)
                    .copyOnDeath()
                    .build());

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<com.example.yuanxian.cultivation.fate.FateState>> FATES =
            ATTACHMENT_TYPES.register("innate_fates", () -> AttachmentType
                    .builder(com.example.yuanxian.cultivation.fate.FateState::empty)
                    .serialize(com.example.yuanxian.cultivation.fate.FateState.CODEC).copyOnDeath().build());

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<com.example.yuanxian.cultivation.fate.FateExtras>> FATE_EXTRAS =
            ATTACHMENT_TYPES.register("fate_extras", () -> AttachmentType
                    .builder(() -> com.example.yuanxian.cultivation.fate.FateExtras.EMPTY)
                    .serialize(com.example.yuanxian.cultivation.fate.FateExtras.CODEC).copyOnDeath().build());

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<com.example.yuanxian.cultivation.fate.SchoolInsightState>> SCHOOL_INSIGHT =
            ATTACHMENT_TYPES.register("school_insight", () -> AttachmentType
                    .builder(() -> com.example.yuanxian.cultivation.fate.SchoolInsightState.EMPTY)
                    .serialize(com.example.yuanxian.cultivation.fate.SchoolInsightState.CODEC).copyOnDeath().build());

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<com.example.yuanxian.cultivation.crafting.CraftingAptitudes>> CRAFTING =
            ATTACHMENT_TYPES.register("crafting_aptitudes", () -> AttachmentType
                    .builder(() -> com.example.yuanxian.cultivation.crafting.CraftingAptitudes.EMPTY)
                    .serialize(com.example.yuanxian.cultivation.crafting.CraftingAptitudes.CODEC)
                    .copyOnDeath().build());

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<com.example.yuanxian.alchemy.LearnedFormulas>> FORMULAS =
            ATTACHMENT_TYPES.register("learned_formulas", () -> AttachmentType
                    .builder(() -> com.example.yuanxian.alchemy.LearnedFormulas.EMPTY)
                    .serialize(com.example.yuanxian.alchemy.LearnedFormulas.CODEC).copyOnDeath().build());

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<com.example.yuanxian.alchemy.LearnedFormulas>> FORGE_PATTERNS =
            ATTACHMENT_TYPES.register("learned_forge_patterns", () -> AttachmentType
                    .builder(() -> com.example.yuanxian.alchemy.LearnedFormulas.EMPTY)
                    .serialize(com.example.yuanxian.alchemy.LearnedFormulas.CODEC).copyOnDeath().build());

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<com.example.yuanxian.cultivation.fate.EverlastingState>> EVERLASTING =
            ATTACHMENT_TYPES.register("everlasting_growth", () -> AttachmentType
                    .builder(() -> com.example.yuanxian.cultivation.fate.EverlastingState.EMPTY)
                    .serialize(com.example.yuanxian.cultivation.fate.EverlastingState.CODEC).copyOnDeath().build());

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<com.example.yuanxian.aptitude.AptitudeState>> APTITUDES =
            ATTACHMENT_TYPES.register("aptitude_training", () -> AttachmentType
                    .builder(() -> com.example.yuanxian.aptitude.AptitudeState.EMPTY)
                    .serialize(com.example.yuanxian.aptitude.AptitudeState.CODEC).copyOnDeath().build());

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<com.example.yuanxian.tempering.BodyTempering>> BODY_TEMPERING =
            ATTACHMENT_TYPES.register("body_tempering", () -> AttachmentType
                    .builder(() -> com.example.yuanxian.tempering.BodyTempering.NONE)
                    .serialize(com.example.yuanxian.tempering.BodyTempering.CODEC).copyOnDeath()
                    .sync((holder, viewer) -> holder == viewer, com.example.yuanxian.tempering.BodyTempering.STREAM_CODEC).build());

    private CultivationAttachments() {
    }

    public static void register(IEventBus modEventBus) {
        ATTACHMENT_TYPES.register(modEventBus);
    }
}
