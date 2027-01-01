package com.example.yuanxian.wilderness.arena;

import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.entity.beast.BeastEntity;
import com.example.yuanxian.entity.beast.FinalBossEntity;
import com.example.yuanxian.entity.beast.HumanBossEntity;
import com.example.yuanxian.entity.beast.PeiShoudengEntity;
import com.example.yuanxian.entity.beast.HumanBossRules;
import com.example.yuanxian.entity.beast.SkyBattleRules;
import com.example.yuanxian.item.ModItems;
import com.example.yuanxian.wilderness.arena.ArenaLayout.Site;
import com.example.yuanxian.wilderness.arena.ArenaLedger.Phase;
import com.example.yuanxian.wilderness.arena.ArenaLedger.Round;
import com.example.yuanxian.wilderness.arena.ArenaRules.Landform;
import com.example.yuanxian.worldplan.landmark.LandmarkInteraction;
import com.example.yuanxian.worldplan.landmark.LandmarkProblem;
import com.example.yuanxian.worldplan.runtime.WorldPlanRuntime;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** 只有场地邀战创建的实体进入这套流程；指令与生成蛋仍可单独试招。 */
public final class ArenaRuntime {
    static final String TAG = "YuanxianArena";

    private ArenaRuntime() {}

    public static void register() {
        var bus=NeoForge.EVENT_BUS;
        bus.addListener(ArenaRuntime::tick);
        bus.addListener(ArenaRuntime::use);
        bus.addListener(ArenaRuntime::visit);
        bus.addListener(ArenaRuntime::joined);
        bus.addListener(ArenaRuntime::travel);
        ArenaCombat.register();
    }

    static ArenaLayout layout(ServerLevel level) {
        if (!level.getServer().getWorldData().worldGenOptions().generateStructures()) return null;
        return WorldPlanRuntime.generator(level).map(g -> g.arenas()).orElse(null);
    }

    static ArenaRules.Encounter rules(ServerLevel level) {
        return WorldPlanRuntime.generator(level).orElseThrow().plan().rules().dungeons.arenas().encounter();
    }

    static void tell(ServerPlayer player, String text) {
        player.displayClientMessage(Component.literal(text),true);
    }

    static boolean playing(ServerPlayer p) {
        return p.isAlive() && !p.isSpectator() && !p.isCreative() && !p.isRemoved();
    }

    static boolean bound(Entity actor) {
        return actor instanceof BeastEntity && actor.getPersistentData().contains(TAG);
    }

    static Round round(ServerLevel level, Entity actor) {
        if (!bound(actor)) return null;
        var round=ArenaLedger.get(level).find(actor.getPersistentData().getString(TAG));
        return round!=null && round.owns(actor.getUUID()) ? round : null;
    }

    public static boolean opponent(BeastEntity actor, LivingEntity target) {
        if (!(actor.level() instanceof ServerLevel level) || !bound(actor)) return true;
        var r=round(level,actor);
        if (r==null || r.phase!=Phase.FIGHT || !(target instanceof ServerPlayer player)
                || !playing(player) || !r.players.contains(player.getUUID())) return false;
        var site=site(level,r.key);
        return site!=null && site.near(player.blockPosition(),reach(site,rules(level)));
    }

    static int reach(Site site,ArenaRules.Encounter rules) {
        return site.form().requiresHuashen() ? rules.skyRadius() : site.form().human() ? rules.humanRadius() : rules.fieldRadius();
    }

    static List<ServerPlayer> nearby(ServerLevel level, Site site, Round r) {
        int radius=reach(site,rules(level));
        return level.players().stream().filter(p -> playing(p) && r.players.contains(p.getUUID())
                && site.near(p.blockPosition(),radius)).toList();
    }

    static Site site(ServerLevel level, String id) {
        var layout=layout(level);
        if (layout!=null) for (var site:layout.sites()) if (site.id().equals(id)) return site;
        return null;
    }

    private static void joined(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !bound(event.getEntity())) return;
        // 脱战时可能有旧实体已经退回区块存档；重载时只接受账上仍然持有的 UUID。
        if (round(level,event.getEntity())==null) event.setCanceled(true);
    }

    public static boolean bindCorpse(BeastEntity owner,BeastEntity king) {
        if (!bound(owner)) return true;
        var level=(ServerLevel)owner.level();
        var r=round(level,owner);
        if (r==null || r.phase!=Phase.FIGHT || r.corpse!=null) return false;
        r.corpse=king.getUUID();
        king.getPersistentData().putString(TAG,r.key);
        ArenaLedger.get(level).setDirty();
        return true;
    }

    public static void unbindCorpse(BeastEntity owner,UUID king) {
        if (!bound(owner)) return;
        var level=(ServerLevel)owner.level();
        var r=round(level,owner);
        if (r!=null && king.equals(r.corpse)) {
            r.corpse=null;
            ArenaLedger.get(level).setDirty();
        }
    }

    public static boolean possess(BeastEntity owner,BeastEntity king) {
        if (!bound(owner)) return true;
        var level=(ServerLevel)owner.level();
        var r=round(level,owner);
        if (r==null || r.phase!=Phase.FIGHT || !king.getUUID().equals(r.corpse)) return false;
        r.primary=r.corpse;
        r.corpse=null;
        r.lastPosition=king.blockPosition();
        ArenaLedger.get(level).setDirty();
        return true;
    }

    private static void travel(EntityTravelToDimensionEvent event) {
        if (bound(event.getEntity())) event.setCanceled(true);
    }

    private static boolean ready(ServerLevel level,BlockPos pos) {
        return level.isPositionEntityTicking(pos) && level.areEntitiesLoaded(ChunkPos.asLong(pos));
    }

    private static BeastEntity loaded(ServerLevel level, Round round) {
        if (round.primary==null) return null;
        var entity=level.getEntity(round.primary);
        return entity instanceof BeastEntity boss && boss.isAlive() && round(level,boss)==round ? boss : null;
    }

    private static BeastEntity spawn(ServerLevel level, Site site, Round round, BlockPos at) {
        if (!ready(level,at) || round.primary!=null || level.getDifficulty()==Difficulty.PEACEFUL) return null;
        var type=BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("yuanxian",site.id()));
        if (type==null || !(type.create(level) instanceof BeastEntity boss)) return null;
        Direction facing=switch (site.kind()) {
            case PEAK, SHORE -> Direction.WEST;
            case RIDGE -> Direction.SOUTH;
            default -> Direction.NORTH;
        };
        float yaw=site.turn().rotate(facing).toYRot();
        if (!stand(level,boss,at,yaw)) return null;
        boss.setPersistenceRequired();
        boss.setNoAi(true);
        boss.setInvulnerable(true);
        boss.residence(level.getGameTime());
        if (site.kind()==Landform.FEN) boss.setNoGravity(true);
        boss.getPersistentData().putString(TAG,site.id());
        round.primary=boss.getUUID();
        round.lastPosition=boss.blockPosition();
        if (!level.addFreshEntity(boss)) {
            round.primary=null;
            return null;
        }
        ArenaLedger.get(level).setDirty();
        return boss;
    }

    private static boolean stand(ServerLevel level, BeastEntity boss, BlockPos feet, float yaw) {
        // 检查实际碰撞。木甲板和半格廊台并非都在整数高度，留给重力完成最后半格落地。
        for (int dy=0;dy<=2;dy++) {
            boss.moveTo(feet.getX()+.5,feet.getY()+dy,feet.getZ()+.5,yaw,0);
            if (level.noCollision(boss,boss.getBoundingBox())) {
                boss.setYBodyRot(yaw);
                boss.setYHeadRot(yaw);
                boss.setDeltaMovement(Vec3.ZERO);
                return true;
            }
        }
        return false;
    }

    private static void use(PlayerInteractEvent.RightClickBlock event) {
        if (event.isCanceled() || event.getHand()!=InteractionHand.MAIN_HAND
                || !(event.getEntity() instanceof ServerPlayer player) || !playing(player)
                || !player.canInteractWithBlock(event.getPos(),1)) return;
        var level=player.serverLevel();
        var layout=layout(level);
        if (layout==null) return;
        for (Site site:layout.sites()) {
            if (!site.trigger().isInside(event.getPos()) || level.getBlockState(event.getPos()).isAir()) continue;
            if (site.kind()==Landform.MOON_POOL && !ArenaScene.screen(level,layout,site,event.getPos())) continue;
            if (site.kind()==Landform.RIFT && !site.block(-7,1,-20).closerThan(event.getPos(),3)
                    && !site.block(6,1,-20).closerThan(event.getPos(),3)) continue;
            event.setCancellationResult(InteractionResult.SUCCESS);
            event.setCanceled(true);
            invite(level,layout,site,player);
            return;
        }
    }

    private static void visit(PlayerInteractEvent.EntityInteract event) {
        if (event.isCanceled() || event.getHand()!=InteractionHand.MAIN_HAND
                || !(event.getEntity() instanceof ServerPlayer p) || !playing(p)
                || !(event.getTarget() instanceof HumanBossEntity boss) || !bound(boss)
                || !p.canInteractWithEntity(boss,1)) return;
        var level=p.serverLevel();
        var r=round(level,boss);
        if (r==null || r.phase!=Phase.IDLE) return;
        var site=site(level,r.key);
        if (site==null) return;
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
        if (site.kind()!=Landform.SALT) {
            tell(p,site.kind()==Landform.RIDGE ? "想过两招，就到钟亭敲钟。" : "船头有一柄剑，拔出来，我陪你练。");
            return;
        }
        int price=rules(level).medicinePrice();
        if (!p.isShiftKeyDown()) {
            tell(p,"潜行右击可用 "+price+" 枚下品灵石换一枚养元丹。想试药，请到檐下药桌。");
            return;
        }
        var problem=LandmarkInteraction.deliver(p,new ItemStack(ModItems.PILL_YANGYUAN.get()),price,ItemStack.EMPTY);
        tell(p,problem==LandmarkProblem.NONE ? "已换得养元丹。" : problem.message);
    }

    private static void invite(ServerLevel level,ArenaLayout layout,Site site,ServerPlayer player) {
        var ledger=ArenaLedger.get(level);
        var r=ledger.round(site);
        var rule=rules(level);
        if (level.getDifficulty()==Difficulty.PEACEFUL) {
            tell(player,"和平难度下无法发起挑战。");
            return;
        }
        if (site.form().requiresHuashen() && !CultivationService.getProfile(player).realmId().toString().equals(SkyBattleRules.get().realm())) {
            tell(player,switch (site.kind()) {
                case LAKE -> "冰下传来一声长吟。踏入化神后才能唤醒烛九阴。";
                case MOON_POOL -> "踏入化神后才能唤醒九尾妖狐。";
                default -> "踏入化神后才能接下峰外的邀战。";
            });
            return;
        }
        if (site.form().sky() && !com.example.yuanxian.combat.runtime.AirMovement.learnedSky(player)) {
            tell(player,"邀战前需先学会《御空诀》。");
            return;
        }
        if (r.phase==Phase.RESTORE) {
            tell(player,"场地正在复原，稍后可再次邀战。");
            return;
        }
        if (r.active()) {
            if (r.players.contains(player.getUUID())) tell(player,"你已在本场挑战中。");
            else if (r.players.size()>=rule.joinLimit()) tell(player,"本场挑战人数已满。");
            else {
                r.players.add(player.getUUID());
                ledger.setDirty();
                tell(player,"已加入"+site.form().title()+"的挑战。");
            }
            return;
        }
        var boss=loaded(level,r);
        // 照壁距湖心超过百格。先登记邀战，等玩家走上浅水、湖心区块自然载入后再召出妖狐。
        if (site.kind()!=Landform.MOON_POOL) {
            if (boss==null) boss=spawn(level,site,r,site.home());
            if (boss==null || !ready(level,site.start())) {
                tell(player,"场地尚未就绪，请等周围区块载入。");
                return;
            }
        }
        if (site.kind()==Landform.LAKE && !CultivationService.spendSpiritualPower(player,rule.wakeCost())) {
            tell(player,"唤醒烛九阴需要 "+rule.wakeCost()+" 点灵力。");
            return;
        }
        r.players.add(player.getUUID());
        r.lastPresent=r.since=level.getGameTime();
        r.phase=Phase.INTRO;
        r.previousCue=-1;
        ledger.setDirty();
        switch (site.kind()) {
            case RIDGE -> {
                level.playSound(null,site.trigger().getCenter(),SoundEvents.BELL_BLOCK,SoundSource.BLOCKS,3,.66f);
                tell(player,"韩伏山应战，切磋点到为止。");
            }
            case SALT -> {
                r.declined=player.isShiftKeyDown();
                if (!r.declined) {
                    r.dose=player.getUUID();
                    ((HumanBossEntity)boss).shareDose();
                    tell(player,"你和温见素各留一枚归元丹。气血降到一半时，你会自动服下。");
                } else tell(player,"两枚归元丹都留给了温见素。首胜时可多得一份炼丹心得。");
            }
            case SHORE -> {
                level.playSound(null,site.trigger().getCenter(),SoundEvents.TRIDENT_RETURN,SoundSource.PLAYERS,1,.9f);
                tell(player,"陆停舟收起鱼竿，向你递了一剑。");
            }
            case PEAK -> tell(player,"踏上升起的石阶，走到双阙前迎战晏登真。");
            case LAKE -> tell(player,"铜盘上的八盏灯正在逐一亮起。");
            case MOON_POOL -> {
                ArenaScene.apply(level,layout,site,r,p -> true);
                level.playSound(null,site.trigger().getCenter(),SoundEvents.AMETHYST_BLOCK_CHIME,SoundSource.BLOCKS,2,.8f);
                tell(player,"照壁上的九尾狐亮了起来，走向湖心迎战。");
            }
            case RIFT -> {
                level.playSound(null,site.home(),SoundEvents.CHAIN_BREAK,SoundSource.BLOCKS,3,.55f);
                tell(player,"朱棺落地，裴守灯开始摇铃。");
            }
            case FEN -> tell(player,"金翎消失，林梢传来一声长鸣。");
        }
    }

    private static void tick(ServerTickEvent.Post event) {
        var level=event.getServer().overworld();
        var layout=layout(level);
        if (layout==null || layout.sites().isEmpty()) return;
        var rule=rules(level);
        long now=level.getGameTime();
        var ledger=ArenaLedger.get(level);
        for (var site:layout.sites()) {
            var r=ledger.round(site);
            if (r.phase==Phase.INTRO) {
                introduce(level,layout,site,r,rule,now);
                continue;
            }
            if (now%rule.visitPeriod()!=0) continue;
            if (r.phase==Phase.RESTORE) {
                ArenaScene.restore(level,layout,site,r);
                if (r.restored() && now-r.since>=rule.retryTicks()) {
                    r.phase=Phase.IDLE;
                    ledger.setDirty();
                }
                continue;
            }
            if (r.phase==Phase.IDLE) rest(level,site,r,rule,now);
            else fight(level,site,r,rule,now);
        }
    }

    private static void rest(ServerLevel level,Site site,Round r,ArenaRules.Encounter rule,long now) {
        boolean present=false;
        int radius=reach(site,rule);
        for (var player:level.players()) {
            if (!player.isAlive() || player.isSpectator() || !site.near(player.blockPosition(),radius)) continue;
            present=true;
            if (!site.trigger().getCenter().closerThan(player.blockPosition(),14)) continue;
            if (now>=r.hints.getOrDefault(player.getUUID(),0L)) {
                tell(player,player.isCreative() ? "切换到生存或冒险模式即可邀战。" : site.form().hint());
                r.hints.put(player.getUUID(),now+rule.hintInterval());
            }
        }
        if (!present) {
            r.hints.clear();
            return;
        }
        var boss=loaded(level,r);
        if (boss==null && r.primary!=null && missing(level,r,now,rule.resetTicks())) {
            r.primary=null;
            ArenaLedger.get(level).setDirty();
        }
        if (boss==null && level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DOMOBSPAWNING)
                && (site.form().human() || site.form().sky() || site.kind()==Landform.RIFT))
            boss=spawn(level,site,r,site.home());
        if (boss==null) return;
        r.missingSince=-1;
        if (!boss.resident()) boss.residence(now);
        if (site.kind()==Landform.LAKE) ArenaScene.sleeping(level,site);
        if (site.kind()==Landform.RIDGE) {
            int age=(int)(now%rule.practicePeriod());
            boss.residence(now-age);
            if (age==10 || age==20 || age==30)
                level.playSound(null,boss.blockPosition(),SoundEvents.PLAYER_ATTACK_STRONG,SoundSource.HOSTILE,1.4f,.7f+age*.01f);
            var dragon=ArenaLedger.get(level).find("zhu_jiuyin");
            if (age==50 && (dragon==null || dragon.victories.isEmpty()) && level.getRandom().nextDouble()<rule.echoChance())
                level.playSound(null,site.block(0,0,18),SoundEvents.AMBIENT_CAVE.value(),SoundSource.AMBIENT,2,.52f);
        }
    }

    private static boolean missing(ServerLevel level,Round round,long now,int grace) {
        if (round.lastPosition==null || !ready(level,round.lastPosition)) {
            round.missingSince=-1;
            return false;
        }
        if (round.missingSince<0) round.missingSince=now;
        return now-round.missingSince>=grace;
    }

    private static void introduce(ServerLevel level,ArenaLayout layout,Site site,Round r,ArenaRules.Encounter rule,long now) {
        long age=now-r.since;
        var boss=loaded(level,r);
        if (site.kind()==Landform.MOON_POOL && r.primary==null) {
            var players=nearby(level,site,r);
            if (age>=rule.stepTimeout() || players.isEmpty() && now-r.lastPresent>=rule.resetTicks()) {
                players.forEach(p -> tell(p,"照壁的光消散了，可回到青丘祠重新邀战。"));
                ArenaCombat.end(level,site,r,false);
                return;
            }
            if (players.isEmpty()) return;
            r.lastPresent=now;
            if (!ready(level,site.start()) || players.stream().noneMatch(p ->
                    site.start().closerThan(p.blockPosition(),site.form().lakeRadius()))) return;
            boss=spawn(level,site,r,site.start());
            if (boss==null) {
                players.forEach(p -> tell(p,"湖心无法落脚，清出空地后再邀战。"));
                ArenaCombat.end(level,site,r,false);
                return;
            }
        }
        if (boss==null) {
            if (age>rule.stepTimeout() || missing(level,r,now,rule.resetTicks())) ArenaCombat.end(level,site,r,false);
            return;
        }
        int duration=rule.dismountTicks();
        if (site.kind()==Landform.PEAK) {
            int n=(int)Math.min(10,age/rule.stairInterval());
            if (r.previousCue!=n) {
                ArenaScene.step(level,layout,site,r,n);
                r.previousCue=n;
            }
            if (age>rule.stepTimeout()) {
                ArenaCombat.end(level,site,r,false);
                return;
            }
            if (n<10 || nearby(level,site,r).stream().noneMatch(p -> site.home().closerThan(p.blockPosition(),7))) return;
            duration=0;
        } else if (site.kind()==Landform.LAKE) {
            int n=(int)Math.min(7,age/rule.lightingInterval());
            if (r.previousCue<n) {
                ArenaScene.light(level,layout,site,r,n);
                r.previousCue=n;
            }
            long lift=age-8L*rule.lightingInterval();
            if (lift<0) return;
            boss.residence(-1);
            if (lift==0 || r.previousCue==7) {
                ArenaScene.rise(level,layout,site,r,boss,0);
                r.previousCue=8;
            }
            if (lift<rule.wakeTicks()) {
                ArenaScene.rise(level,layout,site,r,boss,(lift+1.)/rule.wakeTicks());
                return;
            }
        } else if (r.previousCue<0) {
            r.previousCue=0;
            if (site.kind()==Landform.RIFT || site.kind()==Landform.FEN || site.kind()==Landform.SHORE
                    || site.kind()==Landform.SALT && r.dose!=null)
                ArenaScene.apply(level,layout,site,r,p -> true);
            if (site.form().human()) {
                boss.residence(-1);
                boss.setNoAi(false);
                boss.getNavigation().moveTo(site.start().getX()+.5,site.start().getY(),site.start().getZ()+.5,1.12);
            }
        }
        if (age<duration) {
            if (site.kind()==Landform.FEN) {
                double t=(double)age/duration;
                double y=site.home().getY()+(site.start().getY()-site.home().getY())*t*t*(3-2*t);
                boss.setPos(site.home().getX()+.5,y,site.home().getZ()+.5);
            }
            return;
        }
        var players=nearby(level,site,r);
        if (players.isEmpty() || !ready(level,site.start())) {
            ArenaCombat.end(level,site,r,false);
            return;
        }
        boss.getNavigation().stop();
        var target=players.getFirst();
        if (site.kind()==Landform.PEAK || site.kind()==Landform.MOON_POOL)
            target=players.stream().min(Comparator.comparingDouble(p -> p.distanceToSqr(site.home().getCenter()))).orElseThrow();
        float yaw=(float)Math.toDegrees(Math.atan2(site.start().getX()+.5-target.getX(),target.getZ()-site.start().getZ()-.5));
        if (!stand(level,boss,site.start(),yaw)) {
            ArenaCombat.end(level,site,r,false);
            tell(target,"交手位置被挡住了。");
            return;
        }
        r.phase=Phase.FIGHT;
        r.lastPresent=r.since=now;
        r.lastPosition=boss.blockPosition();
        boss.residence(-1);
        if (site.kind()==Landform.FEN) boss.setNoGravity(false);
        boss.setInvulnerable(false);
        boss.setNoAi(false);
        boss.setTarget(target);
        if (site.kind()==Landform.PEAK && boss instanceof FinalBossEntity sky) {
            ArenaScene.apply(level, layout, site, r, at -> true);
            ArenaScene.launch(level,site,sky,players);
        }
        if (boss instanceof PeiShoudengEntity pei && !pei.begin()) {
            tell(target,"朱棺旁的空地被挡住了。清出位置后再放棺。");
            ArenaCombat.end(level,site,r,false);
            return;
        }
        ArenaLedger.get(level).setDirty();
    }

    private static void rescue(ServerLevel level,Site site,BeastEntity actor,BlockPos at) {
        if (!actor.isAlive() || actor.getY()>=site.center().getY()-3 || !ready(level,at)) return;
        if (actor instanceof PeiShoudengEntity master && master.spirit()) return;
        actor.stopForScript();
        actor.fallDistance=0;
        stand(level,actor,at,actor.getYRot());
    }

    private static void fight(ServerLevel level,Site site,Round r,ArenaRules.Encounter rule,long now) {
        var players=nearby(level,site,r);
        if (players.isEmpty()) {
            if (now-r.lastPresent>=rule.resetTicks()) ArenaCombat.end(level,site,r,false);
            return;
        }
        r.lastPresent=now;
        var boss=loaded(level,r);
        if (boss==null) {
            if (missing(level,r,now,rule.resetTicks())) ArenaCombat.end(level,site,r,false);
            return;
        }
        r.missingSince=-1;
        if (site.kind()==Landform.RIFT) {
            rescue(level,site,boss,site.start());
            if (r.corpse!=null && level.getEntity(r.corpse) instanceof BeastEntity king)
                rescue(level,site,king,site.home());
        }
        if (!site.near(boss.blockPosition(),reach(site,rule))) {
            ArenaCombat.end(level,site,r,false);
            return;
        }
        if (!boss.blockPosition().equals(r.lastPosition)) {
            r.lastPosition=boss.blockPosition();
            ArenaLedger.get(level).setDirty();
        }
        if (r.dose!=null) for (var player:players) {
            if (player.getUUID().equals(r.dose) && player.getHealth()<=player.getMaxHealth()*.5f) {
                r.dose=null;
                player.heal(player.getMaxHealth()*HumanBossRules.get().pill().restore());
                tell(player,"你服下了归元丹。");
                ArenaLedger.get(level).setDirty();
            }
        }
        if (!players.contains(boss.getTarget()) && !boss.isNoAi())
            boss.setTarget(players.stream().min(Comparator.comparingDouble(p -> p.distanceToSqr(boss))).orElseThrow());
    }
}
