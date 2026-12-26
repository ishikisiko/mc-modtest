package com.example.yuanxian.entity.beast;

import com.example.yuanxian.boss.BossBarPresentation;
import com.example.yuanxian.combat.runtime.CombatActors;
import com.example.yuanxian.entity.beast.HumanBossRules.Art;
import com.example.yuanxian.entity.beast.HumanBossRules.Kind;
import com.example.yuanxian.item.TestUnitRuntime;
import com.example.yuanxian.stats.RealmKey;
import com.example.yuanxian.stats.runtime.StatsRuntime;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.registries.BuiltInRegistries;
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
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AnimationState;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 独立人形首领沿用妖兽招式时钟，不占用命簿人物身份。 */
public final class HumanBossEntity extends BeastEntity {
    private static final EntityDataAccessor<CompoundTag> MARKS =
            SynchedEntityData.defineId(HumanBossEntity.class, EntityDataSerializers.COMPOUND_TAG);
    private static final EntityDataAccessor<Integer> STOPPED =
            SynchedEntityData.defineId(HumanBossEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> USED =
            SynchedEntityData.defineId(HumanBossEntity.class, EntityDataSerializers.INT);
    private static final String USED_TAG = "HumanBossDosesUsed";

    private final HumanBossRules.Fighter fighter;
    private final ServerBossEvent healthBar;
    private final Set<ServerPlayer> watchers = new HashSet<>();
    private final AnimationState hurtPose = new AnimationState();
    private final AnimationState deathPose = new AnimationState();
    private final Map<String, AnimationState> clips;
    private HumanBossMotion motion;
    private HumanBossAttack action;
    private int lastHurt;

    public static Map<String, DeferredHolder<EntityType<?>, EntityType<HumanBossEntity>>> register(
            DeferredRegister<EntityType<?>> registry) {
        var body = HumanBossRules.get().body();
        Map<String, DeferredHolder<EntityType<?>, EntityType<HumanBossEntity>>> types = new LinkedHashMap<>();
        for (String name : HumanBossRules.get().fighters().keySet()) {
            types.put(name, registry.register(name, id -> EntityType.Builder.of(HumanBossEntity::new, MobCategory.MONSTER)
                    .sized(body.width(), body.height()).eyeHeight(body.eyeHeight())
                    .clientTrackingRange(body.tracking()).updateInterval(1).build(id.toString())));
        }
        return Collections.unmodifiableMap(types);
    }

    private HumanBossEntity(EntityType<? extends HumanBossEntity> type, Level level) {
        super(type, level);
        fighter = HumanBossRules.get().fighter(beastId());
        var states = new LinkedHashMap<>(super.clipAnimationStates());
        states.put("hurt", hurtPose);
        states.put("death", deathPose);
        clips = Map.copyOf(states);
        healthBar = new ServerBossEvent(getDisplayName(), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS);
        if (!level.isClientSide()) {
            StatsRuntime.applyVanillaRealm(this, fighter.realm(), fighter.stage());
            setHealth(getMaxHealth());
            updateTitle();
        }
        setPersistenceRequired();
        xpReward = 0;
    }

    @Override protected ResourceLocation beastId() { return EntityType.getKey(getType()); }
    public Art art(BeastMoveDefinition move) { return fighter.art(move); }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(MARKS, new CompoundTag());
        builder.define(STOPPED, 0);
        builder.define(USED, 0);
    }

    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (MARKS.equals(key) && level().isClientSide()) motion = HumanBossMotion.decode(entityData.get(MARKS));
    }

    void mark(HumanBossMotion next) {
        motion = next;
        entityData.set(MARKS, next.encode());
    }

    public HumanBossMotion motion() {
        return motion == null ? HumanBossMotion.lock(position(), getYRot()) : motion;
    }

    void stopLanes(int mask) { entityData.set(STOPPED, entityData.get(STOPPED) | mask); }
    public boolean stopped(int lane) { return (entityData.get(STOPPED) & (1 << lane)) != 0; }
    public int dosesUsed() { return entityData.get(USED); }

    /** 试药时让出第一枚，保留原本的第二次服药时机。 */
    public void shareDose() { entityData.set(USED, 1); }

    private boolean canTakePill() {
        return HumanBossRules.get().pill().available(dosesUsed(), getHealth(), getMaxHealth());
    }

    boolean takePill() {
        if (!canTakePill()) return false;
        entityData.set(USED, dosesUsed() + 1);
        return true;
    }

    @Override protected boolean wildOpponent(LivingEntity candidate) {
        return (candidate instanceof Player || Boolean.TRUE.equals(TestUnitRuntime.relation(this, candidate)))
                && !candidate.isInvulnerable() && CombatActors.mayHarm(this, candidate);
    }

    @Override public boolean canAttack(LivingEntity target) {
        return wildOpponent(target) && super.canAttack(target);
    }

    @Override protected boolean canLaunchMove() { return onGround() || isInWater(); }

    @Override protected boolean preparedInAir(BeastMoveDefinition move) {
        return art(move).kind() == Kind.STAR_SWORDS || art(move).kind() == Kind.JADE_MIST;
    }

    @Override protected boolean maneuverAllowed(BeastManeuver v, LivingEntity target) {
        if (canTakePill()) return false;
        if (v.kind() == BeastManeuver.Kind.UPPERCUT) {
            Vec3 forward = com.example.yuanxian.entity.tactics.Footwork.direction(position(), target.position());
            var upper = fighter.arts().values().stream().filter(a -> a.kind() == Kind.SKY_PUNCH).findFirst().orElseThrow();
            var end = position().add(forward.scale(upper.steps().getFirst().distance()));
            return new com.example.yuanxian.entity.tactics.CombatRoute(this)
                    .arc(end, v.ticks(), v.height(), com.example.yuanxian.entity.tactics.Footwork.Medium.AIR)
                    .lands(com.example.yuanxian.entity.tactics.Footwork.Medium.GROUND);
        }
        return true;
    }

    @Override protected boolean moveEligible(BeastMoveDefinition move, LivingEntity target) {
        return switch (art(move).kind()) {
            case RESTORE_PILL -> canTakePill();
            case SKY_PUNCH -> target.getY() - getY() >= HumanBossRules.get().uppercut().highTarget()
                    || distanceToSqr(target) <= Mth.square(HumanBossRules.get().uppercut().liftReach()
                    + move.hit().halfWidth() + target.getBbWidth() / 2);
            default -> true;
        };
    }

    @Override protected boolean prefersMove(BeastMoveDefinition move, LivingEntity target) {
        var kind = art(move).kind();
        if (canTakePill()) return kind == Kind.RESTORE_PILL;
        if (kind == Kind.RETURNING_WIND && tactics().trail().circling() != 0) return true;
        if ((kind == Kind.STAR_SWORDS || kind == Kind.JADE_MIST) && move.maneuver() != null
                && move.maneuver().accepts(target.getY() - getY()) && tactics().ready(move.maneuver())) return true;
        return kind == Kind.RESTORE_PILL || kind == Kind.SKY_PUNCH
                && target.getY() - getY() >= HumanBossRules.get().uppercut().highTarget();
    }

    @Override protected boolean chase(LivingEntity target) {
        Vec3 delta = position().subtract(target.position()).multiply(1, 0, 1);
        if (delta.lengthSqr() > Mth.square(fighter.spacing() + fighter.sidestep())
                || !hasLineOfSight(target)) return super.chase(target);
        // During the gap between arts, circle at the fighter's own preferred distance.
        Vec3 outward = delta.normalize();
        double side = runningMoveSequence() % 2 == 0 ? fighter.sidestep() : -fighter.sidestep();
        Vec3 next = target.position().add(outward.scale(fighter.spacing()))
                .add(-outward.z * side, 0, outward.x * side);
        return getNavigation().moveTo(next.x, next.y, next.z, definition().chase().speedModifier())
                || super.chase(target);
    }

    @Override protected @Nullable LivingEntity moveTarget(@Nullable LivingEntity current) {
        return action == null ? current : action.opponent();
    }

    @Override protected void playWindupSound(BeastMoveDefinition move) {
        var art = art(move);
        action = new HumanBossAttack(this, move, art);
        mark(HumanBossMotion.lock(position(), getYRot()));
        entityData.set(STOPPED, 0);
        updateTitle();
    }

    void playBeat(Art art, int tick) {
        String cue = art.cues().get(tick);
        if (cue == null || art.kind() == Kind.FIRE_LOTUS && stopped(0)) return;
        var sound = HumanBossRules.get().sounds().get(cue);
        var event = BuiltInRegistries.SOUND_EVENT.get(ResourceLocation.parse(sound.event()));
        if (event != null) playSound(event, sound.volume(), sound.pitch());
    }

    @Override protected void onMoveTick(BeastMoveDefinition move, int tick) {
        action.tick(tick);
    }

    @Override protected void strike(BeastMoveDefinition move, @Nullable LivingEntity target) {
        action.strike(runningMoveTick(), target);
    }

    @Override protected void onMoveFinished(BeastMoveDefinition move) {
        showMotion(com.example.yuanxian.entity.tactics.MotionCue.NONE, 0, 0);
        if (art(move).kind() == Kind.LINGERING_CUT && runningMoveTick() >= art(move).beat(3))
            redirectMove(lockedMoveYaw() + HumanBossRules.get().sweep().returnYaw());
        action = null;
    }

    @Override public Map<String, AnimationState> clipAnimationStates() { return clips; }
    public boolean isPresentationShown() { return isDeadOrDying() || hurtPose.isStarted(); }

    @Override protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.PLAYER_HURT; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.PLAYER_DEATH; }

    @Override public AABB getBoundingBoxForCulling() {
        var move = shownMove();
        if (move.isEmpty()) return super.getBoundingBoxForCulling().inflate(1);
        return super.getBoundingBoxForCulling().inflate(move.get().hit().far() + 3);
    }

    @Override public void tick() {
        super.tick();
        if (level().isClientSide()) {
            int clock = (int) clipTime(0);
            if (isDeadOrDying()) deathPose.startIfStopped(clock - deathTime);
            if (hurtTime > 0 && !isMoveShown() && !isStaggerShown() && !isDeadOrDying()) {
                if (!hurtPose.isStarted() || hurtTime > lastHurt) hurtPose.start(clock);
            } else hurtPose.stop();
            lastHurt = hurtTime;
        } else if (isAlive()) {
            healthBar.setProgress(Mth.clamp(getHealth() / getMaxHealth(), 0, 1));
            if (tickCount % HumanBossRules.get().body().checkTicks() == 0) {
                updateTitle();
                watchers.forEach(this::updateObserver);
            }
        } else healthBar.removeAllPlayers();
    }

    private void updateTitle() {
        var assigned = StatsRuntime.assignedRealm(this).orElseGet(() -> new RealmKey(fighter.realm(), fighter.stage()));
        String realm = ResourceLocation.parse(assigned.realmId()).getPath();
        var level = Component.translatable("world_sim.stage." + realm + "." + (assigned.stage() + 1));
        var status = shownMove().map(move -> Component.translatable("move.yuanxian." + move.id().getPath()))
                .orElseGet(() -> Component.translatable(getType().getDescriptionId() + ".role"));
        healthBar.setName(Component.translatable(BossBarPresentation.HUMAN_KEY, getDisplayName(), level, status));
    }

    private void updateObserver(ServerPlayer player) {
        if (isAlive() && player.isAlive() && player.level() == level()
                && com.example.yuanxian.wilderness.arena.ArenaRuntime.opponent(this,player)
                && player.distanceToSqr(this) <= Mth.square(HumanBossRules.get().body().observers()))
            healthBar.addPlayer(player);
        else healthBar.removePlayer(player);
    }

    @Override public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        watchers.add(player);
        updateObserver(player);
    }

    @Override public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        watchers.remove(player);
        healthBar.removePlayer(player);
    }

    @Override public void remove(RemovalReason reason) {
        if (healthBar != null) healthBar.removeAllPlayers();
        super.remove(reason);
    }

    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt(USED_TAG, dosesUsed());
    }

    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(USED, Mth.clamp(tag.getInt(USED_TAG), 0, HumanBossRules.get().pill().thresholds().size()));
        if (!level().isClientSide()) {
            cancelCurrentMove(definition().chase().cancelledCooldownTicks());
            if (StatsRuntime.assignedRealm(this).isEmpty())
                StatsRuntime.applyVanillaRealm(this, fighter.realm(), fighter.stage());
            updateTitle();
        }
    }
}
