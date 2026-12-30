package com.example.yuanxian.combat.art;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.combat.session.AscendantFields;
import com.example.yuanxian.combat.session.AscendantWards;
import com.example.yuanxian.combat.session.CombatArtActions;
import com.example.yuanxian.combat.session.EarlyRealmEffects;
import com.example.yuanxian.combat.session.MentorshipSwordFields;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

@EventBusSubscriber(modid=YuanxianMod.MOD_ID)
public final class AdvancedArtEvents {
    private AdvancedArtEvents() {}
    @SubscribeEvent public static void startup(ServerStartedEvent event) { ArtDefinition.all(); }
    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void burrow(LivingIncomingDamageEvent event) {
        if (event.getEntity().level().isClientSide() || !CombatArtActions.traveling(event.getEntity(),
                com.example.yuanxian.stats.DamageType.EARTH)) return;
        var source = event.getSource();
        if (!source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)
                && !com.example.yuanxian.equipment.immortal.ArmorSetAbilities.settlement(source)
                && !com.example.yuanxian.cultivation.tribulation.TribulationDamage.bypassesDodge(source))
            event.setCanceled(true);
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void damage(LivingIncomingDamageEvent event) { CombatArtActions.guard(event); }
    @SubscribeEvent public static void projectile(net.neoforged.neoforge.event.tick.EntityTickEvent.Pre event) {
        CombatArtActions.realmProjectile(event);
        EarlyRealmEffects.projectile(event);
        AscendantFields.projectile(event);
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void projectileImpact(ProjectileImpactEvent event) {
        MentorshipSwordFields.intercept(event);
        if (!event.isCanceled()) AscendantWards.projectileImpact(event);
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void absorb(LivingDamageEvent.Pre event) {
        MentorshipSwordFields.protect(event);
        AscendantWards.absorb(event);
        CombatArtActions.guardRetreat(event);
    }
    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if(event.getEntity() instanceof ServerPlayer p) CombatArtActions.syncCooldowns(p);
    }
    @SubscribeEvent public static void respawn(PlayerEvent.PlayerRespawnEvent event) {
        if(event.getEntity() instanceof ServerPlayer p) CombatArtActions.syncCooldowns(p);
    }
    @SubscribeEvent public static void dimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if(event.getEntity() instanceof ServerPlayer p) CombatArtActions.syncCooldowns(p);
    }
}
