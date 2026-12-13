package com.example.yuanxian.story;

import com.example.yuanxian.story.craft.FirstCraftProgress;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.*;

public final class StoryAttachments {
    private static final DeferredRegister<AttachmentType<?>> TYPES = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES,"yuanxian");
    public static final DeferredHolder<AttachmentType<?>,AttachmentType<StoryProgress>> PROGRESS = TYPES.register("story_progress",
            () -> AttachmentType.builder(() -> StoryProgress.EMPTY).serialize(StoryProgress.CODEC).copyOnDeath().build());
    public static final DeferredHolder<AttachmentType<?>,AttachmentType<com.example.yuanxian.story.capital.CapitalOpeningProgress>> CAPITAL_OPENING =
            TYPES.register("capital_opening", () -> AttachmentType.builder(() -> com.example.yuanxian.story.capital.CapitalOpeningProgress.EMPTY)
                    .serialize(com.example.yuanxian.story.capital.CapitalOpeningProgress.CODEC).copyOnDeath().build());
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<FirstCraftProgress>> FIRST_CRAFTS =
            TYPES.register("first_crafts", () -> AttachmentType.builder(() -> FirstCraftProgress.EMPTY)
                    .serialize(FirstCraftProgress.CODEC).copyOnDeath().build());
    // Only the workstation stores these receipts. Products keep their ordinary components and stackability.
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<List<UUID>>> CRAFT_MAKERS =
            TYPES.register("first_craft_makers", () -> AttachmentType.builder(() -> List.<UUID>of())
                    .serialize(UUIDUtil.CODEC.listOf()).build());
    private StoryAttachments() {}
    public static void register(IEventBus bus) { TYPES.register(bus); }
}
