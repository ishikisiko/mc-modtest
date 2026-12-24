package com.example.yuanxian.journey;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.item.TechniqueManualItem;
import com.example.yuanxian.story.craft.FirstCraft;
import net.minecraft.advancements.CriterionTrigger;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 修行进度对外的接口：两种原版进度条件。任务书和整合包用 {@code data/yuanxian/advancement/journey}
 * 里的进度，或用这两种条件自己写进度，源仙不依赖任何任务模组。
 */
public final class JourneyTriggers {
    private static final DeferredRegister<CriterionTrigger<?>> TRIGGERS =
            DeferredRegister.create(Registries.TRIGGER_TYPE, YuanxianMod.MOD_ID);
    private static final DeferredHolder<CriterionTrigger<?>, CultivationTrigger> CULTIVATION =
            TRIGGERS.register("cultivation", CultivationTrigger::new);
    private static final DeferredHolder<CriterionTrigger<?>, MilestoneTrigger> MILESTONE =
            TRIGGERS.register("milestone", MilestoneTrigger::new);

    private JourneyTriggers() { }

    public static void register(IEventBus bus) {
        TRIGGERS.register(bus);
    }

    /** 境界、功法或天命已写入存档后调用。 */
    public static void cultivation(ServerPlayer player) {
        CULTIVATION.get().trigger(player);
    }

    public static void firstCraft(ServerPlayer player, FirstCraft craft) {
        MILESTONE.get().trigger(player, switch (craft) {
            case PICKAXE -> MilestoneTrigger.Event.FIRST_PICKAXE;
            case PILL -> MilestoneTrigger.Event.FIRST_PILL;
            case TALISMAN -> MilestoneTrigger.Event.FIRST_TALISMAN;
        });
    }

    public static void sectJoined(ServerPlayer player) {
        milestone(player, MilestoneTrigger.Event.SECT_JOINED);
    }

    public static void milestone(ServerPlayer player, MilestoneTrigger.Event event) {
        MILESTONE.get().trigger(player, event);
    }

    /** 货物交到玩家手里之后调用，只有秘籍算数。 */
    public static void manual(ServerPlayer player, ItemStack goods, MilestoneTrigger.Event event) {
        if (goods.getItem() instanceof TechniqueManualItem) milestone(player, event);
    }
}
