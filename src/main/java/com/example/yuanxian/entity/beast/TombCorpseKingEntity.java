package com.example.yuanxian.entity.beast;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.boss.BossBarPresentation;
import com.example.yuanxian.entity.undead.UndeadRules;
import com.example.yuanxian.wilderness.dungeon.DungeonRuntime;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AnimationState;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/** 镇棺殿的墓主。近战由妖兽时钟驱动，冲锋的移动、撞停及伤害仍归地宫结算。 */
public final class TombCorpseKingEntity extends BeastEntity {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(YuanxianMod.MOD_ID, "tomb_corpse_king");
    private static final EntityDataAccessor<String> CHARGE_CLIP =
            SynchedEntityData.defineId(TombCorpseKingEntity.class, EntityDataSerializers.STRING);

    public enum Charge {
        NONE(""), BRACE("brace"), RUSH("rush"), CRASH("crash");

        private final String clip;

        Charge(String clip) {
            this.clip = clip;
        }
    }

    private final ServerBossEvent healthBar;
    private final AnimationState pose = new AnimationState();
    private Map<String, AnimationState> presentation = Map.of();
    private int previousHurtTime;

    public TombCorpseKingEntity(EntityType<? extends TombCorpseKingEntity> type, Level level) {
        super(type, level);
        xpReward = UndeadRules.get().ticks("experience");
        healthBar = new ServerBossEvent(getDisplayName(), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS);
    }

    @Override protected ResourceLocation beastId() { return ID; }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(CHARGE_CLIP, "");
    }

    @Override protected boolean isVictim(LivingEntity candidate, @Nullable LivingEntity target) {
        return super.isVictim(candidate, target) && hasLineOfSight(candidate);
    }

    /** 只让本场战斗的玩家看到血条，避免在头顶的另一层墓室也显示。 */
    public void encounter(Charge phase, List<ServerPlayer> players) {
        // 地宫在冲锋时暂停普通 AI，脱战时还会把首领移回守位。两者都要中止未完成的攻击。
        if (isMoveRunning() && (phase != Charge.NONE || players.isEmpty()))
            cancelCurrentMove(definition().chase().cancelledCooldownTicks());
        entityData.set(CHARGE_CLIP, phase.clip);
        if (players.isEmpty()) {
            healthBar.removeAllPlayers();
            return;
        }
        healthBar.setProgress(getHealth() / getMaxHealth());
        Component realm = wildernessBirth().map(birth -> {
            String key = ResourceLocation.parse(birth.realm().realmId()).getPath();
            return Component.translatable("world_sim.stage." + key + "." + (birth.realm().stage() + 1));
        }).orElseGet(Component::empty);
        Component status = phase == Charge.NONE
                ? shownMove().map(move -> Component.translatable("move.yuanxian." + move.id().getPath())).orElseGet(Component::empty)
                : Component.translatable(getType().getDescriptionId() + "." + phase.clip);
        healthBar.setName(Component.translatable(BossBarPresentation.TOMB_KEY, getDisplayName(), realm, status));
        for (var watcher : List.copyOf(healthBar.getPlayers())) {
            if (!players.contains(watcher)) healthBar.removePlayer(watcher);
        }
        for (var player : players) healthBar.addPlayer(player);
    }

    @Override public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        healthBar.removePlayer(player);
    }

    @Override public void remove(RemovalReason reason) {
        healthBar.removeAllPlayers();
        super.remove(reason);
    }

    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        // 地宫不保存冲锋预警，重载后也不延续其临时 AI 锁。
        if (DungeonRuntime.tagged(this)) setNoAi(false);
    }

    @Override public void tick() {
        super.tick();
        if (!level().isClientSide()) {
            if (!isAlive()) healthBar.removeAllPlayers();
            return;
        }
        String clip = entityData.get(CHARGE_CLIP);
        if (isDeadOrDying()) clip = "death";
        else if (clip.isEmpty() && hurtTime > 0 && !isMoveShown() && !isStaggerShown()) clip = "hurt";
        if (clip.isEmpty()) {
            if (!presentation.isEmpty()) {
                pose.stop();
                presentation = Map.of();
            }
        } else if (!presentation.containsKey(clip) || clip.equals("hurt") && hurtTime > previousHurtTime) {
            pose.start((int) clipTime(0) - deathTime);
            presentation = Map.of(clip, pose);
        }
        previousHurtTime = hurtTime;
    }

    /** 这些动作都从完整持钺姿势出发，不能再叠加待机或行走的肩臂角度。 */
    public boolean isPresentationShown() {
        return !presentation.isEmpty() || isMoveShown() || isStaggerShown();
    }

    @Override public Map<String, AnimationState> clipAnimationStates() {
        return presentation.isEmpty() ? super.clipAnimationStates() : presentation;
    }

    // 钺刃劈出时会越过躯干数格。仅扩大渲染可见范围，仍按躯干判定受击。
    @Override public AABB getBoundingBoxForCulling() {
        return super.getBoundingBoxForCulling().inflate(3, 1.5, 3);
    }

    @Override protected SoundEvent getAmbientSound() { return SoundEvents.ZOMBIE_AMBIENT; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.ZOMBIE_HURT; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.ZOMBIE_DEATH; }

    @Override protected void playWindupSound(BeastMoveDefinition move) {
        var sounds = UndeadRules.get();
        playSound(SoundEvents.ZOMBIE_AMBIENT, (float) sounds.number("windup_volume"), (float) sounds.number("windup_pitch"));
    }
}
