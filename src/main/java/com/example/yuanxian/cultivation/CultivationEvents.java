package com.example.yuanxian.cultivation;

import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.meditation.MeditationManager;
import com.example.yuanxian.cultivation.meditation.MeditationStopReason;
import com.example.yuanxian.cultivation.meditation.StageBreakthroughPillItem;
import com.example.yuanxian.item.ModItems;
import com.example.yuanxian.cultivation.nascent.NascentTrial;
import com.example.yuanxian.cultivation.tribulation.SpiritTrial;
import com.example.yuanxian.cultivation.network.CultivationSnapshotPayload;
import com.example.yuanxian.cultivation.qi.SpiritualPowerRuntime;
import com.example.yuanxian.cultivation.time.CultivationTimeRuntime;
import com.example.yuanxian.kitchen.KitchenRuntime;
import com.example.yuanxian.stats.runtime.StatsRuntime;
import com.example.yuanxian.stats.runtime.RealmHealthPolicy;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class CultivationEvents {
    private static final Logger LOGGER = LoggerFactory.getLogger(CultivationEvents.class);

    private CultivationEvents() {
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST,
                (net.neoforged.neoforge.event.level.SleepFinishedTimeEvent event) -> {
                    if (event.getLevel() instanceof net.minecraft.server.level.ServerLevel level
                            && level == level.getServer().overworld()
                            && event.getNewTime() > level.getDayTime()) {
                        com.example.yuanxian.cultivation.time.CultivationCalendarSavedData.get(level)
                                .skipNight(event.getNewTime() - level.getDayTime());
                    }
                });
        com.example.yuanxian.cultivation.fate.SteleAwakeningSessions.register();
        com.example.yuanxian.cultivation.fate.FateRuntime.register();
        com.example.yuanxian.entity.npc.NpcNascentRuntime.register();
        NeoForge.EVENT_BUS.addListener(CultivationEvents::onServerStarted);
        NeoForge.EVENT_BUS.addListener(CultivationEvents::onPlayerLoggedIn);
        NeoForge.EVENT_BUS.addListener(CultivationEvents::onStartTracking);
        NeoForge.EVENT_BUS.addListener(CultivationEvents::onPlayerRespawn);
        NeoForge.EVENT_BUS.addListener(CultivationEvents::onPlayerChangedDimension);
        NeoForge.EVENT_BUS.addListener(CultivationEvents::onPlayerLoggedOut);
        NeoForge.EVENT_BUS.addListener(CultivationEvents::onServerTick);
        NeoForge.EVENT_BUS.addListener(CultivationEvents::onServerStopping);
        NeoForge.EVENT_BUS.addListener(CultivationEvents::onLevelSave);
        NeoForge.EVENT_BUS.addListener(CultivationEvents::onLivingJump);
        NeoForge.EVENT_BUS.addListener(CultivationEvents::onLivingDamage);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, CultivationEvents::onLivingDeath);
        NeoForge.EVENT_BUS.addListener(CultivationEvents::onAttackEntity);
        NeoForge.EVENT_BUS.addListener(CultivationEvents::onLeftClickBlock);
        NeoForge.EVENT_BUS.addListener(CultivationEvents::onRightClickBlock);
        NeoForge.EVENT_BUS.addListener(CultivationEvents::onRightClickItem);
        NeoForge.EVENT_BUS.addListener(CultivationEvents::onEntityInteract);
        NeoForge.EVENT_BUS.addListener(CultivationEvents::onEntityInteractSpecific);
        NeoForge.EVENT_BUS.addListener(CultivationEvents::onUseItem);
        NeoForge.EVENT_BUS.addListener(CultivationEvents::onEntityMount);
        NeoForge.EVENT_BUS.addListener(CultivationEvents::onPlayerChangeGameMode);
        NeoForge.EVENT_BUS.addListener(CultivationEvents::onDatapackSync);
    }

    private static void onServerStarted(ServerStartedEvent event) {
        ModCultivationRegistries.RegistrySummary summary =
                ModCultivationRegistries.validateRequiredEntries(event.getServer().registryAccess());
        LOGGER.info("Cultivation definition registries loaded: {}", summary);
        CultivationAttachments.PROFILE.get();
        CultivationAttachments.CRAFTING.get();
        com.example.yuanxian.cultivation.crafting.CraftingRules.get();
        LOGGER.info(
                "Cultivation runtime registered: attachment={}, snapshot={}",
                CultivationAttachments.PROFILE.getId(),
                CultivationSnapshotPayload.TYPE.id());
        CultivationTimeRuntime.onServerStarted(event.getServer());
        MeditationManager.onServerStarted();
        com.example.yuanxian.cultivation.meditation.MeditationVisuals.reset();
        SpiritualPowerRuntime.onServerStarted(event.getServer());
    }

    private static void onStartTracking(PlayerEvent.StartTracking event) {
        if(event.getEntity() instanceof ServerPlayer watcher && event.getTarget() instanceof ServerPlayer player)
            com.example.yuanxian.cultivation.meditation.MeditationVisuals.startTracking(watcher, player);
    }

    private static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            // Short proc windows never resume after a disconnect/crash; deadlines remain saved.
            com.example.yuanxian.cultivation.fate.SwordHeartRuntime.forget(player);
            CultivationService.initializeCraftingAptitudes(player);
            CultivationService.prepareLoginProfile(player);
            StatsRuntime.refreshPlayer(player);
            SpiritualPowerRuntime.initialize(player);
            CultivationService.syncToClient(player);
            CultivationTimeRuntime.onPlayerLoggedIn(player);
            SpiritTrial.login(player);
            NascentTrial.publish(player);
            com.example.yuanxian.journey.JourneyTriggers.cultivation(player);
        }
    }

    private static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            if (!event.isEndConquered()) com.example.yuanxian.cultivation.fate.FateRuntime.respawn(player);
            float previousHealth = player.getHealth();
            float previousMaximum = player.getMaxHealth();
            StatsRuntime.refreshPlayer(player);
            player.setHealth(RealmHealthPolicy.respawned(
                    previousHealth, previousMaximum, player.getMaxHealth(), event.isEndConquered()));
            CultivationTimeRuntime.onPlayerRespawn(player);
            SpiritualPowerRuntime.initialize(player);
            CultivationService.syncToClient(player);
            NascentTrial.publish(player);
        }
    }

    private static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            com.example.yuanxian.cultivation.fate.FateService.forget(player);
            StatsRuntime.refreshPlayer(player);
            MeditationManager.requestStop(player, MeditationStopReason.DIMENSION_CHANGED);
            CultivationTimeRuntime.onPlayerChangedDimension(player);
            SpiritualPowerRuntime.initialize(player);
            CultivationService.syncToClient(player);
        }
    }

    private static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            com.example.yuanxian.cultivation.fate.FateService.forget(player);
            SpiritualPowerRuntime.forget(player);
            MeditationManager.onPlayerLoggedOut(player);
            NascentTrial.logout(player);
            CultivationTimeRuntime.onPlayerLoggedOut(player);
        }
    }

    private static void onServerTick(ServerTickEvent.Post event) {
        CultivationTimeRuntime.tick(event.getServer());
        MeditationManager.tick(event.getServer());
        event.getServer().getPlayerList().getPlayers().forEach(player -> {
            NascentTrial.tick(player);
            SpiritTrial.tick(player);
            KitchenRuntime.meditationRecovery(player);
        });
        SpiritualPowerRuntime.tick(event.getServer());
    }

    private static void onServerStopping(ServerStoppingEvent event) {
        com.example.yuanxian.cultivation.fate.FateService.stop();
        SpiritualPowerRuntime.stop();
        MeditationManager.onServerStopping(event.getServer());
        NascentTrial.reset();
        com.example.yuanxian.cultivation.meditation.MeditationVisuals.reset();
        CultivationTimeRuntime.onServerStopping(event.getServer());
    }

    private static void onLevelSave(LevelEvent.Save event) {
        if (event.getLevel() instanceof ServerLevel level
                && level.dimension().equals(Level.OVERWORLD)) {
            CultivationTimeRuntime.onServerSave(level.getServer());
        }
    }

    private static void onLivingJump(LivingEvent.LivingJumpEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            MeditationManager.requestStop(player, MeditationStopReason.JUMPED);
        }
    }

    private static void onLivingDamage(LivingDamageEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getNewDamage() > 0) {
            MeditationManager.recordPositiveDamage(player);
        }
    }

    private static void onLivingDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            com.example.yuanxian.cultivation.fate.FateService.forget(player);
            SpiritualPowerRuntime.forget(player);
            MeditationManager.requestStop(player, MeditationStopReason.DIED);
            CultivationTimeRuntime.onPlayerDeath(player);
            CultivationService.settleDeath(player);
        } else if (event.getEntity() instanceof com.example.yuanxian.entity.NascentDemon demon) {
            NascentTrial.demonDefeated(demon, event.getSource());
        }
    }

    private static void onAttackEntity(AttackEntityEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            MeditationManager.requestStop(player, MeditationStopReason.ATTACKED);
        }
    }

    private static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (event.getEntity() instanceof ServerPlayer player
                && event.getAction() == PlayerInteractEvent.LeftClickBlock.Action.START) {
            MeditationManager.requestStop(player, MeditationStopReason.MINING);
        }
    }

    private static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (rejectBusyPill(event)) {
            event.setCanceled(true);
            event.setCancellationResult(net.minecraft.world.InteractionResult.FAIL);
            return;
        }
        stopForInteraction(event);
    }

    private static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (rejectBusyPill(event)) {
            event.setCanceled(true);
            event.setCancellationResult(net.minecraft.world.InteractionResult.FAIL);
            return;
        }
        // Holding use through the last eating tick must not cancel the newly started breakthrough.
        if(event.getEntity() instanceof ServerPlayer player &&
                (MeditationManager.foundationAdvancing(player)
                    && event.getItemStack().getItem() instanceof com.example.yuanxian.item.FoundationPillItem
                || NascentTrial.sittingStatus(player).isPresent()
                    && event.getItemStack().getItem() instanceof com.example.yuanxian.item.NascentPillItem)) {
            event.setCanceled(true);event.setCancellationResult(net.minecraft.world.InteractionResult.FAIL);return;
        }
        stopForInteraction(event);
    }

    // 使用丹药先检查原会话，不能由通用交互钩子先中止打坐再放行。
    private static boolean rejectBusyPill(PlayerInteractEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return false;
        var stack = event.getItemStack();
        if (!(stack.is(ModItems.PILL_ZHUJI.get()) || stack.getItem() instanceof StageBreakthroughPillItem)
                || !MeditationManager.active(player)) return false;
        if (!MeditationManager.stagePillAdvancing(player) && !MeditationManager.foundationAdvancing(player)) {
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.yuanxian.alchemy.stage_pill_busy"), true);
        }
        return true;
    }

    private static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        stopForInteraction(event);
    }

    private static void onEntityInteractSpecific(PlayerInteractEvent.EntityInteractSpecific event) {
        stopForInteraction(event);
    }

    private static void stopForInteraction(PlayerInteractEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            MeditationManager.requestStop(player, MeditationStopReason.INTERACTED);
        }
    }

    private static void onUseItem(LivingEntityUseItemEvent.Start event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            MeditationManager.requestStop(player, MeditationStopReason.INTERACTED);
        }
    }

    private static void onEntityMount(EntityMountEvent event) {
        if (event.isMounting() && event.getEntityMounting() instanceof ServerPlayer player) {
            MeditationManager.requestStop(player, MeditationStopReason.MOUNTED);
        }
    }

    private static void onPlayerChangeGameMode(PlayerEvent.PlayerChangeGameModeEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            MeditationManager.requestStop(player, MeditationStopReason.GAME_MODE_CHANGED);
        }
    }

    private static void onDatapackSync(OnDatapackSyncEvent event) {
        if (event.getPlayer() == null) {
            SpiritualPowerRuntime.reload(event.getPlayerList().getServer());
            event.getPlayerList().getPlayers().forEach(StatsRuntime::refreshPlayer);
            MeditationManager.cancelAllAdministrative(
                    event.getPlayerList().getServer(),
                    MeditationStopReason.DEFINITION_RELOADED);
        }
    }
}
