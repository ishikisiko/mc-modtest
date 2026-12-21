package com.example.yuanxian.combat;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.quickuse.QuickSlots;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class CombatAttachments {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, YuanxianMod.MOD_ID);

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<CombatPreference>> PREFERENCE =
            ATTACHMENT_TYPES.register(CombatPreference.ATTACHMENT_PATH, () -> AttachmentType
                    .builder(CombatPreference::defaultPreference)
                    .serialize(CombatPreference.CODEC)
                    .copyOnDeath()
                    .build());

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<QuickSlots>> QUICK_SLOTS =
            ATTACHMENT_TYPES.register("quick_slots", () -> AttachmentType.builder(() -> QuickSlots.DEFAULT)
                    .serialize(QuickSlots.CODEC).copyOnDeath().build());

    private CombatAttachments() {
    }

    public static void register(IEventBus modEventBus) {
        ATTACHMENT_TYPES.register(modEventBus);
    }
}
