package com.example.yuanxian.wilderness.arena;

import com.example.yuanxian.combat.runtime.AirMovement;
import com.example.yuanxian.combat.runtime.CombatCaster;
import com.example.yuanxian.entity.beast.BeastEntity;
import com.example.yuanxian.entity.beast.BeastGeometry;
import com.example.yuanxian.entity.beast.FinalBossEntity;
import com.example.yuanxian.wilderness.arena.ArenaLayout.Site;
import com.example.yuanxian.wilderness.arena.ArenaLedger.Round;
import com.example.yuanxian.wilderness.arena.ArenaRules.Landform;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;

/** 所有变化都有施工时的前后态，只归还本场确实替换过、之后没有被玩家改动的方块。 */
final class ArenaScene {
    private ArenaScene() {}

    /** 只认原位的照壁或已点亮的浮雕，玩家在缺口补的方块不能触发邀战。 */
    static boolean screen(ServerLevel level, ArenaLayout layout, Site site, BlockPos pos) {
        var slice=layout.slice(new net.minecraft.world.level.ChunkPos(pos));
        if (slice==null) return false;
        var work=slice.at[ArenaLayout.Slice.index(pos.getX(),pos.getZ())];
        if (work==null || work.site()!=site) return false;
        var state=level.getBlockState(pos);
        int y=pos.getY()-site.center().getY();
        int[] runs=work.column().runs();
        for (int i=0;i<runs.length;i+=3) {
            if (runs[i]<=y && y<runs[i+1] && state==layout.palette.state(level.registryAccess(),site,runs[i+2]))
                return true;
        }
        return site.form().changes().stream().anyMatch(change -> site.block(change.at()).equals(pos)
                && state==layout.palette.state(level.registryAccess(),site,change.active()));
    }

    static void apply(ServerLevel level, ArenaLayout layout, Site site, Round round, Predicate<BlockPos> selected) {
        var changes=site.form().changes();
        for (int i=0; i<changes.size(); i++) {
            var change=changes.get(i);
            if (round.placed.get(i) || !selected.test(change.at())) continue;
            var at=site.block(change.at());
            if (!level.hasChunkAt(at)) continue;
            var before=layout.palette.state(level.registryAccess(),site,change.rest());
            var after=layout.palette.state(level.registryAccess(),site,change.active());
            if (level.getBlockState(at)==before && level.setBlock(at,after,Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE)) {
                round.placed.set(i);
                ArenaLedger.get(level).setDirty();
            }
        }
    }

    static void restore(ServerLevel level,ArenaLayout layout,Site site,Round round) {
        for (int i=round.placed.nextSetBit(0); i>=0; i=round.placed.nextSetBit(i+1)) {
            if (i >= site.form().changes().size()) {
                round.placed.clear(i);
                continue;
            }
            var change=site.form().changes().get(i);
            var at=site.block(change.at());
            if (!level.hasChunkAt(at)) continue;
            var active=layout.palette.state(level.registryAccess(),site,change.active());
            var rest=layout.palette.state(level.registryAccess(),site,change.rest());
            if (level.getBlockState(at)==active) {
                if (!rest.isAir() && !level.isUnobstructed(rest,at,net.minecraft.world.phys.shapes.CollisionContext.empty()))
                    continue;
                if (!level.setBlock(at,rest,Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE)) continue;
            }
            round.placed.clear(i);
            ArenaLedger.get(level).setDirty();
        }
    }

    static int lamp(BlockPos pos) {
        double angle=Math.atan2(pos.getZ()+19,pos.getX()+.5);
        return Math.floorMod((int)Math.floor(angle*4/Math.PI),8);
    }

    static void step(ServerLevel level, ArenaLayout layout, Site site, Round round, int n) {
        apply(level,layout,site,round,at -> at.getX()<=44+n);
        BlockPos pos=site.block(44+n,218+(int)Math.round(n*.7),150);
        level.playSound(null,pos,SoundEvents.STONE_PLACE,SoundSource.BLOCKS,1.3f,.65f+.04f*n);
        level.sendParticles(ParticleTypes.CLOUD,pos.getX()+.5,pos.getY()+1,pos.getZ()+.5,10,.45,.15,1.7,.04);
    }

    static void light(ServerLevel level, ArenaLayout layout, Site site, Round round, int n) {
        apply(level,layout,site,round,at -> at.getY()>=2 && lamp(at)<=n);
        BlockPos pos=site.block(0,3,-19);
        level.playSound(null,pos,SoundEvents.AMETHYST_BLOCK_CHIME,SoundSource.BLOCKS,1.8f,.48f+.12f*n);
    }

    /** 峰顶上方放不下登天坠。送到下方石阶，不借用创造飞行，也不补满玩家的余量。 */
    static void launch(ServerLevel level, Site site, FinalBossEntity boss, List<ServerPlayer> players) {
        var air = site.block(site.form().airEntry());
        int offset = 0;
        for (var player : players) {
            if (!site.home().closerThan(player.blockPosition(), 8)) continue;
            if (!AirMovement.learnedSky(player)) {
                ArenaRuntime.tell(player, "学会《御空诀》后才能随队进入峰下战圈。");
                continue;
            }
            if (!CombatCaster.active(player)) {
                ArenaRuntime.tell(player, "切换到修行战斗模式后，可御空追到双阙下方。");
                continue;
            }
            var landing = air.offset(new BlockPos(offset % 3 - 1, 0, offset / 3 - 1).rotate(site.turn()));
            offset++;
            Vec3 at = Vec3.atBottomCenterOf(landing);
            if (!level.hasChunkAt(landing) || !level.getBlockState(landing.below()).isFaceSturdy(
                    level, landing.below(), net.minecraft.core.Direction.UP)
                    || !level.noCollision(player, player.getBoundingBox().move(at.subtract(player.position())))) continue;
            move(player, at, boss.position());
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("hud.yuanxian.sky_boss.air"), true);
        }
    }

    static void returnToStairs(ServerLevel level, Site site, ServerPlayer player) {
        if (site.kind() != Landform.PEAK || !level.hasChunkAt(site.entrance())) return;
        for (int dy = 0; dy <= 2; dy++) {
            Vec3 at = Vec3.atBottomCenterOf(site.entrance().above(dy));
            if (!level.noCollision(player, player.getBoundingBox().move(at.subtract(player.position())))) continue;
            move(player, at, site.center().getCenter());
            return;
        }
    }

    private static void move(ServerPlayer player, Vec3 at, Vec3 toward) {
        float yaw = BeastGeometry.yawToward(toward.x-at.x, toward.z-at.z);
        player.fallDistance = 0;
        player.setDeltaMovement(Vec3.ZERO);
        player.connection.teleport(at.x, at.y, at.z, yaw, 5);
    }

    static void rise(ServerLevel level, ArenaLayout layout, Site site, Round round, BeastEntity boss, double fraction) {
        if (fraction==0) {
            apply(level,layout,site,round,p -> true);
            for (var player : ArenaRuntime.nearby(level,site,round))
                player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, ArenaRuntime.rules(level).wakeTicks(), 0, false, false));
            level.playSound(null,site.home(),SoundEvents.GLASS_BREAK,SoundSource.BLOCKS,6,.55f);
            level.playSound(null,site.home(),SoundEvents.ENDER_DRAGON_GROWL,SoundSource.HOSTILE,4,.76f);
        }
        double y=site.home().getY()+(site.start().getY()-site.home().getY())*fraction;
        boss.moveTo(site.start().getX()+.5,y,site.start().getZ()+.5,boss.getYRot(),0);
        if (level.getGameTime()%3==0) {
            var p=site.center();
            level.sendParticles(ParticleTypes.SNOWFLAKE,p.getX(),p.getY()+1,p.getZ(),65,6,1.3,4,.19);
        }
    }

    static void sleeping(ServerLevel level,Site site) {
        // 只改变裂谷里看见的灯光。时间、天气仍由主世界管理。
        long tick=level.getGameTime();
        boolean dark=level.isNight();
        for (int i=0;i<8;i++) {
            var p=site.block(i*3-10,-2,2+(int)Math.round(2*Math.sin(tick*.045+i*.68)));
            level.sendParticles(dark ? ParticleTypes.END_ROD : ParticleTypes.SOUL_FIRE_FLAME,
                    p.getX()+.5,p.getY(),p.getZ()+.5,dark?5:2,.1,.1,.1,.01);
        }
    }
}
