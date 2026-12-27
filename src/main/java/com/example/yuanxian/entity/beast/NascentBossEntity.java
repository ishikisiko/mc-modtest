package com.example.yuanxian.entity.beast;

import com.example.yuanxian.boss.BossBarPresentation;
import com.example.yuanxian.combat.runtime.CombatActors;
import com.example.yuanxian.combat.runtime.CombatImpact;
import com.example.yuanxian.combat.runtime.CombatTargetLock;
import com.example.yuanxian.stats.runtime.StatsRuntime;
import com.example.yuanxian.wilderness.arena.ArenaRuntime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AnimationState;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 本体和飞灯沿用所属实体的命中预算。 */
public abstract class NascentBossEntity extends MultipartBossEntity {
    protected static final NascentRules RULES = NascentRules.get();
    private static final EntityDataAccessor<CompoundTag> MARKS =
            SynchedEntityData.defineId(NascentBossEntity.class, EntityDataSerializers.COMPOUND_TAG);
    private static final EntityDataAccessor<Boolean> DOWN =
            SynchedEntityData.defineId(NascentBossEntity.class, EntityDataSerializers.BOOLEAN);
    private final Set<ServerPlayer> watchers = new HashSet<>();
    private final ServerBossEvent bar;
    private final AnimationState hurtPose = new AnimationState();
    private final AnimationState deathPose = new AnimationState();
    private final Map<String, AnimationState> clips;
    private List<Mark> marks = List.of();
    private int downTicks;
    private int previousHurt;

    /** 坐标在锁定与撤招时同步。飞行与收回由两端用同一时钟插值。 */
    public record Mark(Vec3 at, Vec3 end, int tick) {
        public Vec3 between(double t) { return at.lerp(end, Mth.clamp(t, 0, 1)); }

        private CompoundTag save() {
            var tag = new CompoundTag();
            tag.putDouble("x", at.x);
            tag.putDouble("y", at.y);
            tag.putDouble("z", at.z);
            tag.putDouble("u", end.x);
            tag.putDouble("v", end.y);
            tag.putDouble("w", end.z);
            tag.putInt("tick", tick);
            return tag;
        }

        private static Mark load(CompoundTag tag) {
            return new Mark(new Vec3(tag.getDouble("x"), tag.getDouble("y"), tag.getDouble("z")),
                    new Vec3(tag.getDouble("u"), tag.getDouble("v"), tag.getDouble("w")), tag.getInt("tick"));
        }
    }

    protected NascentBossEntity(EntityType<? extends NascentBossEntity> type, Level level,
                                EntityDimensions... targets) {
        super(type, level);
        var parts = new ArrayList<BossPart>();
        parts.add(new BossPart(this, getBbWidth(), getBbHeight(), -1));
        for (int i = 0; i < targets.length; i++)
            parts.add(new BossPart(this, targets[i].width(), targets[i].height(), i));
        installParts(parts);
        setPersistenceRequired();
        xpReward = 0;
        var animation = new LinkedHashMap<>(super.clipAnimationStates());
        animation.put("hurt", hurtPose);
        animation.put("death", deathPose);
        clips = Map.copyOf(animation);
        bar = new ServerBossEvent(getDisplayName(), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS);
        if (!level.isClientSide()) {
            StatsRuntime.applyRealm(this, RULES.realm(), RULES.fighter(this).stage());
            setHealth(getMaxHealth());
        }
    }

    @Override protected ResourceLocation beastId() { return EntityType.getKey(getType()); }
    @Override public Map<String, AnimationState> clipAnimationStates() { return clips; }
    @Override protected void registerGoals() {
        goalSelector.addGoal(2, new BeastAttackGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, ServerPlayer.class, 6, true, false, this::canAttack));
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(MARKS, new CompoundTag());
        builder.define(DOWN, false);
    }

    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (MARKS.equals(key) && level().isClientSide()) {
            var list = entityData.get(MARKS).getList("marks", 10);
            var points = new ArrayList<Mark>();
            for (int i = 0; i < list.size(); i++) points.add(Mark.load(list.getCompound(i)));
            marks = List.copyOf(points);
        }
    }

    public final List<Mark> marks() { return marks; }
    protected final void marks(List<Mark> next) {
        marks = List.copyOf(next);
        var list = new ListTag();
        for (var mark : next) list.add(mark.save());
        var tag = new CompoundTag();
        tag.put("marks", list);
        entityData.set(MARKS, tag);
    }

    public final boolean down() { return entityData.get(DOWN); }
    @Override protected boolean scriptMoving() { return down(); }
    protected final void collapse(int ticks) {
        stopForScript();
        downTicks = ticks;
        entityData.set(DOWN, true);
        setDeltaMovement(Vec3.ZERO);
    }

    @Override protected void onMoveFinished(BeastMoveDefinition move) {
        if (!marks.isEmpty()) marks(List.of());
        for (int i = 1; i < getParts().length; i++) getParts()[i].hide();
        setNoGravity(false);
        fallDistance = 0;
    }

    @Override boolean hurtAt(BossPart part, DamageSource source, float amount) {
        return hurt(source, amount);
    }

    /** 普通命中和部位命中都在这里结算一次。被闪避、吸收或取消的伤害不能打断招式。 */
    @Override public boolean hurt(DamageSource source, float amount) {
        float before = getHealth();
        boolean hurt = super.hurt(source, amount);
        if (hurt && !level().isClientSide() && isAlive() && getHealth() < before
                && source.getEntity() instanceof LivingEntity attacker && CombatActors.mayHarm(attacker, this)
                && ArenaRuntime.opponent(this, attacker))
            shownMove().ifPresent(move -> onBodyHit(move, runningMoveTick()));
        return hurt;
    }

    protected abstract void onBodyHit(BeastMoveDefinition move, int tick);
    protected abstract String status();

    protected final void ranged(BeastMoveDefinition move, LivingEntity target, Vec3 origin, double power) {
        Vec3 hit = target.getBoundingBox().getCenter();
        if (!CombatTargetLock.clear(this, origin, hit)) return;
        float yaw = BeastGeometry.yawToward(hit.x - origin.x, hit.z - origin.z);
        hitVictim(move, target, power, move.knockback(), yaw, new CombatImpact.RangedMob(this, origin));
    }

    protected final Vec3 floor(Vec3 mark) {
        Vec3 above = mark.add(0, .5, 0);
        var hit = level().clip(new ClipContext(above, mark.add(0, -RULES.plume().floorSearch(), 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        return hit.getType() == HitResult.Type.MISS ? new Vec3(mark.x, getY(), mark.z) : hit.getLocation();
    }

    protected final List<LivingEntity> enemies(AABB box) {
        return level().getEntitiesOfClass(LivingEntity.class, box, e -> isVictim(e, getTarget()));
    }

    @Override protected boolean isVictim(LivingEntity candidate, LivingEntity target) {
        return super.isVictim(candidate, target) && hasLineOfSight(candidate);
    }

    @Override public AABB getBoundingBoxForCulling() {
        return super.getBoundingBoxForCulling().inflate(definition().attributes().followRange());
    }

    @Override public void tick() {
        super.tick();
        getParts()[0].place(getBoundingBox());
        if (level().isClientSide()) {
            if (isDeadOrDying()) deathPose.startIfStopped((int) clipTime(0) - deathTime);
            else if (hurtTime > previousHurt && !isMoveShown() && !down()) hurtPose.start((int) clipTime(0));
            if (isDeadOrDying() || hurtTime == 0 || isMoveShown() || down()) hurtPose.stop();
            previousHurt = hurtTime;
        } else if (isAlive()) {
            if (downTicks > 0 && --downTicks == 0) entityData.set(DOWN, false);
            bar.setProgress(Mth.clamp(getHealth() / getMaxHealth(), 0, 1));
            if (tickCount % 4 == 0) updateBar();
        } else bar.removeAllPlayers();
    }

    private void updateBar() {
        var realm = Component.translatable("world_sim.stage." + ResourceLocation.parse(RULES.realm()).getPath()
                + "." + (RULES.fighter(this).stage() + 1));
        String message = down() ? "失衡" : status();
        Component state = message.isEmpty() ? shownMove().map(m -> Component.translatable("move.yuanxian." + m.id().getPath()))
                .orElseGet(Component::empty) : Component.literal(message);
        var hp = Component.translatable("hud.yuanxian.sky_boss.health", Mth.ceil(getHealth()), Mth.ceil(getMaxHealth()));
        bar.setName(Component.translatable(BossBarPresentation.SKY_KEY, getDisplayName(), realm, state, hp));
        bar.setColor(down() ? BossEvent.BossBarColor.YELLOW : BossEvent.BossBarColor.RED);
        watchers.forEach(this::observe);
    }

    private void observe(ServerPlayer player) {
        if (isAlive() && player.isAlive() && ArenaRuntime.opponent(this, player)
                && distanceToSqr(player) <= Mth.square(definition().attributes().followRange())) bar.addPlayer(player);
        else bar.removePlayer(player);
    }

    @Override public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        watchers.add(player);
        observe(player);
    }

    @Override public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        watchers.remove(player);
        bar.removePlayer(player);
    }

    @Override public void remove(RemovalReason reason) {
        if (bar != null) bar.removeAllPlayers();
        super.remove(reason);
    }

    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("GroundedTicks", downTicks);
    }

    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        downTicks = Math.max(0, tag.getInt("GroundedTicks"));
        entityData.set(DOWN, downTicks > 0);
        setNoGravity(false);
        if (!level().isClientSide()) StatsRuntime.applyRealm(this, RULES.realm(), RULES.fighter(this).stage());
    }
}
