package com.example.yuanxian.entity.npc;

import com.example.yuanxian.combat.runtime.CombatActors;
import com.example.yuanxian.combat.session.CombatSessionManager;
import com.example.yuanxian.combat.session.CombatStopReason;
import com.example.yuanxian.sim.PersonView;
import com.example.yuanxian.sim.WorldSim;
import com.example.yuanxian.sim.combat.NpcCombatProfile;
import com.example.yuanxian.sim.runtime.WorldSimRuntime;
import com.example.yuanxian.sim.runtime.WorldSimSavedData;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.slf4j.LoggerFactory;

/** Bounded index of loaded bodies. All durable mutations go through WorldSim, never entity NBT. */
public final class NpcCombatRuntime {
    private static final Map<UUID, NpcEntity> BODIES = new HashMap<>();
    /** 小于交战范围，赶到时目标不会立刻被判丢失。 */
    private static final double RALLY_RANGE = 20;
    /** 双方脱战后仍可追击的时间。修士重伤退开时，不会立刻变得打不到。 */
    private static final int QUARREL_GRACE = 200;
    /** 挑明动手到修士第一次出手的间隔。 */
    private static final int QUARREL_WARNING = 20;
    private NpcCombatRuntime() {}
    public static NpcEntity find(UUID id) { return BODIES.get(id); }
    public static java.util.List<NpcEntity> loadedBodies() { return java.util.List.copyOf(BODIES.values()); }

    public static void equipInitial(NpcEntity npc) {
        npc.combatInitialized = true;
        if (!npc.getMainHandItem().isEmpty()) return;
        var id = ResourceLocation.parse(NpcCombatRules.get().weapon());
        if (!BuiltInRegistries.ITEM.containsKey(id)) throw new IllegalStateException("Missing NPC weapon " + id);
        npc.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(BuiltInRegistries.ITEM.get(id)));
        npc.setDropChance(EquipmentSlot.MAINHAND, 0); // equipment is persistent, not a respawn loot source
    }

    public static boolean bind(WorldSim sim, NpcEntity npc, PersonView person) {
        return bind(sim, npc, person, true);
    }

    public static boolean bind(WorldSim sim, NpcEntity npc, PersonView person, boolean restorePosition) {
        equipInitial(npc);
        var initial = new NpcCombatProfile(Math.max(1, npc.getMaxHealth() * (1 - person.injury() / 100.0)),
                npc.getMaxHealth(), weapon(npc), 0, 0, "", 0, null);
        long epoch = sim.claimCombat(person.id(), initial);
        if (epoch < 0) return false;
        npc.combatEpoch = epoch;
        var profile = sim.combatProfile(person.id()).orElseThrow();
        NpcSkillRuntime.restoreCooldowns(npc, profile.cooldowns());
        npc.tactics().restoreLanding(profile.landingDelay());
        // 装备已按人物当前境界投影。战斗快照中的旧武器不能覆盖这次配发的兵器。
        npc.setHealth((float) Math.min(npc.getMaxHealth(), profile.health()));
        npc.combatLastAttacker = profile.lastAttacker();
        npc.combatLastDamageTick = profile.lastDamageTick();
        var body = profile.body();
        // 安稳落地后由本次投放决定位置。野外散修若复用上次远处的坐标，会立即被范围检查撤回。
        if (restorePosition && body != null && unresolved(body)
                && body.region().equals(person.regionId())
                && body.dimension().equals(npc.level().dimension().location().toString())) {
            npc.setPos(body.x(), body.y(), body.z());
            npc.setDeltaMovement(body.velocityX(), body.velocityY(), body.velocityZ());
            npc.setOnGround(body.grounded());
            npc.fallDistance = body.fallDistance();
            npc.setRemainingFireTicks(body.fireTicks());
        }
        CombatSessionManager.restoreRecovery(npc, profile.recoveryUntil());
        npc.nextRecoveryTick = Math.max(npc.level().getGameTime() + NpcCombatRules.get().recoveryDelayTicks(), profile.recoveryUntil());
        BODIES.put(npc.getUUID(), npc);
        NpcCultivationRuntime.joined(npc);
        dirty(npc);
        return true;
    }

    public static boolean managed(NpcEntity npc) {
        return BODIES.get(npc.getUUID()) == npc && (!npc.isLedgerAvatar()
                || WorldSimRuntime.sim().map(s -> s.ownsCombat(npc.ledgerPersonId(), npc.combatEpoch)).orElse(false));
    }

    /** 投放被拒时，未入世身体的位置和生命都不能覆盖命簿中的上次有效快照。 */
    public static void cancelProjection(WorldSim sim, NpcEntity npc) {
        sim.releaseCombat(npc.ledgerPersonId(), npc.combatEpoch);
        leaving(npc);
    }

    public static boolean canTick(NpcEntity npc) {
        return npc.level() instanceof ServerLevel level && level.isPositionEntityTicking(npc.blockPosition())
                && !level.tickRateManager().isEntityFrozen(npc);
    }

    public static boolean unresolved(NpcCombatProfile.Body body) {
        return body.unresolved();
    }

    public static boolean canAct(NpcEntity npc) {
        return !npc.level().isClientSide() && npc.isAlive() && !npc.isRemoved() && !npc.isNoAi() && managed(npc)
                && !NpcPhoenixRuntime.active(npc);
    }

    public static void joined(NpcEntity npc) {
        if (!npc.isLedgerAvatar()) {
            if (!npc.combatInitialized) equipInitial(npc);
            BODIES.put(npc.getUUID(), npc);
            if (npc instanceof EvilCultivatorEntity evil) evil.initializeEncounter();
            NpcCultivationRuntime.joined(npc);
            NpcSkillRuntime.joined(npc);
        }
    }

    public static void attacked(NpcEntity npc, DamageSource source) {
        if (!canAct(npc)) return;
        if (com.example.yuanxian.sim.runtime.player.SectTournamentRuntime.opponents(npc, source.getEntity())) {
            npc.lastThreatTick = npc.level().getGameTime();
            return;
        }
        if (source.getEntity() instanceof LivingEntity) {
            npc.combatLastAttacker = actor(source);
            npc.combatLastDamageTick = npc.level().getGameTime();
            if (source.getEntity() instanceof ServerPlayer player) WorldSimRuntime.sim().ifPresent(sim -> {
                if (sim.registerPlayerActor(player.getUUID().toString(), player.getGameProfile().getName())) dirty(npc);
            });
        }
        npc.nextRecoveryTick = npc.level().getGameTime() + NpcCombatRules.get().recoveryDelayTicks();
        if (source.getEntity() instanceof LivingEntity attacker && CombatActors.mayHarm(npc, attacker)) {
            if (npc.getTarget() == null) {
                npc.combatAnchor = npc.position();
                npc.nextCombatDecision = npc.level().getGameTime() + NpcCombatRules.get().reactionTicks();
            }
            npc.setTarget(attacker);
            npc.lastThreatTick = npc.level().getGameTime();
            if (attacker instanceof ServerPlayer player && npc.quarrelsWith(player))
                npc.quarrelUntil = npc.lastThreatTick + QUARREL_GRACE;
            engage(npc, true);
            rally(npc, attacker);
        }
        if (npc.getTarget() == null && npc.isLedgerAvatar()) {
            // Environmental injury also interrupts work, without inventing a combat opponent.
            engage(npc, true); engage(npc, false);
        }
        checkpoint(npc);
    }

    /** 附近得空的同门赶来相助。玩家与弟子的私斗不牵连旁人；重伤者和比试中的人也不加入。 */
    private static void rally(NpcEntity npc, LivingEntity foe) {
        if (!npc.isLedgerAvatar() || foe instanceof net.minecraft.world.entity.player.Player) return;
        for (NpcEntity mate : BODIES.values().toArray(NpcEntity[]::new)) {
            if (mate == npc || !mate.isLedgerAvatar() || mate.level() != npc.level() || mate.getTarget() != null
                    || mate.distanceToSqr(npc) > RALLY_RANGE * RALLY_RANGE || !canAct(mate)
                    || mate.getHealth() / mate.getMaxHealth() <= NpcCombatRules.get().retreatFraction()
                    || com.example.yuanxian.sim.runtime.avatar.WorldSimAvatars.seatedForTournament(mate)
                    || !CombatActors.sameSect(npc, mate) || !CombatActors.mayHarm(mate, foe)) continue;
            selectOpponent(mate, foe);
        }
    }

    public static void engage(NpcEntity npc, boolean fighting) {
        if (npc.combatEngaged() == fighting) return;
        if (npc.isLedgerAvatar()) WorldSimRuntime.settleLifeBeforeCombatChange();
        if (npc.isLedgerAvatar()) WorldSimRuntime.sim().ifPresent(s -> {
            if (s.engageCombat(npc.ledgerPersonId(), npc.combatEpoch, fighting)) dirty(npc);
        });
        npc.setCombatEngaged(fighting);
    }

    /** 测试选敌只提供战斗意图，命中、伤害和冷却仍由共享执行器处理。 */
    public static void selectTestTarget(NpcEntity npc, LivingEntity target) {
        if (target == null) { if (npc.getTarget() != null) disengage(npc); return; }
        if (!canAct(npc) || !Boolean.TRUE.equals(com.example.yuanxian.item.TestUnitRuntime.relation(npc, target))
                || !CombatActors.mayHarm(npc, target)) return;
        selectOpponent(npc, target);
    }

    public static void selectTournamentOpponent(NpcEntity npc, LivingEntity target) {
        if (canAct(npc) && com.example.yuanxian.sim.runtime.player.SectTournamentRuntime.opponents(npc, target)
                && CombatActors.mayHarm(npc, target)) selectOpponent(npc, target);
    }

    public static void selectTideOpponent(NpcEntity npc, LivingEntity target) {
        if (canAct(npc) && com.example.yuanxian.tide.BeastTideRuntime.isGuard(npc)
                && com.example.yuanxian.tide.BeastTideRuntime.isAttacker(target) && CombatActors.mayHarm(npc, target))
            selectOpponent(npc, target);
    }

    /** 能否由玩家主动挑起交手。同门、守城同伴、比试席位和剧情保护的人物都不行。 */
    public static boolean canQuarrel(NpcEntity npc, ServerPlayer player) {
        return canAct(npc) && npc.isAttackable() && !npc.quarrelsWith(player) && !CombatActors.allied(player, npc)
                && com.example.yuanxian.item.TestUnitRuntime.relation(player, npc) == null
                && com.example.yuanxian.sim.runtime.player.SectTournamentRuntime.combatPermission(player, npc) == null
                && !(npc.isLedgerAvatar() && WorldSimRuntime.sim()
                        .map(sim -> sim.storyDamageProtected(npc.ledgerPersonId())).orElse(true));
    }

    public static boolean quarrel(NpcEntity npc, ServerPlayer player) {
        if (!canQuarrel(npc, player)) return false;
        npc.quarrelPlayer = player.getUUID();
        npc.quarrelUntil = npc.level().getGameTime() + QUARREL_GRACE;
        selectOpponent(npc, player);
        npc.nextCombatDecision = npc.level().getGameTime() + QUARREL_WARNING;
        return true;
    }

    private static void tickQuarrel(MinecraftServer server, NpcEntity npc) {
        if (npc.quarrelPlayer == null) return;
        ServerPlayer player = server.getPlayerList().getPlayer(npc.quarrelPlayer);
        long now = npc.level().getGameTime();
        boolean present = player != null && player.isAlive() && player.level() == npc.level();
        if (present && (npc.getTarget() == player || NpcPhoenixRuntime.active(npc))) npc.quarrelUntil = now + QUARREL_GRACE;
        if (present && now < npc.quarrelUntil) return;
        npc.quarrelPlayer = null;
        if (player != null && npc.isAlive()) player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                "entity.yuanxian.cultivator.quarrel_over", npc.getDisplayName()), true);
    }

    private static void selectOpponent(NpcEntity npc, LivingEntity target) {
        if (npc.getTarget() == target) return;
        npc.combatAnchor = npc.position();
        npc.lastThreatTick = npc.level().getGameTime();
        npc.nextCombatDecision = npc.lastThreatTick + NpcCombatRules.get().reactionTicks();
        npc.setTarget(target);
        engage(npc, true);
    }

    public static void disengage(NpcEntity npc) {
        npc.tactics().cancel();
        com.example.yuanxian.combat.runtime.CombatDodgeService.clear(npc.getUUID());
        CombatSessionManager.interruptNpc(npc, CombatStopReason.DISALLOWED, true);
        npc.setTarget(null); npc.getNavigation().stop();
        engage(npc, NpcPhoenixRuntime.active(npc));
        npc.nextRecoveryTick = npc.level().getGameTime() + NpcCombatRules.get().recoveryDelayTicks();
        checkpoint(npc);
    }

    public static void checkpoint(NpcEntity npc) {
        if (!npc.isLedgerAvatar() || !managed(npc)) return;
        if (com.example.yuanxian.sim.runtime.avatar.WorldSimAvatars.seatedForTournament(npc)) return;
        WorldSimRuntime.sim().ifPresent(sim -> {
            var old = sim.combatProfile(npc.ledgerPersonId()).orElseThrow();
            var person = sim.person(npc.ledgerPersonId()).orElseThrow();
            Vec3 v = npc.getDeltaMovement();
            var body = new NpcCombatProfile.Body(npc.level().dimension().location().toString(), person.regionId(),
                    npc.getX(), npc.getY(), npc.getZ(), v.x, v.y, v.z, Math.max(0, npc.fallDistance), Math.max(0, npc.getRemainingFireTicks()), npc.onGround());
            double health = Math.clamp(npc.getHealth(), 0, npc.getMaxHealth());
            String equipment = weapon(npc);
            long recovery = CombatSessionManager.recoveryUntil(npc);
            var cooldowns = NpcSkillRuntime.activeCooldowns(npc);
            int landingDelay = npc.tactics().landingDelay();
            if (health == old.health() && npc.getMaxHealth() == old.maximumHealth() && equipment.equals(old.weapon())
                    && cooldowns.equals(old.cooldowns()) && landingDelay == old.landingDelay()
                    && recovery == old.recoveryUntil() && body.equals(old.body()) && old.lastAttacker().equals(npc.combatLastAttacker) && old.lastDamageTick() == npc.combatLastDamageTick) return;
            if (sim.checkpointCombat(npc.ledgerPersonId(), npc.combatEpoch, new NpcCombatProfile(health,
                    npc.getMaxHealth(), equipment, recovery, Math.incrementExact(old.revision()), npc.combatLastAttacker,
                    npc.combatLastDamageTick, body, cooldowns, landingDelay))) dirty(npc);
        });
    }

    public static void died(NpcEntity npc, DamageSource source) {
        if (!npc.isLedgerAvatar() || !managed(npc)) return;
        WorldSimRuntime.sim().ifPresent(sim -> {
            if (source.getEntity() instanceof ServerPlayer player)
                sim.registerPlayerActor(player.getUUID().toString(), player.getGameProfile().getName());
            String killer = actor(source);
            String name = source.getEntity() == null ? "" : source.getEntity().getName().getString();
            long since = npc.level().getGameTime() - npc.combatLastDamageTick;
            if (source.getEntity() == null && !source.is(net.minecraft.world.damagesource.DamageTypes.GENERIC_KILL) && since >= 0 && since <= NpcCombatRules.get().attributionTicks()
                    && (npc.combatLastAttacker.startsWith("player:") || npc.combatLastAttacker.startsWith("npc:"))) {
                killer = npc.combatLastAttacker;
                var ref = com.example.yuanxian.sim.social.ActorRef.parse(killer);
                name = sim.actor(ref).map(a -> a.name()).orElse(killer);
            }
            if (sim.combatDeath(npc.ledgerPersonId(), npc.combatEpoch, killer, name,
                    source.getMsgId(), NpcCombatRules.get().playerKillStandingPenalty())) {
                boolean survived = sim.person(npc.ledgerPersonId()).map(PersonView::alive).orElse(false);
                LoggerFactory.getLogger(NpcCombatRuntime.class).info("NPC_COMBAT {} person={} epoch={} killer={} cause={}",
                        survived ? "shattered" : "death", npc.ledgerPersonId(), npc.combatEpoch, killer, source.getMsgId());
                if (survived && source.getEntity() instanceof ServerPlayer player)
                    NpcNascentRuntime.tellShattered(player, npc);
                dirty(npc);
            }
        });
        CombatSessionManager.interruptNpc(npc, CombatStopReason.DEATH, false);
    }

    public static void leaving(NpcEntity npc) {
        if (npc.level().isClientSide()) return;
        npc.tactics().cancel();
        if(managed(npc)) {
            com.example.yuanxian.cultivation.fate.SwordHeartRuntime.forget(npc);
            com.example.yuanxian.cultivation.fate.SwordObsessionRuntime.forget(npc);
            com.example.yuanxian.cultivation.fate.FireSpiritRuntime.forget(npc);
            com.example.yuanxian.cultivation.fate.TemperedBonesRuntime.forget(npc);
            com.example.yuanxian.cultivation.fate.JingangRuntime.forget(npc.getUUID());
            com.example.yuanxian.cultivation.fate.WindStepRuntime.clear(npc);
        }
        checkpoint(npc);
        if (npc.combatEngaged()) engage(npc, false);
        if (npc.isLedgerAvatar()) WorldSimRuntime.sim().ifPresent(sim -> {
            if (sim.releaseCombat(npc.ledgerPersonId(), npc.combatEpoch)) dirty(npc);
        });
        CombatSessionManager.interruptNpc(npc, CombatStopReason.DISALLOWED, false);
        CombatSessionManager.removeRuntime(npc.getUUID(), true);
        BODIES.remove(npc.getUUID(), npc);
        NpcCultivationRuntime.forget(npc);
        NpcSkillRuntime.forget(npc);
        com.example.yuanxian.combat.runtime.CombatDodgeService.clear(npc.getUUID());
    }

    public static void tick(MinecraftServer server) {
        for (NpcEntity npc : BODIES.values().toArray(NpcEntity[]::new)) {
            if (npc.isRemoved()) { leaving(npc); continue; }
            tickQuarrel(server, npc);
            if (managed(npc) && canTick(npc)) {
                NpcPhoenixRuntime.tick(npc);
                NpcNascentRuntime.tickIndependent(npc);
            }
            if (!canAct(npc) || !canTick(npc)) continue;
            com.example.yuanxian.cultivation.fate.EverlastingRuntime.tickNpc(npc);
            com.example.yuanxian.cultivation.fate.FateRuntime.refresh(npc);
            com.example.yuanxian.cultivation.fate.FateRuntime.tickActor(npc);
            com.example.yuanxian.cultivation.fate.PillAegisRuntime.tickActor(npc);
            NpcCultivationRuntime.tick(npc);
            NpcSkillRuntime.recoverFromStun(npc);
            if (npc.getTarget() == null && npc.onGround() && !npc.isOnFire() && !npc.isInWater()
                    && npc.level().getGameTime() >= npc.nextRecoveryTick) {
                npc.nextRecoveryTick = npc.level().getGameTime() + NpcCombatRules.get().healIntervalTicks();
                npc.heal((float) (npc.getMaxHealth() * NpcCombatRules.get().healFraction()));
            }
            checkpoint(npc);
        }
    }

    public static void flush() {
        for (NpcEntity npc : BODIES.values().toArray(NpcEntity[]::new)) checkpoint(npc);
    }
    public static void clear() { BODIES.clear(); NpcCultivationRuntime.clear(); }
    private static String weapon(NpcEntity npc) {
        return npc.getMainHandItem().isEmpty() ? "" : npc.getMainHandItem().save(npc.registryAccess()).toString();
    }
    private static String actor(DamageSource source) {
        var entity = source.getEntity();
        if (entity instanceof ServerPlayer player) return "player:" + player.getUUID();
        if (entity instanceof NpcEntity npc && npc.isLedgerAvatar()) return "npc:" + npc.ledgerPersonId();
        return entity == null ? "environment:" + source.getMsgId() : "entity:" + BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
    }
    static String actorKey(DamageSource source) { return actor(source); }
    private static void dirty(NpcEntity npc) {
        if (npc.level() instanceof ServerLevel level) WorldSimSavedData.get(level.getServer().overworld()).setDirty();
    }
}
