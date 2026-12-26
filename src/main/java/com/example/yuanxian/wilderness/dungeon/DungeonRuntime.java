package com.example.yuanxian.wilderness.dungeon;

import com.example.yuanxian.ruins.BattleReceipts;
import com.example.yuanxian.wilderness.dungeon.DungeonLayout.Site;
import com.example.yuanxian.wilderness.dungeon.DungeonProgress.Fight;
import com.example.yuanxian.wilderness.dungeon.DungeonRules.Combat;
import com.example.yuanxian.wilderness.dungeon.DungeonRules.Room;
import com.example.yuanxian.worldplan.WorldPlan;
import com.example.yuanxian.worldplan.runtime.WorldPlanRuntime;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;
import net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;

/** Overworld encounters use the chunk generator's actual locations. No ticket or client supplied progress. */
public final class DungeonRuntime {
    private DungeonRuntime() {}

    public static void register() {
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(DungeonParties::commands);
        bus.addListener(DungeonRuntime::tick);
        bus.addListener(DungeonRuntime::use);
        bus.addListener(DungeonRuntime::joined);
        bus.addListener(DungeonRuntime::leave);
        bus.addListener(DungeonRuntime::travel);
        bus.addListener(DungeonRuntime::target);
        bus.addListener(DungeonRuntime::damage);
        bus.addListener(EventPriority.LOWEST,DungeonRuntime::shield);
        bus.addListener(EventPriority.LOWEST,DungeonRuntime::death);
        bus.addListener(EventPriority.LOWEST,DungeonRuntime::experience);
        bus.addListener(DungeonSkills::guard);
    }

    static DungeonLayout layout(ServerLevel level) {
        if (!level.getServer().getWorldData().worldGenOptions().generateStructures()) return null;
        return WorldPlanRuntime.generator(level).map(g -> g.dungeons()).orElse(null);
    }

    static Site site(ServerPlayer player) {
        var layout = layout(player.serverLevel());
        return layout == null ? null : layout.at(player.blockPosition());
    }

    static boolean playing(ServerPlayer p) { return p.isAlive() && !p.isCreative() && !p.isSpectator(); }
    static void hint(ServerPlayer p, String text) { p.displayClientMessage(Component.literal(text),true); }

    private static void tick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        var layout = layout(level);
        if (layout == null) return;
        var data = DungeonData.get(level);
        var rules = layout.rules().combat();
        data.parties.tick(level,layout);
        var visitors = new IdentityHashMap<Site,List<ServerPlayer>>();
        for (var player : level.players()) {
            if (!playing(player)) continue;
            var site = layout.at(player.blockPosition());
            if (site == null) continue;
            AtlasJournal.visit(player,site.id());
            visitors.computeIfAbsent(site,ignored -> new ArrayList<>()).add(player);
        }
        for (Site site : layout.sites()) {
            var progress = data.find(site.id());
            var players = visitors.getOrDefault(site,List.of());
            if (players.isEmpty() && (progress == null || progress.fights.isEmpty())) continue;
            if (progress == null) progress = data.visit(site.id());
            if (!progress.fights.isEmpty()) advance(level,site,progress,data,rules,players);
            if (!players.isEmpty()) explore(level,site,progress,data,rules,players);
        }
    }

    private static void explore(ServerLevel level, Site site, DungeonProgress progress, DungeonData data,
                                Combat rules, List<ServerPlayer> players) {
        boolean notify = level.getGameTime() % rules.hintInterval() == 0;
        if (notify) DungeonSignals.refresh(level,site,progress);
        for (ServerPlayer player : players) {
            var pos = site.local(player.blockPosition());
            for (var room : site.rooms()) {
                if (!room.contains(pos,0)) continue;
                var fight = progress.fights.get(room.id());
                if (fight != null && !fight.paused) break;
                boolean cleared = progress.cleared.contains(room.id());
                if (level.getDifficulty() == Difficulty.PEACEFUL) {
                    if (notify) hint(player,"和平难度下守卫暂停出战。");
                    break;
                }
                if (fight != null || !cleared && room.automatic(pos)) {
                    start(level,site,room,progress,data,rules,player,notify);
                } else if (notify && !progress.transferred.contains(room.id()) && !progress.earned(player.getUUID(),room.id())) {
                    String action = cleared ? "补战" : "唤醒守卫";
                    hint(player,room.name()+"：右击地面的印石"+action+"。");
                }
                break;
            }
            if (notify) DungeonSignals.guide(site,pos,progress,player);
        }
    }

    private static void start(ServerLevel level, Site site, Room room, DungeonProgress progress,
                              DungeonData data, Combat rules, ServerPlayer player, boolean notify) {
        if (progress.transferred.contains(room.id())) {
            if (notify) hint(player,"这队守兵已经应召前往聚义堂。");
            return;
        }
        var current = progress.fights.get(room.id());
        if (current != null && !current.paused) return;
        if (level.getDifficulty() == Difficulty.PEACEFUL) {
            if (notify) hint(player,"和平难度下守卫暂停出战。");
            return;
        }
        if (current == null && progress.earned(player.getUUID(),room.id())) {
            if (notify) hint(player,"你已经取得这里的战果。");
            return;
        }
        if (room.boss() && !progress.canSummon(site,player.getUUID())) {
            if (notify) hint(player,DungeonSignals.clues(site,progress,player.getUUID()));
            return;
        }
        if (progress.activeCount() >= rules.activeRooms()) {
            if (notify) hint(player,"已有 "+rules.activeRooms()+" 处正在交战。脱离战斗或清完一处后再进入。");
            return;
        }
        int count = (int)level.players().stream().filter(DungeonRuntime::playing)
                .filter(p -> room.contains(site.local(p.blockPosition()),0)).count();
        var fight = progress.start(site,room,player.getUUID(),Math.clamp(count,1,rules.partyLimit()));
        data.setDirty();
        hint(player,room.name()+(fight.replay ? " · 补战只补开箱资格" : " · 守卫即将出场"));
    }

    private static void advance(ServerLevel level, Site site, DungeonProgress progress, DungeonData data,
                                Combat rules, List<ServerPlayer> players) {
        int capacity = rules.siteLimit();
        for (Fight fight : progress.fights.values()) {
            DungeonGuards.reconcile(level,fight);
            if (!fight.paused) capacity -= DungeonGuards.count(fight);
        }
        for (Fight fight : List.copyOf(progress.fights.values())) {
            if (progress.fights.get(fight.room) != fight) continue;
            Room room = site.form().room(fight.room);
            if (fight.complete()) {
                data.skills.forget(fight);
                if (!fight.nextWave(site,rules.wavePause())) {
                    progress.finish(fight);
                    data.parties.credit(level,site,progress,fight);
                    DungeonSignals.victory(level,site,room,progress,fight);
                    data.setDirty();
                    continue;
                }
                data.setDirty();
            }
            if (fight.paused) {
                if (DungeonGuards.count(fight) > 0) DungeonGuards.rest(level,fight);
                continue;
            }
            data.setDirty();
            if (level.getDifficulty() == Difficulty.PEACEFUL) {
                data.skills.forget(fight);
                DungeonGuards.rest(level,fight);
                continue;
            }
            var nearby = players.stream().filter(p -> room.contains(site.local(p.blockPosition()),rules.leash())).toList();
            if (nearby.isEmpty()) {
                data.skills.disengage(level,fight);
                if (++fight.idle >= rules.retreat()) {
                    data.skills.forget(fight);
                    DungeonGuards.rest(level,fight);
                }
                continue;
            }
            fight.idle = 0;
            if (fight.delay > 0) fight.delay--;
            capacity = DungeonGuards.deploy(level,site,fight,room,rules,nearby,capacity);
            if (room.boss() ? fight.bossAlive() : fight.slots.stream().anyMatch(s -> s.spawned && !s.dead)) {
                fight.time++;
                if (room.boss() && site.form().id().equals("fort"))
                    signal(level,site,progress,rules,fight);
            }
            data.skills.tick(level,site,progress,fight,rules,nearby);
        }
    }

    private static void signal(ServerLevel level, Site site, DungeonProgress state, Combat rules, Fight fight) {
        var times = rules.fort().calls();
        if (fight.call >= times.size() || fight.time < times.get(fight.call)) return;
        fight.call++;
        String home = state.callReserve(site,fight);
        if (home == null) return;
        var pos = site.block(site.form().room("boss").marker());
        level.playSound(null,pos,SoundEvents.RAID_HORN.value(),SoundSource.HOSTILE,1,.9f);
        for (ServerPlayer p : level.players()) if (site(p) == site)
            hint(p,site.form().room(home).name()+"的守兵正赶往聚义堂。");
    }

    private static void use(PlayerInteractEvent.RightClickBlock event) {
        if (event.isCanceled() || event.getHand() != InteractionHand.MAIN_HAND
                || !(event.getEntity() instanceof ServerPlayer player) || !playing(player)) return;
        var level = player.serverLevel();
        var site = site(player);
        if (site == null || !level.hasChunkAt(event.getPos()) || !level.mayInteract(player,event.getPos())
                || !player.canInteractWithBlock(event.getPos(),1)) return;
        var pos = site.local(event.getPos());
        if (site.form().number(pos) != 0) return;
        for (Room room : site.rooms()) {
            if (!room.marker().equals(pos) && !room.atRelic(pos)) continue;
            var data = DungeonData.get(level);
            start(level,site,room,data.visit(site.id()),data,layout(level).rules().combat(),player,true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            event.setCanceled(true);
            return;
        }
    }

    /** 本州古迹由近到远。州域之外，或存档没有开启结构生成时为空。 */
    static List<Site> nearby(ServerPlayer player) {
        var level = player.serverLevel();
        var layout = layout(level);
        var region = WorldPlanRuntime.context(level,player.getBlockX(),player.getBlockZ())
                .filter(WorldPlan.Context::core).map(WorldPlan.Context::profileId);
        if (layout == null || region.isEmpty()) return List.of();
        return layout.sites().stream().filter(site -> site.region().equals(region.get()))
                .sorted(Comparator.comparingDouble(site -> Math.hypot(
                        site.entrance().getX()-player.getBlockX(),site.entrance().getZ()-player.getBlockZ())))
                .toList();
    }

    static String bearing(ServerPlayer player, Site site, int step) {
        int dx = site.entrance().getX()-player.getBlockX();
        int dz = site.entrance().getZ()-player.getBlockZ();
        long distance = Math.round(Math.hypot(dx,dz)/step)*step;
        if (distance == 0) return "入口就在附近";
        var headings = List.of("东","东南","南","西南","西","西北","北","东北");
        return "往"+headings.get(Math.floorMod((int)Math.round(Math.atan2(dz,dx)*4/Math.PI),8))+"约 "+distance+" 格";
    }

    /** 普通玩家用搜寻罗盘找古迹，只有管理员能直接列出方位。 */
    private static int directions(ServerPlayer player) {
        if (!player.hasPermissions(2)) {
            player.sendSystemMessage(Component.literal("进入古迹后可查看战果。要找古迹，请使用搜寻罗盘。"));
            return 0;
        }
        var nearby = nearby(player);
        if (nearby.isEmpty()) {
            player.sendSystemMessage(Component.literal("请在开启结构生成的修仙大陆州内查询古迹方位。"));
            return 0;
        }
        for (var site : nearby) player.sendSystemMessage(Component.literal(site.title()+"："+bearing(player,site,100)+"。"));
        return nearby.size();
    }

    static int status(ServerPlayer player) {
        var site = site(player);
        if (site == null) return directions(player);
        var state = DungeonData.get(player.serverLevel()).visit(site.id());
        var visitor = state.visitor(player.getUUID());
        player.sendSystemMessage(Component.literal(site.title()+" · 已完成 "+visitor.victories.size()+"/"+site.rooms().size()+" 处。"
                +"右击各处印石可补战，使用 /yuanxian dungeon invite 玩家名 邀请同行。"));
        if (site.form().lampGuard() != null)
            player.sendSystemMessage(Component.literal(DungeonSignals.clues(site,state,player.getUUID())));
        for (int n : site.form().red()) {
            String goal = DungeonChest.requirement(site,visitor.victories,n);
            if (goal.isEmpty()) goal = visitor.opened.contains(n) ? "已开启" : "已解封";
            player.sendSystemMessage(Component.literal(site.form().chest(n).name()+"："+goal));
        }
        return 1;
    }

    public static boolean allied(Entity a, Entity b) {
        if (a.level() != b.level() || !(a.level() instanceof ServerLevel level)) return false;
        if (a instanceof ServerPlayer first && b instanceof ServerPlayer second) {
            Site site = site(first);
            return site != null && site(second) == site
                    && DungeonData.get(level).parties.allied(first.getUUID(),second.getUUID(),site.id());
        }
        return tagged(a) && tagged(b) && a.getPersistentData().getString(DungeonGuards.TAG)
                .equals(b.getPersistentData().getString(DungeonGuards.TAG));
    }

    public static boolean tagged(Entity e) { return e instanceof Mob && e.getPersistentData().contains(DungeonGuards.TAG); }

    /** 新走位只取房间内的支点。原追击容差仍用于判断何时归位。 */
    public static boolean roomAllows(Mob actor, BlockPos feet) {
        if (!tagged(actor)) return true;
        var bound = DungeonGuards.binding(actor);
        return bound != null && bound.site().form().room(bound.fight().room)
                .contains(bound.site().local(feet), 0);
    }

    public static boolean scriptedBoss(Mob actor) {
        if (!tagged(actor)) return false;
        var bound = DungeonGuards.binding(actor);
        return bound != null && bound.slot().guard.rank() == DungeonRules.Rank.BOSS;
    }

    private static void joined(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof Mob mob) || !tagged(mob)) return;
        var binding = DungeonGuards.binding(mob);
        if (binding == null || binding.slot().dead || BattleReceipts.get(level).status(mob.getUUID()).equals("dead"))
            event.setCanceled(true);
    }

    private static void leave(EntityLeaveLevelEvent event) {
        if (event.getEntity() instanceof Mob mob && tagged(mob) && event.getLevel() instanceof ServerLevel level
                && level.getDifficulty() == Difficulty.PEACEFUL && mob.getRemovalReason() == Entity.RemovalReason.DISCARDED) {
            var binding = DungeonGuards.binding(mob);
            if (binding != null) {
                binding.slot().health = mob.getHealth();
                DungeonData.get(level).setDirty();
            }
        }
    }

    private static void travel(EntityTravelToDimensionEvent event) {
        if (tagged(event.getEntity())) event.setCanceled(true);
    }

    private static void target(LivingChangeTargetEvent event) {
        var target = event.getNewAboutToBeSetTarget();
        if (target == null || !tagged(event.getEntity())) return;
        var binding = DungeonGuards.binding(event.getEntity());
        if (binding == null || binding.fight().paused || !(target instanceof ServerPlayer player) || !playing(player)
                || !binding.site().form().room(binding.fight().room).contains(binding.site().local(player.blockPosition()),
                layout(player.serverLevel()).rules().combat().leash())) {
            event.setNewAboutToBeSetTarget(null);
        }
    }

    public static void participated(LivingEntity actor, Entity guard) {
        if (!(actor instanceof ServerPlayer p) || p.isCreative() || p.isSpectator()
                || !(guard instanceof LivingEntity mob) || !tagged(guard) || p.level() != guard.level()) return;
        var binding = DungeonGuards.binding(mob);
        if (binding != null && site(p) == binding.site() && binding.fight().participants.add(p.getUUID()))
            DungeonData.get(p.serverLevel()).setDirty();
    }

    public static void supported(LivingEntity owner, LivingEntity target) {
        if (owner == target || !(owner instanceof ServerPlayer p) || !(target instanceof ServerPlayer ally)
                || !playing(p) || p.level() != ally.level()) return;
        Site site = site(p);
        if (site == null || site(ally) != site) return;
        var data = DungeonData.get(p.serverLevel());
        var progress = data.find(site.id());
        if (progress == null) return;
        for (Fight fight : progress.fights.values()) {
            if (!fight.paused && fight.participants.contains(ally.getUUID())
                    && site.form().room(fight.room).contains(site.local(ally.blockPosition()),layout(p.serverLevel()).rules().combat().leash())
                    && fight.participants.add(p.getUUID())) data.setDirty();
        }
    }

    private static void damage(LivingDamageEvent.Post event) {
        if (event.getNewDamage() <= 0 || !(event.getSource().getEntity() instanceof LivingEntity source)) return;
        participated(source,event.getEntity());
        participated(event.getEntity(),source);
    }
    private static void shield(LivingShieldBlockEvent event) {
        if (event.getBlocked() && event.getBlockedDamage() > 0)
            participated(event.getEntity(),event.getDamageContainer().getSource().getEntity());
    }
    private static void death(LivingDeathEvent event) {
        if (!event.isCanceled() && event.getSource().getEntity() instanceof ServerPlayer source)
            participated(source,event.getEntity());
    }
    private static void experience(LivingExperienceDropEvent event) {
        if (tagged(event.getEntity())) event.setDroppedExperience(0);
    }

    /** Called from the unified drop hook, after a confirmed, registered death. */
    public static void drops(LivingDropsEvent event, ServerLevel level) {
        event.getDrops().clear();
        var mob = event.getEntity();
        var binding = DungeonGuards.binding(mob);
        if (binding == null || binding.fight().replay || binding.slot().paid
                || !BattleReceipts.get(level).status(mob.getUUID()).equals("dead")) return;
        binding.slot().paid = true;
        DungeonData.get(level).setDirty();
        var rules = layout(level).rules().combat();
        int chance = switch (binding.slot().guard.rank()) {
            case BOSS -> 0;
            case ELITE -> rules.eliteDropPercent();
            case REGULAR -> rules.commonDropPercent();
        };
        if (mob.getRandom().nextInt(100) >= chance) return;
        var pool = binding.site().form().drops();
        var key = ResourceLocation.fromNamespaceAndPath("yuanxian",pool.get(mob.getRandom().nextInt(pool.size())));
        var stack = new ItemStack(BuiltInRegistries.ITEM.getOptional(key).orElseThrow());
        event.getDrops().add(new ItemEntity(level,mob.getX(),mob.getY(),mob.getZ(),stack));
    }
}
