package com.example.yuanxian.tide;

import com.example.yuanxian.combat.runtime.CombatActors;
import com.example.yuanxian.command.ModCommands;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.time.CultivationCalendarSavedData;
import com.example.yuanxian.cultivation.time.CultivationServerConfig;
import com.example.yuanxian.drops.BeastCoreRuntime;
import com.example.yuanxian.drops.BeastMaterialRules;
import com.example.yuanxian.entity.beast.BeastEntity;
import com.example.yuanxian.entity.beast.BeastGeometry;
import com.example.yuanxian.entity.beast.BeastMoveDefinition;
import com.example.yuanxian.entity.npc.NpcCombatRuntime;
import com.example.yuanxian.entity.npc.NpcEntity;
import com.example.yuanxian.exploration.treasure.TechniqueFragmentItem;
import com.example.yuanxian.sim.PersonView;
import com.example.yuanxian.sim.WorldSim;
import com.example.yuanxian.sim.economy.TaskReward;
import com.example.yuanxian.sim.runtime.WorldSimRuntime;
import com.example.yuanxian.sim.runtime.WorldSimSavedData;
import com.example.yuanxian.sim.runtime.avatar.WorldSimAvatars;
import com.example.yuanxian.worldplan.capital.CapitalCity;
import com.example.yuanxian.worldplan.runtime.WorldPlanRuntime;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

public final class BeastTideRuntime {
    private static final int LIVE = 1, KILLED = 2, WITHDRAWN = 3;
    private static ServerBossEvent bar;
    private BeastTideRuntime() {}

    public static void register() {
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(BeastTideRuntime::tick);
        bus.addListener(BeastTideRuntime::commands);
        bus.addListener(BeastTideRuntime::joined);
        bus.addListener(BeastTideRuntime::retaliate);
        bus.addListener(EventPriority.HIGHEST, BeastTideRuntime::incoming);
        bus.addListener(EventPriority.HIGH, BeastTideRuntime::rescue);
        bus.addListener(EventPriority.LOWEST, BeastTideRuntime::death);
        bus.addListener(EventPriority.LOWEST, BeastTideRuntime::leaderDrop);
        bus.addListener((ServerStoppedEvent event) -> clearBar());
    }

    private static long day(ServerLevel level) {
        return CultivationCalendarSavedData.get(level).elapsedCalendarTicks() / CultivationServerConfig.scale().ticksPerDay();
    }

    private static boolean activePlayer(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && !player.isCreative();
    }

    private static Optional<CapitalCity> city(ServerLevel level, String id) {
        return WorldPlanRuntime.generator(level).flatMap(g -> g.plan().capitalOf(id));
    }

    private static Optional<CapitalCity> currentCity(ServerPlayer player) {
        return WorldPlanRuntime.generator(player.serverLevel()).flatMap(g ->
                g.plan().capitalAt(player.getBlockX(), player.getBlockZ()));
    }

    public static void settle(ServerPlayer player, String site) {
        var data = TideSavedData.get(player.serverLevel());
        data.settlements.put(player.getUUID(), site);
        data.setDirty();
    }

    private static boolean encounter(TideSavedData.Battle battle, Entity mob) {
        return battle != null && mob.getPersistentData().hasUUID(TideEnemies.EVENT)
                && mob.getPersistentData().getUUID(TideEnemies.EVENT).equals(battle.id);
    }

    private static TideSavedData.Battle active(ServerLevel level) {
        if (level != level.getServer().overworld()) return null;
        var battle = TideSavedData.get(level).battle;
        return battle != null && battle.started ? battle : null;
    }

    public static boolean isAttacker(Entity entity) {
        return entity.getPersistentData().hasUUID(TideEnemies.EVENT);
    }

    public static Vec3 limitAttackerMovement(BeastEntity beast, Vec3 travel) {
        if (!(beast.level() instanceof ServerLevel level) || !isAttacker(beast)) return travel;
        var battle = active(level);
        if (!encounter(battle, beast)) return travel;
        return TideFront.limitMovement(battle, beast.position(), beast.getBbWidth(), travel);
    }

    public static boolean isGuard(NpcEntity npc) {
        if (!npc.isLedgerAvatar() || !(npc.level() instanceof ServerLevel level)) return false;
        var battle = active(level);
        return battle != null && battle.guards.containsKey(npc.ledgerPersonId());
    }

    public static boolean guardStep(NpcEntity npc, Vec3 point) {
        if (!isGuard(npc)) return true;
        var battle = active((ServerLevel)npc.level());
        return battle != null && TideFront.near(battle, point)
                && TideFront.outside(battle, point) == TideFront.outside(battle, npc.position());
    }

    private static boolean defender(TideSavedData.Battle battle, Entity entity) {
        if (entity instanceof NpcEntity npc) return battle.guards.containsKey(npc.ledgerPersonId());
        return entity instanceof ServerPlayer player && activePlayer(player) && TideFront.near(battle, player.position());
    }

    public static boolean allied(Entity first, Entity second) {
        if (first.level() != second.level() || !(first.level() instanceof ServerLevel level)) return false;
        var battle = active(level);
        return battle != null && (encounter(battle, first) && encounter(battle, second)
                || defender(battle, first) && defender(battle, second));
    }

    private static void incoming(LivingIncomingDamageEvent event) {
        var victim = event.getEntity();
        if (!(event.getSource().getEntity() instanceof LivingEntity attacker) || attacker == victim) return;
        if (allied(attacker, victim)) {
            event.setCanceled(true);
        } else if (isAttacker(attacker) && attacker.level() instanceof ServerLevel level) {
            var battle = active(level);
            if (encounter(battle, attacker) && (battle.wall <= 0 || !TideFront.outside(battle, victim.position()))) {
                event.setCanceled(true);
            }
        }
    }

    private static void retaliate(LivingDamageEvent.Post event) {
        if (!(event.getEntity() instanceof BeastEntity beast) || !isAttacker(beast)
                || !(beast.level() instanceof ServerLevel level) || event.getNewDamage() <= 0
                || !(event.getSource().getEntity() instanceof LivingEntity attacker)) return;
        var battle = active(level);
        if (!encounter(battle, beast) || !TideFront.near(battle, attacker.position())
                || !TideFront.outside(battle, attacker.position())
                || !CombatActors.mayHarm(beast, attacker) || !(attacker instanceof NpcEntity || attacker instanceof ServerPlayer)) return;
        beast.getPersistentData().putUUID("TideProvokedBy", attacker.getUUID());
    }

    private static void rescue(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof NpcEntity npc) || !npc.isLedgerAvatar()
                || !(npc.level() instanceof ServerLevel level)
                || !(event.getSource().getEntity() instanceof BeastEntity source) || !isAttacker(source)) return;
        var battle = active(level);
        if (!encounter(battle, source)) return;
        if (isGuard(npc)) {
            event.setCanceled(true);
            npc.setHealth(1);
        }
    }

    private static void death(LivingDeathEvent event) {
        var entity = event.getEntity();
        if (!isAttacker(entity) || !(entity.level() instanceof ServerLevel level)) return;
        var data = TideSavedData.get(level);
        if (!encounter(data.battle, entity) || data.battle.results.getOrDefault(entity.getUUID(), 0) != LIVE) return;
        data.battle.results.put(entity.getUUID(), KILLED);
        data.battle.blockedTicks = 0;
        if (data.battle.assault != null) data.battle.assault.release(entity.getUUID());
        data.setDirty();
    }

    private static void leaderDrop(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof BeastEntity beast) || !isAttacker(beast)
                || !(beast.level() instanceof ServerLevel level)) return;
        var battle = TideSavedData.get(level).battle;
        if (!encounter(battle, beast) || battle.trial
                || battle.results.getOrDefault(beast.getUUID(), 0) != KILLED
                || battle.enemies.stream().noneMatch(row -> row.leader() && row.id().equals(beast.getUUID()))) return;
        var realm = beast.wildernessBirth().orElseThrow().realm().realmId();
        String family = realm.equals("yuanxian:qi_refining") ? "beast_hide" : "beast_core";
        String element = family.equals("beast_core") ? BeastCoreRuntime.element(beast).orElse(null) : "";
        BeastMaterialRules.bundled().variants().stream()
                .filter(v -> v.family().equals(family) && v.element().equals(element)
                        && v.realm().equals(realm) && v.rarity().equals("legendary"))
                .findFirst().ifPresent(v -> event.getDrops().add(new ItemEntity(level, beast.getX(), beast.getY(), beast.getZ(),
                        new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(v.id()))))));
        dropLeaderFragment(event, beast, level, ResourceLocation.parse(realm));
    }

    private static void dropLeaderFragment(LivingDropsEvent event, BeastEntity beast, ServerLevel level,
                                           ResourceLocation realm) {
        int count = TideRules.get().leaderFragmentCount();
        if (count == 0) return;
        var techniques = level.registryAccess().registryOrThrow(ModCultivationRegistries.TECHNIQUES);
        var pool = techniques.entrySet().stream()
                .filter(entry -> entry.getValue().requirements().minimumRealm().filter(realm::equals).isPresent()
                        && TechniqueFragmentItem.eligible(entry.getKey().location(), entry.getValue()))
                .map(entry -> entry.getKey().location()).toList();
        if (pool.isEmpty()) return;
        var stack = TechniqueFragmentItem.of(pool.get(beast.getRandom().nextInt(pool.size())));
        stack.setCount(count);
        event.getDrops().add(new ItemEntity(level, beast.getX(), beast.getY(), beast.getZ(), stack));
    }

    private static void joined(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof BeastEntity beast)
                || !isAttacker(beast)) return;
        var battle = TideSavedData.get(level).battle;
        if (!encounter(battle, beast) || battle.results.getOrDefault(beast.getUUID(), 0) != LIVE) {
            event.setCanceled(true);
            return;
        }
        if (!TideFront.outside(battle, beast.position())) {
            battle.results.put(beast.getUUID(), WITHDRAWN);
            TideSavedData.get(level).setDirty();
            event.setCanceled(true);
            return;
        }
        beast.targetSelector.removeAllGoals(goal -> true);
        if (battle.assault != null || city(level, battle.city).filter(c -> !c.bundle().gates.isEmpty()).isPresent())
            beast.goalSelector.removeAllGoals(goal -> goal instanceof RandomStrollGoal);
        beast.getPersistentData().remove("TideImpact");
    }

    private static void schedule(ServerLevel level, TideSavedData data) {
        long length = CultivationServerConfig.scale().daysPerYear(), today = day(level);
        long year = today / length;
        if (data.lastYear >= year || today % length < length - TideRules.get().warningDays() - 1) return;
        for (ServerPlayer player : level.players()) {
            if (!activePlayer(player)) continue;
            String site = data.settlements.get(player.getUUID());
            var city = site == null ? currentCity(player) : city(level, site);
            if (city.isEmpty() || !city.get().regionId().equals(
                    WorldPlanRuntime.context(level, player.getBlockX(), player.getBlockZ()).map(c -> c.regionId()).orElse(""))) continue;
            prepare(level, data, city.get(), false, 1, TideRules.get().warningDays());
            return;
        }
    }

    private static void prepare(ServerLevel level, TideSavedData data, CapitalCity city, boolean trial,
                                int firstWave, int warningDays) {
        long today = day(level);
        var battle = new TideSavedData.Battle();
        battle.trial = trial;
        battle.city = city.cityId();
        battle.year = today / CultivationServerConfig.scale().daysPerYear();
        battle.warningEnds = today + warningDays;
        battle.wave = firstWave;
        battle.wall = TideRules.get().wallHealth();
        battle.wallMax = battle.wall;
        TideFront.locate(battle, city);
        TideEnemies.prepare(battle, city.regionId());
        data.battle = battle;
        if (!trial) data.lastYear = Math.max(data.lastYear, battle.year);
        data.setDirty();
        var forecast = Component.literal(city.bundle().displayName + "兽潮将至，防线在 " + TideReports.muster(battle).toShortString());
        var visitors = battle.enemies.stream().filter(TideSavedData.Enemy::foreign).map(TideSavedData.Enemy::species).distinct().toList();
        if (!visitors.isEmpty()) {
            forecast.append("。外州妖兽：");
            for (int i = 0; i < visitors.size(); i++) {
                if (i > 0) forecast.append("、");
                forecast.append(TideEnemies.name(visitors.get(i)));
            }
        }
        level.getServer().getPlayerList().broadcastSystemMessage(forecast, false);
    }

    private static void tick(ServerTickEvent.Post event) {
        ServerLevel level = event.getServer().overworld();
        var data = TideSavedData.get(level);
        long now = level.getGameTime();
        if (now % 20 == 0) {
            TideFront.repair(level, data, day(level));
            if (data.battle == null) schedule(level, data);
        }
        var deadline = data.battle;
        if (deadline != null && !deadline.trial && !deadline.started && day(level) > deadline.warningEnds + TideRules.get().warningDays()) {
            data.battle = null;
            data.setDirty();
        }
        var battle = data.battle;
        if (battle != null && battle.started && battle.wall <= 0) {
            finish(level, data, false);
            return;
        }
        if (battle == null || level.getDifficulty() == Difficulty.PEACEFUL) {
            clearBar();
            return;
        }
        var capital = city(level, battle.city).orElse(null);
        if (capital == null) return;
        if (battle.assault == null && !capital.bundle().gates.isEmpty()) TideFront.locate(battle, capital);
        if (!battle.started && now % 20 == 0) {
            var forecast = TideReports.live(battle, capital.bundle().displayName, day(level), false);
            for (var player : level.players()) {
                if ((battle.trial || activePlayer(player)) && (TideFront.near(battle, player.position())
                        || battle.city.equals(data.settlements.get(player.getUUID()))
                        || capital.regionId().equals(WorldPlanRuntime.context(level, player.getBlockX(), player.getBlockZ())
                                .map(context -> context.regionId()).orElse("")))) {
                    TideReports.send(player, forecast);
                }
            }
        }
        var watchers = level.players().stream().filter(p -> (battle.trial ? p.isAlive() && !p.isSpectator() : activePlayer(p))
                && TideFront.near(battle, p.position())).toList();
        if (watchers.isEmpty()) {
            clearBar();
            return;
        }
        if (!battle.started && !battle.trial && day(level) < battle.warningEnds) return;
        if (battle.assault != null && !battle.assault.loaded(level)) return;
        if (!TideFront.bindGate(level, battle)) {
            if (++battle.blockedTicks >= TideRules.get().approach().blockedTicks()) stopBlocked(level, data);
            return;
        }
        var sim = WorldSimRuntime.sim().orElse(null);
        if (!battle.started) {
            battle.blockedTicks = 0;
            battle.started = true;
            if (sim != null) enlist(sim, battle, capital.regionId());
            if (!battle.trial && sim != null && sim.townReserve(battle.city, "military", -1, () -> true)) {
                battle.wall += TideRules.get().wallHealth() / 4;
                battle.wallMax = battle.wall;
                dirtySim(level);
            }
            data.setDirty();
        }
        for (ServerPlayer player : watchers)
            if (!battle.participants.contains(player.getUUID())) {
                battle.participants.add(player.getUUID());
                data.setDirty();
            }
        List<BeastEntity> mobs = new ArrayList<>();
        var pending = new ArrayList<TideSavedData.Enemy>();
        TideSavedData.Enemy leader = null;
        int alive = 0;
        for (var entry : battle.enemies) {
            if (entry.wave() != battle.wave) continue;
            int result = battle.results.getOrDefault(entry.id(), 0);
            if (result == 0) pending.add(entry);
            if (result == LIVE) {
                alive++;
                if (level.getEntity(entry.id()) instanceof BeastEntity beast && beast.isAlive()) {
                    mobs.add(beast);
                    if (entry.leader()) leader = entry;
                }
            }
        }
        if (leader != null && level.getEntity(leader.id()) instanceof BeastEntity beast) {
            leader(level, data, beast, watchers);
        } else {
            clearBar();
        }
        if (now % 10 == 0) for (var beast : mobs) steer(level, battle, beast);
        boolean blocked = battle.assault != null && battle.assault.advance(level, battle, mobs,
                mobs.size() == alive, !pending.isEmpty());
        if (now % 10 != 0) return;
        if (alive == 0 && pending.isEmpty()) {
            if (battle.wave >= TideRules.get().waves().size()) {
                finish(level, data, true);
                return;
            }
            if ((battle.nextWaveDelay += 10) >= TideRules.get().intermissionTicks()) {
                battle.wave++;
                battle.nextWaveDelay = 0;
            }
            data.setDirty();
        }
        if (battle.nextWaveDelay == 0 && !pending.isEmpty() && alive < TideRules.get().maxBeasts()) {
            admit(level, data, capital.regionId(), pending, alive, blocked);
        }
        if (blocked && battle.blockedTicks >= TideRules.get().approach().blockedTicks()) {
            stopBlocked(level, data);
            return;
        }
        if (sim != null) guards(level, data, sim, mobs);
        if (now % 20 == 0) {
            var frame = TideReports.live(battle, capital.bundle().displayName, day(level), false);
            watchers.forEach(player -> TideReports.send(player, frame));
        }
    }

    private static void admit(ServerLevel level, TideSavedData data, String region,
                              List<TideSavedData.Enemy> pending, int alive, boolean recheck) {
        var battle = data.battle;
        int left = Math.min(2, TideRules.get().maxBeasts() - alive);
        // Do not let an occupied slot starve the rest of the wave. Keep the leader first.
        var ordinary = pending.getFirst().leader() ? pending.subList(1, pending.size()) : pending;
        if (battle.assault != null && ordinary.size() > 1)
            Collections.rotate(ordinary, -battle.assault.nextPending(ordinary.size()));
        int attempts = recheck ? pending.size() : Math.min(left, pending.size());
        for (int i = 0; i < attempts && left > 0; i++) {
            var slot = pending.get(i);
            var beast = TideEnemies.create(level, battle, slot, region);
            if (beast == null) continue;
            battle.results.put(slot.id(), LIVE);
            if (!level.addFreshEntity(beast)) {
                battle.results.remove(slot.id());
                if (battle.assault != null) battle.assault.release(slot.id());
                continue;
            }
            left--;
            battle.blockedTicks = 0;
            data.setDirty();
        }
    }

    private static void steer(ServerLevel level, TideSavedData.Battle battle, BeastEntity beast) {
        if (battle.departing && beast.getAttribute(Attributes.MAX_HEALTH).hasModifier(TideEnemies.HEALTH)) return;
        var stored = beast.getPersistentData();
        LivingEntity opponent = stored.hasUUID("TideProvokedBy") &&
                level.getEntity(stored.getUUID("TideProvokedBy")) instanceof LivingEntity living ? living : null;
        if (opponent != null && TideFront.near(battle, opponent.position()) && CombatActors.mayHarm(beast, opponent)
                && TideFront.outside(battle, opponent.position())
                && beast.distanceToSqr(opponent) < 28 * 28 && beast.hasLineOfSight(opponent)) {
            beast.setTarget(opponent);
            return;
        }
        stored.remove("TideProvokedBy");
        beast.setTarget(null);
        if (battle.assault != null || beast.isMoveRunning()) return;
        var front = BlockPos.of(battle.gate);
        var outward = TideFront.outward(battle);
        int lane = Math.floorMod(beast.getUUID().getLeastSignificantBits(), 5) - 2;
        int standOff = Math.max(2, (int)Math.ceil(.5 + beast.getBbWidth() * .5));
        var stand = front.relative(outward, standOff).relative(outward.getClockWise(), lane);
        var floor = TideFront.ground(level, stand, 3);
        if (beast.tryStartSiegeMove(Vec3.atBottomCenterOf(front))) return;
        if (floor != null && beast.distanceToSqr(Vec3.atBottomCenterOf(floor)) > 1.2)
            beast.getNavigation().moveTo(floor.getX() + .5, floor.getY(), floor.getZ() + .5, 1.05);
    }

    public static boolean nearDefense(BeastEntity beast, Vec3 point) {
        return beast.level() instanceof ServerLevel && isAttacker(beast) && beast.distanceToSqr(point) < 16 * 16;
    }

    public static void impact(BeastEntity beast, BeastMoveDefinition move, float yaw) {
        if (!isAttacker(beast) || !(beast.level() instanceof ServerLevel level)) return;
        var data = TideSavedData.get(level);
        var battle = data.battle;
        if (!encounter(battle, beast) || battle.wall <= 0 || !TideFront.outside(battle, beast.position())
                || battle.departing && beast.getAttribute(Attributes.MAX_HEALTH).hasModifier(TideEnemies.HEALTH)) return;
        var at = BlockPos.of(battle.gate);
        if (!level.isPositionEntityTicking(at) || !BeastGeometry.hitOverlaps(move.hit(), beast.getX(), beast.getY(), beast.getZ(),
                yaw, new AABB(at).expandTowards(0, 2, 0))) return;
        if (!TideRoutes.sight(level, beast, beast.getEyePosition(), at)) return;
        var nbt = beast.getPersistentData();
        if (nbt.getLong("TideImpact") == beast.siegeMoveSequence()) return;
        nbt.putLong("TideImpact", beast.siegeMoveSequence());
        battle.blockedTicks = 0;
        if (battle.assault != null) battle.assault.hit(beast.getUUID());
        int hit = Math.max(1, (int)Math.round(beast.getAttributeValue(Attributes.ATTACK_DAMAGE)
                * move.damageMultiplier() * TideRules.get().damageScale()));
        int before = battle.wall;
        battle.wall = Math.max(0, before - hit);
        data.setDirty();
        int threshold = TideRules.get().wallHealth() / 4;
        if (!battle.trial && (battle.wall == 0 || before > threshold && battle.wall <= threshold)) {
            city(level, battle.city).ifPresent(city -> TideFront.damage(level, city, data, at, day(level)));
        }
    }

    private static void leader(ServerLevel level, TideSavedData data, BeastEntity beast, List<ServerPlayer> watchers) {
        var battle = data.battle;
        battle.leaderTime++;
        if (!battle.departing && battle.leaderTime >= TideRules.get().leaderBattleTicks()) {
            battle.departing = true;
            beast.stopSiegeMove();
        }
        if (battle.departing) {
            battle.exitTime++;
            beast.setTarget(null);
            var exit = BlockPos.of(battle.gate).relative(TideFront.outward(battle), TideRules.get().spawnDistance() + 12);
            if (level.getGameTime() % 10 == 0) {
                var land = TideFront.ground(level, exit, 10);
                if (land != null) beast.getNavigation().moveTo(land.getX() + .5, land.getY(), land.getZ() + .5, 1.2);
            }
            if (beast.distanceToSqr(Vec3.atBottomCenterOf(exit)) <= 25 || battle.exitTime >= TideRules.get().leaderExitTicks()) {
                data.battle.results.put(beast.getUUID(), WITHDRAWN);
                beast.discard();
                data.setDirty();
                clearBar();
                return;
            }
        }
        if (level.getGameTime() % 20 == 0) data.setDirty();
        if (bar == null) bar = new ServerBossEvent(beast.getDisplayName(), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS);
        int remaining = TideRules.get().leaderBattleTicks() - battle.leaderTime;
        var name = beast.getDisplayName().copy();
        if (battle.departing) name.append(" · 正在撤退");
        else if (remaining < 400) name.append(" · " + ((remaining + 19) / 20) + " 秒后撤退");
        bar.setName(name);
        bar.setProgress(beast.getHealth() / beast.getMaxHealth());
        for (var p : List.copyOf(bar.getPlayers())) if (!watchers.contains(p)) bar.removePlayer(p);
        for (var p : watchers) bar.addPlayer(p);
    }

    private static void clearBar() {
        if (bar != null) bar.removeAllPlayers();
        bar = null;
    }

    private static void enlist(WorldSim sim, TideSavedData.Battle battle, String region) {
        sim.livingIn(region).stream().filter(p -> p.alive() && p.sectId() < 0 && p.injury() < sim.lifeRules().injuryRestThreshold()
                && !p.status().equals("travelling") && !p.status().equals("secluded") && !sim.storyDamageProtected(p.id())
                && sim.life(p.id()).map(l -> l.role().equals("rogue") && l.siteId().equals(battle.city)).orElse(true))
                .sorted(Comparator.<PersonView, Boolean>comparing(p -> sim.life(p.id()).isEmpty())
                        .thenComparing(Comparator.comparingInt((PersonView p) -> sim.realmIds().indexOf(p.realmId())).reversed())
                        .thenComparingInt(PersonView::injury).thenComparingInt(PersonView::id))
                .limit(TideRules.get().guardCandidates()).forEach(p -> battle.candidates.add(p.id()));
    }

    private static void guards(ServerLevel level, TideSavedData data, WorldSim sim, List<BeastEntity> mobs) {
        var battle = data.battle;
        BlockPos safe = BlockPos.of(battle.gate).relative(TideFront.outward(battle).getOpposite(), 7);
        var ground = TideFront.ground(level, safe, 7);
        if (ground == null) return;
        for (var row : new ArrayList<>(battle.guards.entrySet())) {
            int id = row.getKey();
            if (sim.person(id).filter(PersonView::alive).isEmpty()) {
                unlist(data, id);
                continue;
            }
            var body = WorldSimAvatars.tideGuard(level, sim, id, ground);
            if (body.isEmpty()) continue;
            NpcEntity npc = body.get();
            if (row.getValue() || npc.getHealth() <= npc.getMaxHealth() * TideRules.get().guardRetreatFraction()) {
                if (!row.getValue()) {
                    battle.guards.put(id, true);
                    NpcCombatRuntime.disengage(npc);
                    data.setDirty();
                }
                if (npc.getTarget() != null) NpcCombatRuntime.disengage(npc);
                if (npc.distanceToSqr(Vec3.atBottomCenterOf(ground)) < 9) {
                    if (!battle.trial && sim.townReserve(battle.city, "medicine", -1, () -> true)) {
                        npc.heal(npc.getMaxHealth() * .25F);
                        dirtySim(level);
                    }
                    NpcCombatRuntime.disengage(npc);
                    unlist(data, id);
                    WorldSimAvatars.releaseTideGuard(id);
                } else {
                    npc.getNavigation().moveTo(ground.getX() + .5, ground.getY(), ground.getZ() + .5, 1.12);
                }
            } else {
                if (npc.distanceToSqr(Vec3.atBottomCenterOf(BlockPos.of(battle.gate))) > 20 * 20
                        && npc.getTarget() == null) {
                    npc.getNavigation().moveTo(ground.getX() + .5, ground.getY(), ground.getZ() + .5, 1.05);
                }
                mobs.stream().filter(mob -> mob.isAlive() && npc.distanceToSqr(mob) < 32 * 32
                                && CombatActors.mayHarm(npc, mob))
                        .min(Comparator.comparingDouble(npc::distanceToSqr))
                        .ifPresent(mob -> NpcCombatRuntime.selectTideOpponent(npc, mob));
            }
        }
        if (battle.guards.size() >= TideRules.get().maxGuards()) return;
        for (int id : battle.candidates) {
            if (battle.guards.containsKey(id) || battle.finishedGuards.contains(id)) continue;
            battle.guards.put(id, false); // reserve before admission to the entity manager
            var lane = TideFront.outward(battle).getClockWise();
            BlockPos muster = TideFront.ground(level, ground.relative(lane, Math.floorMod(id, 7) - 3), 3);
            if (WorldSimAvatars.tideGuard(level, sim, id, muster == null ? ground : muster).isPresent()) {
                data.setDirty();
                return;
            }
            battle.guards.remove(id);
        }
    }

    private static void unlist(TideSavedData data, int id) {
        data.battle.guards.remove(id);
        data.battle.finishedGuards.add(id);
        data.setDirty();
    }

    private static void stopBlocked(ServerLevel level, TideSavedData data) {
        var battle = data.battle;
        org.slf4j.LoggerFactory.getLogger(BeastTideRuntime.class).warn(
                "兽潮防线无法通行：城镇 {}，第 {} 波，城门 {}，事件 {}", battle.city, battle.wave,
                BlockPos.of(battle.gate), battle.id);
        finish(level, data, false, true);
    }

    private static void finish(ServerLevel level, TideSavedData data, boolean win) {
        finish(level, data, win, false);
    }

    private static void finish(ServerLevel level, TideSavedData data, boolean win, boolean stopped) {
        var battle = data.battle;
        data.battle = null;
        clearBar();
        for (var slot : battle.enemies) if (level.getEntity(slot.id()) instanceof BeastEntity beast) beast.discard();
        battle.guards.keySet().forEach(WorldSimAvatars::releaseTideGuard);
        String cityName = city(level, battle.city).map(c -> c.bundle().displayName).orElse(battle.city);
        if (battle.trial || stopped) {
            var phase = stopped ? TideViewFrame.Phase.STOPPED : win ? TideViewFrame.Phase.WON : TideViewFrame.Phase.LOST;
            var report = TideReports.endFrame(battle, cityName, phase);
            for (var player : level.players()) {
                if (player.getUUID().equals(battle.trialOwner) || battle.participants.contains(player.getUUID())
                        || TideFront.near(battle, player.position())) {
                    TideReports.send(player, report);
                }
            }
        } else WorldSimRuntime.sim().ifPresent(sim -> {
            long today = day(level);
            long recovery = battle.wall > 0 ? 0 : day(level) + TideRules.get().repairDays();
            if (data.damage.stream().anyMatch(edit -> edit.getString("city").equals(battle.city))
                    && sim.townReserve(battle.city, "building", -1, () -> true)) {
                if (recovery > 0) recovery--;
                for (var edit : data.damage) if (edit.getString("city").equals(battle.city))
                    edit.putLong("day", Math.max(day(level), edit.getLong("day") - 1));
            }
            sim.settleBeastTide(battle.city, win, recovery);
            var rewarded = new ArrayList<UUID>();
            if (win) for (UUID member : battle.participants) {
                var player = level.getServer().getPlayerList().getPlayer(member);
                String name = player == null ? sim.actor(com.example.yuanxian.sim.social.ActorRef.player(member.toString()))
                        .map(a -> a.name()).orElse("守城修士") : player.getGameProfile().getName();
                if (sim.rewardExpedition(member.toString(), name,
                        new TaskReward(0, TideRules.get().reputationReward(), Map.of()), () -> true)) rewarded.add(member);
            }
            var report = new TideReports.Result(battle.id, battle.city, TideReports.muster(battle).asLong(), win,
                    battle.wall, TideReports.wallMax(battle), recovery, TideRules.get().reputationReward(), rewarded);
            data.reports.put(battle.city, report);
            int rank = sim.townProsperity(battle.city).rank(today) + 1;
            for (var player : level.players()) {
                if (battle.participants.contains(player.getUUID()) || TideFront.near(battle, player.position())) {
                    TideReports.send(player, TideReports.result(report, cityName, today, rank, player.getUUID(), false));
                }
            }
            dirtySim(level);
        });
        data.setDirty();
        level.getServer().getPlayerList().broadcastSystemMessage(Component.literal(stopped
                ? (win ? "兽潮试演已结束。" : "城门外的进攻路线受阻，兽潮已中止。")
                : win ? "兽潮已击退。" : "城镇防线失守，战后开始修缮。"), false);
    }

    private static void dirtySim(ServerLevel level) { WorldSimSavedData.get(level).setDirty(); }

    private static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(ModCommands.root().then(Commands.literal("beast_tide")
                .executes(c -> status(c.getSource()))
                .then(Commands.literal("report").executes(c -> openReport(c.getSource())))
                .then(Commands.literal("settle").executes(c -> {
                    var p = c.getSource().getPlayerOrException();
                    return currentCity(p).map(city -> {
                        settle(p, city.cityId());
                        p.sendSystemMessage(Component.literal("已登记定居城：" + city.bundle().displayName));
                        return 1;
                    }).orElseGet(() -> fail(c.getSource(), "请先进入一座州城。"));
                }))
                .then(Commands.literal("supply").executes(c -> supply(c.getSource().getPlayerOrException())))
                .then(launchCommand("preview", true))
                .then(launchCommand("start", false))
                .then(Commands.literal("stop_preview").requires(c -> c.hasPermission(2)).executes(c -> {
                    var level = c.getSource().getServer().overworld();
                    var data = TideSavedData.get(level);
                    if (data.battle == null || !data.battle.trial) return fail(c.getSource(), "当前没有试演。");
                    finish(level, data, true, true);
                    return 1;
                }))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> launchCommand(String name, boolean trial) {
        return Commands.literal(name).requires(source -> source.hasPermission(2))
                .executes(c -> launch(c.getSource(), 1, trial))
                .then(Commands.argument("wave", IntegerArgumentType.integer(1))
                        .executes(c -> launch(c.getSource(), IntegerArgumentType.getInteger(c, "wave"), trial)));
    }

    private static int launch(CommandSourceStack source, int wave, boolean trial)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var player = source.getPlayerOrException();
        var level = source.getServer().overworld();
        var data = TideSavedData.get(level);
        if (player.serverLevel() != level || data.battle != null)
            return fail(source, "请在主世界启动兽潮，且同时只能进行一场。");
        if (!trial && level.getDifficulty() == Difficulty.PEACEFUL)
            return fail(source, "请先切换到非和平难度。");
        if (wave > TideRules.get().waves().size()) return fail(source, "没有这一波。");
        var place = currentCity(player).or(() -> WorldPlanRuntime.context(level, player.getBlockX(), player.getBlockZ())
                .flatMap(context -> city(level, context.regionId())));
        if (place.isEmpty()) return fail(source, "当前世界没有可用的州城。");
        prepare(level, data, place.get(), trial, wave, 0);
        if (trial) {
            data.battle.trialOwner = player.getUUID();
            data.setDirty();
        } else {
            source.sendSuccess(() -> Component.literal("正式兽潮已启动，生存或冒险模式的玩家到城外防线后开始第 "
                    + wave + " 波。"), false);
        }
        TideReports.send(player, TideReports.live(data.battle, place.get().bundle().displayName, day(level), false));
        return 1;
    }

    private static int openReport(CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var player = source.getPlayerOrException();
        var level = source.getServer().overworld();
        if (player.serverLevel() != level) return fail(source, "请在主世界查看兽潮。");
        var data = TideSavedData.get(level);
        var here = currentCity(player).or(() -> WorldPlanRuntime.context(level, player.getBlockX(), player.getBlockZ())
                .flatMap(context -> city(level, context.regionId())));
        var battle = data.battle;
        if (battle != null && (TideFront.near(battle, player.position())
                || !battle.started && (battle.city.equals(data.settlements.get(player.getUUID()))
                || here.filter(c -> c.cityId().equals(battle.city)).isPresent()))) {
            String name = city(level, battle.city).map(c -> c.bundle().displayName).orElse(battle.city);
            TideReports.send(player, TideReports.live(battle, name, day(level), true));
            return 1;
        }
        var home = here.filter(c -> data.reports.containsKey(c.cityId()))
                .or(() -> city(level, data.settlements.getOrDefault(player.getUUID(), "")));
        if (home.isEmpty()) return fail(source, "这里没有可查的兽潮。");
        var report = data.reports.get(home.get().cityId());
        if (report == null) return fail(source, "这座城还没有兽潮结算。");
        long today = day(level);
        int rank = WorldSimRuntime.sim().map(sim -> sim.townProsperity(report.city()).rank(today) + 1).orElse(0);
        TideReports.send(player, TideReports.result(report, home.get().bundle().displayName, today, rank, player.getUUID(), true));
        return 1;
    }

    private static int status(CommandSourceStack source) {
        var player = source.getPlayer();
        var data = TideSavedData.get(source.getServer().overworld());
        if (data.battle == null) source.sendSuccess(() -> Component.literal("当前没有兽潮。"), false);
        else {
            var battle = data.battle;
            source.sendSuccess(() -> Component.literal(battle.city + "防线 " + TideReports.muster(battle).toShortString()
                    + (battle.started ? "，第 " + battle.wave + " 波" : "，正在预警")), false);
        }
        if (player != null) currentCity(player).ifPresent(city -> WorldSimRuntime.sim().ifPresent(sim -> {
            var state = sim.townProsperity(city.cityId());
            source.sendSuccess(() -> Component.literal("繁荣 " + (state.rank(day(source.getServer().overworld())) + 1)
                    + " 级　医药 " + state.medicine() + "　军械 " + state.military() + "　建材 " + state.building()), false);
        }));
        return 1;
    }

    public static int supply(ServerPlayer player) {
        var city = currentCity(player).orElse(null);
        var sim = WorldSimRuntime.sim().orElse(null);
        String item = BuiltInRegistries.ITEM.getKey(player.getMainHandItem().getItem()).toString();
        var rules = TideRules.get();
        String category = rules.medicine().contains(item) ? "medicine" : rules.military().contains(item) ? "military"
                : rules.building().contains(item) ? "building" : "";
        if (city == null || sim == null || category.isEmpty())
            return fail(player.createCommandSourceStack(), "请在州城内手持补给，例如灵叶、铁锭或石砖。");
        if (!sim.townReserve(city.cityId(), category, 1,
                () -> com.example.yuanxian.industry.WorkshopFreight.supply(player, item)))
            return fail(player.createCommandSourceStack(), "请核对城镇储备和收取货款的背包空间。");
        var level = player.serverLevel();
        var data = TideSavedData.get(level);
        if (category.equals("building")) {
            for (var edit : data.damage) if (edit.getString("city").equals(city.cityId())) {
                edit.putLong("day", Math.max(day(level), edit.getLong("day") - 1));
                data.setDirty();
            }
        }
        dirtySim(level);
        player.sendSystemMessage(Component.literal("已交付一份城镇补给。"));
        return 1;
    }

    private static int fail(CommandSourceStack source, String message) {
        source.sendFailure(Component.literal(message));
        return 0;
    }
}
