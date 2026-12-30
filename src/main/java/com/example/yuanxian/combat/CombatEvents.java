package com.example.yuanxian.combat;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.combat.definition.CombatStyles;
import com.example.yuanxian.combat.runtime.CombatDamageService;
import com.example.yuanxian.combat.runtime.AirMovement;
import com.example.yuanxian.combat.runtime.CombatDodgeService;
import com.example.yuanxian.combat.runtime.CombatGuardService;
import com.example.yuanxian.combat.runtime.CombatTargetLock;
import com.example.yuanxian.combat.runtime.CombatReactionService;
import com.example.yuanxian.combat.session.AscendantWards;
import com.example.yuanxian.combat.session.CombatSessionManager;
import com.example.yuanxian.combat.session.CombatStopReason;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class CombatEvents {
    private static final Logger LOGGER = LoggerFactory.getLogger(CombatEvents.class);

    private CombatEvents() {
    }

    public static void register() {
        // Bundled style and weapon data load here, on both sides; a broken file stops startup.
        CombatStyles styles = CombatStyles.bundled();
        com.example.yuanxian.cultivation.observation.ObservationRules.bundled();
        LOGGER.info(
                "Combat data loaded: {} style(s) {}, {} weapon(s) {}",
                styles.styles().size(),
                styles.styles().stream().map(style -> style.id().toString()).toList(),
                styles.weapons().size(),
                styles.weapons().stream().map(weapon -> weapon.item().toString()).toList());
        NeoForge.EVENT_BUS.addListener(CombatEvents::onServerStarted);
        NeoForge.EVENT_BUS.addListener(CombatEvents::onPlayerLoggedIn);
        NeoForge.EVENT_BUS.addListener(CombatEvents::onPlayerRespawn);
        NeoForge.EVENT_BUS.addListener(CombatEvents::onPlayerChangedDimension);
        NeoForge.EVENT_BUS.addListener(CombatEvents::onPlayerLoggedOut);
        NeoForge.EVENT_BUS.addListener(CombatEvents::onLivingDeath);
        NeoForge.EVENT_BUS.addListener(CombatEvents::onLivingDamage);
        NeoForge.EVENT_BUS.addListener(AirMovement::onFall);
        NeoForge.EVENT_BUS.addListener(CombatEvents::onEntityMount);
        NeoForge.EVENT_BUS.addListener(CombatEvents::onServerTick);
        NeoForge.EVENT_BUS.addListener(CombatEvents::onServerStopping);
        NeoForge.EVENT_BUS.addListener(CombatEvents::onLivingKnockBack);
        NeoForge.EVENT_BUS.addListener(CombatReactionService::onEntityTickPre);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, CombatReactionService::onIncomingDamage);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, CombatDodgeService::onIncomingDamage);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGH, CombatGuardService::incoming);
        NeoForge.EVENT_BUS.addListener(CombatDodgeService::projectileMoved);
        NeoForge.EVENT_BUS.addListener(CombatDodgeService::projectileImpact);
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Pre event) -> {
            if (!event.getServer().tickRateManager().runsNormally()) return;
            CombatDodgeService.tick(event.getServer());
            CombatGuardService.tick(event.getServer());
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.player.AttackEntityEvent event) -> {
            if (!event.getEntity().level().isClientSide() && !CombatDamageService.checkingContact(event.getEntity(), event.getTarget())
                    && (CombatGuardService.blocksAttack(event.getEntity())
                    || CombatDodgeService.isDodging(event.getEntity()) || CombatReactionService.isStunned(event.getEntity())))
                event.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickItem event) -> {
            if (!event.getEntity().level().isClientSide() && CombatDodgeService.phased(event.getEntity())) event.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Start event) -> {
            if (!event.getEntity().level().isClientSide() && CombatDodgeService.phased(event.getEntity())) event.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener(CombatEvents::onEntityLeaveLevel);
        NeoForge.EVENT_BUS.addListener(CombatEvents::onEntityJoinLevel);
    }

    private static void onServerStarted(ServerStartedEvent event) {
        com.example.yuanxian.entity.npc.NpcCombatRuntime.clear();
        CombatAttachments.PREFERENCE.get();
        CombatService.clearRuntime();
        CombatSessionManager.clearAll(event.getServer(), CombatStopReason.SERVER_STOPPING);
        CombatReactionService.clearAll();
        CombatDodgeService.clearAll();
        CombatTargetLock.clearAll();
        CombatStyles styles = CombatStyles.bundled();
        LOGGER.info(
                "Combat foundation registered: attachment={}, styles={} ({} moves), weapons={} {}",
                CombatAttachments.PREFERENCE.getId(),
                styles.styles().size(),
                styles.styles().stream().mapToInt(style -> style.moves().size()).sum(),
                styles.weapons().size(),
                styles.weapons().stream()
                        .map(weapon -> weapon.item() + "->" + weapon.style()
                                + (BuiltInRegistries.ITEM.containsKey(weapon.item()) ? "" : " (item not registered)"))
                        .toList());
    }

    private static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            CombatService.syncToClient(player);
        }
    }

    private static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            CombatSessionManager.removeRuntime(player.getUUID(), true);
            CombatSessionManager.clearCommitment(player);
            CombatReactionService.clear(player);
            CombatService.syncToClient(player);
        }
    }

    private static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            AirMovement.leave(player);
            CombatSessionManager.interrupt(player, CombatStopReason.DIMENSION_CHANGED, false);
            CombatSessionManager.removeRuntime(player.getUUID(), true);
            CombatDodgeService.clear(player.getUUID());
            CombatTargetLock.clear(player);
            CombatService.syncToClient(player);
        }
    }

    private static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            AirMovement.leave(player);
            CombatSessionManager.interrupt(player, CombatStopReason.LOGOUT, false);
            CombatSessionManager.removeRuntime(player.getUUID(), true);
            CombatDodgeService.clear(player.getUUID());
            CombatService.onPlayerRemoved(player.getUUID());
        }
    }

    private static void onLivingDamage(LivingDamageEvent.Post event) {
        AscendantWards.tookDamage(event.getEntity(), event.getSource(), event.getNewDamage());
        if (event.getEntity().level().isClientSide()) return;
        double poiseScale = CombatGuardService.settle(event.getEntity());
        if (event.getNewDamage() <= 0) return;
        CombatSessionManager.confirmGuard(event.getEntity(), event.getSource());
        if (com.example.yuanxian.combat.runtime.CombatImpact.direct(event.getEntity(), event.getSource())) {
            CombatDodgeService.hurt(event.getEntity());
            AirMovement.hurt(event.getEntity());
        }
        CombatReactionService.damaged(event.getEntity(), event.getSource(), poiseScale);
    }

    private static void onLivingDeath(LivingDeathEvent event) {
        CombatReactionService.clear(event.getEntity());
        if (event.getEntity() instanceof ServerPlayer player) {
            AirMovement.leave(player);
            CombatSessionManager.interrupt(player, CombatStopReason.DEATH, false);
            CombatSessionManager.removeRuntime(player.getUUID(), true);
            CombatDodgeService.clear(player.getUUID());
            CombatTargetLock.clear(player);
        }
    }

    private static void onEntityMount(EntityMountEvent event) {
        if (event.isMounting() && event.getEntityMounting() instanceof ServerPlayer player) {
            CombatSessionManager.interrupt(player, CombatStopReason.MOUNTED, true);
        }
    }

    private static void onServerTick(ServerTickEvent.Post event) {
        com.example.yuanxian.combat.runtime.CombatDisciplines.tick(event.getServer());
        com.example.yuanxian.combat.runtime.CombatTraitStates.tick();
        com.example.yuanxian.equipment.traits.InnateGearCombat.tick(event.getServer());
        CombatSessionManager.tick(event.getServer());
        CombatReactionService.tick();
        CombatTargetLock.tick(event.getServer());
        com.example.yuanxian.cultivation.observation.ObservationRuntime.tick(event.getServer());
        AirMovement.tick(event.getServer());
        com.example.yuanxian.combat.runtime.CombatHotbarService.tick(event.getServer());
    }

    private static void onServerStopping(ServerStoppingEvent event) {
        AirMovement.stop();
        com.example.yuanxian.entity.npc.NpcCombatRuntime.flush();
        CombatSessionManager.clearAll(event.getServer(), CombatStopReason.SERVER_STOPPING);
        CombatReactionService.clearAll();
        CombatDodgeService.clearAll();
        CombatTargetLock.clearAll();
        CombatService.clearRuntime();
        com.example.yuanxian.equipment.traits.InnateGearCombat.clear();
        com.example.yuanxian.entity.npc.NpcCombatRuntime.clear();
    }

    /** Our hits replace vanilla's hurt knockback with the move's own reaction impulse. */
    private static void onLivingKnockBack(LivingKnockBackEvent event) {
        if (CombatDamageService.isResolvingHit(event.getEntity())
                || CombatReactionService.steady(event.getEntity(), null)
                || com.example.yuanxian.combat.session.CombatArtActions.traveling(event.getEntity(),com.example.yuanxian.stats.DamageType.WATER)) {
            event.setCanceled(true);
        } else {
            double factor = AscendantWards.knockbackFactor(event.getEntity());
            factor *= com.example.yuanxian.equipment.traits.InnateGearCombat.incomingKnockback(event.getEntity(), null, 0);
            if (factor < 1) event.setStrength((float) (event.getStrength() * factor));
            if (event.getStrength() > 0 && com.example.yuanxian.cultivation.technique.HeartTechniques.shieldAgainstKnockback(event.getEntity()))
                event.setCanceled(true);
        }
    }

    /** Unload, removal and dimension change all leave the level; drop any freeze or stun. */
    private static void onEntityJoinLevel(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof net.minecraft.world.entity.LivingEntity actor)
            com.example.yuanxian.equipment.traits.InnateGearCombat.resumed(actor);
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof com.example.yuanxian.entity.npc.NpcEntity npc)
            com.example.yuanxian.entity.npc.NpcCombatRuntime.joined(npc);
    }

    private static void onEntityLeaveLevel(EntityLeaveLevelEvent event) {
        if (!event.getLevel().isClientSide()) {
            com.example.yuanxian.equipment.traits.InnateGearCombat.forget(event.getEntity());
            com.example.yuanxian.combat.runtime.CombatTraitStates.forget(event.getEntity());
            if (event.getEntity() instanceof com.example.yuanxian.entity.npc.NpcEntity npc)
                com.example.yuanxian.entity.npc.NpcCombatRuntime.leaving(npc);
            CombatReactionService.clear(event.getEntity());
        }
    }
}
