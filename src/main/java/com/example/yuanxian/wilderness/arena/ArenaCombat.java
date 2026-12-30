package com.example.yuanxian.wilderness.arena;

import com.example.yuanxian.aptitude.AptitudeContent;
import com.example.yuanxian.aptitude.AptitudeRules;
import com.example.yuanxian.aptitude.AptitudeRuntime;
import com.example.yuanxian.combat.definition.CombatStyles;
import com.example.yuanxian.combat.runtime.CombatDamageService;
import com.example.yuanxian.combat.session.PlumeScreen;
import com.example.yuanxian.cultivation.time.CultivationCalendarSavedData;
import com.example.yuanxian.entity.beast.BeastEntity;
import com.example.yuanxian.entity.beast.HumanBossEntity;
import com.example.yuanxian.entity.beast.PeiShoudengEntity;
import com.example.yuanxian.entity.beast.TombCorpseKingEntity;
import com.example.yuanxian.wilderness.arena.ArenaLayout.Site;
import com.example.yuanxian.wilderness.arena.ArenaLedger.Phase;
import com.example.yuanxian.wilderness.arena.ArenaLedger.Reward;
import com.example.yuanxian.wilderness.arena.ArenaLedger.Round;
import java.util.Comparator;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

final class ArenaCombat {
    private ArenaCombat() {}

    static void register() {
        var bus=NeoForge.EVENT_BUS;
        bus.addListener(EventPriority.HIGHEST,ArenaCombat::filter);
        bus.addListener(EventPriority.HIGHEST,PlumeScreen::damage);
        bus.addListener(PlumeScreen::projectile);
        bus.addListener(PlumeScreen::tick);
        bus.addListener((net.neoforged.neoforge.event.server.ServerStoppingEvent event) -> PlumeScreen.clear());
        bus.addListener(EventPriority.LOWEST,ArenaCombat::lastHit);
        bus.addListener(EventPriority.LOWEST,ArenaCombat::death);
        bus.addListener(EventPriority.LOWEST,ArenaCombat::drops);
        bus.addListener(EventPriority.LOWEST,ArenaCombat::experience);
    }

    private static void filter(LivingIncomingDamageEvent event) {
        if (!(event.getEntity().level() instanceof ServerLevel level)) return;
        var victim=event.getEntity();
        var from=event.getSource().getEntity();
        if (ArenaRuntime.bound(victim)) {
            if (!(from instanceof LivingEntity attacker) || !ArenaRuntime.opponent((BeastEntity)victim,attacker))
                event.setCanceled(true);
        } else if (from instanceof BeastEntity boss && ArenaRuntime.bound(boss) && !ArenaRuntime.opponent(boss,victim))
            event.setCanceled(true);
    }

    /** 用原版和境界减免后的损血判胜负。比武的最后一击留命，其他首领沿用真实死亡。 */
    private static void lastHit(LivingDamageEvent.Pre event) {
        if (!(event.getEntity().level() instanceof ServerLevel level) || event.getNewDamage()<=0) return;
        var victim=event.getEntity();
        var attacker=event.getSource().getEntity();
        if (victim instanceof PeiShoudengEntity pei) pei.distribute(event);
        if (attacker instanceof ServerPlayer player && ArenaRuntime.bound(victim)) {
            var round=ArenaRuntime.round(level,victim);
            if (round==null || round.phase!=Phase.FIGHT || !round.players.contains(player.getUUID())) return;
            if (!round.contributors.containsKey(player.getUUID())) {
                round.contributors.put(player.getUUID(), weaponFamily(player, event));
                ArenaLedger.get(level).setDirty();
            }
            if (victim instanceof HumanBossEntity && event.getNewDamage()>=victim.getHealth()) {
                event.setNewDamage(0);
                end(level,ArenaRuntime.site(level,round.key),round,true);
            }
        } else if (victim instanceof ServerPlayer player && attacker instanceof HumanBossEntity human
                && event.getNewDamage()>=victim.getHealth()) {
            var round=ArenaRuntime.round(level,human);
            if (round==null || round.phase!=Phase.FIGHT || !round.players.remove(player.getUUID())) return;
            event.setNewDamage(0);
            ArenaLedger.get(level).setDirty();
            ArenaRuntime.tell(player,"切磋落败。休整后可重新邀战。");
            if (round.players.isEmpty()) end(level,ArenaRuntime.site(level,round.key),round,false);
        }
    }

    /** 每名参战者按自己首次造成伤害时的流派记账，纯法术且未持兵器时取最擅长的一门。 */
    private static String weaponFamily(ServerPlayer player, LivingDamageEvent.Pre event) {
        var families = AptitudeRules.get().weapons();
        var held = player.getMainHandItem();
        var family = CombatDamageService.weaponFamilyForHit(event.getEntity(), event.getSource())
                .filter(families::contains)
                .or(() -> CombatStyles.bundled().weapon(held).flatMap(weapon -> weapon.family()).filter(families::contains));
        if (family.isPresent()) return family.get();
        if (held.is(ItemTags.SWORDS)) return "sword";
        if (held.isEmpty() && event.getSource().is(DamageTypes.PLAYER_ATTACK)) return "fist";
        return families.stream().max(Comparator.comparingInt(id -> AptitudeRuntime.score(player, id))).orElseThrow();
    }

    private static void death(LivingDeathEvent event) {
        if (event.isCanceled() || !(event.getEntity().level() instanceof ServerLevel level)) return;
        var mob=event.getEntity();
        Round round=ArenaRuntime.round(level,mob);
        if (round==null || round.phase!=Phase.FIGHT) return;
        if (mob.getUUID().equals(round.corpse)) {
            round.corpse=null;
            ArenaLedger.get(level).setDirty();
            if (level.getEntity(round.primary) instanceof PeiShoudengEntity pei && pei.spirit()) {
                pei.setHealth(0);
                pei.die(event.getSource());
            }
        } else if (mob.getUUID().equals(round.primary)) {
            boolean won=event.getSource().getEntity() instanceof ServerPlayer p && round.players.contains(p.getUUID());
            end(level,ArenaRuntime.site(level,round.key),round,won);
        }
    }

    private static boolean noLoot(LivingEntity entity) {
        return ArenaRuntime.bound(entity) || entity instanceof TombCorpseKingEntity king
                && (king.isBoundCorpse() || king.isGuard());
    }

    private static void drops(LivingDropsEvent event) {
        if (noLoot(event.getEntity())) event.getDrops().clear();
    }

    private static void experience(LivingExperienceDropEvent event) {
        if (noLoot(event.getEntity())) event.setDroppedExperience(0);
    }

    static void end(ServerLevel level,Site site,Round r,boolean victory) {
        if (!r.active()) return;
        r.phase=Phase.RESTORE;
        r.since=level.getGameTime();
        r.missingSince=-1;
        ArenaLedger.get(level).setDirty();
        if (site!=null && victory) {
            long month = CultivationCalendarSavedData.month(level);
            for (var player:ArenaRuntime.nearby(level,site,r)) {
                ArenaScene.returnToStairs(level,site,player);
                UUID id=player.getUUID();
                String family = r.contributors.get(id);
                if (family == null) continue;
                Reward reward = r.claim(id, month);
                if (reward == Reward.NONE) {
                    ArenaRuntime.tell(player,"再次战胜了"+site.form().title()+"的守场者。");
                    continue;
                }
                var rule = site.form().treatise();
                var book = AptitudeContent.create("book", rule.forChallenger(family), rule.tier());
                var message = Component.literal(site.form().title() + (reward == Reward.FIRST ? "首胜，获得" : "本月复战，获得"));
                if (reward == Reward.FIRST) {
                    ItemStack prize = new ItemStack(BuiltInRegistries.ITEM.getOrThrow(
                            net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ITEM, site.form().reward())));
                    if (r.declined) prize.grow(1);
                    message.append(prize.getHoverName()).append(" × " + prize.getCount() + "、");
                    give(player, prize);
                }
                player.sendSystemMessage(message.append(book.getHoverName()).append("。"));
                give(player, book);
            }
        }
        dismiss(level,r.primary);
        dismiss(level,r.corpse);
        r.primary=r.corpse=r.dose=null;
        r.players.clear();
        r.contributors.clear();
        r.declined=false;
        r.previousCue=-1;
        r.hints.clear();
    }

    private static void give(ServerPlayer player, ItemStack stack) {
        if (!player.getInventory().add(stack)) {
            var dropped = player.drop(stack, false);
            if (dropped != null) dropped.setTarget(player.getUUID());
        }
    }

    private static void dismiss(ServerLevel level,UUID id) {
        if (id==null) return;
        Entity entity=level.getEntity(id);
        if (entity instanceof BeastEntity boss && boss.isAlive() && ArenaRuntime.bound(boss)) {
            boss.setInvulnerable(true);
            boss.setNoAi(true);
            boss.discard();
        }
    }
}
